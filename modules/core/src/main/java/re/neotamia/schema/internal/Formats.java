package re.neotamia.schema.internal;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import re.neotamia.schema.StringFormat;
import re.neotamia.schema.internal.regex.EcmaParser;

/**
 * The strict checks of the nine formats of the model.
 *
 * <p>
 * Not an API. The six standard formats are the ones of JSON Schema and are checked by the grammars of research.md R7: RFC 3339 full-date with the calendar
 * check, RFC 3339 full-time with a mandatory offset and the leap second at 23:59:60 UTC, RFC 3339 date-time, RFC 3986 absolute URI with a mandatory scheme, RFC
 * 5321 mailbox and RFC 4122 UUID. The reference of the verdicts is the JSON-Schema-Test-Suite, copied into the test resources: where it and this class would
 * diverge, the suite decides.
 *
 * <p>
 * The {@code regex} format is the syntax of an ECMA-262 2025 pattern in Unicode mode, decided by {@link EcmaParser}: it asks what a regular expression is, not
 * what this library can translate (research.md R17).
 *
 * <p>
 * The two local formats have no RFC: {@link LocalPatterns} holds the pattern, which is also the one the writer emits, so that an editor and this library agree.
 * It is compiled through {@link Patterns}, which translates the anchoring of {@code $} into a strict end of text: a trailing line break is refused.
 *
 * <p>
 * Every check is anchored, so a text with a trailing space or a trailing line break is refused.
 *
 * <p>
 * No check recurses once per character: {@code java.util.regex} does so for each repetition of a group such as {@code (?:A|B)*}, and a long text would end in a
 * {@code StackOverflowError} (FR-020). The URI and the mailbox are read by single-pass scanners; the regular expressions left repeat a group a bounded number
 * of times only, and leave the unbounded repetitions to character classes, which the engine matches in a loop.
 */
public final class Formats {

    /** The hexadecimal digit, of a percent-encoding, an address or a UUID. */
    private static final String HEX = "[0-9A-Fa-f]";

    private static final String DEC_OCTET = "(?:25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9][0-9]|[0-9])";
    private static final String IPV4 = DEC_OCTET + "(?:\\." + DEC_OCTET + "){3}";
    private static final String H16 = HEX + "{1,4}";
    private static final String LS32 = "(?:" + H16 + ":" + H16 + "|" + IPV4 + ")";

    /** IPv6address of RFC 3986, in its nine alternatives. */
    private static final String IPV6 = "(?:" + "(?:" + H16 + ":){6}" + LS32 + "|::(?:" + H16 + ":){5}" + LS32 + "|(?:" + H16 + ")?::(?:" + H16 + ":){4}" + LS32
            + "|(?:(?:" + H16 + ":){0,1}" + H16 + ")?::(?:" + H16 + ":){3}" + LS32 + "|(?:(?:" + H16 + ":){0,2}" + H16 + ")?::(?:" + H16 + ":){2}" + LS32
            + "|(?:(?:" + H16 + ":){0,3}" + H16 + ")?::" + H16 + ":" + LS32 + "|(?:(?:" + H16 + ":){0,4}" + H16 + ")?::" + LS32 + "|(?:(?:" + H16 + ":){0,5}"
            + H16 + ")?::" + H16 + "|(?:(?:" + H16 + ":){0,6}" + H16 + ")?::)";

    /** IPvFuture of RFC 3986: its flag is the quoted string {@code "v"}, which ABNF (RFC 5234) matches in either case. */
    private static final String IPV_FUTURE = "[Vv]" + HEX + "+\\.[A-Za-z0-9\\-._~!$&'()*+,;=:]+";

    /** The sub-delims of RFC 3986. */
    private static final String SUB_DELIMITERS = "!$&'()*+,;=";

    /** The characters a path admits besides the unreserved ones, the percent-encodings and the sub-delims: {@code pchar} and the slash. */
    private static final String PATH_EXTRA = ":@/";

    /** The characters a query and a fragment admit besides the unreserved ones, the percent-encodings and the sub-delims. */
    private static final String QUERY_EXTRA = ":@/?";

    /** The symbols of the {@code atext} of RFC 5321, besides the letters and the digits. */
    private static final String ATEXT_SYMBOLS = "!#$%&'*+-/=?^_`{|}~";

    /**
     * The inside of an IP-literal of RFC 3986, between its brackets. Every repetition of the alternatives is bounded and the unbounded ones are character
     * classes, which {@code java.util.regex} matches without recursing.
     */
    private static final Pattern IP_LITERAL_PATTERN = Pattern.compile("(?:" + IPV6 + "|" + IPV_FUTURE + ")");

    /** The inside of an address literal of RFC 5321, between its brackets. */
    private static final Pattern ADDRESS_LITERAL_PATTERN = Pattern.compile("(?:" + IPV4 + "|[Ii][Pp][Vv]6:" + IPV6 + ")");

    private static final Pattern DATE_PATTERN = Pattern.compile("^([0-9]{4})-([0-9]{2})-([0-9]{2})\\z");

