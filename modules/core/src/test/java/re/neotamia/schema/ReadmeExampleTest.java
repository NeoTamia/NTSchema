package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.testing.NetworkntReferenceValidator;
import re.neotamia.schema.validate.Anomaly;
import re.neotamia.schema.validate.Category;
import re.neotamia.schema.validate.Severity;
import re.neotamia.schema.validate.ValidationReport;
import re.neotamia.schema.validate.Validator;
import re.neotamia.schema.write.SchemaWriter;

/**
 * The Java example of the README, copied identically: the body of its {@code main} is the body of this test,
 * followed by the assertions. It compiles here, the text it writes is a valid draft-07 schema (SC-001) and the
 * report it produces is the one the README shows: the example is the first contact of a third-party developer
 * with the library (SC-005), so it must neither rot nor lie.
 */
class ReadmeExampleTest {

    @Test
    void theExampleOfTheReadmeDescribesWritesAndValidates() {
        SchemaDocument doc = SchemaDocument.builder()
                .define(
                        "Server",
                        Schemas.object()
                                .property("host", Schemas.string().minLength(1).description("Host name"))
                                .property(
                                        "port",
                                        Schemas.integer().range(1, 65535).defaultValue(25565))
                                .property("tls", Schemas.bool().defaultValue(true))
                                .property(
                                        "maxPlayers",
                                        Schemas.integer().range(1, 1000).defaultValue(100))
                                .property(
                                        "compression",
                                        Schemas.integer().range(0, 9).defaultValue(2)))
                .define(
                        "World",
                        Schemas.object()
                                .property("name", Schemas.string().minLength(1))
                                .property("seed", Schemas.integer().nullable(true))
                                .property("difficulty", Schemas.enumOf("easy", "normal", "hard"))
                                .property(
                                        "viewDistance",
                                        Schemas.integer().range(2, 32).defaultValue(10))
                                .property("keepInventory", Schemas.bool().defaultValue(false)))
                .root(Schemas.object()
                        .property("server", Schemas.ref("Server"))
                        .property("worlds", Schemas.list(Schemas.ref("World")))
                        .property("plugins", Schemas.list(Schemas.string()))
                        .property("permissions", Schemas.map(Schemas.bool()))
                        .property(
                                "motd",
                                Schemas.string()
                                        .maxLength(64)
                                        .markdownDescription("**Message** shown in the server list"))
                        .property("logLevel", Schemas.enumOf("OFF", "SEVERE", "WARNING", "INFO", "FINE"))
                        .property(
                                "autosaveMinutes",
                                Schemas.number().range(0.5, 60).multipleOf(0.5).defaultValue(5.0))
                        .property("whitelist", Schemas.set(Schemas.string()))
                        .property(
                                "spawnProtection",
                                Schemas.integer().range(0, 64).deprecated("Use the world settings."))
                        .property("enableQuery", Schemas.bool().defaultValue(false))
                        .allowExtra("$schema"))
                .build();

        String json = SchemaWriter.draft07().toJson(doc);

        Map<String, Object> config = new LinkedHashMap<>();
        config.put("server", Map.of("host", "play.example.com", "port", 25566));
        config.put("logLevel", "LOUD");
        config.put("autosaveMinutes", 7.3);
        config.put("prot", 25565);

        ValidationReport report = Validator.of(doc).validate(config);
        System.out.print(report.format());

        assertEquals(List.of(), new NetworkntReferenceValidator().validateSchema(json), "a valid draft-07 schema");
        assertFalse(report.isSuccess());
        assertEquals(
                List.of(
                        "$.logLevel not-in-enum ERROR one of: \"OFF\", \"SEVERE\", \"WARNING\", \"INFO\", \"FINE\""
                                + " \"LOUD\"",
                        "$.autosaveMinutes not-multiple-of ERROR multiple of 0.5 7.3",
                        "$.prot unknown-key ERROR one of: server, worlds, plugins, permissions, motd, logLevel,"
                                + " autosaveMinutes, whitelist, spawnProtection, enableQuery, $schema \"prot\""),
                positionsAndFields(report));
        assertEquals("""
                ERROR $.logLevel [not-in-enum] Expected one of: "OFF", "SEVERE", "WARNING", "INFO", "FINE", found "LOUD".
                ERROR $.autosaveMinutes [not-multiple-of] Expected multiple of 0.5, found 7.3.
                ERROR $.prot [unknown-key] Unknown key "prot".
                """, report.format());
    }

    private static List<String> positionsAndFields(ValidationReport report) {
        final List<String> found = new ArrayList<>();
        for (Anomaly anomaly : report.anomalies()) {
            final Severity severity = anomaly.severity();
            final Category category = anomaly.category();
            found.add(anomaly.path() + " " + category.code() + " " + severity + " " + anomaly.expected() + " "
                    + anomaly.found());
        }
        return found;
    }
}
