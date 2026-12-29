package re.neotamia.schema;

/**
 * The text formats that a string shape can require.
 *
 * <p>
 * The standard formats are written as a JSON Schema {@code format} and checked strictly against their reference, their RFC or, for {@code regex}, the syntax of
 * ECMA-262. The two local formats are not RFC 3339: they are written as a strict {@code pattern} and validated by that same pattern, so that an editor and this
 * library agree on the verdict, and they stay checked when the standard ones are left to the editors ({@code ValidationOptions.checkFormats(false)}).
 */
public enum StringFormat {

    /**
     * A calendar date, in the {@code full-date} form of RFC 3339: {@code YYYY-MM-DD}.
     */
    DATE,

    /**
     * A time of day with a mandatory offset, in the {@code full-time} form of RFC 3339: {@code HH:MM:SS[.fraction](Z|+HH:MM|-HH:MM)}.
     */
    TIME,

    /**
     * A date and a time with a mandatory offset, in the {@code date-time} form of RFC 3339.
     */
    DATE_TIME,

    /**
     * An absolute URI as defined by RFC 3986: a mandatory scheme, then a scheme-specific part.
     */
    URI,

    /**
     * A mailbox as defined by RFC 5321: a dot-atom or quoted local part, then a domain or an address literal.
     */
    EMAIL,

    /**
     * A universally unique identifier as defined by RFC 4122: the {@code 8-4-4-4-12} hexadecimal form, case insensitive.
     */
    UUID,

    /**
     * A date and a time without an offset, for example {@code 2026-01-01T10:00}: bounded fields (month 01-12, day 01-31, hour 00-23), optional seconds and
     * fraction, no calendar check.
     */
    LOCAL_DATE_TIME,

    /**
     * A time of day without an offset, for example {@code 10:00}: bounded fields, optional seconds and fraction, no calendar check.
     */
    LOCAL_TIME,

    /**
     * An ECMA-262 2025 regular expression, in Unicode mode (the {@code u} flag), its early errors included: the syntax of a JSON Schema {@code pattern}.
     *
     * <p>
     * The check is that of the syntax alone. A pattern that ECMA-262 accepts is valid here even where this library cannot translate it to
     * {@code java.util.regex} with the same meaning, since the format asks what a regular expression is, not what this library can match (research.md R17).
     */
    REGEX
}
