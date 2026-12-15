package re.neotamia.schema.fixtures;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.StringFormat;

/**
 * The models the tests of the writer compare with the golden files, and the ones the verdict tests validate
 * data against.
 *
 * <p>No shape instance is shared, neither between two cases nor inside one: every method builds its own
 * shapes. The extraction by identity of a shared anonymous shape is a property of the writer, and a static
 * shape would change the golden files without the model changing.
 *
 * <p>Each default value follows its shape (a default that does not is refused when the document is built),
 * and a {@code null} default is only set on a shape that accepts {@code null}.
 */
public final class SampleModels {

    private SampleModels() {}

    /**
     * The cases, by name, in the order the goldens are listed.
     *
     * <p>The name of a case is also the name of its golden file.
     *
     * @return an unmodifiable map from the case name to its document, in a deterministic order
     */
    public static SequencedMap<String, SchemaDocument> all() {
        final SequencedMap<String, SchemaDocument> cases = new LinkedHashMap<>();
        cases.put("example", example());
        cases.put("all-shapes", allShapes());
        cases.put("metadata", metadata());
        cases.put("numbers", numbers());
        cases.put("escaping", escaping());
        cases.put("local-formats", localFormats());
        cases.put("ref-neighbors", refNeighbors());
        cases.put("formats", formats());
        cases.put("definitions-named", definitionsNamed());
        cases.put("definitions-extracted", definitionsExtracted());
        cases.put("extraction-scope", extractionScope());
        cases.put("recursive", recursive());
        return cases;
    }

    /**
     * The document of the example of the java-api contract, identically.
     *
     * @return the document
     */
    public static SchemaDocument example() {
        return SchemaDocument.builder()
                .define(
                        "Server",
                        Schemas.object()
                                .property("host", Schemas.string().minLength(1).description("Host name"))
                                .property(
                                        "port",
                                        Schemas.integer().range(1, 65535).defaultValue(25565)))
                .root(Schemas.object()
                        .property("servers", Schemas.list(Schemas.ref("Server")))
                        .allowExtra("$schema"))
                .build();
    }

    /**
     * One property per shape and per constraint, with a {@code nullable} variant of every typed shape and of
     * a reference, an enumeration of numbers, and a {@code nullable} definition targeted by a
     * non-{@code nullable} reference.
     *
     * @return the document
     */
    public static SchemaDocument allShapes() {
        return SchemaDocument.builder()
                .define(
                        "Server",
                        Schemas.object()
                                .property("host", Schemas.string().minLength(1))
                                .property("port", Schemas.integer().range(1, 65535)))
                .define(
                        "Loose",
                        Schemas.object().property("note", Schemas.string()).nullable(true))
                .root(Schemas.object()
                        .property(
                                "text",
                                Schemas.string().minLength(1).maxLength(10).pattern("^[a-z]+$"))
                        .property("date", Schemas.string().format(StringFormat.DATE))
                        .property("time", Schemas.string().format(StringFormat.TIME))
                        .property("date-time", Schemas.string().format(StringFormat.DATE_TIME))
                        .property("uri", Schemas.string().format(StringFormat.URI))
                        .property("email", Schemas.string().format(StringFormat.EMAIL))
                        .property("uuid", Schemas.string().format(StringFormat.UUID))
                        .property(
                                "count",
                                Schemas.integer()
                                        .minimum(1)
                                        .exclusiveMinimum(0)
                                        .maximum(10)
                                        .exclusiveMaximum(11)
                                        .multipleOf(2))
                        .property("ratio", Schemas.number().minimum(0.5d).maximum(1.5d))
                        .property("flag", Schemas.bool())
                        .property("nothing", Schemas.nul())
                        .property("level", Schemas.enumOf("easy", "normal", "hard"))
                        .property(
                                "closed",
                                Schemas.object().property("a", Schemas.string()).allowExtra("$schema"))
                        .property(
                                "open",
                                Schemas.object()
                                        .property("b", Schemas.integer())
                                        .open())
                        .property(
                                "typed",
                                Schemas.object()
                                        .property("c", Schemas.string())
                                        .additional(Schemas.integer().build()))
                        .property(
                                "list",
                                Schemas.list(Schemas.string()).minItems(1).maxItems(3))
                        .property("set", Schemas.set(Schemas.string()))
                        .property(
                                "tuple",
                                Schemas.tuple(
                                        Schemas.string().build(),
                                        Schemas.integer().build()))
                        .property(
                                "dictionary",
                                Schemas.map(Schemas.string()).minEntries(1).maxEntries(2))
                        .property("free", Schemas.any())
                        .property("nullable-text", Schemas.string().nullable(true))
                        .property(
                                "nullable-level", Schemas.enumOf("high", "low").nullable(true))
                        .property("server", Schemas.ref("Server"))
                        .property("loose", Schemas.ref("Loose"))
                        .property("numeric-enum", Schemas.enumOf(1, 2.5f, "a"))
                        .property("nullable-integer", Schemas.integer().nullable(true))
                        .property("nullable-number", Schemas.number().nullable(true))
                        .property("nullable-boolean", Schemas.bool().nullable(true))
                        .property(
                                "nullable-object",
                                Schemas.object().property("d", Schemas.string()).nullable(true))
                        .property(
                                "nullable-list", Schemas.list(Schemas.string()).nullable(true))
                        .property(
                                "nullable-tuple",
                                Schemas.tuple(
                                                Schemas.string().build(),
                                                Schemas.integer().build())
                                        .nullable(true))
                        .property("nullable-map", Schemas.map(Schemas.string()).nullable(true))
                        .property("nullable-server", Schemas.ref("Server").nullable(true)))
                .build();
    }

