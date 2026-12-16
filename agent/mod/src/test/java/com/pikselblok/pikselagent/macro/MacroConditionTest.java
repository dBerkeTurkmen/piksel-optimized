package com.pikselblok.pikselagent.macro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import org.junit.jupiter.api.Test;

class MacroConditionTest {
    private static boolean matches(MacroCondition.Operator operator, String expected, String actual) {
        return new MacroCondition(operator, TestJson.parse(expected)).matches(TestJson.parse(actual));
    }

    @Test
    void comparesNumbersByValueAndStringsExactly() {
        assertTrue(matches(MacroCondition.Operator.EQUALS, "1", "1.0"));
        assertTrue(matches(MacroCondition.Operator.EQUALS, "\"arrived\"", "\"arrived\""));
        assertFalse(matches(MacroCondition.Operator.EQUALS, "\"1\"", "1"));
        assertTrue(matches(MacroCondition.Operator.NOT_EQUALS, "\"running\"", "\"failed\""));
    }

    @Test
    void containsMatchesSubstringsAndArrayElements() {
        assertTrue(matches(MacroCondition.Operator.CONTAINS, "\"Steve\"", "\"Steve joined\""));
        assertTrue(matches(MacroCondition.Operator.CONTAINS, "\"Alex\"", "[\"Steve\",\"Alex\"]"));
        assertFalse(matches(MacroCondition.Operator.CONTAINS, "\"Al\"", "[\"Steve\",\"Alex\"]"));
    }

    @Test
    void numericComparisonsNeedNumbers() {
        assertTrue(matches(MacroCondition.Operator.LESS_THAN, "3", "2.5"));
        assertFalse(matches(MacroCondition.Operator.GREATER_THAN, "3", "\"10\""));
    }

    @Test
    void missingOrNullFieldNeverMatches() {
        MacroCondition notRunning = new MacroCondition(MacroCondition.Operator.NOT_EQUALS,
                TestJson.parse("\"running\""));
        assertFalse(notRunning.matches(null));
        assertFalse(notRunning.matches(TestJson.parse("null")));
    }

    @Test
    void fieldPathWalksObjectsAndArrays() {
        JsonElement root = TestJson.parse("{\"players\":[{\"name\":\"Steve\"},{\"name\":\"Alex\"}],\"n\":2}");

        assertEquals("Alex", JsonFieldPath.resolve(root, "players.1.name").getAsString());
        assertEquals(2, JsonFieldPath.resolve(root, "n").getAsInt());
        assertEquals(root, JsonFieldPath.resolve(root, ""));
        assertNull(JsonFieldPath.resolve(root, "players.5.name"));
        assertNull(JsonFieldPath.resolve(root, "n.x"));
    }
}
