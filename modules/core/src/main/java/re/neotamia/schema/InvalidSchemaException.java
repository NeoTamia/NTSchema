package re.neotamia.schema;

/**
 * Thrown when a schema model is inconsistent, at the {@code build()} of a shape or of a document.
 *
 * <p>It is an {@link IllegalArgumentException} so that a caller may treat it as a programming error. The
 * location says where the inconsistency is, in the model: the keyword for a shape
 * ({@code pattern}, {@code minimum}, {@code defaultValue}), or the path of the shape for a document
 * ({@code definitions.Server.properties.port}, {@code properties.servers.items}).
 */
public final class InvalidSchemaException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /** The location of the inconsistency in the model. */
    private final String location;

    /**
     * Creates the exception.
     *
     * @param location the location of the inconsistency in the model, for example
     *     {@code definitions.Server.properties.port}
     * @param message the reason, in English
     */
    public InvalidSchemaException(String location, String message) {
        super(location + ": " + message);
        this.location = location;
    }

    /**
     * The location of the inconsistency in the model.
     *
     * @return the location, for example {@code definitions.Server.properties.port}
     */
    public String location() {
        return location;
    }
}
