/**
 * The schema model: an immutable description of the shape of a tree-shaped value.
 *
 * <p>A shape is described with a builder, for example {@code Schemas.object().property("port",
 * Schemas.integer().range(1, 65535))}, and frozen by its {@code build()}. Every built object is immutable and
 * thread-safe; the builders are not.
 *
 * <p>A {@code SchemaDocument} groups a root shape and named definitions that the shapes refer to by their
 * name. Its construction refuses an inconsistent model, such as a reference to a missing definition, a
 * name defined twice, or a cycle of references without a container around it.
 *
 * <p>A default value is only held as it was given for now: comparing it with its shape comes with the
 * validator.
 *
 * <p>Two packages consume the model:
 *
 * <ul>
 *   <li>{@code re.neotamia.schema.write} writes a document as JSON Schema text, or as a generic tree, in the
 *       chosen dialect;
 *   <li>{@code re.neotamia.schema.validate} validates a generic value against a document and reports every
 *       anomaly with its path, its category, its severity, the expected and the found value.
 * </ul>
 *
 * <p>The {@code re.neotamia.schema.internal} package is not an API: its content may change at any time.
 */
package re.neotamia.schema;
