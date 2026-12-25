package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import re.neotamia.schema.testing.NetworkntReferenceValidator;
import re.neotamia.schema.testing.ReferenceValidator;
import re.neotamia.schema.testing.SuiteCase;
import re.neotamia.schema.testing.SuiteCatalog;
import re.neotamia.schema.validate.Validator;
import re.neotamia.schema.write.SchemaWriter;

/**
 * The curated cases of the official test suite, each checked four ways (research.md R21 of spec 002): the verdict the suite expects, networknt on the schema of
 * the suite, networknt on the schema NTSchema writes from the model of the case, and the validator of NTSchema on the model.
 *
 * <p>
 * The data and the expected verdicts are read from the copied files by the description of the case, never retyped; the model of each case is built by hand,
 * since spec 002 builds no reader. A case is registered once the model of the phase expresses its schema.
 */
public class SuiteCaseTest {

    private static final ReferenceValidator NETWORKNT = new NetworkntReferenceValidator();

    private static final String UNTYPED = "phase 4: a shape without type, which accepts the values that are not objects (untyped union)";
    private static final String FALSE = "phase 4: the false schema (reject)";
    private static final String BOOLEAN = "phase 4: the true and false schemas (accept, reject)";
    private static final String CONTAINERS = "phase 4: an enumeration of containers";
    private static final String IDENTITY = "phase 6a: embedded documents, anchors and references by URI";
    private static final String UNEVALUATED = "phase 6b: unevaluatedProperties";
    private static final String READER = "spec 003: a JSON pointer to any place, a remote reference, or a definition name outside [A-Za-z0-9._-]";

    /** The cases of the copied files of phase 2 that no model of this phase expresses, by file name and description, in both dialects unless prefixed. */
    private static final Map<String, String> DEFERRED_LOGIC = Map.ofEntries(Map.entry("allOf.json / allOf with boolean schemas, all true", BOOLEAN),
            Map.entry("allOf.json / allOf with boolean schemas, some false", BOOLEAN), Map.entry("allOf.json / allOf with boolean schemas, all false", BOOLEAN),
            Map.entry("anyOf.json / anyOf with boolean schemas, all true", BOOLEAN), Map.entry("anyOf.json / anyOf with boolean schemas, some true", BOOLEAN),
            Map.entry("anyOf.json / anyOf with boolean schemas, all false", BOOLEAN), Map.entry("oneOf.json / oneOf with boolean schemas, all true", BOOLEAN),
            Map.entry("oneOf.json / oneOf with boolean schemas, one true", BOOLEAN),
            Map.entry("oneOf.json / oneOf with boolean schemas, more than one true", BOOLEAN),
            Map.entry("oneOf.json / oneOf with boolean schemas, all false", BOOLEAN),
            Map.entry("not.json / forbid everything with boolean schema true", BOOLEAN),
            Map.entry("not.json / allow everything with boolean schema false", BOOLEAN),
            Map.entry("draft2020-12/not.json / collect annotations inside a 'not', even if collection is disabled", UNEVALUATED),
            Map.entry("if-then-else.json / if with boolean schema true", BOOLEAN), Map.entry("if-then-else.json / if with boolean schema false", BOOLEAN),
            Map.entry("if-then-else.json / then: false fails when condition matches", BOOLEAN),
            Map.entry("if-then-else.json / else: false fails when condition does not match", BOOLEAN),
            Map.entry("enum.json / heterogeneous enum validation", CONTAINERS), Map.entry("enum.json / enum with [false] does not match [0]", CONTAINERS),
            Map.entry("enum.json / enum with [true] does not match [1]", CONTAINERS), Map.entry("enum.json / enum with [0] does not match [false]", CONTAINERS),
            Map.entry("enum.json / enum with [1] does not match [true]", CONTAINERS), Map.entry("draft2020-12/enum.json / empty enum", FALSE),
            Map.entry("ref.json / root pointer ref", UNTYPED), Map.entry("ref.json / relative pointer ref to object", READER),
            Map.entry("ref.json / relative pointer ref to array", READER), Map.entry("ref.json / escaped pointer ref", READER),
            Map.entry("ref.json / remote ref, containing refs itself", READER), Map.entry("ref.json / $ref to boolean schema true", BOOLEAN),
            Map.entry("ref.json / $ref to boolean schema false", BOOLEAN), Map.entry("ref.json / Recursive references between schemas", IDENTITY),
            Map.entry("ref.json / refs with quote", READER), Map.entry("draft2020-12/ref.json / ref creates new scope when adjacent to keywords", UNEVALUATED),
            Map.entry("ref.json / refs with relative uris and defs", IDENTITY), Map.entry("ref.json / relative refs with absolute uris and defs", IDENTITY),
            Map.entry("ref.json / $id must be resolved against nearest parent, not just immediate parent", IDENTITY),
            Map.entry("draft2020-12/ref.json / order of evaluation: $id and $ref", IDENTITY),
            Map.entry("draft2020-12/ref.json / order of evaluation: $id and $anchor and $ref", IDENTITY),
            Map.entry("draft2020-12/ref.json / order of evaluation: $id and $ref on nested schema", IDENTITY),
            Map.entry("ref.json / simple URN base URI with $ref via the URN", IDENTITY),
            Map.entry("ref.json / URN base URI with URN and JSON pointer ref", IDENTITY),
            Map.entry("ref.json / URN base URI with URN and anchor ref", IDENTITY),
            Map.entry("draft2020-12/ref.json / URN ref with nested pointer ref", IDENTITY), Map.entry("ref.json / ref to if", IDENTITY),
            Map.entry("ref.json / ref to then", IDENTITY), Map.entry("ref.json / ref to else", IDENTITY),
            Map.entry("ref.json / ref with absolute-path-reference", IDENTITY), Map.entry("ref.json / empty tokens in $ref json-pointer", READER),
            Map.entry("draft7/ref.json / $ref prevents a sibling $id from changing the base uri", IDENTITY),
            Map.entry("draft7/ref.json / Location-independent identifier", IDENTITY),
            Map.entry("draft7/ref.json / Reference an anchor with a non-relative URI", IDENTITY),
            Map.entry("draft7/ref.json / Location-independent identifier with base URI change in subschema", IDENTITY));

