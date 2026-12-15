package re.neotamia.schema.internal;

/**
 * The two local formats of the model, written to the byte as research.md R7 states them.
 *
 * <p>Not an API. A local date-time and a local time have no RFC: they are written as a {@code pattern}
 * instead of a {@code format}, so that an editor and this library agree, and they are validated by that same
 * pattern (through {@link Patterns}). The fields are bounded (month 01-12, day 01-31, hour 00-23), the
 * seconds and the fraction are optional because {@code LocalDateTime.toString()} omits a zero seconds field,
 * and the fraction goes up to nine digits, the precision of a Java {@code nanoseconds}. The pattern is
 * anchored on the end of the text: with the translation of {@code $} of {@link Patterns}, a trailing line
 * break is refused.
 */
public final class LocalPatterns {

    /**
     * A local date-time, for example {@code 2026-01-01T10:00}, {@code 2026-02-31T10:00:00} or
     * {@code 2026-01-01T10:00:00.123456789}.
     */
    public static final String LOCAL_DATE_TIME =
            "^[0-9]{4}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])T([01][0-9]|2[0-3]):[0-5][0-9](:[0-5][0-9](\\.[0-9]{1,9})?)?$";

    /**
     * A local time, for example {@code 10:00} or {@code 10:00:00.123456789}.
     */
    public static final String LOCAL_TIME = "^([01][0-9]|2[0-3]):[0-5][0-9](:[0-5][0-9](\\.[0-9]{1,9})?)?$";

    private LocalPatterns() {}
}
