package re.neotamia.schema.kotlin

import re.neotamia.schema.EnumSchema
import re.neotamia.schema.InvalidSchemaException
import re.neotamia.schema.NumberSchema
import re.neotamia.schema.ObjectSchema
import re.neotamia.schema.SchemaDocument
import re.neotamia.schema.Schemas
import re.neotamia.schema.StringFormat
import re.neotamia.schema.StringSchema
import re.neotamia.schema.validate.Category
import re.neotamia.schema.validate.Severity
import re.neotamia.schema.validate.ValidationOptions
import re.neotamia.schema.validate.Validator
import re.neotamia.schema.write.SchemaWriter
import java.io.DataInputStream
import java.math.BigDecimal
import java.math.BigInteger
import java.util.Optional
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * User Story 5: the metadata, the accepted null value, the additional properties of an object and the
 * helpers of writing and validation of the DSL.
 *
 * Each case checks the shape the DSL built against the shape of the Java API: the DSL adds no behaviour,
 * it only calls the builders of the core.
 */
class DslMetadataTest {
    @Test
    fun marksThePresenceOfADefaultOnlyWhenItIsAssigned() {
        val explicit = schema { string { default = null } }
        assertTrue(explicit.metadata().hasDefault(), "assigning `null` marks a default")
        assertEquals(null, explicit.metadata().defaultValue())

        val absent = schema { string() }
        assertFalse(absent.metadata().hasDefault(), "without an assignment there is no default")
    }

    /**
     * `default = null` declares a `null` default, so `noDefault()` is the way to withdraw one; a later
     * assignment declares a default again.
     */
    @Test
    fun withdrawsADefaultWithNoDefault() {
        var cleared: Any? = "not read"
        val withdrawn = schema {
            string {
                default = "a"
                noDefault()
                cleared = default
            }
        }
        assertFalse(withdrawn.metadata().hasDefault(), "`noDefault()` withdraws the default")
        assertEquals(null, cleared, "the scope reads no default once it is withdrawn")
        assertEquals(Schemas.string().build(), withdrawn)

        val nullWithdrawn = schema {
            string {
                nullable = true
                default = null
                noDefault()
            }
        }
        assertFalse(nullWithdrawn.metadata().hasDefault(), "a `null` default is withdrawn too")

        val declaredAgain = schema {
            string {
                default = "a"
                noDefault()
                default = "b"
            }
        }
        assertTrue(declaredAgain.metadata().hasDefault(), "a later assignment declares a default again")
        assertEquals("b", declaredAgain.metadata().defaultValue())
    }

    @Test
    fun readsTheDeprecationMessage() {
        val message = schema { string { deprecated = "Use x." } }
        assertEquals(Optional.of("Use x."), message.metadata().deprecationMessage())

        val default = schema { string { deprecated = "" } }
        assertTrue(default.metadata().deprecated(), "an empty message marks the deprecation")
        assertEquals(Optional.of("Deprecated."), default.metadata().deprecationMessage())

        assertFalse(schema { string() }.metadata().deprecated(), "no message, no deprecation")
    }

    @Test
    fun acceptsNullWhenNullableIsSet() {
        assertTrue(schema { string { nullable = true } }.nullable())
        assertFalse(schema { string() }.nullable())
        assertFalse(schema { integer { nullable = false } }.nullable())
    }

    /**
     * The scopes, [ShapeFactory] included, carry the `@SchemaDsl` marker, so a block never writes a property
     * of the block that contains it. The shadowing is a compilation rule and cannot be asserted here:
     * `obj { property("a", schema { nullable = true; string() }) }` does not compile, the compiler answering
     * that `var nullable` cannot be called with an implicit receiver. What is asserted is the way the metadata
     * of an inner shape is written in the trailing block of its factory, and that it stays on that shape.
     */
    @Test
    fun writesTheMetadataOfAnInnerShapeOnThatShapeOnly() {
        val outer = assertIs<ObjectSchema>(schema { obj { property("a", string { nullable = true }) } })

        assertFalse(outer.nullable(), "the object keeps its own accepted null value")
        assertTrue(assertIs<StringSchema>(outer.properties()["a"]).nullable(), "the property accepts null")
    }

