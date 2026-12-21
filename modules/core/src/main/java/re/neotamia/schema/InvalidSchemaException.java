package re.neotamia.schema;

import java.io.Serial;

/**
 * Thrown when a schema model is inconsistent, at the {@code build()} of a shape or of a document.
 *
 * <p>
 * It is an {@link IllegalArgumentException} so that a caller may treat it as a programming error. The location says where the inconsistency is, in the model:
 * the keywords of the shape, prefixed by the path of the shape when it sits inside another one, for example {@code definitions.Server.properties.port.minimum}
 * or {@code properties.servers.items.minLength}.
 */
public final class InvalidSchemaException extends IllegalArgumentException {

    @Serial private static final long serialVersionUID = 1L;

    /**
     * The location of the inconsistency in the model.
     */
    private final String location;

    /**
     * The reason alone, without the location that prefixes the message.
     */
    private final String reason;

    /**
     * Creates the exception.
     *
     * @param location the location of the inconsistency in the model, for example {@code definitions.Server.properties.port}
     * @param message the reason, in English
     */
    public InvalidSchemaException(String location, String message) {
        super(location + ": " + message);
        this.location = location;
        this.reason = message;
    }

    /**
     * The location of the inconsistency in the model.
     *
     * @return the location, for example {@code definitions.Server.properties.port}
     */
    public String location() {
        return location;
    }

    /**
     * The reason alone, without the location.
     *
     * @return the reason, for example {@code the interval is empty}
     */
    String reason() {
        return reason;
    }
}
