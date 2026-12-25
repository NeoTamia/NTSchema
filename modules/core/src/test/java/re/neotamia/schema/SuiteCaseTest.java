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
        return cases;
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

    @Test
    void registersOrDefersEveryCaseOfTheCopiedFiles() {
        final Set<String> registered = new LinkedHashSet<>();
        cases().forEach(registeredCase -> registered.add(registeredCase.toString()));
        final Set<String> found = new LinkedHashSet<>();
        for (String file : FILES) {
            for (String description : SuiteCatalog.of(file).descriptions()) {
                final String name = file + " / " + description;
                found.add(name);
                assertTrue(registered.contains(name) ^ DEFERRED.containsKey(name), () -> name + " is either registered or deferred, not both");
            }
        }
        final Set<String> listed = new LinkedHashSet<>(registered);
        listed.addAll(DEFERRED.keySet());
        assertEquals(found, listed, "every registered or deferred case is a case of a copied file");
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
