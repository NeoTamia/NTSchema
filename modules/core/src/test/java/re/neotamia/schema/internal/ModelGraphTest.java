package re.neotamia.schema.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.ArraySchema;
import re.neotamia.schema.MapSchema;
import re.neotamia.schema.ObjectSchema;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.TupleSchema;
import re.neotamia.schema.fixtures.SampleModels;

/**
 * The walk of a model (research.md R5, R9): every shape once by identity, with its location, the children of a shape and its in-place edges.
 *
 * <p>
 * The oracle is the walk {@code SchemaDocument.Builder} made in spec 001, copied here as {@link #legacyWalk(SchemaDocument)}: {@link ModelGraph} replaces it,
 * and must give the same shapes in the same order at the same locations.
 */
class ModelGraphTest {

    static List<Arguments> documents() {
        final List<Arguments> documents = new ArrayList<>();
        SampleModels.all().forEach((name, document) -> documents.add(Arguments.of(name, document)));
        documents.add(Arguments.of("nested tuple", SchemaDocument.of(nestedTuple(40))));
        return documents;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("documents")
    void walksEveryShapeAsTheWalkOfSpec001(String name, SchemaDocument document) {
        final List<String> expected = render(legacyWalk(document));
        final List<String> actual = new ArrayList<>();
        for (ModelGraph.Node node : ModelGraph.of(document).shapes()) {
            actual.add(node.location() + " = " + System.identityHashCode(node.schema()));
        }

        assertEquals(expected, actual, name + ": the same shapes, in the same order, at the same locations");
    }

    @Test
    void visitsEachInstanceOnce() {
        final Schema tuple = nestedTuple(40);
        final List<ModelGraph.Node> shapes = ModelGraph.of(SchemaDocument.of(tuple)).shapes();

        assertEquals(41, shapes.size(), "41 instances, 2^41 paths through them");
        final Set<Schema> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ModelGraph.Node node : shapes) {
            assertTrue(seen.add(node.schema()), "each instance once: " + node.location());
        }
        assertEquals("", shapes.getFirst().location(), "the root has the empty location");
        assertEquals("items[0]", shapes.get(1).location(), "the first occurrence gives the location");
    }

    @Test
    void walksTheDefinitionsBeforeTheRoot() {
        final Schema server = Schemas.object().property("host", Schemas.string()).build();
        final SchemaDocument document = SchemaDocument.builder().define("Server", server).root(Schemas.list(Schemas.ref("Server"))).build();
        final List<String> locations = new ArrayList<>();
        ModelGraph.of(document.root(), document.definitions()).shapes().forEach(node -> locations.add(node.location()));

        assertEquals(List.of("definitions.Server", "", "definitions.Server.properties.host", "items"), locations,
                "breadth first, the definitions in declaration order, then the root");
    }

    @Test
    void exposesTheChildrenOfAShapeInModelOrder() {
        final Schema host = Schemas.string().build();
        final Schema extra = Schemas.integer().build();
        final ObjectSchema object = Schemas.object().property("host", host).property("port", Schemas.integer()).additional(extra).build();
        final List<ModelGraph.Child> children = ModelGraph.children(object);

        assertEquals(List.of("properties.host", "properties.port", "additionalProperties"), children.stream().map(ModelGraph.Child::location).toList());
        assertEquals(List.of(List.of("host"), List.of("port"), List.of("additionalProperties")), children.stream().map(ModelGraph.Child::segments).toList(),
                "the segments of a written name");
        assertSame(host, children.getFirst().schema());
        assertSame(extra, children.getLast().schema());
        assertTrue(children.stream().noneMatch(ModelGraph.Child::inPlace), "every child of an object descends into the value");

        final TupleSchema tuple = Schemas.tuple(host, extra).build();
        assertEquals(List.of("items[0]", "items[1]"), ModelGraph.children(tuple).stream().map(ModelGraph.Child::location).toList());
        assertEquals(List.of(List.of("items", "0"), List.of("items", "1")), ModelGraph.children(tuple).stream().map(ModelGraph.Child::segments).toList());

        final ArraySchema list = Schemas.list(host).build();
        assertEquals(List.of("items"), ModelGraph.children(list).stream().map(ModelGraph.Child::location).toList());
        final MapSchema map = Schemas.map(host).build();
        assertEquals(List.of("values"), ModelGraph.children(map).stream().map(ModelGraph.Child::location).toList());
        assertEquals(List.of(), ModelGraph.children(host), "a scalar shape holds no shape");
        assertEquals(List.of(), ModelGraph.children(Schemas.ref("Server").build()), "a reference is an in-place edge, not a child");
        assertEquals(List.of(), ModelGraph.children(Schemas.object().build()), "an object without property holds nothing");
    }

