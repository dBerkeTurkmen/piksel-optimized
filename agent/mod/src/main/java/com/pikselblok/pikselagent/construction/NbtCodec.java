package com.pikselblok.pikselagent.construction;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Reads and writes binary NBT (big-endian, modified UTF-8 strings, the format of .schem, .litematic and structure .nbt
 * files). Written here instead of calling the game's NbtIo because NbtIo's signatures and tag getters differ between
 * 1.21.11 and the 26.x releases, and this keeps the schematic parsers free of game types so plain JUnit can test them.
 */
final class NbtCodec {
    static final byte END = 0;
    static final byte BYTE = 1;
    static final byte SHORT = 2;
    static final byte INT = 3;
    static final byte LONG = 4;
    static final byte FLOAT = 5;
    static final byte DOUBLE = 6;
    static final byte BYTE_ARRAY = 7;
    static final byte STRING = 8;
    static final byte LIST = 9;
    static final byte COMPOUND = 10;
    static final byte INT_ARRAY = 11;
    static final byte LONG_ARRAY = 12;
    private static final int MAX_DEPTH = 512;
    private static final int MAX_ARRAY_LENGTH = 64 * 1024 * 1024;

    private NbtCodec() {}

    /** The root compound of gzip-compressed NBT, or of uncompressed NBT when the gzip magic is missing. */
    static NbtCompound read(byte[] fileBytes) {
        boolean gzip = fileBytes.length >= 2 && (fileBytes[0] & 0xFF) == 0x1F && (fileBytes[1] & 0xFF) == 0x8B;
        try (InputStream raw = new ByteArrayInputStream(fileBytes);
                DataInputStream in = new DataInputStream(gzip ? new GZIPInputStream(raw) : raw)) {
            byte rootType = in.readByte();
            if (rootType != COMPOUND) {
                throw new IllegalArgumentException("NBT root is tag type " + rootType + ", not a compound");
            }
            in.readUTF();
            return readCompound(in, 0);
        } catch (IOException exception) {
            throw new IllegalArgumentException("unreadable NBT: " + exception.getMessage(), exception);
        }
    }

    /** Gzip-compressed NBT with one root compound named {@code rootName}. */
    static byte[] writeCompressed(String rootName, NbtCompound root) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeByte(COMPOUND);
            out.writeUTF(rootName);
            writeCompound(out, root, 0);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return bytes.toByteArray();
    }

    private static NbtCompound readCompound(DataInputStream in, int depth) throws IOException {
        checkDepth(depth);
        NbtCompound compound = new NbtCompound();
        while (true) {
            byte type = in.readByte();
            if (type == END) {
                return compound;
            }
            String name = in.readUTF();
            compound.put(name, readPayload(in, type, depth + 1));
        }
    }

    private static Object readPayload(DataInputStream in, byte type, int depth) throws IOException {
        return switch (type) {
            case BYTE -> in.readByte();
            case SHORT -> in.readShort();
            case INT -> in.readInt();
            case LONG -> in.readLong();
            case FLOAT -> in.readFloat();
            case DOUBLE -> in.readDouble();
            case BYTE_ARRAY -> {
                byte[] values = new byte[arrayLength(in)];
                in.readFully(values);
                yield values;
            }
            case STRING -> in.readUTF();
            case LIST -> {
                checkDepth(depth);
                byte elementType = in.readByte();
                int length = arrayLength(in);
                List<Object> elements = new ArrayList<>(Math.min(length, 4096));
                for (int index = 0; index < length; index++) {
                    elements.add(readPayload(in, elementType, depth + 1));
                }
                yield new NbtList(length == 0 ? END : elementType, elements);
            }
            case COMPOUND -> readCompound(in, depth);
            case INT_ARRAY -> {
                int[] values = new int[arrayLength(in)];
                for (int index = 0; index < values.length; index++) {
                    values[index] = in.readInt();
                }
                yield values;
            }
            case LONG_ARRAY -> {
                long[] values = new long[arrayLength(in)];
                for (int index = 0; index < values.length; index++) {
                    values[index] = in.readLong();
                }
                yield values;
            }
            default -> throw new IllegalArgumentException("unknown NBT tag type " + type);
        };
    }

    private static int arrayLength(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_ARRAY_LENGTH) {
            throw new IllegalArgumentException("NBT array length " + length + " out of range");
        }
        return length;
    }

    private static void checkDepth(int depth) {
        if (depth > MAX_DEPTH) {
            throw new IllegalArgumentException("NBT nested deeper than " + MAX_DEPTH);
        }
    }

    private static void writeCompound(DataOutputStream out, NbtCompound compound, int depth) throws IOException {
        checkDepth(depth);
        for (Map.Entry<String, Object> entry : compound.entrySet()) {
            out.writeByte(typeOf(entry.getValue()));
            out.writeUTF(entry.getKey());
            writePayload(out, entry.getValue(), depth + 1);
        }
        out.writeByte(END);
    }

    private static void writePayload(DataOutputStream out, Object value, int depth) throws IOException {
        switch (value) {
            case Byte number -> out.writeByte(number);
            case Short number -> out.writeShort(number);
            case Integer number -> out.writeInt(number);
            case Long number -> out.writeLong(number);
            case Float number -> out.writeFloat(number);
            case Double number -> out.writeDouble(number);
            case byte[] values -> {
                out.writeInt(values.length);
                out.write(values);
            }
            case String text -> out.writeUTF(text);
            case NbtList list -> {
                out.writeByte(list.elementType());
                out.writeInt(list.size());
                for (Object element : list.elements()) {
                    if (typeOf(element) != list.elementType()) {
                        throw new IllegalArgumentException("NBT list mixes element types");
                    }
                    writePayload(out, element, depth + 1);
                }
            }
            case NbtCompound compound -> writeCompound(out, compound, depth);
            case int[] values -> {
                out.writeInt(values.length);
                for (int element : values) {
                    out.writeInt(element);
                }
            }
            case long[] values -> {
                out.writeInt(values.length);
                for (long element : values) {
                    out.writeLong(element);
                }
            }
            default -> throw new IllegalArgumentException("not an NBT value: " + value.getClass().getName());
        }
    }

    static byte typeOf(Object value) {
        return switch (value) {
            case Byte ignored -> BYTE;
            case Short ignored -> SHORT;
            case Integer ignored -> INT;
            case Long ignored -> LONG;
            case Float ignored -> FLOAT;
            case Double ignored -> DOUBLE;
            case byte[] ignored -> BYTE_ARRAY;
            case String ignored -> STRING;
            case NbtList ignored -> LIST;
            case NbtCompound ignored -> COMPOUND;
            case int[] ignored -> INT_ARRAY;
            case long[] ignored -> LONG_ARRAY;
            default -> throw new IllegalArgumentException("not an NBT value: " + value.getClass().getName());
        };
    }
}
