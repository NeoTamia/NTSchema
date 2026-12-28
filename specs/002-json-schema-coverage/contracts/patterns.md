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

Edition: pinned to **ECMA-262 2025** (16th edition), `Pattern[+UnicodeMode, +NamedCaptureGroups]`. Every
construct of that grammar appears below. A JSON Schema pattern carries no flags: the `i`, `m` and `s` below
can only come from the pattern modifiers `(?ims-ims:…)` of that edition.

Unicode version: the **syntax** follows **Unicode 16.0**, the version of the reference engine (research.md
R24). The names of `\p{…}` and the characters a group name may hold are read from tables of that version, so
a verdict does not depend on the JDK. The membership of a property, the code points it covers, is the
translator's business (research.md R18) and stays at the version of its data; a property the translator has no
table for is refused by the translator, at the location of the pattern, which is the "refused" outcome of the
table above and not a syntax error.

### Kept as is

| Construct | Note |
|---|---|
| literal characters, `\` + syntax character, `\/` | same in both engines |
| `\|` alternation, empty alternatives | |
| `^` | start of input (no multiline outside a modifier) |
| `(…)`, `(?:…)` | |
| `(?=…)`, `(?!…)` | atomic in both engines |
| `(?<=…)`, `(?<!…)` | kept when `Pattern.compile` accepts the translation: JDK 21 compiles and matches `(?<=a+)b`, `(?<=a*)b`, `(?<=a{2,})b`, as spec 001 R8 accepted them |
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
| `\N`, `\k<name>` to a group outside every lookaround | the text of the group, or the empty text when the group has not participated | a marker group at the end of the referenced group, and `(?:\M\N\|(?!\M))` |
| `\N`, `\k<name>` written outside a negative lookaround that holds the group | always the empty text (the captures of a negative lookaround are undefined once it succeeds) | the empty text |
| `(?m:…)` | `^`/`$` also at the four line terminators | lookaround assertions on those terminators |
| `(?s:…)` | `.` is any code point | `[\x{0}-\x{10FFFF}]` |
| `(?i:…)`, `(?-i:…)` | simple case folding (Unicode `CaseFolding.txt` C + S) | every literal, escape and class replaced by its case closure (every code point whose folding equals the folding of a member). An escape that denotes a complement (`\P{…}`, `\S`, `\D`, `\W`) is complemented **first** and closed after: `/\P{Lu}/iu` matches `"A"`, since `a` is not `Lu` and folds like `A`. A negated class `[^…]` is closed **first** and complemented after: `/[^\p{Lu}]/iu` does not match `"A"`. `\w`, `\b`, `\B` gain U+017F and U+212A, and `\W` loses them |
| `\p{gc=…}`, `\p{General_Category=…}`, `\p{Lu}` and every value or alias | General_Category | the Java category (Unicode 15.0 on JDK 21, checked against `DerivedGeneralCategory.txt`) |
| `\p{sc=…}`, `\p{Script=…}` and every value or alias | Script | `\p{Is<long name>}` (checked against `Scripts.txt`) |
| `\p{scx=…}`, `\p{Script_Extensions=…}` and every value or alias | Script_Extensions | an explicit class generated from `ScriptExtensions.txt` and `Scripts.txt` (UCD 15.0.0) |
| every binary property of the ECMA-262 table (`ASCII`, `ASCII_Hex_Digit`, `Alphabetic`, `Any`, `Assigned`, `Bidi_Control`, `Bidi_Mirrored`, `Case_Ignorable`, `Cased`, `Changes_When_*`, `Dash`, `Default_Ignorable_Code_Point`, `Deprecated`, `Diacritic`, `Emoji*`, `Extended_Pictographic`, `Extender`, `Grapheme_Base`, `Grapheme_Extend`, `Hex_Digit`, `IDS_Binary_Operator`, `IDS_Trinary_Operator`, `ID_Continue`, `ID_Start`, `Ideographic`, `Join_Control`, `Logical_Order_Exception`, `Lowercase`, `Math`, `Noncharacter_Code_Point`, `Pattern_Syntax`, `Pattern_White_Space`, `Quotation_Mark`, `Radical`, `Regional_Indicator`, `Sentence_Terminal`, `Soft_Dotted`, `Terminal_Punctuation`, `Unified_Ideograph`, `Uppercase`, `Variation_Selector`, `White_Space`, `XID_Continue`, `XID_Start`) and their aliases, `\P{…}` of each | binary property | an explicit class generated from the UCD 15.0.0 files that define it (`PropList.txt`, `DerivedCoreProperties.txt`, `DerivedBinaryProperties.txt`, `DerivedNormalizationProps.txt`, `emoji-data.txt`); `Any`, `ASCII` and `Assigned` are fixed sets. No binary property of `java.util.regex` is used: some differ from Unicode (`\p{IsHex_Digit}` matches U+0660) |

### Refused

Only what `java.util.regex` cannot express at all (FR-031).

| Construct | Reason |
|---|---|
| a backreference inside an `i` scope | ECMA-262 compares simple case foldings, Java its own case mappings (they differ on U+0130, U+0131) |
| a lookbehind whose translation `Pattern.compile` refuses, such as `(?<=(?:ab)+)c` ("Look-behind group does not have an obvious maximum length" on JDK 21) | `java.util.regex` cannot express it |
| a lookbehind that holds more than one unbounded quantifier (`*`, `+`, `{n,}`, lazy included, nested lookarounds not counted), or exactly one that sits inside an alternation branch or a quantified group (`?` included) or next to anything of variable length, such as `(?<=\d+\.\d+)x`, `(?<=a+b+)c`, `(?<=\s*,\s*)a`, `(?<!a+b+)c`, `(?<=a+b\|c)d`, `(?<=foo\d+\|bar\d+)z`, `(?<=a+b?b?b?)c`, `(?<=\d+\.?\d{0,2})x` | JDK 21 and 25 compile many such lookbehinds but match them wrongly (`(?<=\d+\.\d+)x` finds nothing in `1.5x`, where ECMA-262 matches at 3); the cause is not documented by the JDK, and the observed behaviour is that of an unchecked addition of the maximum lengths. A lookbehind is kept when it holds no unbounded quantifier, or exactly one, outside any alternation branch and quantified group, with everything else in it of fixed length (`(?<=a+)b`, `(?<=x\d+)y`, `(?<=(?:a+))b`, `(?<=a+(?:b\|c))d`). The rule also refuses some lookbehinds Java happens to match correctly (`(?<=a+\|b+)c`, `(?<=a+b+c+)d`): deliberately, since a safe rule is simpler than an exact one; this rule had no wrongly matched pattern in a fuzz of 6,000 shapes on JDK 21 and 25 against V8 |
| every backreference to a group inside a lookaround (positive or negative, ahead or behind), wherever it is written, inside the same lookaround included, except one written outside a negative lookaround that holds the group (translated above) | `java.util.regex` keeps a capture set inside a lookaround when it backtracks out of it and from one `find()` start position to the next: `/^(?:(?=(a))b\|a)\1$/u` matches `"a"` in ECMA-262 and not in Java, and `/(?=(?:(a)\|b)\1c)..Z/u` matches `"aacXbcZ"` at index 4 in ECMA-262 while its translation `(?=(?:(a())\|b)(?:\2\1\|(?!\2))c)..Z` finds nothing on JDK 21 |
| a backreference inside a lookbehind | ECMA-262 matches a lookbehind from right to left; the text it compares differs from Java's |
| a backreference to a group nested in a quantifier whose maximum is above 1 | ECMA-262 resets the captures of each iteration; Java keeps the last one |
| a quantifier count above 2147483647 | beyond the counts of `java.util.regex` |

### Syntax errors (Unicode mode)

Reported as a refusal is (construct and index), with the reason "not valid ECMA-262 in Unicode mode": an
identity escape of a letter or digit (`\a`, `\e`, `\h`, `\Q`, `\A`, `\z`, `\Z`, `\G`, `\R`, `\X`, `\N{…}`),
an octal escape, `\0` followed by a digit, `\c` without a letter, `\x{…}`, a lone `{`, `}` or `]`, a quantifier
after an assertion or another quantifier (possessive `*+` included), `(?>…)`, inline flags other than the
modifiers above (`(?x)`, `(?i)` without a group), an unknown property name or value, `\k` without a group of
that name, a backreference number above the number of groups, a class range out of order or bounded by a class
escape, a duplicate group name in one alternative, a group name that is not an `ID_Start` followed by
`ID_Continue` of Unicode 16.0.0 with `$`, `_`, ZWNJ and ZWJ added, an escape of a group name that is not
`\u`, an unclosed group or class.

## Replacing 001-R8 (SC-005)

Every pattern spec 001 accepted is still accepted and gets the same translation for every construct 001-R8
listed, so its matches do not change; the proof is the differential test against the legacy translator of
research.md R19. Lengths stay counted in code points (spec 001).
