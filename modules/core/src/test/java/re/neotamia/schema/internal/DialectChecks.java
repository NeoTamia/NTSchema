package re.neotamia.schema.internal;

import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import re.neotamia.schema.Schema;
import re.neotamia.schema.write.Dialect;

/**
 * The test door of {@link DialectCheck}: the refusal hook is package-private, and the tests of the writer live in another package.
 */
public final class DialectChecks {

    private DialectChecks() {}

    /**
     * Refuses, until the returned handle is closed, the constructs a rule finds on a shape.
     *
     * @param rule for a shape and a dialect, the refused constructs, each the keyword it sits at, relative to the shape, and the construct as written
     * @return the handle that withdraws the rule
     */
    public static AutoCloseable refuse(BiFunction<Schema, Dialect, List<Map.Entry<String, String>>> rule) {
        return DialectCheck.refuse((schema, dialect) -> {
            final List<Map.Entry<String, String>> found = rule.apply(schema, dialect);
            return found.stream().map(entry -> new DialectCheck.Refused(entry.getKey(), entry.getValue())).toList();
        });
    }
}