    /**
     * The metadata: an identifier, the three descriptions, a default value, examples, the deprecation and two
     * extensions.
     *
     * @return the document
     */
    public static SchemaDocument metadata() {
        final Map<String, Object> extensionValue = new LinkedHashMap<>();
        extensionValue.put("k", "v");
        final Map<String, Object> objectDefault = new LinkedHashMap<>();
        objectDefault.put("a", 1);
        return SchemaDocument.builder()
                .id("https://example.com/metadata.schema.json")
                .root(Schemas.object()
                        .property("titled", Schemas.string().title("A title"))
                        .property("described", Schemas.string().description("A description"))
                        .property("formatted", Schemas.string().markdownDescription("A **formatted** description"))
                        .property(
                                "both",
                                Schemas.string()
                                        .description("Plain")
                                        .markdownDescription("A **formatted** description"))
                        .property(
                                "with-default", Schemas.string().nullable(true).defaultValue(null))
                        .property(
                                "object-default", Schemas.map(Schemas.integer()).defaultValue(objectDefault))
                        .property("examples", Schemas.integer().examples(1, 2))
                        .property("deprecated", Schemas.string().deprecated())
                        .property("deprecated-message", Schemas.string().deprecated("Use x."))
                        .property(
                                "extension",
                                Schemas.string().extension("x-vendor", 1).extension("x-other", extensionValue)))
                .build();
    }

    /**
     * The numbers at the limits: a bound at {@code Long.MAX_VALUE}, a bound beyond 64 bits, a whole default
     * written in digits, and decimal bounds.
     *
     * @return the document
     */
    public static SchemaDocument numbers() {
        return SchemaDocument.builder()
                .root(Schemas.object()
                        .property("max", Schemas.integer().maximum(Long.MAX_VALUE))
                        .property("beyond", Schemas.integer().minimum(new BigInteger("1180591620717411303424")))
                        .property("port", Schemas.integer().range(1, 65535).defaultValue(25565.0d))
                        .property("min", Schemas.number().minimum(0.5d))
                        .property("tiny", Schemas.number().maximum(0.000001d)))
                .build();
    }

    /**
     * The escaping of a text: a quote, a reverse solidus, a line break, a control character and a character
     * outside the basic plane. The isolated surrogate is covered by {@code JsonTextTest}: a golden file must
     * stay valid JSON, and a lone surrogate escape is not.
     *
     * @return the document
     */
    public static SchemaDocument escaping() {
        return SchemaDocument.builder()
                .root(Schemas.object()
                        .property("quotes", Schemas.string().description("a \"quoted\" text"))
                        .property("backslash", Schemas.string().description("a \\ backslash"))
                        .property("lines", Schemas.string().description("first\nsecond"))
                        .property("control", Schemas.string().description("a \u0001 control"))
                        .property("emoji", Schemas.string().description("an \ud83d\ude00 emoji")))
                .build();
    }

    /**
     * The two local formats, written as a pattern.
     *
     * @return the document
     */
    public static SchemaDocument localFormats() {
        return SchemaDocument.builder()
                .root(Schemas.object()
                        .property("when", Schemas.string().format(StringFormat.LOCAL_DATE_TIME))
                        .property("at", Schemas.string().format(StringFormat.LOCAL_TIME)))
                .build();
    }

    /**
     * One property per {@link StringFormat}: the six standard formats, written as a {@code format}, and the two
     * local ones, written as a {@code pattern} (research.md R7).
     *
     * <p>The case has no golden file: it serves the comparison of the verdicts with networknt (SC-002), where
     * each format must give the same verdict on the written schema.
     *
     * @return the document
     */
    public static SchemaDocument formats() {
        return SchemaDocument.builder()
                .root(Schemas.object()
                        .property("date", Schemas.string().format(StringFormat.DATE))
                        .property("time", Schemas.string().format(StringFormat.TIME))
                        .property("date-time", Schemas.string().format(StringFormat.DATE_TIME))
                        .property("uri", Schemas.string().format(StringFormat.URI))
                        .property("email", Schemas.string().format(StringFormat.EMAIL))
                        .property("uuid", Schemas.string().format(StringFormat.UUID))
                        .property("local-date-time", Schemas.string().format(StringFormat.LOCAL_DATE_TIME))
                        .property("local-time", Schemas.string().format(StringFormat.LOCAL_TIME)))
                .build();
    }