    /** The copied files of phase 2, in each dialect. */
    private static final List<String> LOGIC_FILES = List.of("allOf.json", "anyOf.json", "oneOf.json", "not.json", "if-then-else.json", "const.json",
            "enum.json", "ref.json", "infinite-loop-detection.json");

    /**
     * The cases of the copied files that no model of this phase expresses yet, by {@code <file> / <description>}, with the phase that will.
     *
     * <p>
     * Every case of every copied file is either registered in {@link #cases()} or listed here, which {@link #registersOrDefersEveryCaseOfTheCopiedFiles()}
     * checks, so that a later phase cannot forget one.
     */
    private static final Map<String, String> DEFERRED = Map.ofEntries(Map.entry("draft7/required.json / required validation", UNTYPED),
            Map.entry("draft7/required.json / required properties whose names are Javascript object property names", UNTYPED),
            Map.entry("draft7/dependencies.json / dependencies", UNTYPED), Map.entry("draft7/dependencies.json / dependencies with empty array", UNTYPED),
            Map.entry("draft7/dependencies.json / dependencies with boolean subschemas", FALSE),
            Map.entry("draft7/minProperties.json / minProperties validation", UNTYPED),
            Map.entry("draft7/maxProperties.json / maxProperties validation", UNTYPED), Map.entry("draft2020-12/required.json / required validation", UNTYPED),
            Map.entry("draft2020-12/required.json / required properties whose names are Javascript object property names", UNTYPED),
            Map.entry("draft2020-12/dependentRequired.json / single dependency", UNTYPED),
            Map.entry("draft2020-12/dependentRequired.json / empty dependents", UNTYPED),
            Map.entry("draft2020-12/dependentSchemas.json / single dependency", UNTYPED),
            Map.entry("draft2020-12/dependentSchemas.json / boolean subschemas", FALSE),
            Map.entry("draft2020-12/minProperties.json / minProperties validation", UNTYPED),
            Map.entry("draft2020-12/maxProperties.json / maxProperties validation", UNTYPED));

    /** The copied files of the keywords of spec 002. */
    private static final List<String> FILES = List.of("draft7/required.json", "draft7/dependencies.json", "draft7/minProperties.json",
            "draft7/maxProperties.json", "draft2020-12/required.json", "draft2020-12/dependentRequired.json", "draft2020-12/dependentSchemas.json",
            "draft2020-12/minProperties.json", "draft2020-12/maxProperties.json");

