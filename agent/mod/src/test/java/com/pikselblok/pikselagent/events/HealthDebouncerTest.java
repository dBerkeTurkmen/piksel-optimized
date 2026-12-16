package com.pikselblok.pikselagent.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class HealthDebouncerTest {
    @Test
    void mergesRapidChangesIntoOneReportAfterQuietTicks() {
        HealthDebouncer debouncer = new HealthDebouncer(3);
        assertTrue(debouncer.observe(20f).isEmpty());
        assertTrue(debouncer.observe(18f).isEmpty());
        assertTrue(debouncer.observe(15f).isEmpty());
        assertTrue(debouncer.observe(15f).isEmpty());
        assertTrue(debouncer.observe(15f).isEmpty());
        Optional<HealthDebouncer.HealthChange> change = debouncer.observe(15f);
        assertEquals(new HealthDebouncer.HealthChange(20f, 15f), change.orElseThrow());
        assertTrue(debouncer.observe(15f).isEmpty());
    }

    @Test
    void noReportWhenHealthReturnsToReportedValue() {
        HealthDebouncer debouncer = new HealthDebouncer(2);
        debouncer.observe(20f);
        debouncer.observe(19f);
        debouncer.observe(20f);
        assertTrue(debouncer.observe(20f).isEmpty());
        assertTrue(debouncer.observe(20f).isEmpty());
    }

    @Test
    void resetForgetsBaseline() {
        HealthDebouncer debouncer = new HealthDebouncer(1);
        debouncer.observe(20f);
        debouncer.reset();
        assertTrue(debouncer.observe(5f).isEmpty());
        assertTrue(debouncer.observe(5f).isEmpty());
    }
}
