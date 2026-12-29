package re.neotamia.schema.internal.regex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.testing.GraalJs;

/**
 * Checks the three tables of {@link EcmaProperties} against the Unicode Character Database 16.0.0 they are built from, and against the engine of the tests.
 *
 * <p>
 * The files {@code PropertyAliases.txt} and {@code PropertyValueAliases.txt} of the database are committed next to this test, with the licence header they are
 * published with, so that a table is rebuilt from them here: a table that drifts from the database, or from ECMA-262 2025, fails this test instead of a
 * validation at run time.
 */
class EcmaPropertiesTest {

    /**
     * The two names of the script that the database holds and that ECMA-262 2025 does not, since the value names no single script.
     */
    private static final Set<String> SCRIPT_OF_SCRIPTS = Set.of("Hrkt", "Katakana_Or_Hiragana");

    /**
     * The twenty-five binary properties of the database that ECMA-262 2025 does not name: the deprecated ones, {@code Hyphen}, {@code Gr_Link}, {@code IDSU},
     * {@code ID_Compat_Math_Start} and {@code ID_Compat_Math_Continue}, the ones whose value the database derives from other properties, {@code CE},
     * {@code Comp_Ex}, {@code NFD_QC}, {@code NFKD_QC}, {@code MCM} and {@code XO_*}, the contributory ones of the general categories, {@code O*} and
     * {@code Other_*}, and the two tags of the Unihan database, {@code kEH_NoMirror} and {@code kEH_NoRotate}. The engine refuses them too, which
     * {@link #refusesTheBinaryPropertiesThatNoTableNames()} checks.
     */
    private static final Set<String> NOT_BINARY_IN_ECMA262 = Set.of("CE", "Comp_Ex", "Gr_Link", "Hyphen", "IDSU", "ID_Compat_Math_Continue",
            "ID_Compat_Math_Start", "MCM", "NFD_QC", "NFKD_QC", "OAlpha", "ODI", "OGr_Ext", "OIDC", "OIDS", "OLower", "OMath", "OUpper", "PCM", "XO_NFC",
            "XO_NFD", "XO_NFKC", "XO_NFKD", "kEH_NoMirror", "kEH_NoRotate");

    /**
     * The three properties that ECMA-262 2025 names and the database does not, since they are properties of the language, not of the characters.
     */
    private static final Set<String> BINARY_PROPERTIES_OF_THE_EDITION = Set.of("Any", "ASCII", "Assigned");

    private static final Set<String> BOOLEAN_VALUES = Set.of("Y", "Yes", "T", "True", "N", "No", "F", "False");

    /**
     * The aliases of each property of {@code PropertyAliases.txt}, by the short name of the property, read once.
     */
    private static final Map<String, Set<String>> ALIASES = readAliases();

    /**
     * The values of each property of {@code PropertyValueAliases.txt}, by the short name of the property, read once.
     */
    private static final Map<String, Set<String>> VALUES = readValues();

    @Test
    void generalCategoryTableIsTheValueAliasTable() {
        assertEquals(new TreeSet<>(valuesOf("gc")), new TreeSet<>(Arrays.asList(EcmaProperties.GENERAL_CATEGORY)),
                "the general categories are the values and aliases of `gc`");
    }

    @Test
    void scriptTableIsTheValueAliasTableWithoutTheScriptOfScripts() {
        final Set<String> expected = new TreeSet<>(valuesOf("sc"));
        expected.removeAll(SCRIPT_OF_SCRIPTS);

        assertEquals(expected, new TreeSet<>(Arrays.asList(EcmaProperties.SCRIPT)),
                "the scripts are the values and aliases of `sc`, but for the script of scripts");
    }

    @Test
    void binaryTableIsTheBinaryPropertyTable() {
        final Set<String> expected = new TreeSet<>();
        for (Map.Entry<String, Set<String>> alias : aliasesOfProperties().entrySet()) {
            if (NOT_BINARY_IN_ECMA262.contains(alias.getKey())) continue;
            if (!propertyIsBoolean(alias.getKey())) continue;
            expected.addAll(alias.getValue());
        }
        expected.addAll(BINARY_PROPERTIES_OF_THE_EDITION);

        assertEquals(expected, new TreeSet<>(Arrays.asList(EcmaProperties.BINARY)),
                "the binary table is the boolean properties of the database, and the three of the edition");
    }