    /**
     * The registered cases: phase 1 expresses those whose tests are all objects, an open object with no type standing for a schema with no type there.
     *
     * @return the cases, in the order of the files
     */
    static List<SuiteCase> cases() {
        final List<SuiteCase> cases = new ArrayList<>();
        for (String dialect : List.of("draft7", "draft2020-12")) {
            cases.add(
                    SuiteCase.of(dialect + "/required.json", "required default validation", document(Schemas.object().open().property("foo", Schemas.any()))));
            cases.add(SuiteCase.of(dialect + "/required.json", "required with empty array",
                    document(Schemas.object().open().property("foo", Schemas.any()).required())));
            cases.add(SuiteCase.of(dialect + "/required.json", "required with escaped characters",
                    document(Schemas.object().open().required("foo\nbar", "foo\"bar", "foo\\bar", "foo\rbar", "foo\tbar", "foo\fbar"))));
            cases.add(SuiteCase.of(dialect + "/minProperties.json", "minProperties validation with a decimal",
                    document(Schemas.object().open().minProperties(1))));
            cases.add(SuiteCase.of(dialect + "/maxProperties.json", "maxProperties validation with a decimal",
                    document(Schemas.object().open().maxProperties(2))));
            cases.add(SuiteCase.of(dialect + "/maxProperties.json", "maxProperties = 0 means the object is empty",
                    document(Schemas.object().open().maxProperties(0))));
        }
        cases.add(SuiteCase.of("draft7/dependencies.json", "multiple dependencies", document(Schemas.object().open().dependentRequired("quux", "foo", "bar"))));
        cases.add(SuiteCase.of("draft7/dependencies.json", "multiple dependencies subschema", document(Schemas.object().open().dependentSchema("bar",
                Schemas.object().open().property("foo", Schemas.integer()).property("bar", Schemas.integer())))));
        cases.add(SuiteCase.of("draft7/dependencies.json", "dependencies with escaped characters",
                document(Schemas.object().open().dependentRequired("foo\nbar", "foo\rbar").dependentSchema("foo\tbar", Schemas.object().open().minProperties(4))
                        .dependentSchema("foo'bar", Schemas.object().open().required("foo\"bar")).dependentRequired("foo\"bar", "foo'bar"))));
        cases.add(SuiteCase.of("draft7/dependencies.json", "dependent subschema incompatible with root", incompatibleWithRoot()));
        cases.add(SuiteCase.of("draft2020-12/dependentRequired.json", "multiple dependents required",
                document(Schemas.object().open().dependentRequired("quux", "foo", "bar"))));
        cases.add(SuiteCase.of("draft2020-12/dependentRequired.json", "dependencies with escaped characters",
                document(Schemas.object().open().dependentRequired("foo\nbar", "foo\rbar").dependentRequired("foo\"bar", "foo'bar"))));
        cases.add(SuiteCase.of("draft2020-12/dependentSchemas.json", "dependencies with escaped characters",
                document(Schemas.object().open().dependentSchema("foo\tbar", Schemas.object().open().minProperties(4)).dependentSchema("foo'bar",
                        Schemas.object().open().required("foo\"bar")))));
        cases.add(SuiteCase.of("draft2020-12/dependentSchemas.json", "dependent subschema incompatible with root", incompatibleWithRoot()));
        for (String dialect : List.of("draft7", "draft2020-12")) {
            logic(dialect, cases);
        }
        return cases;
    }

