# Contract: patterns (`pattern`, `patternProperties`, the `regex` format)

Replaces the whitelist of spec 001 (001-R8). A pattern is an ECMA-262 regular expression in Unicode mode (the
`u` flag), the syntax of JSON Schema, and keeps the ECMA-262 meaning whatever `java.util.regex` would do with
the same characters (FR-030). The written schema keeps the pattern as declared; the translation only serves
the internal compilation. Decisions: [research.md](../research.md) R17 to R19.

## Three outcomes

| Outcome | When | Effect |
|---|---|---|
| syntax error | the text is not an ECMA-262 `Pattern` in Unicode mode, early errors included | `pattern`/`patternProperties`: refused at build, `InvalidSchemaException` at the location of the pattern, naming the construct and its position; `regex` format: `invalid-format` |
| refused | valid ECMA-262, but a construct below is marked refused | `pattern`/`patternProperties`: refused at build the same way; `regex` format: **valid** (the format checks the syntax only) |
| accepted | everything else | compiled with the translation below, searched with `find()` (unanchored, as spec 001) |

A refusal message reads `<location>: the construct "<construct>" at index <i> is refused: <reason>.`, the
index counting code points from 0. The text of the message is not contractual; the location, the construct
and its index are.

## Inventory

Edition: ECMA-262 2025, `Pattern[+UnicodeMode, +NamedCaptureGroups]`. Every construct of that grammar
appears below.

### Kept as is

