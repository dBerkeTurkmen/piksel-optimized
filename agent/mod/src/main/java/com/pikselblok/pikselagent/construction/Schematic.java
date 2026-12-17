package com.pikselblok.pikselagent.construction;

import java.util.ArrayList;
import java.util.List;

/**
 * Blocks read from a schematic file, positioned so the minimum corner of the file's box is 0,0,0. Air is kept (a
 * schematic's air means "clear this cell"); structure voids and cells outside every region are left out.
 */
record Schematic(String format, int sizeX, int sizeY, int sizeZ, List<SchematicBlock> blocks) {
    /** Largest box a file may describe, to keep a typo'd or hostile size from exhausting memory. */
    static final long MAX_VOLUME = 16_000_000L;

    record SchematicBlock(int x, int y, int z, String state) {}

    Schematic {
        blocks = List.copyOf(blocks);
    }

    static void checkVolume(long sizeX, long sizeY, long sizeZ) {
        if (sizeX < 0 || sizeY < 0 || sizeZ < 0 || sizeX * sizeY * sizeZ > MAX_VOLUME) {
            throw new IllegalArgumentException("schematic size " + sizeX + "x" + sizeY + "x" + sizeZ
                    + " is negative or larger than " + MAX_VOLUME + " cells");
        }
    }

    /** Moves the blocks so their minimum corner is 0,0,0 and recomputes the size from them. */
    static Schematic normalized(String format, List<SchematicBlock> blocks, int sizeX, int sizeY, int sizeZ,
            int minX, int minY, int minZ) {
        List<SchematicBlock> moved = new ArrayList<>(blocks.size());
        for (SchematicBlock block : blocks) {
            moved.add(new SchematicBlock(block.x() - minX, block.y() - minY, block.z() - minZ, block.state()));
        }
        return new Schematic(format, sizeX, sizeY, sizeZ, moved);
    }
}