    @Test
    void everyTableIsSortedForTheBinarySearch() {
        for (String[] table : List.of(EcmaProperties.GENERAL_CATEGORY, EcmaProperties.SCRIPT, EcmaProperties.BINARY)) {
            final String[] sorted = table.clone();
            Arrays.sort(sorted);
            assertEquals(Arrays.asList(sorted), Arrays.asList(table), "a table is sorted, since a lookup is a binary search");
        }
    }

    @Test
    void acceptsEveryNameOfTheTables() {
        for (String name : EcmaProperties.BINARY) {
            assertTrue(GraalJs.isValid("\\p{" + name + "}"), "the engine reads the binary property `" + name + "`");
        }
        for (String name : EcmaProperties.GENERAL_CATEGORY) {
            assertTrue(GraalJs.isValid("\\p{gc=" + name + "}"), "the engine reads the general category `" + name + "`");
        }
        for (String name : EcmaProperties.SCRIPT) {
            assertTrue(GraalJs.isValid("\\p{sc=" + name + "}"), "the engine reads the script `" + name + "`");
            assertTrue(GraalJs.isValid("\\p{scx=" + name + "}"), "the engine reads the script extension `" + name + "`");
        }
    }

    @Test
    void refusesTheBinaryPropertiesThatNoTableNames() {
        int refused = 0;
        for (String property : NOT_BINARY_IN_ECMA262) {
            for (String name : aliasesOfProperties().get(property)) {
                assertFalse(GraalJs.isValid("\\p{" + name + "}"), "the engine refuses the binary property `" + name + "`, which no table names");
                refused++;
            }
        }
        assertEquals(45, refused, "the twenty-five properties ECMA-262 does not name hold 45 aliases, which the tables leave out");
    }

    @Test
    void refusesTheScriptOfScripts() {
        for (String name : SCRIPT_OF_SCRIPTS) {
            assertFalse(GraalJs.isValid("\\p{sc=" + name + "}"), "the engine refuses the script of scripts `" + name + "`");
        }
    }

    private static Set<String> valuesOf(String property) {
        return VALUES.getOrDefault(property, Set.of());
    }

    private static Map<String, Set<String>> aliasesOfProperties() {
        return ALIASES;
    }

    /**
     * Tells whether the property has a boolean value, which is what a binary property of the database is.
     *
     * @param property the short name of the property
     * @return whether every value of the property is a yes or a no
     */
    private static boolean propertyIsBoolean(String property) {
        final Set<String> values = valuesOf(property);
        return !values.isEmpty() && BOOLEAN_VALUES.containsAll(values);
    }

    private static Map<String, Set<String>> readAliases() {
        final Map<String, Set<String>> aliases = new LinkedHashMap<>();
        for (List<String> row : rowsOf("ucd/PropertyAliases.txt")) {
            aliases.computeIfAbsent(row.getFirst(), property -> new LinkedHashSet<>()).addAll(row);
        }
        return aliases;
    }

    private static Map<String, Set<String>> readValues() {
        final Map<String, Set<String>> values = new LinkedHashMap<>();
        for (List<String> row : rowsOf("ucd/PropertyValueAliases.txt")) {
            values.computeIfAbsent(row.getFirst(), property -> new LinkedHashSet<>()).addAll(row.subList(1, row.size()));
        }
        return values;
    }

    /**
     * Reads the rows of a file of the database, its comments and its empty fields removed.
     *
     * @param resource the name of the file, in the resources of the tests
     * @return the fields of every row, in the order of the file
     */
    private static List<List<String>> rowsOf(String resource) {
        final List<List<String>> rows = new ArrayList<>();
        try (InputStream stream = EcmaPropertiesTest.class.getClassLoader().getResourceAsStream(resource)) {
            if (stream == null) throw new IllegalStateException("the database file " + resource + " is missing");
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                    final int comment = line.indexOf('#');
                    final String row = (comment < 0 ? line : line.substring(0, comment)).strip();
                    if (row.isEmpty()) continue;
                    final List<String> fields = new ArrayList<>();
                    for (String field : row.split(";")) {
                        fields.add(field.strip());
                    }
                    rows.add(fields);
                }
            }
        } catch (IOException cause) {
            throw new UncheckedIOException(cause);
        }
        return rows;
    }
}
