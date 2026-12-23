package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * SC-006 on the data set that conforms to the model: 10,000 values validated in less than 100 ms, as {@link ValidationPerformance} measures it.
 *
 * <p>
 * Alone in its class, so that the {@code performanceTest} task, which forks a JVM per test class, times the first call of this data set in a JVM that has never
 * validated anything.
 */
@Tag("performance")
class ConformingDataPerformanceTest {

    @Test
    void validatesTenThousandConformingValuesInLessThanOneHundredMilliseconds() {
        // 1,000 objects of 10 properties: 10,000 values, whatever the depth of the containers.
        final Map<String, Object> data = ValidationPerformance.conformingData();

        ValidationPerformance.assertUnderLimit("conforming data", data, first -> assertTrue(first.isSuccess(), "the measured data conforms to the model"));
    }
}
