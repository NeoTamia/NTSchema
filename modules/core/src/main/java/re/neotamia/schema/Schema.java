package re.neotamia.schema;

/**
 * One node of a schema model: the description of an expected value.
 *
 * <p>
 * The set of shapes is closed (FR-001): text, integer, decimal, boolean, null, enumeration, object, list, tuple, dictionary, free shape, reference and constant
 * (spec 002). Each one is an immutable final class, built by its builder (see {@link Schemas}) and frozen by {@code build()}; adding a shape would break the
 * exhaustive switches of the integrators, so it is a major change of the contract.
 */
public sealed interface Schema permits StringSchema, IntegerSchema, NumberSchema, BooleanSchema, NullSchema, EnumSchema, ObjectSchema, ArraySchema, TupleSchema,
        MapSchema, AnySchema, RefSchema, ConstSchema {

    /**
     * The metadata of the shape: title, descriptions, default value, examples, deprecation and extensions.
     *
     * @return the metadata, never {@code null}
     */
    Metadata metadata();

    /**
     * Tells whether {@code null} is an accepted value of the shape.
     *
     * @return {@code true} when {@code null} is accepted; always {@code true} for a null shape and a free shape
     */
    boolean nullable();

    /**
     * The logic of the shape: {@code allOf}, {@code anyOf}, {@code oneOf}, {@code not}, {@code if}, {@code then} and {@code else}.
     *
     * @return the logic, never {@code null}; {@link Logic#empty()} for a shape without logic, and always for a reference, which carries none
     */
    Logic logic();
}
