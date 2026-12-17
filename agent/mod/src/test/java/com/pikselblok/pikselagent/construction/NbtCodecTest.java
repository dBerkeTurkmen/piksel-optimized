package com.pikselblok.pikselagent.construction;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class NbtCodecTest {
    @Test
    void everyTagTypeSurvivesAWriteAndRead() {
        NbtCompound inner = new NbtCompound().put("name", "Piksel Çeviri");
        NbtCompound root = new NbtCompound()
                .put("b", (byte) -3)
                .put("s", (short) 40000)
                .put("i", 123456)
                .put("l", Long.MIN_VALUE)
                .put("f", 1.5f)
                .put("d", -2.25)
                .put("bytes", new byte[] {1, 2, 3})
                .put("ints", new int[] {7, -8})
                .put("longs", new long[] {Long.MAX_VALUE, 9})
                .put("list", new NbtList(NbtCodec.INT, List.of(4, 5, 6)))
                .put("empty", new NbtList(NbtCodec.END, List.of()))
                .put("inner", inner);

        NbtCompound read = NbtCodec.read(NbtCodec.writeCompressed("", root));

        assertEquals((byte) -3, read.get("b"));
        assertEquals((short) 40000, read.get("s"));
        assertEquals(40000, read.intValue("s") & 0xFFFF);
        assertEquals(123456, read.intValue("i"));
        assertEquals(Long.MIN_VALUE, read.get("l"));
        assertEquals(1.5f, read.get("f"));
        assertEquals(-2.25, read.get("d"));
        assertArrayEquals(new byte[] {1, 2, 3}, read.byteArray("bytes"));
        assertArrayEquals(new int[] {7, -8}, read.intArray("ints"));
        assertArrayEquals(new long[] {Long.MAX_VALUE, 9}, read.longArray("longs"));
        assertEquals(List.of(4, 5, 6), read.list("list").elements());
        assertEquals(0, read.list("empty").size());
        assertEquals("Piksel Çeviri", read.compound("inner").string("name"));
    }

    @Test
    void readsUncompressedNbtToo() {
        byte[] uncompressed = {NbtCodec.COMPOUND, 0, 0, NbtCodec.INT, 0, 1, 'a', 0, 0, 0, 42, NbtCodec.END};
        assertEquals(42, NbtCodec.read(uncompressed).intValue("a"));
    }

    @Test
    void missingFieldsNameTheField() {
        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> new NbtCompound().compound("Regions"));
        assertEquals("NBT field Regions is missing or not a compound", error.getMessage());
    }

    @Test
    void rejectsANonCompoundRoot() {
        assertThrows(IllegalArgumentException.class, () -> NbtCodec.read(new byte[] {NbtCodec.INT, 0, 0, 0, 0, 0, 1}));
    }
}
