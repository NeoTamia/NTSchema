package re.neotamia.schema.write;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Objects;

/**
 * Thrown when a model holds a construct the chosen dialect cannot express (FR-041).
 *
 * <p>
 * Nothing is dropped or approximated: the writer lists every such construct, with its location in the model, in the order it would have met them, and throws
 * before anything is written. {@link SchemaWriter#writeJson(re.neotamia.schema.SchemaDocument, Appendable)} therefore appends nothing to its destination. The
 * same model can still be written in a dialect that expresses it. It is an {@link IllegalArgumentException}, like the
 * {@link re.neotamia.schema.InvalidSchemaException} of the construction.
 */
public final class DialectException extends IllegalArgumentException {

    @Serial private static final long serialVersionUID = 1L;

    /** The dialect asked for. */
    private final Dialect dialect;

    /** The refused constructs, in writing order; an array so that the exception stays serializable. */
    private final Refusal[] refusals;

    /**
     * Creates the exception.
     *
     * @param dialect the dialect asked for, never {@code null}
     * @param refusals the refused constructs, in the order the writer meets them, at least one
     * @throws IllegalArgumentException if the list is empty
     */
    public DialectException(Dialect dialect, List<Refusal> refusals) {
        super(message(dialect, refusals));
        this.dialect = dialect;
        this.refusals = refusals.toArray(Refusal[]::new);
    }

    private static String message(Dialect dialect, List<Refusal> refusals) {
        Objects.requireNonNull(dialect, "The dialect must not be null.");
        Objects.requireNonNull(refusals, "The refusals must not be null.");
        if (refusals.isEmpty()) {
            throw new IllegalArgumentException("A dialect exception lists at least one refused construct.");
        }
        final StringBuilder message = new StringBuilder(dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12").append(" cannot express this model: ");
        for (int index = 0; index < refusals.size(); index++) {
            if (index > 0) message.append("; ");
            message.append(Objects.requireNonNull(refusals.get(index), "A refusal must not be null."));
        }
        return message.append('.').toString();
    }

    /**
     * The dialect asked for.
     *
     * @return the dialect
     */
    public Dialect dialect() {
        return dialect;
    }

    /**
     * The constructs the dialect cannot express, in the order the writer meets them.
     *
     * @return an unmodifiable list, never empty
     */
    public List<Refusal> refusals() {
        return List.of(refusals);
    }

    /**
     * One construct a dialect cannot express, and where it is in the model.
     *
     * <p>
     * A final class rather than a record, so that it can grow.
     */
    public static final class Refusal implements Serializable {

        @Serial private static final long serialVersionUID = 1L;

        /** The location in the model. */
        private final String location;

        /** The construct, as written in JSON Schema. */
        private final String construct;

        private Refusal(String location, String construct) {
            this.location = Objects.requireNonNull(location, "The location of a refusal must not be null.");
            this.construct = Objects.requireNonNull(construct, "The construct of a refusal must not be null.");
        }

        /**
         * A refused construct.
         *
         * @param location the location in the model, as an {@link re.neotamia.schema.InvalidSchemaException} gives it, for example
         *            {@code definitions.Item.unevaluatedProperties}; {@code root} for the root shape itself
         * @param construct the construct as written in JSON Schema, for example {@code unevaluatedProperties} or {@code minContains: 2}
         * @return the refusal
         */
        public static Refusal of(String location, String construct) {
            return new Refusal(location, construct);
        }

        /**
         * The location of the construct in the model.
         *
         * @return the location, for example {@code definitions.Item.unevaluatedProperties}
         */
        public String location() {
            return location;
        }

        /**
         * The construct, as written in JSON Schema.
         *
         * @return the construct, for example {@code minContains: 2}
         */
        public String construct() {
            return construct;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            return other instanceof Refusal that && location.equals(that.location) && construct.equals(that.construct);
        }

        @Override
        public int hashCode() {
            return Objects.hash(location, construct);
        }

        /**
         * The construct and its location, as the message of the exception lists them.
         *
         * @return for example {@code minContains: 2 at items.minContains}
         */
        @Override
        public String toString() {
            return construct + " at " + location;
        }
    }
}
