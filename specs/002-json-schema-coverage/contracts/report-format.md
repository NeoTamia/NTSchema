# Contract: validation report format (additions of spec 002)

Extends [the report contract of spec 001](../../001-schema-model-validation/contracts/report-format.md),
shared with NTConfig. It grows by addition only (FR-054): every category of spec 001, every field, the path
renderings, the success rule and the form of a line of `format()` keep their meaning, and a model of spec
001 gets exactly the report it got (SC-007). Decisions: [research.md](../research.md) R9, R10, R13, R14.

## Categories

New core categories, `ERROR` by default, replaceable through `ValidationOptions` like any other (FR-055).

| Code | Constant | When | Path | `expected` (example) | `found` (example) |
|---|---|---|---|---|---|
| `missing-key` | `MISSING_KEY` | a required key is absent; a key required by the presence of another is absent | the object | `port`; `certificate (required by ssl)` | `object (1 entry)` |
| `no-alternative-matches` | `NO_ALTERNATIVE_MATCHES` | no alternative of `anyOf` or `oneOf` matches | the value | `any of 2 alternatives`; `exactly one of 10 alternatives` | `42` |
| `several-alternatives-match` | `SEVERAL_ALTERNATIVES_MATCH` | more than one alternative of `oneOf` matches | the value | `exactly one of 2 alternatives` | `object (2 entries)` |
| `forbidden-shape` | `FORBIDDEN_SHAPE` | the value matches the shape of `not` | the value | `no match for the forbidden shape` | `"admin"` |
| `invalid-key-name` | `INVALID_KEY_NAME` | a key is refused by the shape of the key names | the object | the `expected` of the first error the key got, e.g. `match for ^[a-z_]+$` | `"World-1"` |
| `contains` | `CONTAINS` | the number of items matching `contains` is outside its bounds (one anomaly per bound) | the list | `matching items >= 1`; `matching items <= 2` | `0 matching items`; `3 matching items` |
| `forbidden-value` | `FORBIDDEN_VALUE` | a value meets a `false` schema (see below) | the value | `no value` | `true` |

The `missing-key` anomaly is reported for each missing key, in the order of `required`, then for each
dependency in declaration order. A present `null` is never a `missing-key`: it is the `missing-value` of spec
001 when the shape refuses `null`.

`unevaluatedProperties: false` gives the `unknown-key` of spec 001 for each key no part evaluated, at the path
of the key, `expected` listing the names the evaluated parts declare (`no key` when none), with the
suggestion of spec 001 in the message.

A shape of several types gives `wrong-type` for a value of another type, `expected` listing the types in
member order: `text or integer`.

### Forbidden value

`reject()` (the `false` schema) gives `forbidden-value` at the value it meets, except where spec 001 already
names the refusal, so that two models that write the same text get the same report:

| Place of `reject()` | Anomaly |
|---|---|
| additional properties of an object, values of a dictionary, `unevaluatedProperties` | `unknown-key` at the key, as `additionalProperties: false` in spec 001 |
| rest of a tuple | `invalid-size` at the list, as a closed tuple in spec 001 |
| anywhere else (a property, a pattern of keys, items of a list, `unevaluatedItems`, an alternative, the root…) | `forbidden-value` at the value |

## Anomalies held by an anomaly

An anomaly MAY hold the anomalies of the alternatives of a composition (FR-054). Every anomaly of spec 001
holds none.

| Field | Content |
|---|---|
| `alternatives` | a list of `Alternative`: `index` (0-based, the place of the alternative in `anyOf`/`oneOf`) and `anomalies` |
| `selection` | for FR-057 only: `key`, `alternative` (the index the key selected, or empty) and `anomalies` (the anomaly of the key when it selects none) |
| `keyword` | the keyword of the composition, `anyOf` or `oneOf` for every anomaly of the validator that holds alternatives or a selection; empty unless the builder gives one |

- The held anomalies carry **full paths**, from the root of the validated value: they are the report of a
  validation of the value against that alternative alone, prefixed by the path of the value (SC-003).
- `no-alternative-matches` holds every alternative, in index order, each with its anomalies.
- `several-alternatives-match` holds the matching alternatives, each with its anomalies (warnings at most,
  possibly none); the message names their indexes.
- A held anomaly is never counted by `isSuccess()`, `errors()` or `warnings()`: the composition anomaly that
  holds it is.

### Key selection (FR-057)

When every alternative of `anyOf`/`oneOf` is an object that requires one same key and fixes it to its own
constants (research.md R14), and the value is an object:

| The key of the value | `no-alternative-matches` holds |
|---|---|
| selects alternative *i*, which fails | `alternatives`: alternative *i* only; `selection`: the key, *i* |
| is absent | `alternatives`: none; `selection`: the key, no index, one `missing-key` at the path of the value, expected the key |
| is `null`, and no alternative accepts `null` for the key | `alternatives`: none; `selection`: the key, no index, one `missing-value` at the path of the key, expected every value of every alternative in alternative order |
| selects no alternative (any other value) | `alternatives`: none; `selection`: the key, no index, one `not-in-enum` at the path of the key, expected every value of every alternative in alternative order |

A `null` key that an alternative accepts (its `EnumSchema` is `nullable`, or a reference of the chain that leads
to its constant or enumeration is `nullable`) is a value of that alternative and selects it. A map that holds the
text of the key under two keys (an `IdentityHashMap` of two distinct `String` instances) is selected by the first
of them in its iteration order, the entry spec 001 validates. The anomaly is always given when the value fails, at the path of the value; the verdict is the one
of the plain rule, and `several-alternatives-match` cannot occur for an object value. A value that is not an
object gets the plain report of FR-051, `several-alternatives-match` included (`null` when two alternatives
accept it).

