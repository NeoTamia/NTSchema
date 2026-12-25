package re.neotamia.schema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.SequencedSet;

/**
 * An object shape: the expected value is a map with text keys, whose properties are declared.
 *
 * <p>
 * An object is <strong>closed</strong> by default: an undeclared key is refused. It is the common case of a configuration, and {@code $schema} or another
 * editor key is allowed with {@link Builder#allowExtra(String...)}. {@link Builder#open()} and {@link Builder#additional(Schema)} make it open or typed
 * instead. An object never has a mandatory property: the absence of a key is not a notion of the model.
 */
public final class ObjectSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final SequencedMap<String, Schema> properties;
    private final Additional additional;
    private final SequencedSet<String> extraNames;

    private ObjectSchema(Builder builder) {
        this.metadata = builder.buildMetadata();
        this.nullable = builder.isNullable();
        this.properties = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(builder.properties));
        this.additional = builder.additional;
        this.extraNames = Collections.unmodifiableSequencedSet(new LinkedHashSet<>(builder.extraNames));
    }

    @Override
    public Metadata metadata() {
        return metadata;
    }

    @Override
    public boolean nullable() {
        return nullable;
    }

    /**
     * The declared properties, in the order of the calls to {@link Builder#property(String, Schema)}.
     *
     * @return an unmodifiable map of the properties
     */
    public SequencedMap<String, Schema> properties() {
        return properties;
    }

    /**
     * What an undeclared key may be: nothing, anything, or the values of a shape.
     *
     * @return the additional behaviour, {@link Additional.Closed} by default
     */
    public Additional additional() {
        return additional;
    }

    /**
     * The undeclared key names that a closed object accepts anyway.
     *
     * @return an unmodifiable set of the names, empty unless the object is closed
     */
    public SequencedSet<String> extraNames() {
        return extraNames;
    }

    /**
     * A builder holding the values of this shape.
     *
     * <p>
     * The builder holds the same shape instances as this object, for the properties and the typed keys: they are not copied. Two objects derived from one base
     * through {@code toBuilder()} therefore share those instances, and the writer extracts a shared one as a definition referenced by both (for example
     * {@code a.host}, named after its first written occurrence), which is valid output.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder();
        builder.copyOf(this);
        // Through property(), so that the copy knows its names and refuses a duplicate as a fresh builder does.
        properties.forEach(builder::property);
        builder.additional = additional;
        builder.extraNames.addAll(extraNames);
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ObjectSchema that)) return false;
        // In declaration order: the writer keeps it, so the same properties in another order are another schema.
        return nullable == that.nullable && metadata.equals(that.metadata) && Ordered.equals(properties, that.properties) && additional.equals(that.additional)
                && Ordered.equals(extraNames, that.extraNames);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, nullable, Ordered.hash(properties), additional, Ordered.hash(extraNames));
    }

    @Override
    public String toString() {
        return "ObjectSchema{metadata=" + metadata + ", nullable=" + nullable + ", properties=" + properties.keySet() + ", additional=" + additional
                + ", extraNames=" + extraNames + '}';
    }

    /**
     * What an undeclared key of the object may be.
     */
    public sealed interface Additional {

        /**
         * An undeclared key is refused.
         */
        record Closed() implements Additional {
        }

        /**
         * An undeclared key is accepted, whatever its value.
         */
        record Open() implements Additional {
        }

        /**
         * An undeclared key is accepted, and its value must follow a shape.
         *
         * @param schema the shape of the values
         */
        record Typed(Schema schema) implements Additional {

            /**
             * Creates the behaviour.
             *
             * @param schema the shape of the values, never {@code null}
             */
            public Typed {
                Objects.requireNonNull(schema, "The shape of the values must not be null.");
            }
        }
    }

    /**
     * The builder of an object shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, ObjectSchema> {

        private final SequencedMap<String, Schema> properties = new LinkedHashMap<>();
        private final List<String> names = new ArrayList<>();
        private final List<String> duplicates = new ArrayList<>();
        private Additional additional = new Additional.Closed();
        private final SequencedSet<String> extraNames = new LinkedHashSet<>();

        Builder() {}

        /**
         * Declares a property.
         *
         * @param name the name of the key, never {@code null} nor declared twice
         * @param schema the shape of the value, never {@code null}
         * @return this builder
         */
        public Builder property(String name, Schema schema) {
            Objects.requireNonNull(name, "The name of a property must not be null.");
            Objects.requireNonNull(schema, "The shape of a property must not be null.");
            if (names.contains(name)) {
                duplicates.add(name);
            }
            names.add(name);
            properties.put(name, schema);
            return this;
        }

        /**
         * Declares a property, the shape of the value being built now.
         *
         * @param name the name of the key, never {@code null} nor declared twice
         * @param schema the builder of the shape of the value, never {@code null}
         * @return this builder
         */
        public Builder property(String name, SchemaBuilder<?, ?> schema) {
            Objects.requireNonNull(name, "The name of a property must not be null.");
            Objects.requireNonNull(schema, "The shape of a property must not be null.");
            try {
                return property(name, schema.build());
            } catch (InvalidSchemaException e) {
                // Deferred, so that the place this object holds in the model prefixes the location too.
                // Never withdrawn: declaring the same name again is the duplicate the contract refuses,
                // not a correction, so a property can only be fixed on a fresh builder.
                defer("properties." + name, "properties." + name + "." + e.location(), e.reason());
                return this;
            }
        }

        /**
         * Makes the object closed: an undeclared key is refused. It is the default.
         *
         * @return this builder
         */
        public Builder closed() {
            this.additional = new Additional.Closed();
            return this;
        }

        /**
         * Makes the object open: an undeclared key is accepted, whatever its value.
         *
         * @return this builder
         */
        public Builder open() {
            this.additional = new Additional.Open();
            return this;
        }

        /**
         * Makes the object typed: an undeclared key is accepted as long as its value follows the shape.
         *
         * @param schema the shape of the values, never {@code null}
         * @return this builder
         */
        public Builder additional(Schema schema) {
            this.additional = new Additional.Typed(Objects.requireNonNull(schema, "The shape of the values must not be null."));
            return this;
        }

        /**
         * Allows undeclared key names in a closed object.
         *
         * @param names the allowed names, none of them {@code null}
         * @return this builder
         */
        public Builder allowExtra(String... names) {
            Objects.requireNonNull(names, "The names must not be null.");
            for (String name : names) {
                extraNames.add(Objects.requireNonNull(name, "An allowed name must not be null."));
            }
            return this;
        }

        @Override
        public ObjectSchema build() {
            throwIfDeferred();
            if (!duplicates.isEmpty()) {
                throw new InvalidSchemaException("properties", "`" + duplicates.getFirst() + "` is declared twice");
            }
            if (!extraNames.isEmpty() && !(additional instanceof Additional.Closed)) {
                throw new InvalidSchemaException("extraNames",
                        "only a closed object allows extra names: this object is " + (additional instanceof Additional.Open ? "open" : "typed"));
            }
            for (String name : extraNames) {
                if (properties.containsKey(name)) {
                    throw new InvalidSchemaException("extraNames", "`" + name + "` is already a declared property");
                }
            }
            return new ObjectSchema(this);
        }
    }
}
