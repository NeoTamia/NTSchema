package re.neotamia.schema.kotlin

import re.neotamia.schema.SchemaDocument
import re.neotamia.schema.validate.ValidationOptions
import re.neotamia.schema.validate.ValidationReport
import re.neotamia.schema.validate.Validator
import re.neotamia.schema.write.Dialect
import re.neotamia.schema.write.SchemaWriter

/**
 * Writes the document as indented JSON text: two spaces, LF line endings, a final line break.
 *
 * @param dialect the dialect, draft-07 by default
 * @return the text
 */
public fun SchemaDocument.toJson(dialect: Dialect = Dialect.DRAFT_07): String = SchemaWriter.of(dialect).toJson(this)

/**
 * Writes the document as a generic tree: unmodifiable maps in the order of the contract, lists, strings,
 * booleans, whole numbers as `Long` or `BigInteger`, decimals as `BigDecimal`.
 *
 * @param dialect the dialect, draft-07 by default
 * @return the tree, deeply unmodifiable
 */
public fun SchemaDocument.toTree(dialect: Dialect = Dialect.DRAFT_07): Map<String, Any?> = SchemaWriter.of(dialect).toTree(this)

/**
 * Validates a generic value against the document.
 *
 * @param data the value, `null` included
 * @param options the severities, the defaults of the core by default
 * @return the report of the anomalies, complete and never thrown
 */
public fun SchemaDocument.validate(data: Any?, options: ValidationOptions = ValidationOptions.defaults()): ValidationReport =
    Validator.of(this, options).validate(data)

/**
 * Builds the options of the validation.
 *
 * ```kotlin
 * val options = validationOptions { severity(Category.UNKNOWN_KEY, Severity.WARNING) }
 * ```
 *
 * @param block the builder of the core
 * @return the options
 */
public fun validationOptions(block: ValidationOptions.Builder.() -> Unit): ValidationOptions {
    val builder = ValidationOptions.builder()
    builder.block()
    return builder.build()
}
