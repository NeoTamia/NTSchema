# Contract: validation report format

Shared with NTConfig (`002-config-validation`). What is contractual: the path and its renderings, the codes
and default severities of the categories, the `expected` and `found` fields, the success rule and the form
of a line of `format()`. The text of the messages is not.

## Anomaly

| Field | Content |
|---|---|
| `path` | path of the value in question (for `unknown-key`: path of the unknown key itself) |
| `category` | stable code (table below, or integrator category `namespace:code`) |
| `severity` | `ERROR` or `WARNING`: default severity of the category, unless replaced by `ValidationOptions` |
| `expected` | readable text of what was expected |
| `found` | rendering of the found value (see "Rendering of the found value") |
| `message` | sentence in English, readable on its own; may contain a suggestion |

The report is a **success** if and only if it contains no `ERROR` anomaly. A report containing only warnings
is therefore a success.

## Categories

Core categories. The Java constants carry the name given in `Category`.

| Code | Constant | Default severity | When | `expected` (example) | `found` (example) |
|---|---|---|---|---|---|
| `missing-value` | `MISSING_VALUE` | ERROR | `null` value present for a non-`nullable` shape | `integer` | `null` |
| `unknown-key` | `UNKNOWN_KEY` | ERROR | key not declared in a closed object | `one of: host, port` | `"prot"` |
| `wrong-type` | `WRONG_TYPE` | ERROR | wrong JSON type, Java type outside the generic model (also inside a free shape or the value of an undeclared key of an open object: expected `generic value`), `NaN` or infinity, non-whole decimal for an integer, non-text key of a `Map`, in any shape that holds one (expected `text key`, reported at the path of the map: a non-text key has no `PathSegment`), two keys of the same text in a `Map` (two `String` instances of an `IdentityHashMap`: expected `unique key`, found the text, reported once per text at the path of the map; only the first entry of the text is validated) | `integer` | `"abc"`, `<java.time.LocalDate>`, `NaN` |
| `out-of-range` | `OUT_OF_RANGE` | ERROR | numeric bound not respected | `>= 1 and <= 65535` | `70000` |
| `not-multiple-of` | `NOT_MULTIPLE_OF` | ERROR | `multipleOf` not respected | `multiple of 5` | `12` |
| `invalid-format` | `INVALID_FORMAT` | ERROR | text format not respected (standard and local formats) | `date (RFC 3339 full-date)` | `"2026-13-01"` |
| `pattern-mismatch` | `PATTERN_MISMATCH` | ERROR | pattern not respected, or not decidable: a text too long for the regular expression engine (its stack overflows) is reported here, with a message that says so | `match for ^[a-z]+$` | `"Abc"` |
| `invalid-length` | `INVALID_LENGTH` | ERROR | text length (in code points) outside the limits | `length >= 1` | `""` |
| `invalid-size` | `INVALID_SIZE` | ERROR | size of a list, a dictionary or a tuple outside the limits | `size <= 5` | `list (6 items)` |
| `duplicate` | `DUPLICATE` | ERROR | item equal to a previous item in a set (reported on the second one); a cyclic item is a duplicate only of the same instance | `unique items` | `"a"` |
| `not-in-enum` | `NOT_IN_ENUM` | ERROR | value outside the enumeration | `one of: "easy", "normal", "hard"` | `"Hard"` |
| `decimal-for-integer` | `DECIMAL_FOR_INTEGER` | WARNING | decimal with a zero fractional part for an integer | `integer` | `25565.0` |
| `cyclic-value` | `CYCLIC_VALUE` | ERROR | container that contains itself (not traversed a second time) | `acyclic value` | `list (cycle to $.a)` |

Default severity rules: `ERROR` for every anomaly that makes the value invalid in the sense of JSON Schema
for the written schema; `WARNING` for `decimal-for-integer`, which JSON Schema accepts. With the default
severities, `isSuccess()` therefore gives the same verdict as a third-party JSON Schema validator (SC-002).

**Integrator categories**: `Category.of("namespace:code", severity)`, code in `[a-z0-9-]+:[a-z0-9-]+`.
Examples planned by NTConfig: `ntconfig:precision-loss`, `ntconfig:number-as-text`, `ntconfig:adapter`,
`ntconfig:assertion`. The core never uses `:` in its codes.

**Strict mode of an integrator** (NTConfig): severity options, for example normal = `unknown-key → WARNING`;
strict = `decimal-for-integer → ERROR` plus its own categories as `ERROR`.

## Order and no cascade

- Report order = depth-first traversal order of the data (iteration order of the objects, order of the
  lists). For one same value: `missing-value` or `wrong-type` (and nothing else for that value), otherwise
  `decimal-for-integer`, then format, pattern, length, bounds, multiple, enumeration, size, duplicates, then
  the unknown keys and the children in the order of the data.
