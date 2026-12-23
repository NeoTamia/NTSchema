package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * SC-006 on the data set full of anomalies: the same 10,000 values, nine of the ten properties of every object wrong, validated in less than 100 ms, as
 * {@link ValidationPerformance} measures it.
 *
 * <p>
 * Alone in its class, so that the {@code performanceTest} task, which forks a JVM per test class, times the first call of this data set in a JVM that has never
 * validated anything.
 */
@Tag("performance")
class AnomalousDataPerformanceTest {

    @Test
    void validatesTenThousandValuesFullOfAnomaliesInLessThanOneHundredMilliseconds() {
        final Map<String, Object> data = ValidationPerformance.brokenData();

        ValidationPerformance.assertUnderLimit("data full of anomalies", data, first -> {
            assertFalse(first.isSuccess(), "the measured data breaks the model");
            assertEquals(ValidationPerformance.ENTRIES * ValidationPerformance.BROKEN_PROPERTIES, first.anomalies().size(), "one anomaly per broken property");
        });
    }
}
