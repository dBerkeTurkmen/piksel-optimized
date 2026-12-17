package com.pikselblok.pikselagent.construction;

import java.io.ByteArrayOutputStream;

/** Palette index arrays as schematic formats store them: Litematica's packed longs and Sponge's varint bytes. */
final class PackedBlockData {
    private PackedBlockData() {}

    /** Litematica uses at least 2 bits per entry, more when the palette needs them. */
    static int litematicaBitsPerEntry(int paletteSize) {
        return Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, paletteSize - 1)));
    }

    /**
     * Litematica's LitematicaBitArray layout: entries are packed back to back from bit 0 of the first long, and unlike
     * the vanilla chunk format an entry may span two longs.
     */
    static int[] unpackLitematica(long[] packed, int bitsPerEntry, int count) {
        if (bitsPerEntry < 1 || bitsPerEntry > 32) {
            throw new IllegalArgumentException("bits per entry must be 1-32, got " + bitsPerEntry);
        }
        long neededLongs = ((long) count * bitsPerEntry + 63) / 64;
        if (packed.length < neededLongs) {
            throw new IllegalArgumentException("BlockStates has " + packed.length + " longs, " + neededLongs
                    + " needed for " + count + " entries");
        }
        long mask = (1L << bitsPerEntry) - 1;
        int[] values = new int[count];
        for (int index = 0; index < count; index++) {
            long bitIndex = (long) index * bitsPerEntry;
            int startLong = (int) (bitIndex >> 6);
            int endLong = (int) (((long) (index + 1) * bitsPerEntry - 1) >> 6);
            int startBit = (int) (bitIndex & 63);
            long value = packed[startLong] >>> startBit;
            if (startLong != endLong) {
                value |= packed[endLong] << (64 - startBit);
            }
            values[index] = (int) (value & mask);
        }
        return values;
    }

    static long[] packLitematica(int[] values, int bitsPerEntry) {
        long mask = (1L << bitsPerEntry) - 1;
        long[] packed = new long[(int) (((long) values.length * bitsPerEntry + 63) / 64)];
        for (int index = 0; index < values.length; index++) {
            long value = values[index] & mask;
            long bitIndex = (long) index * bitsPerEntry;
            int startLong = (int) (bitIndex >> 6);
            int endLong = (int) (((long) (index + 1) * bitsPerEntry - 1) >> 6);
            int startBit = (int) (bitIndex & 63);
            packed[startLong] |= value << startBit;
            if (startLong != endLong) {
                packed[endLong] |= value >>> (64 - startBit);
            }
        }
        return packed;
    }

    /** Sponge schematic BlockData/Data: unsigned LEB128 varints, 7 bits per byte, low bits first. */
    static int[] readVarints(byte[] data, int count) {
        int[] values = new int[count];
        int position = 0;
        for (int index = 0; index < count; index++) {
            int value = 0;
            int shift = 0;
            while (true) {
                if (position >= data.length) {
                    throw new IllegalArgumentException("block data ends after " + index + " of " + count + " entries");
                }
                byte next = data[position++];
                value |= (next & 0x7F) << shift;
                if ((next & 0x80) == 0) {
                    break;
                }
                shift += 7;
                if (shift > 28) {
                    throw new IllegalArgumentException("varint longer than 5 bytes in block data");
                }
            }
            values[index] = value;
        }
        return values;
    }

    static byte[] writeVarints(int[] values) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(values.length);
        for (int value : values) {
            int remaining = value;
            while ((remaining & ~0x7F) != 0) {
                bytes.write((remaining & 0x7F) | 0x80);
                remaining >>>= 7;
            }
            bytes.write(remaining);
        }
        return bytes.toByteArray();
    }
}