    /**
     * The guard of the scoping the test above cannot assert: the compiler only hides the members of an outer
     * scope from a receiver whose class carries a marker, so each scope of the contract must carry
     * [SchemaDsl], and [SchemaDsl] must itself be a marker. The compile-time rule, that a block does not see
     * the members of an outer scope, is then guaranteed by `@DslMarker`, which the compiler enforces; this test
     * only guards the annotations it relies on.
     *
     * `@DslMarker` has a binary retention: it is written in the class file of [SchemaDsl] as an invisible
     * annotation, which reflection cannot read, so the test reads the class file itself.
     */
    @Test
    fun marksEveryScopeOfTheDsl() {
        for (scope in listOf(ShapeFactory::class, MetaScope::class, ObjectScope::class, DocumentScope::class)) {
            assertTrue(scope.java.isAnnotationPresent(SchemaDsl::class.java), "${scope.simpleName} carries @SchemaDsl")
        }
        assertTrue(
            "Lkotlin/DslMarker;" in invisibleAnnotationsOf(SchemaDsl::class.java),
            "SchemaDsl is itself annotated with @DslMarker"
        )
    }

    /**
     * Reads the descriptors of the annotations a class file records in its `RuntimeInvisibleAnnotations`
     * attribute (JVMS 4.7.17), the ones of a binary retention.
     */
    private fun invisibleAnnotationsOf(type: Class<*>): List<String> {
        val bytes = requireNotNull(type.getResourceAsStream("${type.simpleName}.class")) { "the class file of $type" }
        DataInputStream(bytes.buffered()).use { input ->
            input.skipBytes(8) // magic, minor and major versions
            val utf8 = arrayOfNulls<String>(input.readUnsignedShort())
            var index = 1
            while (index < utf8.size) {
                when (val tag = input.readUnsignedByte()) {
                    1 -> {
                        utf8[index] = input.readUTF()
                    }
                    7, 8, 16, 19, 20 -> {
                        input.skipBytes(2)
                    }
                    15 -> {
                        input.skipBytes(3)
                    }
                    3, 4, 9, 10, 11, 12, 17, 18 -> {
                        input.skipBytes(4)
                    }
                    5, 6 -> {
                        input.skipBytes(8)
                        index++ // a long or a double takes two entries
                    }
                    else -> {
                        error("unknown constant pool tag $tag")
                    }
                }
                index++
            }
            input.skipBytes(6) // access flags, this class, super class
            input.skipBytes(2 * input.readUnsignedShort()) // interfaces
            repeat(2) {
                // fields, then methods
                repeat(input.readUnsignedShort()) {
                    input.skipBytes(6) // access flags, name, descriptor
                    skipAttributes(input)
                }
            }
            val annotations = mutableListOf<String>()
            repeat(input.readUnsignedShort()) {
                val name = utf8[input.readUnsignedShort()]
                val length = input.readInt()
                if (name == "RuntimeInvisibleAnnotations") {
                    repeat(input.readUnsignedShort()) {
                        annotations += requireNotNull(utf8[input.readUnsignedShort()])
                        repeat(input.readUnsignedShort()) {
                            input.skipBytes(2) // element name
                            skipElementValue(input)
                        }
                    }
                } else {
                    input.skipBytes(length)
                }
            }
            return annotations
        }
    }

    private fun skipAttributes(input: DataInputStream) {
        repeat(input.readUnsignedShort()) {
            input.skipBytes(2)
            input.skipBytes(input.readInt())
        }
    }

    /** Skips an `element_value` of an annotation (JVMS 4.7.16.1). */
    private fun skipElementValue(input: DataInputStream) {
        when (val tag = input.readUnsignedByte().toChar()) {
            'e' -> {
                input.skipBytes(4)
            }
            '@' -> {
                input.skipBytes(2)
                repeat(input.readUnsignedShort()) {
                    input.skipBytes(2)
                    skipElementValue(input)
                }
            }
            '[' -> {
                repeat(input.readUnsignedShort()) { skipElementValue(input) }
            }
            else -> {
                check(tag in "BCDFIJSZsc") { "unknown element value tag $tag" }.also { input.skipBytes(2) }
            }
        }
    }

