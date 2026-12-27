package re.neotamia.schema.write;

import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.internal.DialectCheck;
import re.neotamia.schema.internal.JsonText;
import re.neotamia.schema.internal.TreeWriter;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;

/**
 * Writes a schema model as JSON Schema, in the chosen dialect.
 *
 * <p>
 * The same model always gives the same text byte for byte: the keyword order is fixed, the properties follow the model, and the numbers are written according
 * to their value. The text and the tree come from the same traversal, so {@code toJson} is exactly the tree written by the JSON text writer (FR-012).
 */
public final class SchemaWriter {

    private final Dialect dialect;

    private SchemaWriter(Dialect dialect) {
        this.dialect = dialect;
    }

    /**
     * A writer of draft-07, the default dialect.
     *
     * @return a writer
     */
    public static SchemaWriter draft07() {
        return new SchemaWriter(Dialect.DRAFT_07);
    }

    /**
     * A writer of the given dialect.
     *
     * @param dialect the dialect, never {@code null}
     * @return a writer
     */
    public static SchemaWriter of(Dialect dialect) {
        return new SchemaWriter(Objects.requireNonNull(dialect, "The dialect must not be null."));
    }

    /**
     * The dialect this writer writes.
     *
     * @return the dialect
     */
    public Dialect dialect() {
        return dialect;
    }

    /**
     * Writes a document as indented JSON text: two spaces, LF line endings, a final line break.
     *
     * @param document the document, never {@code null}
     * @return the text
     * @throws DialectException if the document holds a construct the dialect of this writer cannot express
     */
    public String toJson(SchemaDocument document) {
        return JsonText.write(toTree(document));
    }

    /**
     * Writes a document as indented JSON text into an {@link Appendable}.
     *
     * @param document the document, never {@code null}
     * @param out the destination, never {@code null}
     * @throws IOException if the destination fails
     * @throws DialectException if the document holds a construct the dialect of this writer cannot express; nothing is appended then
     */
    public void writeJson(SchemaDocument document, Appendable out) throws IOException {
        Objects.requireNonNull(out, "The destination must not be null.");
        JsonText.write(toTree(document), out);
    }

    /**
     * Writes a document as a generic tree: unmodifiable maps in the order of the contract, lists, strings, booleans, {@link Long}, {@link java.math.BigInteger}
     * and {@link java.math.BigDecimal}.
     *
     * @param document the document, never {@code null}
     * @return the tree, deeply unmodifiable
     * @throws DialectException if the document holds a construct the dialect of this writer cannot express
     */
    public Map<String, Object> toTree(SchemaDocument document) {
        Objects.requireNonNull(document, "The document must not be null.");
        DialectCheck.check(document, dialect);
        return TreeWriter.write(document, dialect);
    }
}
