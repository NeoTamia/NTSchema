/**
 * The writing of a schema model as JSON Schema.
 *
 * <p>
 * A {@link re.neotamia.schema.write.SchemaWriter} produces either indented JSON text, ready to be written to a file, or a generic tree of dictionaries, lists
 * and scalars. Both come from the same traversal, so they never diverge, and the same model always gives the same text byte for byte (FR-014). The dialect is
 * chosen when the writer is created ({@link re.neotamia.schema.write.Dialect}), draft-07 by default, and it changes the written keywords only.
 *
 * <p>
 * The mapping is the one of {@code specs/001-schema-model-validation/contracts/json-schema-output.md}.
 */
package re.neotamia.schema.write;
