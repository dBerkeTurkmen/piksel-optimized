package com.pikselblok.pikselagent.options;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.List;
import org.junit.jupiter.api.Test;

class OptionDomainTest {
    @Test
    void integerRangeAcceptsBoundsAndWholeNumbersOnly() {
        OptionDomain renderDistance = new OptionDomain.IntegerRange(2, 32);
        assertNull(renderDistance.problemWith(new JsonPrimitive(2)));
        assertNull(renderDistance.problemWith(new JsonPrimitive(32)));
        assertNull(renderDistance.problemWith(new JsonPrimitive(12.0)));
        assertNotNull(renderDistance.problemWith(new JsonPrimitive(1)));
        assertNotNull(renderDistance.problemWith(new JsonPrimitive(33)));
        assertNotNull(renderDistance.problemWith(new JsonPrimitive(8.5)));
        assertNotNull(renderDistance.problemWith(new JsonPrimitive("8")));
        assertNotNull(renderDistance.problemWith(new JsonPrimitive(true)));
    }

    @Test
    void decimalRangeAcceptsFractionsInsideTheBounds() {
        OptionDomain volume = new OptionDomain.DecimalRange(0.0, 1.0);
        assertNull(volume.problemWith(new JsonPrimitive(0.35)));
        assertNull(volume.problemWith(new JsonPrimitive(1)));
        assertNotNull(volume.problemWith(new JsonPrimitive(1.01)));
        assertNotNull(volume.problemWith(new JsonPrimitive(-0.1)));
        assertNotNull(volume.problemWith(new JsonPrimitive("loud")));
    }

    @Test
    void choicesMatchTheEncodedValuesExactly() {
        OptionDomain graphics = new OptionDomain.Choices(List.of(new JsonPrimitive("fast"), new JsonPrimitive("fancy")));
        assertNull(graphics.problemWith(new JsonPrimitive("fancy")));
        assertNotNull(graphics.problemWith(new JsonPrimitive("ultra")));
        assertNotNull(graphics.problemWith(new JsonPrimitive(1)));
    }

    @Test
    void booleanChoicesRejectNumbersAndStrings() {
        OptionDomain flag = new OptionDomain.Choices(List.of(new JsonPrimitive(true), new JsonPrimitive(false)));
        assertNull(flag.problemWith(new JsonPrimitive(false)));
        assertNotNull(flag.problemWith(new JsonPrimitive("true")));
        assertNotNull(flag.problemWith(new JsonPrimitive(1)));
    }

    @Test
    void unboundedLeavesJudgmentToTheGame() {
        assertNull(new OptionDomain.Unbounded().problemWith(new JsonPrimitive("anything")));
    }

    @Test
    void describeWritesRangeOrAllowedValues() {
        JsonObject range = new JsonObject();
        new OptionDomain.IntegerRange(30, 110).describeInto(range);
        assertEquals(30, range.get("min").getAsInt());
        assertEquals(110, range.get("max").getAsInt());

        JsonObject choices = new JsonObject();
        new OptionDomain.Choices(List.of(new JsonPrimitive("a"))).describeInto(choices);
        assertEquals(1, choices.getAsJsonArray("allowed").size());
    }
}
