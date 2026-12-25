package re.neotamia.schema.validate;

/**
 * The severity of an anomaly, and the only thing that decides the verdict of a report.
 *
 * <p>
 * A report is a success if and only if it contains no {@link #ERROR} anomaly: a report made only of {@link #WARNING}s is therefore a success. Each
 * {@code Category} has a default severity, which the {@code ValidationOptions} can replace for a given category.
 */
public enum Severity {

    /** An anomaly that makes the value invalid. */
    ERROR,

    /** An anomaly that does not change the verdict, for example an integer written as a decimal. */
    WARNING
}
