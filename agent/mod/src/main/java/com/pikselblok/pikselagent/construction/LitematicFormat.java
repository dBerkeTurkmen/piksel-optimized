package com.pikselblok.pikselagent.construction;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Read-only parser of Litematica's .litematic files (no Litematica dependency). Each entry of Regions has Position and
 * Size (an axis may be negative: the region then extends from Position towards smaller coordinates), a
 * BlockStatePalette of {Name, Properties} compounds and BlockStates, palette indices packed into longs (see
 * {@link PackedBlockData#unpackLitematica}) in (y * sizeZ + z) * sizeX + x order.
 */
final class LitematicFormat {
    static final String FORMAT_NAME = "litematic";

    private LitematicFormat() {}

    private record RegionBox(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {}

    static Schematic read(NbtCompound root) {
        NbtCompound regions = root.compound("Regions");
        if (regions.size() == 0) {
            throw new IllegalArgumentException("litematic has no regions");
        }
        List<Schematic.SchematicBlock> blocks = new ArrayList<>();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        long totalVolume = 0;
        for (Map.Entry<String, Object> entry : regions.entrySet()) {
            NbtCompound region = regions.compound(entry.getKey());
            RegionBox box = boxOf(region);
            totalVolume += (long) box.sizeX() * box.sizeY() * box.sizeZ();
            Schematic.checkVolume(totalVolume, 1, 1);
            readRegion(region, box, blocks);
            minX = Math.min(minX, box.minX());
            minY = Math.min(minY, box.minY());
            minZ = Math.min(minZ, box.minZ());
            maxX = Math.max(maxX, box.minX() + box.sizeX() - 1);
            maxY = Math.max(maxY, box.minY() + box.sizeY() - 1);
            maxZ = Math.max(maxZ, box.minZ() + box.sizeZ() - 1);
        }
        return Schematic.normalized(FORMAT_NAME, blocks, maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1,
                minX, minY, minZ);
    }

    private static RegionBox boxOf(NbtCompound region) {
        NbtCompound position = region.compound("Position");
        NbtCompound size = region.compound("Size");
        int[] min = new int[3];
        int[] absoluteSize = new int[3];
        String[] axes = {"x", "y", "z"};
        for (int axis = 0; axis < 3; axis++) {
            int start = position.intValue(axes[axis]);
            int extent = size.intValue(axes[axis]);
            if (extent == 0) {
                throw new IllegalArgumentException("litematic region has size 0 on " + axes[axis]);
            }
            min[axis] = extent > 0 ? start : start + extent + 1;
            absoluteSize[axis] = Math.abs(extent);
        }
        Schematic.checkVolume(absoluteSize[0], absoluteSize[1], absoluteSize[2]);
        return new RegionBox(min[0], min[1], min[2], absoluteSize[0], absoluteSize[1], absoluteSize[2]);
    }

    private static void readRegion(NbtCompound region, RegionBox box, List<Schematic.SchematicBlock> blocks) {
        NbtList palette = region.list("BlockStatePalette");
        String[] states = new String[palette.size()];
        for (int index = 0; index < palette.size(); index++) {
            states[index] = stateText(palette.compoundAt(index));
        }
        int volume = box.sizeX() * box.sizeY() * box.sizeZ();
        int[] indices = PackedBlockData.unpackLitematica(region.longArray("BlockStates"),
                PackedBlockData.litematicaBitsPerEntry(states.length), volume);
        for (int y = 0; y < box.sizeY(); y++) {
            for (int z = 0; z < box.sizeZ(); z++) {
                for (int x = 0; x < box.sizeX(); x++) {
                    int paletteIndex = indices[(y * box.sizeZ() + z) * box.sizeX() + x];
                    if (paletteIndex >= states.length) {
                        throw new IllegalArgumentException("BlockStates uses palette index " + paletteIndex
                                + " of a " + states.length + "-entry palette");
                    }
                    blocks.add(new Schematic.SchematicBlock(box.minX() + x, box.minY() + y, box.minZ() + z,
                            states[paletteIndex]));
                }
            }
        }
    }

    /** {Name, Properties{name: value}} as used by Litematica and vanilla structure palettes. */
    static String stateText(NbtCompound entry) {
        TreeMap<String, String> properties = new TreeMap<>();
        NbtCompound propertyCompound = entry.optionalCompound("Properties");
        if (propertyCompound != null) {
            for (Map.Entry<String, Object> property : propertyCompound.entrySet()) {
                properties.put(property.getKey(), propertyCompound.string(property.getKey()));
            }
        }
        return new BlockStateText(BlockStateText.withNamespace(entry.string("Name")), properties).format();
    }
}