- All the independent anomalies are reported (no stop at the first one).
- A container shared by several paths (the same instance, a YAML alias) is reported at each of its
  paths. One validated against a shape without any anomaly is not traversed again against that shape,
  which changes no report; one with anomalies is, so the report holds them once per path, and a value
  with exponentially many paths to an anomaly gives an exponentially long report.
- An absent key never produces an anomaly.

## Path

Default rendering (`Path.toString()`): RFC 9535 JSONPath expression that designates exactly the value.

- root: `$`
- index: `[n]`
- key: `.name` if `name` follows `member-name-shorthand` (first character `A-Z`, `a-z`, `_` or a character
  ≥ U+0080 outside surrogates; following characters: the same or `0-9`), otherwise `['name']`;
- escaping inside `'…'`: `\'`, `\\`, `\b`, `\f`, `\n`, `\r`, `\t`, other characters U+0000-U+001F as
  `\u00xx` (lowercase hexadecimal); the rest as is.
- a key holding an **isolated surrogate** (a `\uD800`-`\uDFFF` code unit without its pair) is shown with that
  escape, `$['\ud800x']`: RFC 9535 has no valid selector for such a key, so this is a diagnostic form, but a
  lone surrogate is never written raw. A surrogate pair is one character and stays as it is.

Normalized form (`Path.toNormalizedPath()`): each key as `['…']`, each index as `[n]`.

| Data | `toString()` | `toNormalizedPath()` |
|---|---|---|
| root | `$` | `$` |
| `servers` → 2 → `port` | `$.servers[2].port` | `$['servers'][2]['port']` |
| `view-distance` | `$['view-distance']` | `$['view-distance']` |
| `a.b` → `port` (one key named `a.b`) | `$['a.b'].port` | `$['a.b']['port']` |
| `a` → `b` → `port` | `$.a.b.port` | `$['a']['b']['port']` |
| empty key | `$['']` | `$['']` |
| `it's` | `$['it\'s']` | `$['it\'s']` |
| `_x1` → `é` | `$._x1.é` | `$['_x1']['é']` |
| `1st` | `$['1st']` | `$['1st']` |
| `\ud800x` (an isolated surrogate) | `$['\ud800x']` | `$['\ud800x']` |
| `😀` (a surrogate pair) | `$.😀` | `$['😀']` |

## Rendering of the found value (`found`)

`Anomaly.render(Object)`, deterministic:

| Value | Rendering |
|---|---|
| `null` | `null` |
| `Boolean` | `true` / `false` |
| integer (`Byte` … `BigInteger`) | decimal digits (`9223372036854775807`); beyond 64 digits, its size instead: `<integer of N bits>` (`N` the bit length of its magnitude, `<negative integer of N bits>` below zero), since writing out the digits of a huge number would cost seconds and megabytes |
| finite `Float`, `Double` | `BigDecimal.valueOf(v).toString()` (`25565.0`, `1.0E+20`) for a `Double`; `new BigDecimal(Float.toString(v)).toString()` for a `Float`, so that `0.3f` gives `0.3` and not `0.30000001192092896` |
| non-finite `Float`, `Double` | `NaN`, `Infinity`, `-Infinity` (the value is classified `wrong-type` before any conversion, never converted to `BigDecimal`) |
| `BigDecimal` | `toString()`; when its unscaled value has more than 64 digits, its size instead: `<decimal of N bits, scale S>` (`<negative decimal of N bits, scale S>` below zero) |
| `String` | JSON literal between quotes, escaped like the JSON output; beyond 64 code points, truncated to 64 followed by `…` before the closing quote |
| `Map` | `object (N entries)`, `object (1 entry)` for a single entry |
| `List` | `list (N items)`, `list (1 item)` for a single item |
| container of a `cyclic-value` | `list (cycle to <path>)` or `object (cycle to <path>)`, `<path>` being the first occurrence of the container (`cycleTarget()`): `prefixed(Path)` moves it with the path of the anomaly |
| other | `<full.name.of.the.Class>` |

## Line of `format()`

One line per anomaly, ended by `\n`, in the order of the report. A line break of the message, given by
an integrator or generated from `expected` and `found` (a `pattern` that contains one, for example), is
replaced by a space; the `expected` and `found` fields keep their text as is.

```text
<SEVERITY> <path> [<code>] <message>
```

Examples:

```text
ERROR $.servers[2].port [wrong-type] Expected integer, found "abc".
WARNING $.port [decimal-for-integer] Expected integer, found 25565.0 (accepted as 25565).
ERROR $.prot [unknown-key] Unknown key "prot"; did you mean "port"?
ERROR $.difficulty [not-in-enum] Expected one of: "easy", "normal", "hard", found "Hard"; did you mean "hard"?
```

`ValidationReport.format()` of an empty report returns an empty string.