| Construct | Note |
|---|---|
| literal characters, `\` + syntax character, `\/` | same in both engines |
| `\|` alternation, empty alternatives | |
| `^` | start of input (no multiline outside a modifier) |
| `(…)`, `(?:…)` | |
| `(?=…)`, `(?!…)` | atomic in both engines |
| `*`, `+`, `?`, `{n}`, `{n,}`, `{n,m}` and their lazy forms | `{n,m}` with `n > m` is a syntax error |
| `\d`, `\D`, `\w`, `\W` | ASCII in Unicode mode without `i`, as Java by default |
| `\t`, `\n`, `\f`, `\r`, `\xHH`, `\uHHHH` (outside a surrogate pair) | |
| class ranges, negated classes `[^…]`, `\-` in a class | |

### Translated

| Construct | ECMA-262 meaning | Java form |
|---|---|---|
| `$` | end of input | `\z` |
| `.` | any code point but the four line terminators | `[^\n\r\u2028\u2029]` |
| `\s`, `\S` (in a class too) | WhiteSpace + LineTerminator | the explicit set of 001-R8 and its complement |
| `\b`, `\B` outside a class | ASCII word boundary | the lookaround assertions of 001-R8 |
| `\v` | U+000B only | `\x{B}` |
| `[\b]` | backspace | `\x{8}` |
| `\0` (not followed by a digit) | NUL | `\x{0}` |
| `\cA` … `\cZ`, `\ca` … `\cz` | the control character | `\x{1}` … `\x{1A}` |
| `\u{…}`, surrogate pair `\uD83D\uDE00` | one code point | `\x{…}` |
| `[]` | matches nothing | `(?!)` |
| `[^]` | any code point | `[\x{0}-\x{10FFFF}]` |
| `[` `&` in a class | literals | escaped (`\[`, `\&`) |
| `(?<name>…)` | named group, any IdentifierName (`année`, `$x`, `\u` escapes) | a synthetic Java name; `\k<name>` follows it |
| duplicate group names in different alternatives | one name, the participating group | one synthetic name per group |
| `\N`, `\k<name>` | the text of the group, or the empty text when the group has not participated | a marker group at the end of the referenced group, and `(?:\M\N\|(?!\M))` |
| `(?m:…)` | `^`/`$` also at the four line terminators | lookaround assertions on those terminators |
| `(?s:…)` | `.` is any code point | `[\x{0}-\x{10FFFF}]` |
| `(?i:…)`, `(?-i:…)` | simple case folding (Unicode `CaseFolding.txt` C + S) | each literal and class expanded to its folding class; `\w`, `\W`, `\b`, `\B` gain U+017F and U+212A |
| `\p{gc=…}`, `\p{General_Category=…}`, `\p{Lu}` and every value or alias | General_Category | the Java category |
| `\p{sc=…}`, `\p{Script=…}` and every value or alias | Script | `\p{Is<long name>}` |
| `\p{Alphabetic}`, `\p{Assigned}`, `\p{ASCII}`, `\p{Any}`, `\p{ASCII_Hex_Digit}`, `\p{Hex_Digit}`, `\p{Ideographic}`, `\p{Join_Control}`, `\p{Lowercase}`, `\p{Noncharacter_Code_Point}`, `\p{Uppercase}`, `\p{White_Space}`, `\p{Emoji}`, `\p{Emoji_Component}`, `\p{Emoji_Modifier}`, `\p{Emoji_Modifier_Base}`, `\p{Emoji_Presentation}`, `\p{Extended_Pictographic}` and their aliases, `\P{…}` of each | binary property | the Java property or an explicit class |

A property kept in the last row is one the differential test of research.md R21 confirms code point by
code point; a property that fails it moves to the refused table.

### Refused

| Construct | Reason |
|---|---|
| `\p{scx=…}`, `\p{Script_Extensions=…}` | the platform has no Script_Extensions data |
| every other binary property of the ECMA-262 table (`ID_Start`, `ID_Continue`, `XID_*`, `Dash`, `Math`, `Diacritic`, `Extender`, `Pattern_Syntax`, `Regional_Indicator`, `Cased`, `Case_Ignorable`, `Changes_When_*`, `Default_Ignorable_Code_Point`, `Grapheme_*`, `IDS_*`, `Bidi_Control`, `Bidi_Mirrored`, `Deprecated`, `Logical_Order_Exception`, `Quotation_Mark`, `Radical`, `Sentence_Terminal`, `Soft_Dotted`, `Terminal_Punctuation`, `Unified_Ideograph`, `Variation_Selector`, `Pattern_White_Space`) | no platform property with the same definition |
| a property escape inside an `i` scope | its case closure cannot be computed from the platform data |
| a backreference inside an `i` scope | ECMA-262 compares simple case foldings, Java its own case mappings (they differ on U+0130, U+0131) |
| a lookbehind without an obvious maximum length (`(?<=a+)`) | `java.util.regex` cannot express it |
| a backreference to a group defined inside a lookbehind, a backreference inside a lookbehind | ECMA-262 matches a lookbehind from right to left; its captures differ from Java's |
| a backreference to a group nested in a quantifier whose maximum is above 1 | ECMA-262 resets the captures of each iteration; Java keeps the last one |
| a quantifier count above 2147483647 | beyond the counts of `java.util.regex` |

### Syntax errors (Unicode mode)

Reported as a refusal is (construct and index), with the reason "not valid ECMA-262 in Unicode mode": an
identity escape of a letter or digit (`\a`, `\e`, `\h`, `\Q`, `\A`, `\z`, `\Z`, `\G`, `\R`, `\X`, `\N{…}`),
an octal escape, `\0` followed by a digit, `\c` without a letter, `\x{…}`, a lone `{`, `}` or `]`, a quantifier
after an assertion or another quantifier (possessive `*+` included), `(?>…)`, inline flags other than the
modifiers above (`(?x)`, `(?i)` without a group), an unknown property name or value, `\k` without a group of
that name, a backreference number above the number of groups, a class range out of order or bounded by a class
escape, a duplicate group name in one alternative, an unclosed group or class.

## Replacing 001-R8 (SC-005)

Every pattern spec 001 accepted is still accepted and gets the same translation for every construct 001-R8
listed, so its matches do not change; the proof is the differential test against the legacy translator of
research.md R19. Lengths stay counted in code points (spec 001).
