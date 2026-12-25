package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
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
class SuiteCaseTest {

    private static final ReferenceValidator NETWORKNT = new NetworkntReferenceValidator();

    /**
     * The registered cases.
     *
     * @return the cases, in the order of the files
     */
    static List<SuiteCase> cases() {
        return List.of();
    }

    static List<Arguments> tests() {
        final List<Arguments> tests = new ArrayList<>();
        for (SuiteCase registered : cases()) {
            for (SuiteCatalog.Test test : registered.read().tests()) {
                tests.add(Arguments.of(registered + " / " + test.description(), registered, test));
            }
        }
        return tests;
    }

    @ParameterizedTest(name = "{0}", allowZeroInvocations = true)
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
