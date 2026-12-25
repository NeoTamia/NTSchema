package re.neotamia.schema.internal;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * A keyed hash of the generic values, consistent with {@link JsonValues#equalsJson(Object, Object)}, by which the duplicates of a set are only looked for among
 * the items of the same hash.
 *
 * <p>
 * Not an API. The whole value is hashed, whatever its depth and its size, so that two distinct items share a hash by chance only and a set of n distinct items
 * costs about n comparisons. The hash is keyed by a secret drawn once per instance, so that no data can be crafted to make its items collide:
 * <ul>
 * <li>a text, a boolean and {@code null} go through SipHash-2-4, keyed by 128 random bits, one word of four characters at a time;</li>
 * <li>a number of the model hashes its value modulo a random prime of 31 bits, which is the same for every type and every scale of one value ({@code 1},
 * {@code 1.0} and {@code BigDecimal("1.00")}), and is computed without ever expanding an exponent;</li>
 * <li>a list chains the hashes of its items in order, and an object sums the hashes of its entries, whatever their order;</li>
 * <li>a value outside the model, a map with a key that is not a text and a map holding one text under two keys are equal only to themselves, and hash by their
 * identity.</li>
 * </ul>
 *
 * <p>
 * A cyclic value is not a JSON value: an item that reaches one of its own containers again is a duplicate only of itself (the same instance), and hashes by its
 * identity. The hash is iterative, and remembers the hash of every container it completes, so a container shared by several paths is hashed once.
 */
final class JsonHash {

    /** The source of the keys: one draw per validator. */
    private static final SecureRandom KEYS = new SecureRandom();

    private static final long NULL = 0x6e75_6c6cL << 32;
    private static final long FALSE = 0x6661_6c73L << 32;
    private static final long TRUE = 0x7472_7565L << 32;
    private static final long NUMBER = 0x6e75_6d62L << 32;
    private static final long TEXT = 0x7465_7874L << 32;
    private static final long LIST = 0x6c69_7374L << 32;
    private static final long MAP = 0x6d61_7073L << 32;
    private static final long IDENTITY = 0x6964_656eL << 32;

    private final long key0;
    private final long key1;
    private final long prime;
    private final BigInteger bigPrime;
    private final long inverseOfTen;

    /** A hash keyed by a secret drawn from a {@link SecureRandom}. */
    JsonHash() {
        this(KEYS);
    }

    /**
     * A hash keyed by a secret drawn from a source.
     *
     * @param random the source of the key and of the prime
     */
    JsonHash(Random random) {
        this.key0 = random.nextLong();
        this.key1 = random.nextLong();
        this.bigPrime = BigInteger.probablePrime(31, random);
        this.prime = bigPrime.longValue();
        this.inverseOfTen = power(10, prime - 2);
    }

    /**
     * The prime the numbers hash modulo, for a test that makes two distinct numbers collide.
     *
     * @return the prime, below {@code 2^31}
     */
    long prime() {
        return prime;
    }

    /**
     * A new hashing of the items of one set, which remembers the containers it has hashed.
     *
     * @return the hashing, for one thread
     */
    Items items() {
        return new Items();
    }

    /**
     * The hashing of the items of one set. It remembers the hash of each container it completes and each container found on a cycle, so a container shared by
     * several items is walked once.
     */
    final class Items {

        private final Map<Object, Long> done = new IdentityHashMap<>();
        private final Set<Object> cyclic = Collections.newSetFromMap(new IdentityHashMap<>());

        private Items() {}

        /**
         * Hashes a value.
         *
         * @param value the value, {@code null} included
         * @return the hash, equal for two values {@link JsonValues#equalsJson(Object, Object)} finds equal unless one of them is cyclic
         */
        long hash(Object value) {
            if (!isContainer(value)) return scalar(value);
            final Long known = done.get(value);
            if (known != null) return known;
            if (cyclic.contains(value) || !hasTextKeys(value)) return identity(value);
            final Deque<Frame> frames = new ArrayDeque<>();
            final Set<Object> path = Collections.newSetFromMap(new IdentityHashMap<>());
            frames.push(new Frame(value));
            path.add(value);
            while (true) {
                final Frame frame = frames.element();
                if (frame.iterator.hasNext()) {
                    final Object child = frame.next();
                    if (!isContainer(child)) {
                        frame.accept(scalar(child));
                        continue;
                    }
                    final Long memo = done.get(child);
                    if (memo != null) {
                        frame.accept(memo);
                    } else if (path.contains(child) || cyclic.contains(child)) {
                        for (Frame open : frames) {
                            cyclic.add(open.container);
                        }
                        return identity(value);
                    } else if (!hasTextKeys(child)) {
                        frame.accept(identity(child));
                    } else {
                        frames.push(new Frame(child));
                        path.add(child);
                    }
                    continue;
                }
                frames.pop();
                path.remove(frame.container);
                final long hash = frame.finish();
                done.put(frame.container, hash);
                if (frames.isEmpty()) return hash;
                frames.element().accept(hash);
            }
        }

        /**
         * Tells whether a value hashed before reaches one of its own containers again.
         *
         * @param value a value given to {@link #hash(Object)}
         * @return {@code true} for a cyclic container, which is a duplicate only of itself
         */
        boolean isCyclic(Object value) {
            return isContainer(value) && cyclic.contains(value);
        }
    }

    /** A container being hashed: the hash of its items so far, and where it stands among them. */
    private final class Frame {

        private final Object container;
        private final Iterator<?> iterator;
        private final boolean map;
        private long state;
        private long entries;
        private long key;

        Frame(Object container) {
            this.container = container;
            if (container instanceof Map<?, ?> object) {
                this.map = true;
                this.iterator = object.entrySet().iterator();
                this.state = sip(MAP ^ object.size());
            } else {
                final List<?> list = (List<?>) container;
                this.map = false;
                this.iterator = list.iterator();
                this.state = sip(LIST ^ list.size());
            }
        }

        /** The next item of a list, or the value of the next entry of an object, whose key is hashed on the way. */
        Object next() {
            if (!map) return iterator.next();
            final Map.Entry<?, ?> entry = (Map.Entry<?, ?>) iterator.next();
            key = sip(text((String) entry.getKey()));
            return entry.getValue();
        }

        void accept(long hash) {
            if (map) {
                entries += sip(key ^ hash);
            } else {
                state = sip(state ^ hash);
            }
        }

        long finish() {
            return map ? sip(state ^ entries) : state;
        }
    }

    private long scalar(Object value) {
        if (value == null) return sip(NULL);
        if (value instanceof String text) return text(text);
        if (value instanceof Boolean flag) return sip(flag ? TRUE : FALSE);
        if (JsonValues.isIntegerNumber(value) || JsonValues.isDecimalNumber(value)) return sip(NUMBER ^ residue((Number) value));
        return identity(value);
    }

    /** A value equal only to itself. Its own {@code hashCode} belongs to the data and is never called. */
    private long identity(Object value) {
        return sip(IDENTITY ^ (System.identityHashCode(value) & 0xffff_ffffL));
    }

    private long text(String text) {
        final int length = text.length();
        long hash = sip(TEXT ^ length);
        for (int start = 0; start < length; start += 4) {
            long word = 0;
            for (int index = Math.min(length, start + 4) - 1; index >= start; index--) {
                word = word << 16 | text.charAt(index);
            }
            hash = sip(hash ^ word);
        }
        return hash;
    }

    /**
     * The value of a number modulo the prime. With {@code v = u·10^-s} (unscaled value and scale), the residue is {@code u·10^-s mod p}: a ring homomorphism,
     * so every representation of one value gives one residue, and the scale only costs a modular power, logarithmic in the exponent.
     */
    private long residue(Number value) {
        if (value instanceof Long || value instanceof Integer || value instanceof Short || value instanceof Byte) {
            return Math.floorMod(value.longValue(), prime);
        }
        if (value instanceof BigInteger integer) return integer.mod(bigPrime).longValue();
        final BigDecimal decimal = JsonValues.toBigDecimal(value);
        final long unscaled = decimal.unscaledValue().mod(bigPrime).longValue();
        final long scale = decimal.scale();
        return unscaled * (scale >= 0 ? power(inverseOfTen, scale) : power(10, -scale)) % prime;
    }

    /** {@code base^exponent mod p}, by squaring: the operands stay below {@code 2^31}, so a product never overflows. */
    private long power(long base, long exponent) {
        long result = 1;
        long square = base % prime;
        for (long remaining = exponent; remaining > 0; remaining >>= 1) {
            if ((remaining & 1) == 1) result = result * square % prime;
            square = square * square % prime;
        }
        return result;
    }

    /** SipHash-2-4 of one word of eight bytes, keyed by the secret of this instance. */
    private long sip(long word) {
        long v0 = key0 ^ 0x736f_6d65_7073_6575L;
        long v1 = key1 ^ 0x646f_7261_6e64_6f6dL;
        long v2 = key0 ^ 0x6c79_6765_6e65_7261L;
        long v3 = key1 ^ 0x7465_6462_7974_6573L ^ word;
        final long last = 8L << 56;
        for (int round = 0; round < 8; round++) {
            if (round == 2) {
                v0 ^= word;
                v3 ^= last;
            } else if (round == 4) {
                v0 ^= last;
                v2 ^= 0xff;
            }
            v0 += v1;
            v1 = Long.rotateLeft(v1, 13) ^ v0;
            v0 = Long.rotateLeft(v0, 32);
            v2 += v3;
            v3 = Long.rotateLeft(v3, 16) ^ v2;
            v0 += v3;
            v3 = Long.rotateLeft(v3, 21) ^ v0;
            v2 += v1;
            v1 = Long.rotateLeft(v1, 17) ^ v2;
            v2 = Long.rotateLeft(v2, 32);
        }
        return v0 ^ v1 ^ v2 ^ v3;
    }

    private static boolean isContainer(Object value) {
        return value instanceof Map<?, ?> || value instanceof List<?>;
    }

    /**
     * A list, or a map whose keys are distinct texts: a map with another key, or with one text under two keys, is outside the model and equal to no other map.
     */
    private static boolean hasTextKeys(Object container) {
        return !(container instanceof Map<?, ?> map) || JsonValues.hasTextKeys(map) && !JsonValues.repeatsText(map);
    }
}
