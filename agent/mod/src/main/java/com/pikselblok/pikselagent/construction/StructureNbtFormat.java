package com.pikselblok.pikselagent.construction;

import java.util.ArrayList;
import java.util.List;

/**
 * Vanilla structure block files (.nbt): size [x, y, z], palette (or palettes, of which the first is used) of
 * {Name, Properties}, and blocks of {pos [x, y, z], state}. Cells missing from blocks are structure voids and are
 * left out, as are explicit minecraft:structure_void entries.
 */
final class StructureNbtFormat {
    static final String FORMAT_NAME = "structure";

    private StructureNbtFormat() {}

    static Schematic read(NbtCompound root) {
        NbtList size = root.list("size");
        if (size.size() != 3) {
            throw new IllegalArgumentException("structure size must have 3 entries");
        }
        int sizeX = size.intAt(0);
        int sizeY = size.intAt(1);
        int sizeZ = size.intAt(2);
        Schematic.checkVolume(sizeX, sizeY, sizeZ);
        NbtList palette = root.has("palette") ? root.list("palette") : firstPalette(root.list("palettes"));
        String[] states = new String[palette.size()];
        for (int index = 0; index < palette.size(); index++) {
            states[index] = LitematicFormat.stateText(palette.compoundAt(index));
        }
        NbtList blockList = root.list("blocks");
        List<Schematic.SchematicBlock> blocks = new ArrayList<>(blockList.size());
        for (int index = 0; index < blockList.size(); index++) {
            NbtCompound block = blockList.compoundAt(index);
            NbtList position = block.list("pos");
            int stateIndex = block.intValue("state");
            if (stateIndex < 0 || stateIndex >= states.length) {
                throw new IllegalArgumentException("structure block uses palette index " + stateIndex
                        + " of a " + states.length + "-entry palette");
            }
            String state = states[stateIndex];
            if (state.equals("minecraft:structure_void")) {
                continue;
            }
            blocks.add(new Schematic.SchematicBlock(position.intAt(0), position.intAt(1), position.intAt(2), state));
        }
        return new Schematic(FORMAT_NAME, sizeX, sizeY, sizeZ, blocks);
    }

    private static NbtList firstPalette(NbtList palettes) {
        if (palettes.size() == 0 || !(palettes.elements().getFirst() instanceof NbtList first)) {
            throw new IllegalArgumentException("structure has neither palette nor palettes");
        }
        return first;
    }
}
