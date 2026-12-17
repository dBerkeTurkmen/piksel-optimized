package com.pikselblok.pikselagent.construction;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PackedBlockDataTest {
    @Test
    void bitsPerEntryHasAMinimumOfTwo() {
        assertEquals(2, PackedBlockData.litematicaBitsPerEntry(1));
        assertEquals(2, PackedBlockData.litematicaBitsPerEntry(4));
        assertEquals(3, PackedBlockData.litematicaBitsPerEntry(5));
        assertEquals(4, PackedBlockData.litematicaBitsPerEntry(16));
        assertEquals(5, PackedBlockData.litematicaBitsPerEntry(17));
    }

    @Test
    void unpacksEntriesFromBitZeroOfTheFirstLong() {
        long packed = 1L | 2L << 2 | 3L << 4;
        assertArrayEquals(new int[] {1, 2, 3, 0}, PackedBlockData.unpackLitematica(new long[] {packed}, 2, 4));
    }

    @Test
    void entriesMaySpanTwoLongs() {
        // 13 entries of 5 bits: entry 12 occupies bits 60..64, so its top bit is bit 0 of the second long.
        long first = 0b1011L << 60;
        long second = 0b1L;
        int[] values = PackedBlockData.unpackLitematica(new long[] {first, second}, 5, 13);
        assertEquals(0b11011, values[12]);
    }

    @Test
    void packAndUnpackRoundTrip() {
        int[] values = new int[100];
        for (int index = 0; index < values.length; index++) {
            values[index] = (index * 7) % 23;
        }
        long[] packed = PackedBlockData.packLitematica(values, 5);
        assertEquals(8, packed.length);
        assertArrayEquals(values, PackedBlockData.unpackLitematica(packed, 5, values.length));
    }

    @Test
    void tooFewLongsIsAnError() {
        assertThrows(IllegalArgumentException.class, () -> PackedBlockData.unpackLitematica(new long[1], 5, 13));
    }

    @Test
    void varintsUseSevenBitsPerByte() {
        assertArrayEquals(new byte[] {0, 127, (byte) 0xAC, 0x02}, PackedBlockData.writeVarints(new int[] {0, 127, 300}));
        assertArrayEquals(new int[] {0, 127, 300},
                PackedBlockData.readVarints(new byte[] {0, 127, (byte) 0xAC, 0x02}, 3));
    }

    @Test
    void truncatedVarintsAreAnError() {
        assertThrows(IllegalArgumentException.class, () -> PackedBlockData.readVarints(new byte[] {(byte) 0x80}, 1));
    }
}
