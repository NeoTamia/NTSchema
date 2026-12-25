package re.neotamia.schema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.SequencedMap;
import java.util.SequencedSet;
import java.util.Set;

/**
 * An object shape: the expected value is a map with text keys, whose properties are declared.
 *
 * <p>
 * An object is <strong>closed</strong> by default: an undeclared key is refused. It is the common case of a configuration, and {@code $schema} or another
 * editor key is allowed with {@link Builder#allowExtra(String...)}. {@link Builder#open()} and {@link Builder#additional(Schema)} make it open or typed
 * instead.
 *
 * <p>
 * A key may be <strong>required</strong> ({@link Builder#required(String...)}, {@link Builder#requiredProperty(String, Schema)}): its absence is then a
 * {@code missing-key} anomaly at the path of the object. Without a required key, an absent property gives no anomaly, as in spec 001. The presence of a key may
 * also require other keys ({@link Builder#dependentRequired(String, String...)}) or a shape of the whole object
 * ({@link Builder#dependentSchema(String, Schema)}), evaluated on the same value.
 */
public final class ObjectSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final Logic logic;
    private final SequencedMap<String, Schema> properties;
    private final Additional additional;
    private final SequencedSet<String> extraNames;
    private final SequencedSet<String> required;
    private final SequencedMap<String, SequencedSet<String>> dependentRequired;
    private final SequencedMap<String, Schema> dependentSchemas;
    private final OptionalInt minProperties;
    private final OptionalInt maxProperties;

    private ObjectSchema(Builder builder) {
        this.metadata = builder.buildMetadata();
        this.nullable = builder.isNullable();
        this.logic = builder.buildLogic();
        this.properties = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(builder.properties));
        this.additional = builder.additional;
        this.extraNames = Collections.unmodifiableSequencedSet(new LinkedHashSet<>(builder.extraNames));
        this.required = Collections.unmodifiableSequencedSet(new LinkedHashSet<>(builder.required));
        final SequencedMap<String, SequencedSet<String>> dependencies = new LinkedHashMap<>();
        builder.dependentRequired.forEach((key, names) -> dependencies.put(key, Collections.unmodifiableSequencedSet(new LinkedHashSet<>(names))));
        this.dependentRequired = Collections.unmodifiableSequencedMap(dependencies);
        this.dependentSchemas = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(builder.dependentSchemas));
        this.minProperties = builder.minProperties;
        this.maxProperties = builder.maxProperties;
    }

    @Override
    public Metadata metadata() {
        return metadata;
    }

    @Override
    public boolean nullable() {
        return nullable;
    }

    @Override
    public Logic logic() {
        return logic;
    }

    /**
     * The declared properties, in the order of the calls to {@link Builder#property(String, Schema)}.
     *
     * @return an unmodifiable map of the properties
     */
    public SequencedMap<String, Schema> properties() {
        return properties;
    }

    /**
     * What an undeclared key may be: nothing, anything, or the values of a shape.
     *
     * @return the additional behaviour, {@link Additional.Closed} by default
     */
    public Additional additional() {
        return additional;
    }

    /**
     * The undeclared key names that a closed object accepts anyway.
     *
     * @return an unmodifiable set of the names, empty unless the object is closed
     */
    public SequencedSet<String> extraNames() {
        return extraNames;
    }

    /**
     * The keys whose absence is a {@code missing-key} anomaly, in the order of the calls to {@link Builder#required(String...)} and
     * {@link Builder#requiredProperty(String, Schema)}.
     *
     * @return an unmodifiable set of the names, empty by default
     */
    public SequencedSet<String> required() {
        return required;
    }

    /**
     * The keys that the presence of a key requires, by key, in the order of the calls to {@link Builder#dependentRequired(String, String...)}.
     *
     * @return an unmodifiable map of unmodifiable sets, empty by default
     */
    public SequencedMap<String, SequencedSet<String>> dependentRequired() {
        return dependentRequired;
    }

    /**
     * The shapes of the whole object that the presence of a key requires, by key, in the order of the calls to {@link Builder#dependentSchema(String, Schema)}.
     * A key may have both required keys and a shape.
     *
     * @return an unmodifiable map, empty by default
     */
    public SequencedMap<String, Schema> dependentSchemas() {
        return dependentSchemas;
    }

    /**
     * The minimum number of entries of the object, whatever their keys.
     *
     * @return the minimum, zero or more, or an empty {@link OptionalInt}
     */
    public OptionalInt minProperties() {
        return minProperties;
    }

    /**
     * The maximum number of entries of the object, whatever their keys.
     *
     * @return the maximum, zero or more, or an empty {@link OptionalInt}
     */
    public OptionalInt maxProperties() {
        return maxProperties;
    }

    /**
     * A builder holding the values of this shape.
     *
     * <p>
     * The builder holds the same shape instances as this object, for the properties and the typed keys: they are not copied. Two objects derived from one base
     * through {@code toBuilder()} therefore share those instances, and the writer extracts a shared one as a definition referenced by both (for example
     * {@code a.host}, named after its first written occurrence), which is valid output.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder();
        builder.copyOf(this);
        // Through property(), so that the copy knows its names and refuses a duplicate as a fresh builder does.
        properties.forEach(builder::property);
        builder.additional = additional;
        builder.extraNames.addAll(extraNames);
        builder.required.addAll(required);
        dependentRequired.forEach((key, names) -> builder.dependentRequired.put(key, new ArrayList<>(names)));
        builder.dependentSchemas.putAll(dependentSchemas);
        builder.minProperties = minProperties;
        builder.maxProperties = maxProperties;
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ObjectSchema that)) return false;
        // In declaration order: the writer keeps it, so the same properties in another order are another schema.
        return nullable == that.nullable && metadata.equals(that.metadata) && logic.equals(that.logic) && Ordered.equals(properties, that.properties)
                && additional.equals(that.additional) && Ordered.equals(extraNames, that.extraNames) && Ordered.equals(required, that.required)
                && Ordered.equalsNested(dependentRequired, that.dependentRequired) && Ordered.equals(dependentSchemas, that.dependentSchemas)
                && minProperties.equals(that.minProperties) && maxProperties.equals(that.maxProperties);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic, nullable, Ordered.hash(properties), additional, Ordered.hash(extraNames), Ordered.hash(required),
                Ordered.hashNested(dependentRequired), Ordered.hash(dependentSchemas), minProperties, maxProperties);
    }

    @Override
    public String toString() {
        return "ObjectSchema{metadata=" + metadata + ", nullable=" + nullable + ", logic=" + logic + ", properties=" + properties.keySet() + ", additional="
                + additional + ", extraNames=" + extraNames + ", required=" + required + ", dependentRequired=" + dependentRequired + ", dependentSchemas="
                + dependentSchemas.keySet() + ", minProperties=" + minProperties + ", maxProperties=" + maxProperties + '}';
    }

    /**
     * What an undeclared key of the object may be.
     */
    public sealed interface Additional {

        /**
         * An undeclared key is refused.
         */
        record Closed() implements Additional {
        }

        /**
         * An undeclared key is accepted, whatever its value.
         */
        record Open() implements Additional {
        }

        /**
         * An undeclared key is accepted, and its value must follow a shape.
         *
         * @param schema the shape of the values
         */
        record Typed(Schema schema) implements Additional {

            /**
             * Creates the behaviour.
             *
             * @param schema the shape of the values, never {@code null}
             */
            public Typed {
                Objects.requireNonNull(schema, "The shape of the values must not be null.");
            }
        }
    }

    /**
     * The builder of an object shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, ObjectSchema> {

        private final SequencedMap<String, Schema> properties = new LinkedHashMap<>();
        private final List<String> names = new ArrayList<>();
        private final List<String> duplicates = new ArrayList<>();
        private Additional additional = new Additional.Closed();
        private final SequencedSet<String> extraNames = new LinkedHashSet<>();
        private final SequencedSet<String> required = new LinkedHashSet<>();
        private final List<String> requiredTwice = new ArrayList<>();
        private final SequencedMap<String, List<String>> dependentRequired = new LinkedHashMap<>();
        private final SequencedMap<String, Schema> dependentSchemas = new LinkedHashMap<>();
        private final List<String> dependentTwice = new ArrayList<>();
        private OptionalInt minProperties = OptionalInt.empty();
        private OptionalInt maxProperties = OptionalInt.empty();

        Builder() {}

        /**
         * Declares a property.
         *
         * @param name the name of the key, never {@code null} nor declared twice
         * @param schema the shape of the value, never {@code null}
         * @return this builder
         */
        public Builder property(String name, Schema schema) {
            Objects.requireNonNull(name, "The name of a property must not be null.");
            Objects.requireNonNull(schema, "The shape of a property must not be null.");
            if (names.contains(name)) {
                duplicates.add(name);
            }
            names.add(name);
            properties.put(name, schema);
            return this;
        }

        /**
         * Declares a property, the shape of the value being built now.
         *
         * @param name the name of the key, never {@code null} nor declared twice
         * @param schema the builder of the shape of the value, never {@code null}
         * @return this builder
         */
        public Builder property(String name, SchemaBuilder<?, ?> schema) {
            Objects.requireNonNull(name, "The name of a property must not be null.");
            Objects.requireNonNull(schema, "The shape of a property must not be null.");
            try {
                return property(name, schema.build());
            } catch (InvalidSchemaException e) {
                // Deferred, so that the place this object holds in the model prefixes the location too.
                // Never withdrawn: declaring the same name again is the duplicate the contract refuses,
                // not a correction, so a property can only be fixed on a fresh builder.
                defer("properties." + name, "properties." + name + "." + e.location(), e.reason());
                return this;
            }
        }

        /**
         * Requires keys: the absence of each one is a {@code missing-key} anomaly at the path of the object. Each call appends, in order.
         *
         * <p>
         * A required key is a property, an extra name, or any key of an open or typed object; {@link #build()} refuses a key required twice, and a key that a
         * closed object forbids, since every value would then be invalid.
         *
         * @param names the names of the keys, none of them {@code null}
         * @return this builder
         */
        public Builder required(String... names) {
            Objects.requireNonNull(names, "The required names must not be null.");
            for (String name : names) {
                require(Objects.requireNonNull(name, "A required name must not be null."));
            }
            return this;
        }

        /**
         * Declares a property and requires its key: {@link #property(String, Schema)} then {@link #required(String...)}.
         *
         * @param name the name of the key, never {@code null} nor declared twice
         * @param schema the shape of the value, never {@code null}
         * @return this builder
         */
        public Builder requiredProperty(String name, Schema schema) {
            property(name, schema);
            require(name);
            return this;
        }

        /**
         * Declares a property, the shape of the value being built now, and requires its key.
         *
         * @param name the name of the key, never {@code null} nor declared twice
         * @param schema the builder of the shape of the value, never {@code null}
         * @return this builder
         */
        public Builder requiredProperty(String name, SchemaBuilder<?, ?> schema) {
            property(name, schema);
            require(name);
            return this;
        }

        private void require(String name) {
            if (!required.add(name)) requiredTwice.add(name);
        }

        /**
         * Requires keys when a key is present: the absence of each one is a {@code missing-key} anomaly at the path of the object, expected
         * {@code <name> (required by <key>)}. Each call appends to the keys of its key, in order; a key may require nothing, and may also have a dependent
         * shape.
         *
         * <p>
         * {@link #build()} refuses a key listed twice for one key, and, as for {@link #required(String...)}, a required key that a closed object forbids.
         *
         * @param key the key whose presence requires the others, never {@code null}
         * @param names the required keys, none of them {@code null}
         * @return this builder
         */
        public Builder dependentRequired(String key, String... names) {
            Objects.requireNonNull(key, "The key of a dependency must not be null.");
            Objects.requireNonNull(names, "The required names must not be null.");
            final List<String> listed = dependentRequired.computeIfAbsent(key, ignored -> new ArrayList<>());
            for (String name : names) {
                listed.add(Objects.requireNonNull(name, "A required name must not be null."));
            }
            return this;
        }

        /**
         * Requires a shape of the whole object when a key is present: the object is then also checked against the shape, on the same value, and the anomalies
         * of the shape are reported at their paths, in data order with those of the object.
         *
         * <p>
         * {@link #build()} refuses a second shape for one key. A key may also require keys through {@link #dependentRequired(String, String...)}.
         *
         * @param key the key whose presence requires the shape, never {@code null}
         * @param schema the shape, never {@code null}
         * @return this builder
         */
        public Builder dependentSchema(String key, Schema schema) {
            Objects.requireNonNull(key, "The key of a dependency must not be null.");
            Objects.requireNonNull(schema, "The dependent shape must not be null.");
            if (dependentSchemas.containsKey(key)) dependentTwice.add(key);
            dependentSchemas.put(key, schema);
            return this;
        }

        /**
         * Requires a shape of the whole object when a key is present, the shape being built now.
         *
         * @param key the key whose presence requires the shape, never {@code null}
         * @param schema the builder of the shape, never {@code null}
         * @return this builder
         */
        public Builder dependentSchema(String key, SchemaBuilder<?, ?> schema) {
            Objects.requireNonNull(key, "The key of a dependency must not be null.");
            Objects.requireNonNull(schema, "The dependent shape must not be null.");
            try {
                return dependentSchema(key, schema.build());
            } catch (InvalidSchemaException e) {
                // Deferred like a property: the place this object holds in the model prefixes the location too.
                defer("dependentSchemas." + key, "dependentSchemas." + key + "." + e.location(), e.reason());
                return this;
            }
        }

        /**
         * Sets the minimum number of entries of the object, whatever their keys: a smaller object is an {@code invalid-size} anomaly.
         *
         * @param count the minimum, zero or more
         * @return this builder
         */
        public Builder minProperties(int count) {
            this.minProperties = OptionalInt.of(count);
            return this;
        }

        /**
         * Sets the maximum number of entries of the object, whatever their keys: a larger object is an {@code invalid-size} anomaly.
         *
         * @param count the maximum, zero or more
         * @return this builder
         */
        public Builder maxProperties(int count) {
            this.maxProperties = OptionalInt.of(count);
            return this;
        }

        /**
         * Makes the object closed: an undeclared key is refused. It is the default.
         *
         * @return this builder
         */
        public Builder closed() {
            this.additional = new Additional.Closed();
            return this;
        }

        /**
         * Makes the object open: an undeclared key is accepted, whatever its value.
         *
         * @return this builder
         */
        public Builder open() {
            this.additional = new Additional.Open();
            return this;
        }

        /**
         * Makes the object typed: an undeclared key is accepted as long as its value follows the shape.
         *
         * @param schema the shape of the values, never {@code null}
         * @return this builder
         */
        public Builder additional(Schema schema) {
            this.additional = new Additional.Typed(Objects.requireNonNull(schema, "The shape of the values must not be null."));
            return this;
        }

        /**
         * Allows undeclared key names in a closed object.
         *
         * @param names the allowed names, none of them {@code null}
         * @return this builder
         */
        public Builder allowExtra(String... names) {
            Objects.requireNonNull(names, "The names must not be null.");
            for (String name : names) {
                extraNames.add(Objects.requireNonNull(name, "An allowed name must not be null."));
            }
            return this;
        }

        /** Tells whether a closed object admits a key: a property or an extra name. */
        private boolean admits(String name) {
            return properties.containsKey(name) || extraNames.contains(name);
        }

        @Override
        public ObjectSchema build() {
            throwIfDeferred();
            if (!duplicates.isEmpty()) {
                throw new InvalidSchemaException("properties", "`" + duplicates.getFirst() + "` is declared twice");
            }
            if (!extraNames.isEmpty() && !(additional instanceof Additional.Closed)) {
                throw new InvalidSchemaException("extraNames",
                        "only a closed object allows extra names: this object is " + (additional instanceof Additional.Open ? "open" : "typed"));
            }
            for (String name : extraNames) {
                if (properties.containsKey(name)) {
                    throw new InvalidSchemaException("extraNames", "`" + name + "` is already a declared property");
                }
            }
            if (minProperties.isPresent() && minProperties.getAsInt() < 0) {
                throw new InvalidSchemaException("minProperties", "the minimum number of properties must be zero or more");
            }
            if (maxProperties.isPresent() && maxProperties.getAsInt() < 0) {
                throw new InvalidSchemaException("maxProperties", "the maximum number of properties must be zero or more");
            }
            if (minProperties.isPresent() && maxProperties.isPresent() && minProperties.getAsInt() > maxProperties.getAsInt()) {
                throw new InvalidSchemaException("minProperties",
                        "the minimum number of properties (" + minProperties.getAsInt() + ") is greater than the maximum (" + maxProperties.getAsInt() + ")");
            }
            for (Map.Entry<String, List<String>> dependency : dependentRequired.entrySet()) {
                final Set<String> seen = new HashSet<>();
                for (String name : dependency.getValue()) {
                    if (!seen.add(name)) {
                        throw new InvalidSchemaException("dependentRequired." + dependency.getKey(), "`" + name + "` is listed twice");
                    }
                }
            }
            if (!dependentTwice.isEmpty()) {
                throw new InvalidSchemaException("dependentSchemas." + dependentTwice.getFirst(), "a dependent shape is declared twice for this key");
            }
            if (!requiredTwice.isEmpty()) {
                throw new InvalidSchemaException("required", "`" + requiredTwice.getFirst() + "` is required twice");
            }
            if (additional instanceof Additional.Closed) {
                for (String name : required) {
                    if (!admits(name)) {
                        throw new InvalidSchemaException("required", "`" + name
                                + "` is required, but this closed object neither declares it nor allows it as an extra name: every value would be invalid");
                    }
                }
                for (Map.Entry<String, List<String>> dependency : dependentRequired.entrySet()) {
                    for (String name : dependency.getValue()) {
                        if (!admits(name)) {
                            throw new InvalidSchemaException("dependentRequired." + dependency.getKey(),
                                    "`" + name
                                            + "` is required, but this closed object neither declares it nor allows it as an extra name: every value holding `"
                                            + dependency.getKey() + "` would be invalid");
                        }
                    }
                }
            }
            return new ObjectSchema(this);
        }
    }
}
