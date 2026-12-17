package com.pikselblok.pikselagent.construction;

import java.util.List;

/** An NBT list: its element tag id (see {@link NbtCodec}) and the elements, all of that type. */
record NbtList(byte elementType, List<Object> elements) {
    NbtList {
        elements = List.copyOf(elements);
    }

    NbtCompound compoundAt(int index) {
        if (elements.get(index) instanceof NbtCompound compound) {
            return compound;
        }
        throw new IllegalArgumentException("NBT list element " + index + " is not a compound");
    }

    int intAt(int index) {
        if (elements.get(index) instanceof Integer value) {
            return value;
        }
        throw new IllegalArgumentException("NBT list element " + index + " is not an int");
    }

    int size() {
        return elements.size();
    }
}
