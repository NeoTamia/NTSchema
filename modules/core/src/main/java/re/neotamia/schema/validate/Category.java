package re.neotamia.schema.validate;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The category of an anomaly: a stable text code and the default severity attached to it.
 *
 * <p>
 * The set is open (FR-023). The core provides the constants below, whose codes have no namespace and are {@code [a-z0-9-]+}; {@link #of(String, Severity)}
 * declares an integrator category, whose code carries a mandatory namespace and is {@code [a-z0-9-]+:[a-z0-9-]+}, for example
 * {@code Category.of("ntconfig:precision-loss", Severity.WARNING)}. Adding a category to the core is therefore never a break of the contract, and the core
 * never uses a namespace.
 *
 * <p>
 * Two categories are equal when they carry the same code, whatever the severity they were declared with: the code identifies the anomaly, the severity is a
 * policy that the {@link ValidationOptions} can replace. The table of the codes is the one of
 * {@code specs/001-schema-model-validation/contracts/report-format.md}, extended by {@code specs/002-json-schema-coverage/contracts/report-format.md}.
 */
public final class Category {

    private static final Pattern NAMESPACED_CODE = Pattern.compile("[a-z0-9-]+:[a-z0-9-]+");

    /** A {@code null} value present for a shape that does not accept it. */
    public static final Category MISSING_VALUE = new Category("missing-value", Severity.ERROR);

    /** A key that a closed object does not declare. */
    public static final Category UNKNOWN_KEY = new Category("unknown-key", Severity.ERROR);

    /** A wrong JSON type, a Java type outside the generic model, {@code NaN} or an infinity. */
    public static final Category WRONG_TYPE = new Category("wrong-type", Severity.ERROR);

    /** A numeric bound that the value does not respect. */
    public static final Category OUT_OF_RANGE = new Category("out-of-range", Severity.ERROR);

    /** A {@code multipleOf} that the value does not respect. */
    public static final Category NOT_MULTIPLE_OF = new Category("not-multiple-of", Severity.ERROR);

    /** A text that does not respect its format, standard or local. */
    public static final Category INVALID_FORMAT = new Category("invalid-format", Severity.ERROR);

    /** A text that does not match the pattern of its shape. */
    public static final Category PATTERN_MISMATCH = new Category("pattern-mismatch", Severity.ERROR);

    /** A text whose length, in code points, is outside the limits. */
    public static final Category INVALID_LENGTH = new Category("invalid-length", Severity.ERROR);

    /** A list, a dictionary or a tuple whose size is outside the limits. */
    public static final Category INVALID_SIZE = new Category("invalid-size", Severity.ERROR);

    /** An item equal to a previous item of a set, reported on the second one. */
    public static final Category DUPLICATE = new Category("duplicate", Severity.ERROR);

    /** A value outside the enumeration of its shape. */
    public static final Category NOT_IN_ENUM = new Category("not-in-enum", Severity.ERROR);

    /** A decimal with a zero fractional part given for an integer; JSON Schema accepts it. */
    public static final Category DECIMAL_FOR_INTEGER = new Category("decimal-for-integer", Severity.WARNING);

    /** A container that contains itself, and that is therefore not traversed a second time. */
    public static final Category CYCLIC_VALUE = new Category("cyclic-value", Severity.ERROR);

    /** A required key absent from an object, or a key that the presence of another one requires (spec 002). */
    public static final Category MISSING_KEY = new Category("missing-key", Severity.ERROR);

    /** No alternative of {@code anyOf} or {@code oneOf} matches the value; the anomaly holds the anomalies of each alternative (spec 002). */
    public static final Category NO_ALTERNATIVE_MATCHES = new Category("no-alternative-matches", Severity.ERROR);

    /** More than one alternative of {@code oneOf} matches the value; the anomaly holds the matching alternatives (spec 002). */
    public static final Category SEVERAL_ALTERNATIVES_MATCH = new Category("several-alternatives-match", Severity.ERROR);

    /** The value matches the shape of {@code not} (spec 002). */
    public static final Category FORBIDDEN_SHAPE = new Category("forbidden-shape", Severity.ERROR);

    private final String code;
    private final Severity defaultSeverity;

    private Category(String code, Severity defaultSeverity) {
        this.code = code;
        this.defaultSeverity = defaultSeverity;
    }

    /**
     * Declares a category, core or integrator.
     *
     * @param namespacedCode the code of an integrator category, {@code [a-z0-9-]+:[a-z0-9-]+}, never {@code null}
     * @param defaultSeverity the severity used when the options do not replace it, never {@code null}
     * @return the category
     * @throws IllegalArgumentException if the code is outside the syntax
     */
    public static Category of(String namespacedCode, Severity defaultSeverity) {
        Objects.requireNonNull(namespacedCode, "The code of a category must not be null.");
        Objects.requireNonNull(defaultSeverity, "The severity of a category must not be null.");
        if (!NAMESPACED_CODE.matcher(namespacedCode).matches()) {
            throw new IllegalArgumentException("The code of an integrator category is " + "`[a-z0-9-]+:[a-z0-9-]+`, found \"" + namespacedCode + "\".");
        }
        return new Category(namespacedCode, defaultSeverity);
    }

    /**
     * The stable code of the category.
     *
     * @return the code, for example {@code wrong-type} or {@code ntconfig:precision-loss}
     */
    public String code() {
        return code;
    }

    /**
     * The severity used when the {@link ValidationOptions} do not replace it.
     *
     * @return the default severity
     */
    public Severity defaultSeverity() {
        return defaultSeverity;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Category category)) return false;
        return code.equals(category.code);
    }

    @Override
    public int hashCode() {
        return code.hashCode();
    }

    /**
     * The code of the category, which is also its rendering in a line of {@code format()}.
     *
     * @return the code
     */
    @Override
    public String toString() {
        return code;
    }
}