    @Test
    fun copiesTheExtensionsInAdditionOrder() {
        val extensions = schema {
            string {
                extension("x-vendor", 1)
                extension("x-other", "two")
            }
        }.metadata().extensions()

        assertEquals(listOf("x-vendor", "x-other"), extensions.keys.toList(), "in addition order")
        assertEquals(1, extensions["x-vendor"])
        assertEquals("two", extensions["x-other"])
    }

    /**
     * The scope only records what the block wrote: nothing is declared before the assignment, and an
     * assignment is kept as it was written. The record is applied to the builder when the shape is completed.
     */
    @Test
    fun recordsOnlyWhatTheBlockWrote() {
        val scope = MetaScope()

        assertEquals(null, scope.title, "no title before an assignment")
        assertEquals(null, scope.description, "no description before an assignment")
        assertEquals(null, scope.markdownDescription, "no markdown description before an assignment")
        assertEquals(null, scope.default, "no default before an assignment")
        assertEquals(emptyList(), scope.examples, "no example before an assignment")
        assertEquals(null, scope.deprecated, "no deprecation before an assignment")
        assertFalse(scope.nullable, "a shape refuses null until it is told to accept it")

        scope.title = "A title"
        scope.description = "A description"
        scope.markdownDescription = "A **formatted** description"
        scope.default = 1
        scope.examples = listOf(1, 2)
        scope.deprecated = "Use x."
        scope.nullable = true

        assertEquals("A title", scope.title)
        assertEquals("A description", scope.description)
        assertEquals("A **formatted** description", scope.markdownDescription)
        assertEquals(1, scope.default)
        assertEquals(listOf(1, 2), scope.examples)
        assertEquals("Use x.", scope.deprecated)
        assertTrue(scope.nullable)
    }

    @Test
    fun buildsTheAdditionalPropertiesOfAnObject() {
        val closed = assertIs<ObjectSchema>(schema { obj { property("a", string()) } })
        assertIs<ObjectSchema.Additional.Closed>(closed.additional(), "closed by default")

        val open = assertIs<ObjectSchema>(
            schema {
                obj {
                    property("a", string())
                    open()
                }
            }
        )
        assertIs<ObjectSchema.Additional.Open>(open.additional())

        val closedAgain = assertIs<ObjectSchema>(
            schema {
                obj {
                    property("a", string())
                    open()
                    closed()
                }
            }
        )
        assertIs<ObjectSchema.Additional.Closed>(closedAgain.additional(), "`closed()` takes the object back")

        val typed = assertIs<ObjectSchema>(
            schema {
                obj {
                    property("a", string())
                    additional(integer())
                }
            }
        )
        val additional = assertIs<ObjectSchema.Additional.Typed>(typed.additional())
        assertEquals(Schemas.integer().build(), additional.schema())

        val withExtras = assertIs<ObjectSchema>(
            schema {
                obj {
                    property("a", string())
                    allowExtra("b", "c")
                }
            }
        )
        assertEquals(listOf("b", "c"), withExtras.extraNames().toList())
        assertIs<ObjectSchema.Additional.Closed>(withExtras.additional(), "extra names keep it closed")
    }

    @Test
    fun validatesWithTheOptionsOfTheDsl() {
        val document = schemaDocument {
            root(obj { property("a", string()) })
        }
        val options = validationOptions { severity(Category.UNKNOWN_KEY, Severity.WARNING) }

        assertEquals(
            Validator.of(document, options).validate(mapOf("b" to 1)).format(),
            document.validate(mapOf("b" to 1), options).format()
        )
        assertTrue(
            document.validate(mapOf("b" to 1), options).isSuccess,
            "an unknown key downgraded to a warning is a success"
        )
    }