## Order of one validation

Report order stays the data order of spec 001 (FR-056). With several parts evaluated on one value:

1. For one value: `missing-value`, `wrong-type` or `forbidden-value` alone, and nothing else for it (no
   cascade, its logic included).
2. Otherwise, the anomalies at the path of the value, part by part: first the own keywords of the shape
   (`decimal-for-integer`, format, pattern, length, bounds, multiple, enumeration or constant, size,
   duplicates, `contains`, missing keys, invalid key names), then each part in keyword order: the `allOf`
   members in order, the `anyOf` then `oneOf` anomaly (or, when they succeed, their matching alternatives
   in index order), `forbidden-shape`, the branch of the condition that applies, the dependent shapes in
   declaration order.
3. Then the children (unknown keys included) in the order of the data, every part merged: at one child, the
   parts keep the order of point 2, and the unevaluated keys or items come in their data place.
4. An anomaly reported at the path of a container in the place of one of its entries (a non-text key, a
   repeated text key, spec 001) keeps that place.

The held anomalies follow the same rules inside their alternative.

### Identical anomalies

An anomaly identical to one already reported for the same value (same place in the data, path, category,
severity, `expected`, `found`, message, cycle target, keyword and held anomalies) is reported once: two `allOf` members
that refuse the same value, or two matching alternatives that warn about the same `25565.0`. A model of spec
001 never produces two identical anomalies, so nothing changes for it.

### Not reported

The anomalies of the condition of `if`, of the shape of `not`, of the failing alternatives of a composition
that succeeds, of the items `contains` does not count, and of the key names checked by the shape of the key
names (only the `invalid-key-name` is) are never reported. A match is always decided with the default
severities (FR-052): an alternative whose anomalies are only warnings matches.

## Line of `format()`

Unchanged for every anomaly that holds nothing. An anomaly that holds alternatives is followed by its held
anomalies, one header line per alternative and each held anomaly indented by four spaces under it; a held
anomaly that holds alternatives in turn indents its own by four more. Each header starts with the keyword of
the composition, when the anomaly has one, so that an `anyOf` and a `oneOf` that both fail at one path are
told apart, in the headers and in the references below.

```text
ERROR $.icon [no-alternative-matches] No alternative matches: 2 tried.
  anyOf alternative 0:
    ERROR $.icon [wrong-type] Expected text, found 42.
  anyOf alternative 1:
    ERROR $.icon [wrong-type] Expected object, found 42.
ERROR $.actions[0] [no-alternative-matches] No alternative matches: the alternative 0 selected by "type" fails.
  oneOf alternative 0 (selected by "type"):
    ERROR $.actions[0] [missing-key] Missing key "volume".
    ERROR $.actions[0].volum [unknown-key] Unknown key "volum"; did you mean "volume"?
ERROR $.actions[1] [no-alternative-matches] No alternative matches: "type" selects none.
  oneOf key "type":
    ERROR $.actions[1].type [not-in-enum] Expected one of: "sound", "message", found "sond"; did you mean "sound"?
```

A report without an anomaly that holds alternatives formats exactly as in spec 001.

The validator holds one instance of an anomaly at every place it applies (the check of a child shared by two
alternatives, a composition below a composition), so a held anomaly is often shared. `format()` writes each
instance once, where it comes first in the text. A later occurrence among held anomalies is one line, at the
indentation of the anomaly, naming where the instance was written: `(same as anyOf alternative 1 at $.children[0])`,
`(same as oneOf key "type" at $)`, or `(same as $.x above)` for an anomaly written at the top level. A top-level anomaly
that was already written keeps its own line, followed by that reference in place of its held lines. The text is
then linear in the number of distinct anomalies, where writing the shared anomalies again would be exponential in
the nesting. Each line still writes the full path of its anomaly and four spaces per level of nesting, so a report
whose anomalies nest D levels deep, D of them, writes on the order of D² characters, and up to D³ when every level
restates the recursion, since each reference to an anomaly already written takes a line of its own (80 MB at 320
levels): `format()` is a diagnostic,
and a consumer of a deeply nested report reads `anomalies()` and the held lists, which share their anomalies. A tree node that is one of two objects, both holding its children, with an invalid child:

```text
ERROR $ [no-alternative-matches] No alternative matches: 2 tried.
  anyOf alternative 0:
    ERROR $.children[0] [no-alternative-matches] No alternative matches: 2 tried.
      anyOf alternative 0:
        ERROR $.children[0] [missing-key] Missing key "name".
      anyOf alternative 1:
        ERROR $.children[0] [missing-key] Missing key "id".
  anyOf alternative 1:
    ERROR $ [missing-key] Missing key "id".
    (same as anyOf alternative 0 at $)
```

## Integrators

An integrator builds such anomalies and reports with the same API (FR-054, spec 001 FR-027):
`Anomaly.builder(path, category).alternative(index, anomalies)…`, `.selection(…)` and `.keyword(…)`, then
`ValidationReport.of` and `merge` as in spec 001. Any category, an integrator category included, may hold
alternatives. `prefixed(Path)` moves the held anomalies; `ValidationReport.withSeverity(Category, Severity)`
replaces the severity at every depth.
