/**
 * The validation of a generic value against a schema model, and the report of the anomalies.
 *
 * <p>A {@link re.neotamia.schema.validate.Validator} is prepared once from a
 * {@code re.neotamia.schema.SchemaDocument} and reused, including from several threads. It returns a
 * {@link re.neotamia.schema.validate.ValidationReport}: every anomaly carries its
 * {@link re.neotamia.schema.validate.Path}, its {@link re.neotamia.schema.validate.Category}, its
 * {@link re.neotamia.schema.validate.Severity}, the expected value, the found value and a readable message.
 * A value never makes the validation throw: a non-conforming value, a cyclic value and a value nested over
 * a hundred thousand levels all produce a report.
 *
 * <p>The format of the report is a contract shared with the integrators, documented in
 * {@code specs/001-schema-model-validation/contracts/report-format.md}.
 */
package re.neotamia.schema.validate;