    private static final Pattern TIME_PATTERN = Pattern.compile("^([0-9]{2}):([0-9]{2}):([0-9]{2})(?:\\.[0-9]+)?(?:[Zz]|([+\\-])([0-9]{2}):([0-9]{2}))\\z");

    private static final Pattern DATE_TIME_PATTERN = Pattern
            .compile("^([0-9]{4})-([0-9]{2})-([0-9]{2})[Tt]([0-9]{2}):([0-9]{2}):([0-9]{2})(?:\\.[0-9]+)?" + "(?:[Zz]|([+\\-])([0-9]{2}):([0-9]{2}))\\z");

    private static final Pattern UUID_PATTERN = Pattern.compile("^" + HEX + "{8}-" + HEX + "{4}-" + HEX + "{4}-" + HEX + "{4}-" + HEX + "{12}\\z");

    private static final Pattern LOCAL_DATE_TIME_PATTERN = Patterns.compile(LocalPatterns.LOCAL_DATE_TIME, "LocalPatterns.LOCAL_DATE_TIME");

    private static final Pattern LOCAL_TIME_PATTERN = Patterns.compile(LocalPatterns.LOCAL_TIME, "LocalPatterns.LOCAL_TIME");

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
            case URI -> isUri(text);
            case EMAIL -> isEmail(text);
            case UUID -> UUID_PATTERN.matcher(text).matches();
            case LOCAL_DATE_TIME -> LOCAL_DATE_TIME_PATTERN.matcher(text).find();
            case LOCAL_TIME -> LOCAL_TIME_PATTERN.matcher(text).find();
            case REGEX -> EcmaParser.isValid(text);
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
            case "regex" -> Optional.of(StringFormat.REGEX);
            default -> Optional.empty();
        };
    }

    /**
     * The readable expectation of a format, used as the {@code expected} of an {@code invalid-format} anomaly.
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
            case REGEX -> "regex (ECMA-262 2025 pattern in Unicode mode)";
        };
    }

    /**
     * Tells whether a format is one of the two local formats of spec 001, which are written as a {@code pattern} instead of a {@code format}.
     *
     * <p>
     * The distinction decides what {@code ValidationOptions.Builder.checkFormats(false)} turns off: the formats written as an annotation, never the local ones,
     * since an editor does not check a pattern and this library does ({@code contracts/formats.md}, FR-022).
     *
     * @param format the format, never {@code null}
     * @return {@code true} for a local date-time and a local time
     */
    public static boolean isLocal(StringFormat format) {
        Objects.requireNonNull(format, "The format must not be null.");
        return format == StringFormat.LOCAL_DATE_TIME || format == StringFormat.LOCAL_TIME;
    }

    /**
     * The absolute URI of RFC 3986, {@code scheme ":" hier-part [ "?" query ] [ "#" fragment ]}, checked in one pass over the text.
     *
     * <p>
     * The grammar splits without any backtracking: a scheme never contains a colon, so the first colon ends it; nothing before a fragment contains a {@code #},
     * nor anything before a query a {@code ?}; an authority starts with {@code //} and ends at the first slash. The host and the port of an authority without
     * an IP-literal are a reg-name, which every IPv4 address already is, then the digits after the first colon.
     */
    private static boolean isUri(String text) {
        final int colon = text.indexOf(':');
        if (colon < 1 || !isAlpha(text.charAt(0))) return false;
        for (int index = 1; index < colon; index++) {
            if (!isSchemeCharacter(text.charAt(index))) return false;
        }
        final int length = text.length();
        final int fragment = find(text, '#', colon, length);
        if (fragment < length && !isUriRun(text, fragment + 1, length, QUERY_EXTRA)) return false;
        final int query = find(text, '?', colon, fragment);
        if (query < fragment && !isUriRun(text, query + 1, fragment, QUERY_EXTRA)) return false;
        int path = colon + 1;
        if (text.startsWith("//", path)) {
            final int authority = find(text, '/', path + 2, query);
            if (!isAuthority(text, path + 2, authority)) return false;
            path = authority;
        }
        return isUriRun(text, path, query, PATH_EXTRA);
    }

    /** {@code [ userinfo "@" ] host [ ":" port ]}, between two indexes of the text. */
    private static boolean isAuthority(String text, int from, int to) {
        final int at = find(text, '@', from, to);
        int host = from;
        if (at < to) {
            if (!isUriRun(text, from, at, ":")) return false;
            host = at + 1;
        }
        if (host < to && text.charAt(host) == '[') {
            final int close = find(text, ']', host, to);
            if (close == to || !IP_LITERAL_PATTERN.matcher(text.substring(host + 1, close)).matches()) return false;
            return isPort(text, close + 1, to);
        }
        final int port = find(text, ':', host, to);
        return isUriRun(text, host, port, "") && isPort(text, port, to);
    }

    /** Nothing, or a colon followed by digits, between two indexes of the text. */
    private static boolean isPort(String text, int from, int to) {
        if (from == to) return true;
        if (text.charAt(from) != ':') return false;
        for (int index = from + 1; index < to; index++) {
            if (!isDigit(text.charAt(index))) return false;
        }
        return true;
    }

    /**
     * Tells whether the text holds, between two indexes, only unreserved characters, percent-encodings, sub-delims and the given extra characters.
     */
    private static boolean isUriRun(String text, int from, int to, String extra) {
        int index = from;
        while (index < to) {
            final char character = text.charAt(index);
            if (character == '%') {
                if (to - index < 3 || !isHex(text.charAt(index + 1)) || !isHex(text.charAt(index + 2))) return false;
                index += 3;
            } else if (isUnreserved(character) || SUB_DELIMITERS.indexOf(character) >= 0 || extra.indexOf(character) >= 0) {
                index++;
            } else {
                return false;
            }
        }
        return true;
    }

    /** The first index of a character between two indexes of the text, or the upper index when it is not there. */
    private static int find(String text, char character, int from, int to) {
        final int found = text.indexOf(character, from);
        return found < 0 || found > to ? to : found;
    }

    /**
     * The mailbox of RFC 5321, {@code Local-part "@" ( Domain / address-literal )}, checked in one pass over the text. Neither a domain nor an address literal
     * contains an {@code @}, so the last one of the text separates the two parts, even when a quoted local part holds another.
     */
    private static boolean isEmail(String text) {
        final int at = text.lastIndexOf('@');
        if (at < 0) return false;
        final boolean local = at > 0 && text.charAt(0) == '"' ? isQuotedString(text, at) : isDotAtom(text, at);
        return local && isMailDomain(text, at + 1);
    }

    /** {@code Dot-string}: atoms of {@code atext} separated by single dots, before an index of the text. */
    private static boolean isDotAtom(String text, int end) {
        boolean atomStart = true;
        for (int index = 0; index < end; index++) {
            final char character = text.charAt(index);
            if (character == '.') {
                if (atomStart) return false;
                atomStart = true;
            } else if (isAlpha(character) || isDigit(character) || ATEXT_SYMBOLS.indexOf(character) >= 0) {
                atomStart = false;
            } else {
                return false;
            }
        }
        return !atomStart;
    }

    /**
     * {@code Quoted-string}: a double quote, printable characters other than the double quote and the backslash or a backslash followed by a printable
     * character, then the closing double quote, which must be the last character before an index of the text.
     */
    private static boolean isQuotedString(String text, int end) {
        int index = 1;
        while (index < end) {
            final char character = text.charAt(index);
            if (character == '"') return index == end - 1;
            if (!isPrintable(character)) return false;
            if (character == '\\') {
                if (index + 1 == end || !isPrintable(text.charAt(index + 1))) return false;
                index++;
            }
            index++;
        }
        return false;
    }

    /** A domain of labels separated by dots, or an address literal between brackets, from an index to the end of the text. */
    private static boolean isMailDomain(String text, int from) {
        final int length = text.length();
        if (from < length && text.charAt(from) == '[') {
            return text.charAt(length - 1) == ']' && ADDRESS_LITERAL_PATTERN.matcher(text.substring(from + 1, length - 1)).matches();
        }
        int labelStart = from;
        for (int index = from; index <= length; index++) {
            if (index == length || text.charAt(index) == '.') {
                if (index == labelStart || text.charAt(labelStart) == '-' || text.charAt(index - 1) == '-') return false;
                labelStart = index + 1;
            } else if (!isAlpha(text.charAt(index)) && !isDigit(text.charAt(index)) && text.charAt(index) != '-') {
                return false;
            }
        }
        return true;
    }

    private static boolean isSchemeCharacter(char character) {
        return isAlpha(character) || isDigit(character) || character == '+' || character == '-' || character == '.';
    }

    private static boolean isUnreserved(char character) {
        return isAlpha(character) || isDigit(character) || character == '-' || character == '.' || character == '_' || character == '~';
    }

    private static boolean isAlpha(char character) {
        return (character >= 'A' && character <= 'Z') || (character >= 'a' && character <= 'z');
    }

    private static boolean isDigit(char character) {
        return character >= '0' && character <= '9';
    }

    private static boolean isHex(char character) {
        return isDigit(character) || (character >= 'A' && character <= 'F') || (character >= 'a' && character <= 'f');
    }

    private static boolean isPrintable(char character) {
        return character >= 0x20 && character <= 0x7E;
    }

    private static boolean isDate(String text) {
        final Matcher matcher = DATE_PATTERN.matcher(text);
        if (!matcher.matches()) return false;
        return isDayOfMonth(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)));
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
        if (!isDayOfMonth(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)))) {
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
     * The offset of a match, in minutes and signed ({@code 0} for {@code Z}); {@code valid} is {@code false} when the hours or the minutes of the offset are
     * outside their bounds.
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
    private record Offset(boolean valid, int minutes) {
    }
}
