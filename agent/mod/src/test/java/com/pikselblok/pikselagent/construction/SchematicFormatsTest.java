package com.pikselblok.pikselagent.construction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class SchematicFormatsTest {
    private static final String STAIRS = "minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]";

    @Test
    void spongeV3WriteThenReadKeepsEveryCell() {
        // 2 wide, 1 high, 2 long: index = x + z*2.
        String[] states = {"minecraft:stone", "minecraft:air", STAIRS, "minecraft:stone"};
        byte[] file = NbtCodec.writeCompressed("", SpongeSchematicFormat.write(2, 1, 2, states, 4790));

        Schematic schematic = SchematicFiles.parse("copy.schem", file);

        assertEquals("sponge-v3", schematic.format());
        assertEquals(List.of(2, 1, 2), List.of(schematic.sizeX(), schematic.sizeY(), schematic.sizeZ()));
        assertEquals(List.of(
                new Schematic.SchematicBlock(0, 0, 0, "minecraft:stone"),
                new Schematic.SchematicBlock(1, 0, 0, "minecraft:air"),
                new Schematic.SchematicBlock(0, 0, 1, STAIRS),
                new Schematic.SchematicBlock(1, 0, 1, "minecraft:stone")), schematic.blocks());
    }

    @Test
    void spongeV2ReadsPaletteAndBlockDataFromTheRoot() {
        NbtCompound root = new NbtCompound()
                .put("Version", 2)
                .put("Width", (short) 1)
                .put("Height", (short) 2)
                .put("Length", (short) 1)
                .put("Palette", new NbtCompound().put("minecraft:dirt", 0).put("minecraft:grass_block[snowy=false]", 1))
                .put("BlockData", new byte[] {0, 1});

        Schematic schematic = SchematicFiles.parse("old.schem", NbtCodec.writeCompressed("Schematic", root));

        assertEquals(List.of(
                new Schematic.SchematicBlock(0, 0, 0, "minecraft:dirt"),
                new Schematic.SchematicBlock(0, 1, 0, "minecraft:grass_block[snowy=false]")), schematic.blocks());
    }

    @Test
    void litematicRegionsWithNegativeSizeExtendTowardsSmallerCoordinates() {
        NbtList palette = new NbtList(NbtCodec.COMPOUND, List.of(
                new NbtCompound().put("Name", "minecraft:air"),
                new NbtCompound().put("Name", "minecraft:oak_log")
                        .put("Properties", new NbtCompound().put("axis", "x"))));
        // Position 5,0,0 with size -2,1,1 covers x 4..5. Index order (y*sizeZ + z)*sizeX + x: x=4 is entry 0.
        NbtCompound region = new NbtCompound()
                .put("Position", new NbtCompound().put("x", 5).put("y", 0).put("z", 0))
                .put("Size", new NbtCompound().put("x", -2).put("y", 1).put("z", 1))
                .put("BlockStatePalette", palette)
                .put("BlockStates", PackedBlockData.packLitematica(new int[] {1, 0}, 2));
        NbtCompound root = new NbtCompound().put("Version", 6)
                .put("Regions", new NbtCompound().put("Main", region));

        Schematic schematic = SchematicFiles.parse("house.litematic", NbtCodec.writeCompressed("", root));

        assertEquals(2, schematic.sizeX());
        assertEquals(List.of(
                new Schematic.SchematicBlock(0, 0, 0, "minecraft:oak_log[axis=x]"),
                new Schematic.SchematicBlock(1, 0, 0, "minecraft:air")), schematic.blocks());
    }

    @Test
    void structureNbtSkipsStructureVoids() {
        NbtList palette = new NbtList(NbtCodec.COMPOUND, List.of(
                new NbtCompound().put("Name", "minecraft:structure_void"),
                new NbtCompound().put("Name", "minecraft:torch")));
        NbtList blocks = new NbtList(NbtCodec.COMPOUND, List.of(
                new NbtCompound().put("pos", new NbtList(NbtCodec.INT, List.of(0, 0, 0))).put("state", 0),
                new NbtCompound().put("pos", new NbtList(NbtCodec.INT, List.of(0, 1, 0))).put("state", 1)));
        NbtCompound root = new NbtCompound()
                .put("size", new NbtList(NbtCodec.INT, List.of(1, 2, 1)))
                .put("palette", palette)
                .put("blocks", blocks);

        Schematic schematic = SchematicFiles.parse("tower.nbt", NbtCodec.writeCompressed("", root));

        assertEquals(List.of(new Schematic.SchematicBlock(0, 1, 0, "minecraft:torch")), schematic.blocks());
    }

    @Test
    void paletteIndexOutsideThePaletteIsAnError() {
        NbtCompound root = new NbtCompound()
                .put("Version", 2)
                .put("Width", (short) 1)
                .put("Height", (short) 1)
                .put("Length", (short) 1)
                .put("Palette", new NbtCompound().put("minecraft:dirt", 0))
                .put("BlockData", new byte[] {3});
        assertThrows(IllegalArgumentException.class,
                () -> SchematicFiles.parse("bad.schem", NbtCodec.writeCompressed("Schematic", root)));
    }

    @Test
    void hugeSizesAreRejected() {
        NbtCompound root = new NbtCompound()
                .put("size", new NbtList(NbtCodec.INT, List.of(100000, 100000, 100000)))
                .put("palette", new NbtList(NbtCodec.END, List.of()))
                .put("blocks", new NbtList(NbtCodec.END, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> SchematicFiles.parse("huge.nbt", NbtCodec.writeCompressed("", root)));
    }
}