    /**
     * The formats are annotations when the options of the DSL turn them off: a `date` of the model is then a
     * hint for the reader, and the local formats of the core stay checked, being written as a pattern.
     */
    @Test
    fun turnsTheFormatsOffWithTheOptionsOfTheDsl() {
        val document = schemaDocument {
            root(
                obj {
                    property("date", string(format = StringFormat.DATE))
                    property("when", string(format = StringFormat.LOCAL_DATE_TIME))
                }
            )
        }
        val annotations = validationOptions { checkFormats(false) }

        assertFalse(annotations.checksFormats(), "the option the DSL writes reaches the core")
        assertTrue(
            document.validate(mapOf("date" to "not a date"), annotations).isSuccess,
            "an invalid date is left to the reader"
        )
        assertFalse(
            document.validate(mapOf("when" to "not a date-time"), annotations).isSuccess,
            "the local format is written as a pattern and stays checked"
        )
        assertFalse(
            document.validate(mapOf("date" to "not a date")).isSuccess,
            "the defaults of the core check the formats"
        )
    }

    /**
     * The options are optional: without them the validation runs with the defaults of the core, which refuse
     * an unknown key.
     */
    @Test
    fun validatesWithTheDefaultsOfTheCore() {
        val document = schemaDocument { root(obj { property("a", string()) }) }
        val data = mapOf("b" to 1)

        assertEquals(Validator.of(document).validate(data).format(), document.validate(data).format())
        assertEquals(
            Validator.of(document, ValidationOptions.defaults()).validate(data).format(),
            document.validate(data).format()
        )
        assertFalse(document.validate(data).isSuccess, "an unknown key is refused by default")
    }

    @Test
    fun writesTheTreeOfTheJavaApi() {
        val document = schemaDocument {
            define("Server", obj { property("host", string()) })
            root(obj { property("servers", list(ref("Server"))) })
        }

        assertEquals(SchemaWriter.draft07().toTree(document), document.toTree())
    }

    @Test
    fun buildsASingleShape() {
        assertEquals(Schemas.string().minLength(1).build(), schema { string(minLength = 1) })
        assertEquals(Schemas.list(Schemas.string()).build(), schema { list(string()) })
    }

    @Test
    fun writesTheIdentifierOfTheDocument() {
        val withId = schemaDocument {
            id = "https://example.com/x.json"
            root(obj {})
        }
        assertEquals("https://example.com/x.json", withId.id().orElse(null))
        assertTrue(withId.toJson().contains("\"${'$'}id\": \"https://example.com/x.json\""), withId.toJson())

        val withoutId = schemaDocument { root(obj {}) }
        assertEquals(Optional.empty<String>(), withoutId.id())
        assertFalse(withoutId.toJson().contains("\"${'$'}id\""), "no `\$id` without an identifier")
    }

    /**
     * The scope records the identifier like [MetaScope] records the metadata, and hands the last value to the
     * core when the document is built: a later `null` drops an identifier assigned before it, so the document
     * is the one the getter describes.
     */
    @Test
    fun writesTheLastIdentifierAssignedInTheBlock() {
        var recorded: String? = null
        var cleared: String? = "not read"
        val document = schemaDocument {
            id = "https://example.com/dropped.json"
            recorded = id
            id = null
            cleared = id
            root(obj {})
        }

        assertEquals("https://example.com/dropped.json", recorded, "the scope records the identifier")
        assertEquals(null, cleared, "a later `null` clears it")
        assertEquals(Optional.empty<String>(), document.id(), "the document follows the scope")
        assertFalse(document.toJson().contains("\"${'$'}id\""), "no `\$id` once the identifier is cleared")
    }

