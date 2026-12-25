# Contract: formats

What each value of `StringFormat` accepts. Every format is written `format: "<name>"` in both dialects
(FR-021) and checked by NTSchema in both, by default; `ValidationOptions.Builder.checkFormats(false)` turns
the check of these formats off (FR-022). The local formats of spec 001 are written as a `pattern` and stay
checked. A text that fails gives `invalid-format`, `expected` naming the format and its reference
(`hostname (RFC 1123)`). Every check is a scanner or a regular expression with bounded repetitions, without
recursion per character (001-R7), and needs no dependency (FR-061). Decisions:
[research.md](../research.md) R15, R16.

The examples of each RFC section and the `optional/format/<name>.json` files of the official test suite
(both dialects) are the corpora of SC-004. Where networknt disagrees with a corpus, the corpus decides and
the case is an exclusion of SC-002, listed with its reason.

## Formats of spec 001 (unchanged)

| Constant | Name | Reference |
|---|---|---|
| `DATE` | `date` | RFC 3339 §5.6 full-date, calendar checked |
| `TIME` | `time` | RFC 3339 §5.6 full-time, offset mandatory, leap second at 23:59:60 UTC only |
| `DATE_TIME` | `date-time` | RFC 3339 §5.6 date-time |
| `URI` | `uri` | RFC 3986 §3, `URI` (absolute, scheme mandatory) |
| `EMAIL` | `email` | RFC 5321 §4.1.2 `Mailbox` |
| `UUID` | `uuid` | RFC 4122 §3 (RFC 9562 §4, same text form) |
| `LOCAL_DATE_TIME`, `LOCAL_TIME` | written as a `pattern` | 001-R7 |

## Formats of spec 002

| Constant | Name | Reference | Decided points |
|---|---|---|---|
| `DURATION` | `duration` | RFC 3339 Appendix A, `duration` | `P` then a date part (`Y`, `M`, `D` in that order), a time part after `T` (`H`, `M`, `S` in that order, at least one), or weeks alone (`P4W`); integers only (no fraction); at least one element; ASCII digits only |
| `IDN_EMAIL` | `idn-email` | RFC 6531 §3.3 (`Mailbox` of RFC 5321 extended with `UTF8-non-ascii` in `atext` and `qtext`) | the domain is a `hostname`, an `idn-hostname` or an address literal as for `email` |
| `HOSTNAME` | `hostname` | RFC 1123 §2.1, RFC 5890 §2.3.2.1 for A-labels | labels of letters, digits and `-`, not starting or ending with `-`, 1 to 63 octets; at most 253 octets without the trailing dot; one trailing dot accepted (absolute name, RFC 1034 §3.1); no empty label; a label starting `xn--` must decode by RFC 3492 into a valid U-label (`idn-hostname` rules) and re-encode to itself; any other label with `--` in positions 3 and 4 is refused (RFC 5891 §4.2.3.1) |
| `IDN_HOSTNAME` | `idn-hostname` | RFC 5890, RFC 5891 §5.3 and §5.4, RFC 5892 (derived properties and appendix A rules), RFC 5893 (Bidi rule), RFC 3492 | separator `.` only (no UTS #46 mapping, so U+3002 and the full-width forms are not separators); each label is an LDH label as for `hostname`, an A-label, or a U-label: NFC, 1 to 63 octets once encoded, no leading combining mark, no `-` at either end, no `--` in positions 3 and 4, every code point PVALID or CONTEXTJ/CONTEXTO with its rule satisfied; the Bidi rule when a label holds a right-to-left character |
| `IPV4` | `ipv4` | RFC 2673 §3.2 dotted-quad | four decimal octets 0 to 255, no leading zero (`01` refused), ASCII digits only |
| `IPV6` | `ipv6` | RFC 4291 §2.2 | the eight forms of `IPv6address` (RFC 3986 §3.2.2), one `::` at most, groups of 1 to 4 hexadecimal digits, an IPv4 tail checked as `ipv4`; no zone identifier, no brackets, no surrounding space |
| `URI_REFERENCE` | `uri-reference` | RFC 3986 §4.1 `URI-reference` | the empty text is a valid relative reference |
| `IRI` | `iri` | RFC 3987 §2.2 `IRI` | `ucschar` in the components RFC 3987 allows, `iprivate` in the query only |
| `IRI_REFERENCE` | `iri-reference` | RFC 3987 §2.2 `IRI-reference` | the empty text is valid |
| `URI_TEMPLATE` | `uri-template` | RFC 6570 §2 (level 4 grammar) | literals without the excluded characters (unless percent-encoded), expressions with an optional operator (`op-reserve` included, as the ABNF allows), variable names of `varchar` with `.` separators, prefix modifier 1 to 9999 without leading zero or explode `*` |
| `JSON_POINTER` | `json-pointer` | RFC 6901 §3 | `~0` and `~1` the only escapes; the empty text is valid |
| `RELATIVE_JSON_POINTER` | `relative-json-pointer` | draft-bhutton-relative-json-pointer-00 §3 | a non-negative integer without leading zero, an optional index manipulation (`+n` or `-n`, `n` positive), then a JSON pointer or `#`; in both dialects (research.md R15: the draft-07 grammar is its subset, the extra forms are an SC-002 exclusion) |
| `REGEX` | `regex` | ECMA-262 2025, `Pattern` in Unicode mode, with its early errors | syntax only: a pattern the translator refuses is still a valid `regex` text ([patterns.md](patterns.md)) |

## Unicode data

`idn-hostname` and `idn-email` read General_Category, Script, Bidi_Class, blocks, NFC, NFKC, White_Space and
Noncharacter_Code_Point from the JDK (Unicode 15.0 on JDK 21), and Default_Ignorable_Code_Point, case folding,
Joining_Type and the Virama combining class from tables generated from the Unicode Character Database 15.0.0.
`java.net.IDN` (IDNA2003) is not used. UTS #46 mapping is not applied. On a JDK with a later Unicode version,
a code point assigned after 15.0 gets its category from the JDK and the rest from the 15.0 tables, and may
differ from the IANA table of that later version (research.md R16). The Javadoc of `StringFormat.IDN_HOSTNAME`
and of `IDN_EMAIL` says so.
