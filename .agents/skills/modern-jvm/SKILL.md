---
name: "modern-jvm"
description: "Pick the modern idiom when writing or reviewing Java or Kotlin in a NeoTamia Gradle project: records, sealed types, pattern matching, switch expressions, Sequenced collections and the immutable factories, inside what the build already enforces."
compatibility: "Java 21 modules and Kotlin modules of an ntschema-* convention build"
metadata:
  author: "NeoTamia"
  version: "1.0.0"
user-invocable: true
disable-model-invocation: false
---

# Modern JVM

The model of this project is Java 21 for Java modules and Kotlin for Kotlin modules. The build already
refuses a lot (`-Xlint:all -Werror`, Spotless with an Eclipse profile, no wildcard imports, the Javadoc
formatted); this skill covers what no tool checks: choosing the modern construct.

## The rule

Write the code a Java 21 developer would write today, not the code a tutorial from 2010 shows. If two
spellings exist, take the newer one unless it changes behaviour — and say so when it does.

## Java

Take these, in this order of preference.

- **A value carrier is a `record`.** Validation belongs in a compact constructor, with
  `Objects.requireNonNull` and a message that says what is wrong. A class with three final fields, a
  constructor that copies them and `equals`/`hashCode`/`toString` is a record that was not declared.
- **A closed family is a `sealed` interface** with its implementations listed in `permits`. A caller
  then switches on it exhaustively instead of chaining `instanceof`.
- **Pattern matching, never a cast after a test.** `if (value instanceof Map<?, ?> map)` in one step,
  `if (current instanceof PathSegment.Index(int index))` when the record is deconstructed, and the same
  in `equals`: match the record's components rather than reading them one by one.
- **A `switch` expression** when every branch produces a value, `->` arms, no `break`, and the
  compiler checks the exhaustion. `if`/`else if` chains over a type or an enum are the old spelling.
- **`SequencedMap` / `SequencedSet` / `SequencedCollection`** when the order matters, instead of
  `LinkedHashMap` typed as `Map` and hoping the order survives.
- **The immutable factories** for a literal: `List.of`, `Map.of`, `Set.of`, `Map.entry`. For a copy of
  something that may hold `null`, keep `Collections.unmodifiableList(new ArrayList<>(values))`:
  `List.copyOf` and `Collections.unmodifiableList` do not treat `null` the same way, and a JSON value
  may be `null`.
- **`Objects.requireNonNull(x, "message")`**, `String.formatted`, `String.join`, text blocks for a
  multi-line literal, and try-with-resources.
- **Keep the explicit type.** This project writes `final Map<String, Object> frozen = …`, not `var`,
  and marks every local it can `final`.

Refuse these, they are the ones that keep coming back: a cast after `instanceof`; a loop that copies a
collection (`for (var v : values) copy.add(v)` → `new ArrayList<>(values)` or `Collections.addAll`);
`size() == 0` → `isEmpty()`; an index loop over a `List` where a for-each reads; string concatenation
in a loop; `new Integer(…)`, `Vector`, `Hashtable`, `StringBuffer`, `java.util.Date`, `Collections.EMPTY_LIST`;
a getter and a setter where a record or a read-only accessor belongs.

## Kotlin

- A value carrier is a `data class`; a closed family is a `sealed interface` and an exhaustive `when`.
- `buildList` / `buildMap` instead of a mutable list filled in a loop; `require` / `check` /
  `requireNotNull` for the preconditions, with a message.
- `val` unless mutation is the point, an expression body for a single expression, no platform type left
  unannotated at a boundary with Java.
- A nullable type over a sentinel; `?.let` and the Elvis operator over a null test, but no deep chain of
  them where an `if` reads better.

## Before calling it done

`./gradlew spotlessApply` then `./gradlew build`. The first one rewrites the layout the check wants;
the second one runs the formatter check, the Javadoc under `-Werror` and the tests. A change that
compiles but leaves `spotlessCheck` red is not finished.
