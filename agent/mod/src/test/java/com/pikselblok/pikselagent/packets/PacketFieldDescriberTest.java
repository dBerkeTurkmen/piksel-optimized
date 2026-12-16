package com.pikselblok.pikselagent.packets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PacketFieldDescriberTest {
    enum Color { RED }

    record Inner(int value, String label) {}

    record Sample(int number, double ratio, String text, Color color, Optional<String> present,
            Optional<String> absent, UUID id, byte[] bytes, Inner inner) {}

    static class Parent {
        private final int parentField = 1;
        private static final int STATIC_FIELD = 9;
    }

    static class Child extends Parent {
        private final String childField = "c";
    }

    record Nested(Object next) {}

    record Holding(Object value) {}

    @Test
    void describesRecordComponentsAndSimpleValues() {
        UUID id = new UUID(1, 2);
        JsonObject json = new PacketFieldDescriber().describe(new Sample(
                7, 0.5, "hi", Color.RED, Optional.of("yes"), Optional.empty(), id, new byte[12], new Inner(3, "x")));
        assertEquals(7, json.get("number").getAsInt());
        assertEquals(0.5, json.get("ratio").getAsDouble());
        assertEquals("hi", json.get("text").getAsString());
        assertEquals("RED", json.get("color").getAsString());
        assertEquals("yes", json.get("present").getAsString());
        assertTrue(json.get("absent").isJsonNull());
        assertEquals(id.toString(), json.get("id").getAsString());
        assertEquals(12, json.getAsJsonObject("bytes").get("bytes").getAsInt());
        assertEquals(3, json.getAsJsonObject("inner").get("value").getAsInt());
    }

    @Test
    void includesInheritedFieldsAndSkipsStatics() {
        JsonObject json = new PacketFieldDescriber().describe(new Child());
        assertEquals(1, json.get("parentField").getAsInt());
        assertEquals("c", json.get("childField").getAsString());
        assertEquals(2, json.size());
    }

    @Test
    void capsCollectionsMapsAndStrings() {
        List<Integer> numbers = IntStream.range(0, 50).boxed().toList();
        Map<String, Integer> map = new LinkedHashMap<>();
        IntStream.range(0, 30).forEach(index -> map.put("k" + index, index));
        JsonObject listJson = new PacketFieldDescriber().describe(new Holding(numbers));
        JsonObject capped = listJson.getAsJsonObject("value");
        assertEquals(50, capped.get("size").getAsInt());
        assertEquals(PacketFieldDescriber.MAX_COLLECTION_ITEMS, capped.getAsJsonArray("first").size());

        JsonObject mapJson = new PacketFieldDescriber().describe(new Holding(map)).getAsJsonObject("value");
        assertEquals(30, mapJson.get("size").getAsInt());
        assertEquals(0, mapJson.getAsJsonObject("first").get("k0").getAsInt());

        JsonObject small = new PacketFieldDescriber().describe(new Holding(List.of(1, 2)));
        assertEquals(2, small.getAsJsonArray("value").size());

        String longText = "a".repeat(1000);
        String described = new PacketFieldDescriber().describe(new Holding(longText)).get("value").getAsString();
        assertTrue(described.length() < 300);
        assertTrue(described.endsWith("(1000 chars)"));
    }

    @Test
    void writesNonFiniteNumbersAsStrings() {
        JsonObject json = new PacketFieldDescriber().describe(new Holding(Double.NaN));
        assertEquals("NaN", json.get("value").getAsString());
    }

    @Test
    void summarizesObjectsBeyondMaxDepth() {
        Nested chain = new Nested(new Nested(new Nested(new Nested(new Nested("end")))));
        JsonObject json = new PacketFieldDescriber(2, 100).describe(chain);
        assertEquals("<Nested>", json.getAsJsonObject("next").get("next").getAsString());
    }

    @Test
    void stopsAtNodeBudget() {
        List<Integer> numbers = IntStream.range(0, 10).boxed().toList();
        JsonObject json = new PacketFieldDescriber(4, 5).describe(new Holding(numbers));
        String text = json.toString();
        assertTrue(text.contains("..."), text);
    }

    @Test
    void describesLambdasByClassNameOnly() {
        Supplier<String> lambda = () -> "x";
        String described = new PacketFieldDescriber().describe(new Holding(lambda)).get("value").getAsString();
        assertTrue(described.startsWith("<"), described);
    }

    @Test
    void reportsFailingFieldWithoutThrowing() {
        Collection<Integer> broken = new ArrayList<>() {
            @Override
            public Iterator<Integer> iterator() {
                throw new IllegalStateException("boom");
            }
        };
        JsonObject json = new PacketFieldDescriber().describe(new Holding(broken));
        assertTrue(json.get("value").getAsString().contains("IllegalStateException"));
    }
}
