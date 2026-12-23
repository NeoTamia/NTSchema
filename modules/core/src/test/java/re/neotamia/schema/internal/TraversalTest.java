package re.neotamia.schema.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.validate.Anomaly;
import re.neotamia.schema.validate.ValidationOptions;

/**
 * The traversal with a known key: what a secret key keeps the data from doing.
 */
class TraversalTest {

    @Test
    void comparesTheItemsOfASetThatShareAHashByChance() {
        final JsonHash hash = new JsonHash(new Random(7));
        final BigInteger one = BigInteger.ONE;
        final BigInteger collision = one.add(BigInteger.valueOf(hash.prime()));
        final JsonHash.Items hashes = hash.items();
        assertEquals(hashes.hash(one), hashes.hash(collision), "1 and 1 + p have one residue");
        final Traversal traversal = new Traversal(SchemaDocument.of(Schemas.set(Schemas.any()).build()), ValidationOptions.defaults(), hash);

        final List<String> positions = new ArrayList<>();
        for (Anomaly anomaly : traversal.validate(List.of(one, collision, 1L, collision)).anomalies()) {
            positions.add(anomaly.path() + " " + anomaly.category().code());
        }

        assertEquals(List.of("$[2] duplicate", "$[3] duplicate"), positions, "a shared hash leads to a comparison, never to a duplicate on its own");
    }
}
