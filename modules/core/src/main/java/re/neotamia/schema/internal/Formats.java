package re.neotamia.schema.internal;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import re.neotamia.schema.StringFormat;

/**
 * The strict checks of the eight formats of the model.
 *
 * <p>Not an API. The six standard formats are the ones of JSON Schema and are checked by the grammars of
 * research.md R7: RFC 3339 full-date with the calendar check, RFC 3339 full-time with a mandatory offset and
 * the leap second at 23:59:60 UTC, RFC 3339 date-time, RFC 3986 absolute URI with a mandatory scheme, RFC 5321
 * mailbox and RFC 4122 UUID. The reference of the verdicts is the JSON-Schema-Test-Suite, copied into the test
 * resources: where it and this class would diverge, the suite decides.
 *
 * <p>The two local formats have no RFC: {@link LocalPatterns} holds the pattern, which is also the one the
 * writer emits, so that an editor and this library agree. It is compiled through {@link Patterns}, which
 * translates the anchoring of {@code $} into a strict end of text: a trailing line break is refused.
 *
 * <p>Every check is anchored, so a text with a trailing space or a trailing line break is refused.
 */
public final class Formats {

    /** The hexadecimal digit, of a percent-encoding, an address or a UUID. */
    private static final String HEX = "[0-9A-Fa-f]";

    private static final String UNRESERVED = "[A-Za-z0-9\\-._~]";
    private static final String SUB_DELIMITS = "[!$&'()*+,;=]";
    private static final String PERCENT = "%" + HEX + "{2}";
    private static final String PCHAR = "(?:" + UNRESERVED + "|" + PERCENT + "|" + SUB_DELIMITS + "|[:@])";
    private static final String USER_INFO = "(?:" + UNRESERVED + "|" + PERCENT + "|" + SUB_DELIMITS + "|:)*";
    private static final String DEC_OCTET = "(?:25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9][0-9]|[0-9])";
    private static final String IPV4 = DEC_OCTET + "(?:\\." + DEC_OCTET + "){3}";
    private static final String H16 = HEX + "{1,4}";
    private static final String LS32 = "(?:" + H16 + ":" + H16 + "|" + IPV4 + ")";

    /** IPv6address of RFC 3986, in its nine alternatives. */
    private static final String IPV6 = "(?:"
            + "(?:" + H16 + ":){6}" + LS32
            + "|::(?:" + H16 + ":){5}" + LS32
            + "|(?:" + H16 + ")?::(?:" + H16 + ":){4}" + LS32
            + "|(?:(?:" + H16 + ":){0,1}" + H16 + ")?::(?:" + H16 + ":){3}" + LS32
            + "|(?:(?:" + H16 + ":){0,2}" + H16 + ")?::(?:" + H16 + ":){2}" + LS32
            + "|(?:(?:" + H16 + ":){0,3}" + H16 + ")?::" + H16 + ":" + LS32
            + "|(?:(?:" + H16 + ":){0,4}" + H16 + ")?::" + LS32
            + "|(?:(?:" + H16 + ":){0,5}" + H16 + ")?::" + H16
            + "|(?:(?:" + H16 + ":){0,6}" + H16 + ")?::)";

    private static final String IPV_FUTURE = "v" + HEX + "+\\.[A-Za-z0-9\\-._~!$&'()*+,;=:]+";
    private static final String REG_NAME = "(?:" + UNRESERVED + "|" + PERCENT + "|" + SUB_DELIMITS + ")*";
    private static final String HOST = "(?:\\[(?:" + IPV6 + "|" + IPV_FUTURE + ")\\]|" + IPV4 + "|" + REG_NAME + ")";
    private static final String AUTHORITY = "(?:" + USER_INFO + "@)?" + HOST + "(?::[0-9]*)?";
    private static final String PATH_ABEMPTY = "(?:/" + PCHAR + "*)*";
    private static final String PATH_ABSOLUTE = "/(?:" + PCHAR + "+(?:/" + PCHAR + "*)*)?";
    private static final String PATH_ROOTLESS = PCHAR + "+(?:/" + PCHAR + "*)*";
    private static final String SCHEME = "[A-Za-z][A-Za-z0-9+\\-.]*";
    private static final String QUERY = "(?:\\?(?:" + PCHAR + "|[/?])*)?";
    private static final String FRAGMENT = "(?:#(?:" + PCHAR + "|[/?])*)?";