    /**
     * The cases of phase 2 of one dialect: the logic, the constants, the scalar enumerations and the references to definitions. A shape that the tests of a
     * case only meet with numbers, texts or objects stands for a schema without type there, as in phase 1.
     */
    private static void logic(String dialect, List<SuiteCase> cases) {
        final String allOf = dialect + "/allOf.json";
        cases.add(SuiteCase.of(allOf, "allOf", document(Schemas.any().allOf(Schemas.object().open().property("bar", Schemas.integer()).required("bar"),
                Schemas.object().open().property("foo", Schemas.string()).required("foo")))));
        cases.add(SuiteCase.of(allOf, "allOf with base schema",
                document(Schemas.object().open().property("bar", Schemas.integer()).required("bar").allOf(
                        Schemas.object().open().property("foo", Schemas.string()).required("foo"),
                        Schemas.object().open().property("baz", Schemas.nul()).required("baz")))));
        cases.add(SuiteCase.of(allOf, "allOf simple types", document(Schemas.any().allOf(Schemas.number().maximum(30), Schemas.number().minimum(20)))));
        cases.add(SuiteCase.of(allOf, "allOf with one empty schema", document(Schemas.any().allOf(Schemas.any()))));
        cases.add(SuiteCase.of(allOf, "allOf with two empty schemas", document(Schemas.any().allOf(Schemas.any(), Schemas.any()))));
        cases.add(SuiteCase.of(allOf, "allOf with the first empty schema", document(Schemas.any().allOf(Schemas.any(), Schemas.number()))));
        cases.add(SuiteCase.of(allOf, "allOf with the last empty schema", document(Schemas.any().allOf(Schemas.number(), Schemas.any()))));
        cases.add(SuiteCase.of(allOf, "nested allOf, to check validation semantics", document(Schemas.any().allOf(Schemas.any().allOf(Schemas.nul())))));
        cases.add(SuiteCase.of(allOf, "allOf combined with anyOf, oneOf",
                document(Schemas.any().allOf(Schemas.number().multipleOf(2)).anyOf(Schemas.number().multipleOf(3)).oneOf(Schemas.number().multipleOf(5)))));

        final String anyOf = dialect + "/anyOf.json";
        cases.add(SuiteCase.of(anyOf, "anyOf", document(Schemas.any().anyOf(Schemas.integer(), Schemas.number().minimum(2)))));
        cases.add(
                SuiteCase.of(anyOf, "anyOf with base schema", document(Schemas.string().anyOf(Schemas.string().maxLength(2), Schemas.string().minLength(4)))));
        cases.add(SuiteCase.of(anyOf, "anyOf complex types",
                document(Schemas.any().anyOf(Schemas.object().open().property("bar", Schemas.integer()).required("bar"),
                        Schemas.object().open().property("foo", Schemas.string()).required("foo")))));
        cases.add(SuiteCase.of(anyOf, "anyOf with one empty schema", document(Schemas.any().anyOf(Schemas.number(), Schemas.any()))));
        cases.add(SuiteCase.of(anyOf, "nested anyOf, to check validation semantics", document(Schemas.any().anyOf(Schemas.any().anyOf(Schemas.nul())))));

        final String oneOf = dialect + "/oneOf.json";
        cases.add(SuiteCase.of(oneOf, "oneOf", document(Schemas.any().oneOf(Schemas.integer(), Schemas.number().minimum(2)))));
        cases.add(
                SuiteCase.of(oneOf, "oneOf with base schema", document(Schemas.string().oneOf(Schemas.string().minLength(2), Schemas.string().maxLength(4)))));
        cases.add(SuiteCase.of(oneOf, "oneOf complex types",
                document(Schemas.any().oneOf(Schemas.object().open().property("bar", Schemas.integer()).required("bar"),
                        Schemas.object().open().property("foo", Schemas.string()).required("foo")))));
        cases.add(SuiteCase.of(oneOf, "oneOf with empty schema", document(Schemas.any().oneOf(Schemas.number(), Schemas.any()))));
        cases.add(SuiteCase.of(oneOf, "oneOf with required",
                document(Schemas.object().open().oneOf(Schemas.object().open().required("foo", "bar"), Schemas.object().open().required("foo", "baz")))));
        cases.add(SuiteCase.of(oneOf, "oneOf with missing optional property",
                document(Schemas.any().oneOf(Schemas.object().open().property("bar", Schemas.any()).property("baz", Schemas.any()).required("bar"),
                        Schemas.object().open().property("foo", Schemas.any()).required("foo")))));
        cases.add(SuiteCase.of(oneOf, "nested oneOf, to check validation semantics", document(Schemas.any().oneOf(Schemas.any().oneOf(Schemas.nul())))));

        final String not = dialect + "/not.json";
        cases.add(SuiteCase.of(not, "not", document(Schemas.any().not(Schemas.integer()))));
        cases.add(SuiteCase.of(not, "not multiple types", document(Schemas.any().not(Schemas.any().anyOf(Schemas.integer(), Schemas.bool())))));
        cases.add(SuiteCase.of(not, "not more complex schema", document(Schemas.any().not(Schemas.object().open().property("foo", Schemas.string())))));
        cases.add(SuiteCase.of(not, "forbidden property", document(Schemas.object().open().property("foo", Schemas.any().not(Schemas.any())))));
        cases.add(SuiteCase.of(not, "forbid everything with empty schema", document(Schemas.any().not(Schemas.any()))));
        cases.add(SuiteCase.of(not, "double negation", document(Schemas.any().not(Schemas.any().not(Schemas.any())))));

        final String condition = dialect + "/if-then-else.json";
        cases.add(SuiteCase.of(condition, "ignore if without then or else", document(Schemas.any().when(Schemas.constant(0)))));
        cases.add(SuiteCase.of(condition, "ignore then without if", document(Schemas.any().then(Schemas.constant(0)))));
        cases.add(SuiteCase.of(condition, "ignore else without if", document(Schemas.any().otherwise(Schemas.constant(0)))));
        cases.add(SuiteCase.of(condition, "if and then without else",
                document(Schemas.any().when(Schemas.number().exclusiveMaximum(0)).then(Schemas.number().minimum(-10)))));
        cases.add(SuiteCase.of(condition, "if and else without then",
                document(Schemas.any().when(Schemas.number().exclusiveMaximum(0)).otherwise(Schemas.number().multipleOf(2)))));
        cases.add(SuiteCase.of(condition, "validate against correct branch, then vs else", document(
                Schemas.any().when(Schemas.number().exclusiveMaximum(0)).then(Schemas.number().minimum(-10)).otherwise(Schemas.number().multipleOf(2)))));
        cases.add(SuiteCase.of(condition, "non-interference across combined schemas",
                document(Schemas.any().allOf(Schemas.any().when(Schemas.number().exclusiveMaximum(0)), Schemas.any().then(Schemas.number().minimum(-10)),
                        Schemas.any().otherwise(Schemas.number().multipleOf(2))))));
        cases.add(SuiteCase.of(condition, "if appears at the end when serialized (keyword processing sequence)",
                document(Schemas.any().then(Schemas.constant("yes")).otherwise(Schemas.constant("other")).when(Schemas.string().maxLength(4)))));

        final String constant = dialect + "/const.json";
        cases.add(SuiteCase.of(constant, "const validation", document(Schemas.constant(2))));
        cases.add(SuiteCase.of(constant, "const with object", document(Schemas.constant(Map.of("foo", "bar", "baz", "bax")))));
        cases.add(SuiteCase.of(constant, "const with array", document(Schemas.constant(List.of(Map.of("foo", "bar"))))));
        cases.add(SuiteCase.of(constant, "const with null", document(Schemas.nul())));
        cases.add(SuiteCase.of(constant, "const with false does not match 0", document(Schemas.constant(false))));
        cases.add(SuiteCase.of(constant, "const with true does not match 1", document(Schemas.constant(true))));
        cases.add(SuiteCase.of(constant, "const with [false] does not match [0]", document(Schemas.constant(List.of(false)))));
        cases.add(SuiteCase.of(constant, "const with [true] does not match [1]", document(Schemas.constant(List.of(true)))));
        cases.add(SuiteCase.of(constant, "const with {\"a\": false} does not match {\"a\": 0}", document(Schemas.constant(Map.of("a", false)))));
        cases.add(SuiteCase.of(constant, "const with {\"a\": true} does not match {\"a\": 1}", document(Schemas.constant(Map.of("a", true)))));
        cases.add(SuiteCase.of(constant, "const with 0 does not match other zero-like types", document(Schemas.constant(0))));
        cases.add(SuiteCase.of(constant, "const with 1 does not match true", document(Schemas.constant(1))));
        cases.add(SuiteCase.of(constant, "const with -2.0 matches integer and float types", document(Schemas.constant(-2.0))));
        cases.add(SuiteCase.of(constant, "float and integers are equal up to 64-bit representation limits", document(Schemas.constant(9007199254740992L))));
        cases.add(SuiteCase.of(constant, "nul characters in strings", document(Schemas.constant("hello\u0000there"))));
        cases.add(SuiteCase.of(constant, "characters with the same visual representation but different codepoint", document(Schemas.constant("\u03bc"))));
        cases.add(SuiteCase.of(constant, "characters with the same visual representation, but different number of codepoints",
                document(Schemas.constant("\u00e4"))));

        final String enumeration = dialect + "/enum.json";
        cases.add(SuiteCase.of(enumeration, "simple enum validation", document(Schemas.enumOf(1, 2, 3))));
        cases.add(SuiteCase.of(enumeration, "heterogeneous enum-with-null validation", document(Schemas.enumOf(6).nullable(true))));
        cases.add(SuiteCase.of(enumeration, "enums in properties",
                document(Schemas.object().open().property("foo", Schemas.enumOf("foo")).property("bar", Schemas.enumOf("bar")).required("bar"))));
        cases.add(SuiteCase.of(enumeration, "enum with escaped characters", document(Schemas.enumOf("foo\nbar", "foo\rbar"))));
        cases.add(SuiteCase.of(enumeration, "enum with false does not match 0", document(Schemas.enumOf(false))));
        cases.add(SuiteCase.of(enumeration, "enum with true does not match 1", document(Schemas.enumOf(true))));
        cases.add(SuiteCase.of(enumeration, "enum with 0 does not match false", document(Schemas.enumOf(0))));
        cases.add(SuiteCase.of(enumeration, "enum with 1 does not match true", document(Schemas.enumOf(1))));
        cases.add(SuiteCase.of(enumeration, "nul characters in strings", document(Schemas.enumOf("hello\u0000there"))));
        cases.add(SuiteCase.of(enumeration, "characters with the same visual representation, but different number of codepoints",
                document(Schemas.enumOf("\u00e4"))));

        final String ref = dialect + "/ref.json";
        cases.add(SuiteCase.of(ref, "nested refs", SchemaDocument.builder().define("a", Schemas.integer()).define("b", Schemas.ref("a"))
                .define("c", Schemas.ref("b")).root(Schemas.ref("c")).build()));
        cases.add(SuiteCase.of(ref, "property named $ref that is not a reference", document(Schemas.object().open().property("$ref", Schemas.string()))));
        cases.add(SuiteCase.of(ref, "property named $ref, containing an actual $ref", SchemaDocument.builder().define("is-string", Schemas.string())
                .root(Schemas.object().open().property("$ref", Schemas.ref("is-string"))).build()));
        if (dialect.equals("draft7")) {
            cases.add(SuiteCase.of(ref, "ref overrides any sibling keywords", SchemaDocument.builder().define("reffed", Schemas.list(Schemas.any()))
                    .root(Schemas.object().open().property("foo", Schemas.ref("reffed"))).build()));
        } else {
            cases.add(SuiteCase.of(ref, "ref applies alongside sibling keywords",
                    SchemaDocument.builder().define("reffed", Schemas.list(Schemas.any()))
                            .root(Schemas.object().open().property("foo", Schemas.any().allOf(Schemas.ref("reffed"), Schemas.list(Schemas.any()).maxItems(2))))
                            .build()));
        }
        final String definitions = dialect.equals("draft7") ? "#/definitions/" : "#/$defs/";
        cases.add(SuiteCase.of(ref, "naive replacement of $ref with its destination is not correct",
                SchemaDocument.builder().define("a_string", Schemas.string()).root(Schemas.constant(Map.of("$ref", definitions + "a_string"))).build()));
        cases.add(SuiteCase.of(ref, "$id with file URI still resolves pointers - *nix",
                SchemaDocument.builder().id("file:///folder/file.json").define("foo", Schemas.number()).root(Schemas.ref("foo")).build()));
        cases.add(SuiteCase.of(ref, "$id with file URI still resolves pointers - windows",
                SchemaDocument.builder().id("file:///c:/folder/file.json").define("foo", Schemas.number()).root(Schemas.ref("foo")).build()));
        for (Map.Entry<String, String> urn : Map.of("simple URN base URI with JSON pointer", "urn:uuid:deadbeef-1234-00ff-ff00-4321feebdaed",
                "URN base URI with NSS", "urn:example:1/406/47452/2", "URN base URI with r-component", "urn:example:foo-bar-baz-qux?+CCResolve:cc=uk",
                "URN base URI with q-component", "urn:example:weather?=op=map&lat=39.56&lon=-104.85&datetime=1969-07-21T02:56:15Z").entrySet()) {
            cases.add(SuiteCase.of(ref, urn.getKey(), SchemaDocument.builder().id(urn.getValue()).define("bar", Schemas.string())
                    .root(Schemas.object().open().property("foo", Schemas.ref("bar"))).build()));
        }

        cases.add(SuiteCase.of(dialect + "/infinite-loop-detection.json",
                "evaluating the same schema location against the same data location twice is not a sign of an infinite loop",
                SchemaDocument.builder().define("int", Schemas.integer()).root(Schemas.any().allOf(Schemas.object().open().property("foo", Schemas.ref("int")),
                        Schemas.object().open().additional(Schemas.ref("int").build()))).build()));
    }

