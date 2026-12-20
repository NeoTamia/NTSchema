package re.neotamia.schema.write;

/**
 * The dialect of the written JSON Schema.
 *
 * <p>
 * The dialect changes the written keywords only — the declaration, the keyword of the definitions, the reference, the form of a tuple and the deprecation —
 * never the constraints expressed (FR-011). draft-07 is the default, because the JSON service built into VS Code does not handle 2020-12 properly.
 */
public enum Dialect {

    /**
     * JSON Schema draft-07, declared {@code http://json-schema.org/draft-07/schema#}.
     */
    DRAFT_07("http://json-schema.org/draft-07/schema#"),

    /**
     * JSON Schema 2020-12, declared {@code https://json-schema.org/draft/2020-12/schema}.
     */
    DRAFT_2020_12("https://json-schema.org/draft/2020-12/schema");

    private final String metaSchemaUri;

    Dialect(String metaSchemaUri) {
        this.metaSchemaUri = metaSchemaUri;
    }

    /**
     * The dialect used when the caller does not choose one.
     *
     * @return {@link #DRAFT_07}
     */
    public static Dialect defaultDialect() {
        return DRAFT_07;
    }

    /**
     * The URI of the meta-schema of the dialect, written as {@code $schema}.
     *
     * @return the URI
     */
    public String metaSchemaUri() {
        return metaSchemaUri;
    }
}