    /**
     * Every factory calls exactly one builder of the core, handed the constraints the block named and the
     * ones it left out: both give the shape the Java API builds with the same call.
     */
    @Test
    fun buildsEveryFactoryLikeTheJavaApi() {
        assertEquals(Schemas.string().build(), schema { string() })
        assertEquals(
            Schemas
                .string()
                .minLength(1)
                .maxLength(4)
                .pattern("^[a-z]+$")
                .format(StringFormat.EMAIL)
                .build(),
            schema { string(minLength = 1, maxLength = 4, pattern = "^[a-z]+$", format = StringFormat.EMAIL) }
        )

        assertEquals(Schemas.integer().build(), schema { integer() })
        assertEquals(
            Schemas
                .integer()
                .minimum(1)
                .maximum(9)
                .exclusiveMinimum(0)
                .exclusiveMaximum(10)
                .multipleOf(2)
                .build(),
            schema { integer(min = 1, max = 9, exclusiveMin = 0, exclusiveMax = 10, multipleOf = 2) }
        )

        val beyond = BigInteger("1180591620717411303424")
        val above = beyond.add(BigInteger.TEN)
        assertEquals(Schemas.integer().build(), schema { bigInteger() })
        assertEquals(
            Schemas
                .integer()
                .minimum(beyond)
                .maximum(above)
                .exclusiveMinimum(beyond.subtract(BigInteger.ONE))
                .exclusiveMaximum(above.add(BigInteger.ONE))
                .multipleOf(BigInteger.TWO)
                .build(),
            schema {
                bigInteger(
                    min = beyond,
                    max = above,
                    exclusiveMin = beyond.subtract(BigInteger.ONE),
                    exclusiveMax = above.add(BigInteger.ONE),
                    multipleOf = BigInteger.TWO
                )
            }
        )

        assertEquals(Schemas.number().build(), schema { number() })
        assertEquals(
            Schemas
                .number()
                .minimum(BigDecimal("0.5"))
                .maximum(BigDecimal("1.5"))
                .exclusiveMinimum(BigDecimal("0.25"))
                .exclusiveMaximum(BigDecimal("1.75"))
                .multipleOf(BigDecimal("0.5"))
                .build(),
            schema {
                number(
                    min = BigDecimal("0.5"),
                    max = BigDecimal("1.5"),
                    exclusiveMin = BigDecimal("0.25"),
                    exclusiveMax = BigDecimal("1.75"),
                    multipleOf = BigDecimal("0.5")
                )
            }
        )

        assertEquals(Schemas.list(Schemas.string()).build(), schema { list(string()) })
        assertEquals(
            Schemas
                .list(Schemas.string())
                .minItems(1)
                .maxItems(3)
                .build(),
            schema { list(string(), minItems = 1, maxItems = 3) }
        )

        assertEquals(Schemas.set(Schemas.string()).build(), schema { set(string()) })
        assertEquals(
            Schemas
                .set(Schemas.string())
                .minItems(1)
                .maxItems(3)
                .build(),
            schema { set(string(), minItems = 1, maxItems = 3) }
        )

        assertEquals(Schemas.map(Schemas.integer()).build(), schema { map(integer()) })
        assertEquals(
            Schemas
                .map(Schemas.integer())
                .minEntries(1)
                .maxEntries(2)
                .build(),
            schema { map(integer(), minEntries = 1, maxEntries = 2) }
        )

        assertEquals(Schemas.bool().build(), schema { bool() })
        assertEquals(Schemas.nul().build(), schema { nul() })
        assertEquals(Schemas.enumOf("a", "b").build(), schema { enumOf("a", "b") })
        assertEquals(
            Schemas.tuple(Schemas.string().build(), Schemas.integer().build()).build(),
            schema { tuple(string(), integer()) }
        )
        assertEquals(Schemas.any().build(), schema { any() })
        assertEquals(Schemas.ref("Server").build(), schema { ref("Server") })
        assertEquals(
            Schemas.`object`().property("a", Schemas.string()).build(),
            schema { obj { property("a", string()) } }
        )
    }