    /** The {@code atext} of RFC 5321, without its brackets. */
    private static final String ATEXT = "A-Za-z0-9!#$%&'*+\\-/=?^_`{|}~";

    private static final String DOT_ATOM_TEXT = "[" + ATEXT + "]+(?:\\.[" + ATEXT + "]+)*";
    private static final String QUOTED_STRING = "\"(?:[\\x20-\\x21\\x23-\\x5B\\x5D-\\x7E]|\\\\[\\x20-\\x7E])*\"";
    private static final String LABEL = "[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?";
    private static final String DOMAIN_NAME = LABEL + "(?:\\." + LABEL + ")*";
    private static final String ADDRESS_LITERAL = "\\[(?:" + IPV4 + "|[Ii][Pp][Vv]6:" + IPV6 + ")\\]";

    private static final Pattern DATE_PATTERN = Pattern.compile("^([0-9]{4})-([0-9]{2})-([0-9]{2})\\z");

    private static final Pattern TIME_PATTERN =
            Pattern.compile("^([0-9]{2}):([0-9]{2}):([0-9]{2})(?:\\.[0-9]+)?(?:[Zz]|([+\\-])([0-9]{2}):([0-9]{2}))\\z");

    private static final Pattern DATE_TIME_PATTERN =
            Pattern.compile("^([0-9]{4})-([0-9]{2})-([0-9]{2})[Tt]([0-9]{2}):([0-9]{2}):([0-9]{2})(?:\\.[0-9]+)?"
                    + "(?:[Zz]|([+\\-])([0-9]{2}):([0-9]{2}))\\z");

    private static final Pattern URI_PATTERN = Pattern.compile("^" + SCHEME + ":(?://"
            + AUTHORITY + PATH_ABEMPTY + "|" + PATH_ABSOLUTE + "|" + PATH_ROOTLESS + "|" + ")" + QUERY + FRAGMENT
            + "\\z");

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^(?:" + DOT_ATOM_TEXT + "|" + QUOTED_STRING + ")@(?:" + DOMAIN_NAME + "|" + ADDRESS_LITERAL + ")\\z");

    private static final Pattern UUID_PATTERN =
            Pattern.compile("^" + HEX + "{8}-" + HEX + "{4}-" + HEX + "{4}-" + HEX + "{4}-" + HEX + "{12}\\z");

    private static final Pattern LOCAL_DATE_TIME_PATTERN =
            Patterns.compile(LocalPatterns.LOCAL_DATE_TIME, "LocalPatterns.LOCAL_DATE_TIME");

    private static final Pattern LOCAL_TIME_PATTERN =
            Patterns.compile(LocalPatterns.LOCAL_TIME, "LocalPatterns.LOCAL_TIME");

    private static final int MINUTES_PER_DAY = 24 * 60;
    private static final int LEAP_SECOND_MINUTE = 23 * 60 + 59;
    private static final int MAX_SECOND = 60;