    /**
     * The registered cases, for the tests of other packages that run on them (SC-003, {@code AlternativeReportTest}).
     *
     * @return the cases, in the order of the files
     */
    public static List<SuiteCase> registered() {
        return cases();
    }

    private static SchemaDocument incompatibleWithRoot() {
        return document(Schemas.object().open().property("foo", Schemas.any()).dependentSchema("foo", Schemas.object().property("bar", Schemas.any())));
    }

    private static SchemaDocument document(SchemaBuilder<?, ?> root) {
        return SchemaDocument.builder().root(root).build();
    }

    /** Whether a case is deferred: a case of phase 1 by its full name, a case of phase 2 by its file and description, or its dialect, file and description. */
    private static boolean deferred(String name) {
        if (DEFERRED.containsKey(name)) return true;
        return DEFERRED_LOGIC.containsKey(name) || DEFERRED_LOGIC.containsKey(name.substring(name.indexOf('/') + 1));
    }

    /** Every file of the cases, those of phase 1 and those of phase 2 in both dialects. */
    private static List<String> files() {
        final List<String> files = new ArrayList<>(FILES);
        for (String dialect : List.of("draft7", "draft2020-12")) {
            LOGIC_FILES.forEach(file -> files.add(dialect + "/" + file));
        }
        return files;
    }