    /**
     * A bound of `number` is any exact number: the integral types are handed to the core as their exact
     * decimal, a `Double` or a `Float` to the `double` setter of the core, the `Float` widened first.
     */
    @Test
    fun buildsADecimalShapeFromAnyNumber() {
        assertEquals(
            Schemas
                .number()
                .minimum(0.5)
                .maximum(1.5)
                .exclusiveMinimum(0.25)
                .exclusiveMaximum(1.75)
                .multipleOf(0.5)
                .build(),
            schema { number(min = 0.5, max = 1.5, exclusiveMin = 0.25, exclusiveMax = 1.75, multipleOf = 0.5) }
        )
        assertEquals(
            Schemas
                .number()
                .minimum(BigDecimal.ONE)
                .maximum(BigDecimal.valueOf(9))
                .exclusiveMinimum(BigDecimal.ZERO)
                .exclusiveMaximum(BigDecimal("1180591620717411303424"))
                .multipleOf(BigDecimal.ONE)
                .build(),
            schema {
                number(
                    min = 1,
                    max = 9L,
                    exclusiveMin = 0.toShort(),
                    exclusiveMax = BigInteger("1180591620717411303424"),
                    multipleOf = 1.toByte()
                )
            }
        )
        assertEquals(Schemas.number().maximum(0.3f.toDouble()).build(), schema { number(max = 0.3f) })
        assertEquals(
            BigDecimal("0.30000001192092896"),
            assertIs<NumberSchema>(schema { number(max = 0.3f) }).maximum().orElseThrow(),
            "a Float is widened to its double value"
        )
    }

    /** A `Double` that is not finite is refused by the core itself, with its message; another type by the DSL. */
    @Test
    fun refusesANumberTheCoreCannotKeep() {
        for (value in listOf(Double.NaN, Double.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            val java = assertFailsWith<InvalidSchemaException> { Schemas.number().minimum(value.toDouble()).build() }
            val dsl = assertFailsWith<InvalidSchemaException> { schema { number(min = value) } }
            assertEquals(java.message, dsl.message, "$value is refused like the Java API refuses it")
        }

        val unsupported = assertFailsWith<IllegalArgumentException> { schema { number(multipleOf = AtomicInteger(2)) } }
        assertEquals(
            "multipleOf: a java.util.concurrent.atomic.AtomicInteger is not a supported number; " +
                "pass a BigDecimal, a BigInteger, a Long, an Int, a Short, a Byte, a Double or a Float",
            unsupported.message
        )
    }

    /**
     * A collection is the list of the values, like for `Schemas.enumOf(Collection)`, and not one value: the
     * overload taking it is picked over the `vararg` one, which would refuse the list as a non-scalar.
     */
    @Test
    fun buildsAnEnumerationFromACollection() {
        val values = listOf("easy", "hard")

        assertEquals(Schemas.enumOf(values).build(), schema { enumOf(values) })
        assertEquals(Schemas.enumOf("easy", "hard").build(), schema { enumOf(setOf("easy", "hard")) })

        val titled = assertIs<EnumSchema>(schema { enumOf(values) { title = "Difficulty" } })
        assertEquals(listOf("easy", "hard"), titled.values().toList())
        assertEquals(Optional.of("Difficulty"), titled.metadata().title())
    }

    /**
     * An iterable that is not a collection, and a sequence, are the list of the values too; an array is spread
     * into the `vararg` overload.
     */
    @Test
    fun buildsAnEnumerationFromAnIterableASequenceOrASpreadArray() {
        val expected = Schemas.enumOf("easy", "hard").build()
        val iterable = Iterable { listOf("easy", "hard").iterator() }
        val array = arrayOf("easy", "hard")

        assertEquals(expected, schema { enumOf(iterable) })
        assertEquals(expected, schema { enumOf(sequenceOf("easy", "hard")) })
        assertEquals(expected, schema { enumOf(*array) })

        val titled = assertIs<EnumSchema>(schema { enumOf(sequenceOf("easy", "hard")) { title = "Difficulty" } })
        assertEquals(Optional.of("Difficulty"), titled.metadata().title())
    }

    @Test
    fun buildsADocumentWithoutDefinitions() {
        val document: SchemaDocument = schemaDocument { root(obj { property("a", string()) }) }

        assertTrue(document.definitions().isEmpty())
        assertEquals(SchemaDocument.of(Schemas.`object`().property("a", Schemas.string()).build()), document)
    }
}
