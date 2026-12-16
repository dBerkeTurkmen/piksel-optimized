package com.pikselblok.pikselagent.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pikselblok.pikselagent.world.EntityFilter.EntityFacts;
import org.junit.jupiter.api.Test;

class EntityFilterTest {
    private static final EntityFacts ZOMBIE = new EntityFacts("minecraft:zombie", false, true, false);
    private static final EntityFacts PLAYER = new EntityFacts("minecraft:player", true, false, false);
    private static final EntityFacts ITEM = new EntityFacts("minecraft:item", false, false, true);
    private static final EntityFacts COW = new EntityFacts("minecraft:cow", false, false, false);

    @Test
    void blankSpecificationMatchesEverything() {
        EntityFilter filter = EntityFilter.parse("  ");
        assertTrue(filter.matches(ZOMBIE));
        assertTrue(filter.matches(COW));
    }

    @Test
    void groupsSelectByKind() {
        EntityFilter filter = EntityFilter.parse("players, items");
        assertTrue(filter.matches(PLAYER));
        assertTrue(filter.matches(ITEM));
        assertFalse(filter.matches(ZOMBIE));
        assertFalse(filter.matches(COW));
    }

    @Test
    void hostileGroupMatchesMonsters() {
        EntityFilter filter = EntityFilter.parse("HOSTILE");
        assertTrue(filter.matches(ZOMBIE));
        assertFalse(filter.matches(COW));
    }

    @Test
    void bareIdsGetTheMinecraftNamespace() {
        EntityFilter filter = EntityFilter.parse("cow,mymod:ghost");
        assertTrue(filter.matches(COW));
        assertTrue(filter.matches(new EntityFacts("mymod:ghost", false, false, false)));
        assertFalse(filter.matches(ZOMBIE));
    }
}