    @Test
    void exposesTheReferencesReachedInPlace() {
        final Schema server = Schemas.object().property("host", Schemas.string()).build();

        assertEquals(List.of("Server @"), references(ModelGraph.inPlaceReferences(Schemas.ref("Server").build())), "a reference is reached in place by itself");
        assertEquals(List.of(), references(ModelGraph.inPlaceReferences(server)), "an object descends into the value: its references are not in place");
        assertEquals(List.of(), references(ModelGraph.inPlaceReferences(Schemas.list(Schemas.ref("Server")).build())), "nor are those of a list");
    }

    @Test
    void exposesTheDependentShapesAsInPlaceChildren() {
        final Schema shared = Schemas.ref("Port").build();
        final Schema certificate = Schemas.object().open().required("key").build();
        final ObjectSchema object = Schemas.object().open().property("ssl", Schemas.bool()).dependentSchema("certificate", certificate)
                .dependentSchema("proxy", shared).dependentSchema("port", shared).build();
        final List<ModelGraph.Child> children = ModelGraph.children(object);

        assertEquals(List.of("properties.ssl", "dependentSchemas.certificate", "dependentSchemas.proxy", "dependentSchemas.port"),
                children.stream().map(ModelGraph.Child::location).toList());
        assertEquals(List.of(false, true, true, true), children.stream().map(ModelGraph.Child::inPlace).toList(), "a dependent shape is evaluated in place");
        assertEquals(List.of("dependentSchemas", "certificate"), children.get(1).segments());
        assertEquals(List.of("Port @dependentSchemas.proxy"), references(ModelGraph.inPlaceReferences(object)),
                "a reference reached twice through in-place edges is named once, at its first place");
        final ObjectSchema nested = Schemas.object().open().dependentSchema("a", Schemas.object().open().dependentSchema("b", Schemas.ref("Deep"))).build();
        assertEquals(List.of("Deep @dependentSchemas.a.dependentSchemas.b"), references(ModelGraph.inPlaceReferences(nested)));
    }

    private static List<String> references(List<ModelGraph.Reference> references) {
        return references.stream().map(reference -> reference.name() + " @" + reference.location()).toList();
    }

    private static Schema nestedTuple(int depth) {
        Schema shape = Schemas.string().build();
        for (int level = 0; level < depth; level++) {
            shape = Schemas.tuple(shape, shape).build();
        }
        return shape;
    }

    private static List<String> render(List<Map.Entry<String, Schema>> shapes) {
        final List<String> rendered = new ArrayList<>();
        shapes.forEach(entry -> rendered.add(entry.getKey() + " = " + System.identityHashCode(entry.getValue())));
        return rendered;
    }

    /** The walk of {@code SchemaDocument.Builder} in spec 001, word for word: breadth first, the definitions before the root, each instance once. */
    private static List<Map.Entry<String, Schema>> legacyWalk(SchemaDocument document) {
        final List<Map.Entry<String, Schema>> found = new ArrayList<>();
        final Deque<Map.Entry<String, Schema>> pending = new ArrayDeque<>();
        pending.add(Map.entry("", document.root()));
        final List<String> names = new ArrayList<>(document.definitions().keySet());
        for (int index = names.size() - 1; index >= 0; index--) {
            pending.addFirst(Map.entry("definitions." + names.get(index), document.definitions().get(names.get(index))));
        }
        final Set<Schema> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        while (!pending.isEmpty()) {
            final Map.Entry<String, Schema> location = pending.removeFirst();
            if (!visited.add(location.getValue())) continue;
            found.add(location);
            final String path = location.getKey();
            switch (location.getValue()) {
                case ObjectSchema object -> {
                    object.properties().forEach((key, property) -> pending.addLast(Map.entry(join(path, "properties." + key), property)));
                    if (object.additional() instanceof ObjectSchema.Additional.Typed(Schema schema)) {
                        pending.addLast(Map.entry(join(path, "additionalProperties"), schema));
                    }
                }
                case ArraySchema array -> pending.addLast(Map.entry(join(path, "items"), array.items()));
                case MapSchema dictionary -> pending.addLast(Map.entry(join(path, "values"), dictionary.values()));
                case TupleSchema tuple -> {
                    for (int item = 0; item < tuple.items().size(); item++) {
                        pending.addLast(Map.entry(join(path, "items[" + item + "]"), tuple.items().get(item)));
                    }
                }
                default -> {
                }
            }
        }
        return found;
    }

    private static String join(String path, String segment) {
        return path.isEmpty() ? segment : path + "." + segment;
    }
}