    /**
     * The neighbours of a reference: a description, an accepted {@code null}, the exclusion of {@code null}
     * for a non-{@code nullable} reference to a definition that accepts it, with and without a description, a
     * {@code nullable} reference that carries metadata, a reference followed by a default, examples and an
     * extension, and a root that is a reference (research.md R9; json-schema-output contract).
     *
     * @return the document
     */
    public static SchemaDocument refNeighbors() {
        return SchemaDocument.builder()
                .define(
                        "Root",
                        Schemas.object()
                                .property("described", Schemas.ref("Server").description("A server"))
                                .property("nullable", Schemas.ref("Server").nullable(true))
                                .property("exclusive", Schemas.ref("Tolerant"))
                                .property(
                                        "described-exclusive",
                                        Schemas.ref("Tolerant").description("Not null"))
                                .property(
                                        "described-nullable",
                                        Schemas.ref("Server").nullable(true).description("A nullable server"))
                                .property(
                                        "defaulted",
                                        Schemas.ref("Server")
                                                .defaultValue(new LinkedHashMap<>())
                                                .examples(Map.of("host", "example"))
                                                .extension("x-order", 1)))
                .define("Server", Schemas.object().property("host", Schemas.string()))
                .define(
                        "Tolerant",
                        Schemas.object().property("note", Schemas.string()).nullable(true))
                .root(Schemas.ref("Root"))
                .build();
    }

    /**
     * The named definitions: one used in three places, one used once and one never referenced (US4 scenarios 1
     * and 2, FR-015; json-schema-output contract "Definitions").
     *
     * @return the document
     */
    public static SchemaDocument definitionsNamed() {
        return SchemaDocument.builder()
                .define(
                        "Server",
                        Schemas.object()
                                .property("host", Schemas.string().minLength(1))
                                .property("port", Schemas.integer().range(1, 65535)))
                .define("Lone", Schemas.string().pattern("^[a-z]+$"))
                .define("Unused", Schemas.integer().minimum(0))
                .root(Schemas.object()
                        .property("primary", Schemas.ref("Server"))
                        .property("secondary", Schemas.ref("Server"))
                        .property("backup", Schemas.ref("Server"))
                        .property("note", Schemas.ref("Lone")))
                .build();
    }

    /**
     * The extraction of the anonymous instances met at least twice: one under {@code servers.items} and
     * {@code backups.items}, one whose name collides with the explicit definition {@code servers.items}, one
     * under a key that is not a legal name, two equal but distinct instances that stay inline, one whose
     * first occurrence is inside a named definition, and a use of that definition from the root, so that the
     * data sets reach the extracted definition nested in it (US4 scenarios 1 and 3; FR-015; R9).
     *
     * @return the document
     */
    public static SchemaDocument definitionsExtracted() {
        final Schema host = Schemas.string().build();
        final Schema label = Schemas.string().build();
        final Schema tags = Schemas.string().minLength(1).build();
        return SchemaDocument.builder()
                .define("servers.items", Schemas.string())
                .define(
                        "Server",
                        Schemas.object().property("host", Schemas.string()).property("tags", tags))
                .define("Alias", Schemas.object().property("tags", tags))
                .root(Schemas.object()
                        .property("servers", Schemas.list(host))
                        .property("backups", Schemas.list(host))
                        .property("my key", label)
                        .property("labels", Schemas.list(label))
                        .property("subtitle", Schemas.string().minLength(1))
                        .property("title", Schemas.string().minLength(1))
                        .property("delegate", Schemas.ref("Server")))
                .build();
    }

    /**
     * The scope of the extraction: a {@code StringSchema} and an {@code EnumSchema} each used twice are
     * extracted, a {@code RefSchema} used twice never is and stays a reference to its definition (R9).
     *
     * @return the document
     */
    public static SchemaDocument extractionScope() {
        final Schema text = Schemas.string().minLength(2).build();
        final Schema level = Schemas.enumOf("low", "high").build();
        final Schema reference = Schemas.ref("Server").build();
        return SchemaDocument.builder()
                .define("Server", Schemas.object().property("host", Schemas.string()))
                .root(Schemas.object()
                        .property("first", text)
                        .property("second", text)
                        .property("level-a", level)
                        .property("level-b", level)
                        .property("one", reference)
                        .property("two", reference))
                .build();
    }

    /**
     * A recursive shape: a node whose children are nodes of the same definition, referenced at the root (US4
     * scenario 4, FR-028).
     *
     * @return the document
     */
    public static SchemaDocument recursive() {
        return SchemaDocument.builder()
                .define(
                        "Node",
                        Schemas.object()
                                .property("name", Schemas.string())
                                .property("children", Schemas.list(Schemas.ref("Node"))))
                .root(Schemas.ref("Node"))
                .build();
    }
}
