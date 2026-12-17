package com.pikselblok.pikselagent.construction;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Sponge schematic (.schem, WorldEdit's format). v2: fields in the root, Palette and BlockData there. v3: everything
 * inside a "Schematic" compound, blocks in Blocks{Palette, Data}. Both index cells as x + z*Width + y*Width*Length and
 * store palette indices as varints. Width/Height/Length are unsigned shorts.
 */
final class SpongeSchematicFormat {
    static final String FORMAT_NAME = "sponge";

    private SpongeSchematicFormat() {}

    static Schematic read(NbtCompound root) {
        NbtCompound schematic = root.optionalCompound("Schematic");
        if (schematic == null) {
            schematic = root;
        }
        int version = schematic.intValue("Version");
        int width = schematic.intValue("Width") & 0xFFFF;
        int height = schematic.intValue("Height") & 0xFFFF;
        int length = schematic.intValue("Length") & 0xFFFF;
        Schematic.checkVolume(width, height, length);
        NbtCompound palette;
        byte[] data;
        if (version >= 3) {
            NbtCompound blocks = schematic.compound("Blocks");
            palette = blocks.compound("Palette");
            data = blocks.byteArray("Data");
        } else {
            palette = schematic.compound("Palette");
            data = schematic.byteArray("BlockData");
        }
        String[] statesByIndex = paletteArray(palette);
        int volume = width * height * length;
        int[] indices = PackedBlockData.readVarints(data, volume);
        List<Schematic.SchematicBlock> blocks = new ArrayList<>(volume);
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < length; z++) {
                for (int x = 0; x < width; x++) {
                    int paletteIndex = indices[x + z * width + y * width * length];
                    if (paletteIndex < 0 || paletteIndex >= statesByIndex.length || statesByIndex[paletteIndex] == null) {
                        throw new IllegalArgumentException("block data uses palette index " + paletteIndex
                                + " which the palette does not define");
                    }
                    blocks.add(new Schematic.SchematicBlock(x, y, z, statesByIndex[paletteIndex]));
                }
            }
        }
        return new Schematic(FORMAT_NAME + "-v" + version, width, height, length, blocks);
    }

    private static String[] paletteArray(NbtCompound palette) {
        int maxIndex = -1;
        for (Map.Entry<String, Object> entry : palette.entrySet()) {
            maxIndex = Math.max(maxIndex, palette.intValue(entry.getKey()));
        }
        if (maxIndex >= palette.size() * 4 + 16) {
            throw new IllegalArgumentException("palette index " + maxIndex + " is far beyond the palette size");
        }
        String[] statesByIndex = new String[maxIndex + 1];
        for (Map.Entry<String, Object> entry : palette.entrySet()) {
            int index = palette.intValue(entry.getKey());
            if (index < 0) {
                throw new IllegalArgumentException("negative palette index for " + entry.getKey());
            }
            statesByIndex[index] = entry.getKey();
        }
        return statesByIndex;
    }

    /**
     * A Sponge v3 root compound (the file's root is unnamed and holds one "Schematic" compound). {@code states} lists
     * one state string per cell in x + z*width + y*width*length order.
     */
    static NbtCompound write(int width, int height, int length, String[] states, int dataVersion) {
        if (width > 0xFFFF || height > 0xFFFF || length > 0xFFFF) {
            throw new IllegalArgumentException("Sponge schematics are at most 65535 blocks per side");
        }
        if (states.length != width * height * length) {
            throw new IllegalArgumentException("expected " + width * height * length + " states, got " + states.length);
        }
        NbtCompound palette = new NbtCompound();
        int[] indices = new int[states.length];
        for (int cell = 0; cell < states.length; cell++) {
            Object known = palette.get(states[cell]);
            int index;
            if (known instanceof Integer existing) {
                index = existing;
            } else {
                index = palette.size();
                palette.put(states[cell], index);
            }
            indices[cell] = index;
        }
        NbtCompound blocks = new NbtCompound()
                .put("Palette", palette)
                .put("Data", PackedBlockData.writeVarints(indices))
                .put("BlockEntities", new NbtList(NbtCodec.END, List.of()));
        NbtCompound schematic = new NbtCompound()
                .put("Version", 3)
                .put("DataVersion", dataVersion)
                .put("Width", (short) width)
                .put("Height", (short) height)
                .put("Length", (short) length)
                .put("Offset", new int[] {0, 0, 0})
                .put("Blocks", blocks);
        return new NbtCompound().put("Schematic", schematic);
    }
}
