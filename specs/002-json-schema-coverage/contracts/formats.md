# Contract: formats

What each value of `StringFormat` accepts. Every format is written `format: "<name>"` in both dialects
(FR-021) and checked by NTSchema in both, by default; `ValidationOptions.Builder.checkFormats(false)` turns
the check of these formats off (FR-022). The local formats of spec 001 are written as a `pattern` and stay
checked. A text that fails gives `invalid-format`, `expected` naming the format and its reference
(`hostname (RFC 1123)`). Every check is a scanner or a regular expression with bounded repetitions, without
recursion per character (001-R7), and needs no dependency (FR-061). Decisions:
[research.md](../research.md) R15, R16.

The examples of each RFC section and the `optional/format/<name>.json` files of the official test suite
(both dialects) are the corpora of SC-004. **Strictness wins** (FR-020): where the reference validator is
looser than the RFC or differs from it, NTSchema follows the RFC, and the case is one of the exceptions of
FR-050, listed in the plan with its RFC rule.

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
| `DURATION` | `duration` | RFC 3339 Appendix A, `duration` | the ABNF as written: `duration = "P" (dur-date / dur-time / dur-week)`, `dur-date = (dur-day / dur-month / dur-year) [dur-time]`, `dur-year = 1*DIGIT "Y" [dur-month]`, `dur-month = 1*DIGIT "M" [dur-day]`, `dur-time = "T" (dur-hour / dur-minute / dur-second)`, `dur-hour = 1*DIGIT "H" [dur-minute]`, `dur-minute = 1*DIGIT "M" [dur-second]`; so an element skipped in the chain is refused (`P1Y2D`, `PT1H2S`), weeks stand alone (`P4W`, never `P1Y2W`), integers only, ASCII digits only |
| `IDN_EMAIL` | `idn-email` | RFC 6531 §3.3 (`Mailbox` of RFC 5321 extended with `UTF8-non-ascii` in `atext` and `qtext`) | the domain is a `hostname`, an `idn-hostname` or an address literal as for `email` |
| `HOSTNAME` | `hostname` | RFC 1123 §2.1, RFC 5890 §2.3.2.1 for A-labels | labels of letters, digits and `-`, not starting or ending with `-`, 1 to 63 octets; at most 253 octets; no empty label, so no trailing dot (suite 1.041: `"example."` is invalid); a label whose prefix is `xn--` in any case (`XN--`, `Xn--` included) must decode by RFC 3492 into a valid U-label (`idn-hostname` rules, among them the `--` rule of RFC 5891 §4.2.3.1) and re-encode to itself, compared without case; any other label may hold `--` anywhere inside it, in positions 3 and 4 too (`r3---sn-xxxx.googlevideo.com` is valid): the `--` rule of RFC 5891 belongs to U-labels, not to RFC 1123 |
| `IDN_HOSTNAME` | `idn-hostname` | RFC 5890, RFC 5891 §5.3 and §5.4, RFC 5892 (derived properties and appendix A rules), RFC 5893 (Bidi rule), RFC 3492 | separator `.` only (no UTS #46 mapping, so U+3002 and the full-width forms are not separators), no empty label and no trailing dot; each label is an LDH label as for `hostname`, an A-label, or a U-label: NFC, 1 to 63 octets once encoded, no leading combining mark, no `-` at either end, no `--` in positions 3 and 4, every code point PVALID or CONTEXTJ/CONTEXTO with its rule satisfied; the Bidi rule when a label holds a right-to-left character |
| `IPV4` | `ipv4` | RFC 2673 §3.2 dotted-quad | four decimal octets 0 to 255, no leading zero (`01` refused), ASCII digits only |
| `IPV6` | `ipv6` | RFC 4291 §2.2 | the nine forms of `IPv6address` (RFC 3986 §3.2.2), one `::` at most, groups of 1 to 4 hexadecimal digits, an IPv4 tail checked as `ipv4`; no zone identifier, no brackets, no surrounding space |
| `URI_REFERENCE` | `uri-reference` | RFC 3986 §4.1 `URI-reference` | the empty text is a valid relative reference |
| `IRI` | `iri` | RFC 3987 §2.2 `IRI` | `ucschar` in the components RFC 3987 allows, `iprivate` in the query only |
| `IRI_REFERENCE` | `iri-reference` | RFC 3987 §2.2 `IRI-reference` | the empty text is valid |
| `URI_TEMPLATE` | `uri-template` | RFC 6570 §2 (level 4 grammar) | literals without the excluded characters (unless percent-encoded), expressions with an optional operator (`op-reserve` included, as the ABNF allows), variable names of `varchar` with `.` separators, prefix modifier 1 to 9999 without leading zero or explode `*` |
| `JSON_POINTER` | `json-pointer` | RFC 6901 §3 | `~0` and `~1` the only escapes; the empty text is valid |
| `RELATIVE_JSON_POINTER` | `relative-json-pointer` | draft-bhutton-relative-json-pointer-00 §3 | a non-negative integer without leading zero, an optional index manipulation (`+n` or `-n`, `n` positive), then a JSON pointer or `#`; in both dialects (research.md R15: a grammar per dialect would make the meaning of a model depend on the dialect; the draft-07 grammar, draft-handrews-relative-json-pointer-01, is a subset, and accepting the index manipulation in draft-07 is a named exception of FR-050) |
| `REGEX` | `regex` | ECMA-262 2025, `Pattern` in Unicode mode, with its early errors, at the Unicode version of the reference engine, 16.0 (research.md R24) | syntax only: a pattern the translator refuses is still a valid `regex` text ([patterns.md](patterns.md)) |

## Unicode data

`idn-hostname` and `idn-email` read General_Category, Script, Bidi_Class, blocks, NFC, NFKC, White_Space and
Noncharacter_Code_Point from the JDK (Unicode 15.0 on JDK 21), and Default_Ignorable_Code_Point, case folding,
Hangul_Syllable_Type, Joining_Type and the Virama combining class from tables generated from the Unicode
Character Database 15.0.0.
`java.net.IDN` (IDNA2003) is not used. UTS #46 mapping is not applied. On a JDK with a later Unicode version,
a code point assigned after 15.0 gets its category from the JDK and the rest from the 15.0 tables, and may
differ from the IANA table of that later version (research.md R16). The Javadoc of `StringFormat.IDN_HOSTNAME`
and of `IDN_EMAIL` says so.

## Known differences of the reference validator

networknt 3.0.9 (`Formats`, `DurationFormat`), where NTSchema follows the RFC instead (exceptions of FR-050;
the plan keeps the full list, completed by the corpora):

| Format | networknt | RFC rule NTSchema applies |
|---|---|---|
| `duration` | elements not chained: accepts `P1Y2D`, `PT1H2S`; its non-strict variant also accepts signs and fractions | RFC 3339 Appendix A ABNF |
| `hostname` | no total length bound, `xn--` labels not decoded | RFC 1123 §2.1 (253 octets), RFC 5890 §2.3.2.1 |
| `json-pointer` | refuses `#` in a reference token | RFC 6901 §3: `unescaped` includes U+0023 |
| `relative-json-pointer` | -01 grammar (no index manipulation), `#` refused in tokens | draft-bhutton-relative-json-pointer-00 §3 |
| `uri-template` | accepts the space, `'` and `\` in literals | RFC 6570 §2.1 `literals` |
