package re.neotamia.schema.validate;

import java.util.Objects;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.internal.Traversal;

/**
 * The validation of a generic value against a schema model, and the report of what does not conform.
 *
 * <p>
 * A validator is prepared once from a document and its options, then reused as often as needed, including from several threads: the model is immutable and the
 * traversal keeps its state on its own stack.
 *
 * <p>
 * {@link #validate(Object)} <strong>never</strong> throws because of the value it is given: a wrong type, a {@code NaN}, a value outside the generic model, a
 * cyclic container and a value nested over a hundred thousand levels all produce a {@link ValidationReport}. The only programming errors it refuses are a
 * {@code null} document and a {@code null} option. The report follows the contract of {@code specs/001-schema-model-validation/contracts/report-format.md}: its
 * order is the depth-first order of the data, an absent key is never an anomaly, and a value carries at most one of {@code missing-value} and
 * {@code wrong-type}.
 *
 * <p>
 * A key of the validated {@code Map} that is not a {@code String} is reported as {@code wrong-type} at the path of the dictionary or of the object that holds
 * it, because a path segment is a key or an index and has no form for a non-text key. A map holding one text under two keys, which only a map comparing its
 * keys by identity can, is reported the same way, once per text: the first entry of the text is validated, and the others, whose path would be the same, are
 * not.
 *
 * <p>
 * The validator reads the containers it is given in place, without copying them, unlike the builders of the API, which copy the collections they are given at
 * the latest at their {@code build()}: the value must not be modified during {@link #validate(Object)}, by another thread or otherwise. A value modified during
 * its validation is outside this contract: the iteration of its containers may throw, as a {@link java.util.ConcurrentModificationException}, or the report may
 * describe a state the value never had.
 */
public final class Validator {

    private final Traversal traversal;

    private Validator(Traversal traversal) {
        this.traversal = traversal;
    }

    /**
     * A validator of a document, with the default severities.
     *
     * @param document the document to validate against, never {@code null}
     * @return the validator
     */
    public static Validator of(SchemaDocument document) {
        return of(document, ValidationOptions.defaults());
    }

    /**
     * A validator of a document, with options that replace the severity of some categories.
     *
     * @param document the document to validate against, never {@code null}
     * @param options the options, never {@code null}
     * @return the validator
     */
    public static Validator of(SchemaDocument document, ValidationOptions options) {
        Objects.requireNonNull(document, "The document must not be null.");
        Objects.requireNonNull(options, "The options must not be null.");
        return new Validator(new Traversal(document, options));
    }

    /**
     * Validates a value and returns every anomaly it carries, in the order of the data.
     *
     * @param data the value, {@code null} included; never an exception because of it, as long as it is not modified during the call
     * @return the report, which is a success if and only if it holds no {@link Severity#ERROR} anomaly
     */
    public ValidationReport validate(Object data) {
        return traversal.validate(data);
    }
}
