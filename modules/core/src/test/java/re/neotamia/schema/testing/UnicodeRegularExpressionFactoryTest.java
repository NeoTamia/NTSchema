package re.neotamia.schema.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The regular expression factory of the reference validator: every pattern of networknt is compiled in Unicode mode, in both dialects (research.md R21).
 *
 * <p>
 * networknt reads a pattern with the JDK engine by default, and its own GraalJS factory sets the {@code u} flag only from 2019-09 on: in draft-07 it would read
 * {@code \p{L}}, a code point escape and a {@code .} on an astral character without Unicode mode, so the comparison of the verdicts (SC-002) would not be a
 * comparison of the same language. The factory of {@link UnicodeRegularExpressionFactory} closes that gap, and these cases are the ones that separate the two
 * engines.
 */
class UnicodeRegularExpressionFactoryTest {

    private static final ReferenceValidator REFERENCE = new NetworkntReferenceValidator();

    @Test
    void matchesAPropertyEscapeInDraft07() {
        assertEquals(List.of(), REFERENCE.validate("{\"pattern\": \"^\\\\p{L}$\"}", "\"é\""), "a letter is a letter in Unicode mode");
    }

    @Test
    void matchesACodePointEscapeInDraft07() {
        assertEquals(List.of(), REFERENCE.validate("{\"pattern\": \"^\\\\u{1F600}$\"}", "\"😀\""), "a code point escape names one code point");
    }

    @Test
    void matchesOneCodePointWithADotInDraft07() {
        assertEquals(List.of(), REFERENCE.validate("{\"pattern\": \"^.$\"}", "\"😀\""), "a code point is the unit of `.` in Unicode mode");
    }

    @Test
    void matchesAPropertyEscapeIn202012() {
        assertEquals(List.of(), REFERENCE.validate("{\"$schema\": \"https://json-schema.org/draft/2020-12/schema\", \"pattern\": \"^\\\\p{L}$\"}", "\"é\""),
                "2020-12 reads the same pattern the same way");
    }
}