    @Test
    void registersOrDefersEveryCaseOfTheCopiedFiles() {
        final Set<String> registered = new LinkedHashSet<>();
        cases().forEach(registeredCase -> registered.add(registeredCase.toString()));
        final Set<String> found = new LinkedHashSet<>();
        final Set<String> deferred = new LinkedHashSet<>();
        for (String file : files()) {
            for (String description : SuiteCatalog.of(file).descriptions()) {
                final String name = file + " / " + description;
                found.add(name);
                assertTrue(registered.contains(name) ^ deferred(name), () -> name + " is either registered or deferred, not both");
                if (deferred(name)) deferred.add(name);
            }
        }
        final Set<String> listed = new LinkedHashSet<>(registered);
        listed.addAll(deferred);
        assertEquals(found, listed, "every registered case is a case of a copied file");
        final Set<String> used = new LinkedHashSet<>(DEFERRED.keySet());
        deferred.forEach(name -> used.add(DEFERRED_LOGIC.containsKey(name.substring(name.indexOf('/') + 1)) ? name.substring(name.indexOf('/') + 1) : name));
        final Set<String> declared = new LinkedHashSet<>(DEFERRED.keySet());
        declared.addAll(DEFERRED_LOGIC.keySet());
        assertEquals(declared, used, "every deferred case is a case of a copied file");
    }

    static List<Arguments> tests() {
        final List<Arguments> tests = new ArrayList<>();
        final Set<String> names = new LinkedHashSet<>();
        for (SuiteCase registered : cases()) {
            for (SuiteCatalog.Test test : registered.read().tests()) {
                assertTrue(names.add(registered + " / " + test.description()), () -> "the case " + registered + " is registered once");
                tests.add(Arguments.of(registered + " / " + test.description(), registered, test));
            }
        }
        return tests;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tests")
    void agreesFourWays(String name, SuiteCase registered, SuiteCatalog.Test test) {
        final SuiteCatalog.Case read = registered.read();
        final boolean expected = test.valid();

        assertEquals(expected, NETWORKNT.validate(read.schema(), test.json()).isEmpty(), "networknt on the schema of the suite");
        final String written = SchemaWriter.of(registered.dialect()).toJson(registered.model());
        assertEquals(expected, NETWORKNT.validate(written, test.json()).isEmpty(), () -> "networknt on the written schema:\n" + written);
        assertEquals(expected, Validator.of(registered.model()).validate(test.data()).isSuccess(),
                () -> "NTSchema: " + Validator.of(registered.model()).validate(test.data()).format());
    }
}