    private static final int[] DAYS_PER_MONTH = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};

    private Formats() {}

    /**
     * Tells whether a text respects a format of the model.
     *
     * @param format the format, never {@code null}
     * @param text the text, never {@code null}
     * @return {@code true} if the text respects the format
     */
    public static boolean matches(StringFormat format, String text) {
        Objects.requireNonNull(format, "The format must not be null.");
        Objects.requireNonNull(text, "The text must not be null.");
        return switch (format) {
            case DATE -> isDate(text);
            case TIME -> isTime(text);
            case DATE_TIME -> isDateTime(text);
            case URI -> URI_PATTERN.matcher(text).matches();
            case EMAIL -> EMAIL_PATTERN.matcher(text).matches();
            case UUID -> UUID_PATTERN.matcher(text).matches();
            case LOCAL_DATE_TIME -> LOCAL_DATE_TIME_PATTERN.matcher(text).find();
            case LOCAL_TIME -> LOCAL_TIME_PATTERN.matcher(text).find();
        };
    }

    /**
     * The format a JSON Schema names, when it is one of the six standard ones.
     *
     * @param jsonName the name of the {@code format} keyword, for example {@code date-time}
     * @return the format, or an empty {@link Optional} for a name the model does not know
     */
    public static Optional<StringFormat> byJsonName(String jsonName) {
        Objects.requireNonNull(jsonName, "The name of a format must not be null.");
        return switch (jsonName) {
            case "date" -> Optional.of(StringFormat.DATE);
            case "time" -> Optional.of(StringFormat.TIME);
            case "date-time" -> Optional.of(StringFormat.DATE_TIME);
            case "uri" -> Optional.of(StringFormat.URI);
            case "email" -> Optional.of(StringFormat.EMAIL);
            case "uuid" -> Optional.of(StringFormat.UUID);
            default -> Optional.empty();
        };
    }

    /**
     * The readable expectation of a format, used as the {@code expected} of an {@code invalid-format}
     * anomaly.
     *
     * @param format the format, never {@code null}
     * @return the text, for example {@code date (RFC 3339 full-date)}
     */
    public static String expected(StringFormat format) {
        Objects.requireNonNull(format, "The format must not be null.");
        return switch (format) {
            case DATE -> "date (RFC 3339 full-date)";
            case TIME -> "time (RFC 3339 full-time with an offset)";
            case DATE_TIME -> "date-time (RFC 3339 date-time with an offset)";
            case URI -> "uri (RFC 3986 absolute URI)";
            case EMAIL -> "email (RFC 5321 mailbox)";
            case UUID -> "uuid (RFC 4122 UUID)";
            case LOCAL_DATE_TIME -> "local date-time (YYYY-MM-DDThh:mm[:ss[.fraction]])";
            case LOCAL_TIME -> "local time (hh:mm[:ss[.fraction]])";
        };
    }

    private static boolean isDate(String text) {
        final Matcher matcher = DATE_PATTERN.matcher(text);
        if (!matcher.matches()) return false;
        return isDayOfMonth(
                Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)));
    }

    private static boolean isTime(String text) {
        final Matcher matcher = TIME_PATTERN.matcher(text);
        if (!matcher.matches()) return false;
        final int hour = Integer.parseInt(matcher.group(1));
        final int minute = Integer.parseInt(matcher.group(2));
        final int second = Integer.parseInt(matcher.group(3));
        if (hour > 23 || minute > 59 || second > MAX_SECOND) return false;
        final Offset offset = offsetOf(matcher, 4, 5, 6);
        if (!offset.valid()) return false;
        return acceptsSecond(second, hour, minute, offset.minutes());
    }

    private static boolean isDateTime(String text) {
        final Matcher matcher = DATE_TIME_PATTERN.matcher(text);
        if (!matcher.matches()) return false;
        if (!isDayOfMonth(
                Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)))) {
            return false;
        }
        final int hour = Integer.parseInt(matcher.group(4));
        final int minute = Integer.parseInt(matcher.group(5));
        final int second = Integer.parseInt(matcher.group(6));
        if (hour > 23 || minute > 59 || second > MAX_SECOND) return false;
        final Offset offset = offsetOf(matcher, 7, 8, 9);
        if (!offset.valid()) return false;
        return acceptsSecond(second, hour, minute, offset.minutes());
    }

    /**
     * The offset of a match, in minutes and signed ({@code 0} for {@code Z}); {@code valid} is {@code false}
     * when the hours or the minutes of the offset are outside their bounds.
     */
    private static Offset offsetOf(Matcher matcher, int signGroup, int hourGroup, int minuteGroup) {
        final String sign = matcher.group(signGroup);
        if (sign == null) return new Offset(true, 0);
        final int hour = Integer.parseInt(matcher.group(hourGroup));
        final int minute = Integer.parseInt(matcher.group(minuteGroup));
        if (hour > 23 || minute > 59) return new Offset(false, 0);
        final int offset = hour * 60 + minute;
        return new Offset(true, "-".equals(sign) ? -offset : offset);
    }

    /**
     * A leap second is admitted only at 23:59:60 UTC, as RFC 3339 and the JSON-Schema-Test-Suite state it.
     */
    private static boolean acceptsSecond(int second, int hour, int minute, int offsetMinutes) {
        if (second < MAX_SECOND) return true;
        final int utc = Math.floorMod(hour * 60 + minute - offsetMinutes, MINUTES_PER_DAY);
        return utc == LEAP_SECOND_MINUTE;
    }

    private static boolean isDayOfMonth(int year, int month, int day) {
        if (month < 1 || month > 12) return false;
        final int days = month == 2 && isLeapYear(year) ? 29 : DAYS_PER_MONTH[month - 1];
        return day >= 1 && day <= days;
    }

    private static boolean isLeapYear(int year) {
        return (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
    }

    /**
     * A time offset of a match: its minutes, and whether its fields are inside their bounds.
     *
     * @param valid {@code false} for an offset outside its bounds
     * @param minutes the signed offset in minutes
     */
    private record Offset(boolean valid, int minutes) {}
}
