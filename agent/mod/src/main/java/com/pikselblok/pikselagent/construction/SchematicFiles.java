package com.pikselblok.pikselagent.construction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Picks the parser for a schematic file: by extension, else by the fields of its root compound. */
final class SchematicFiles {
    private SchematicFiles() {}

    static Schematic read(Path file) {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException exception) {
            throw new IllegalArgumentException("cannot read " + file + ": " + exception.getMessage(), exception);
        }
        return parse(file.getFileName().toString(), bytes);
    }

    static Schematic parse(String fileName, byte[] bytes) {
        NbtCompound root = NbtCodec.read(bytes);
        String lowerName = fileName.toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(".litematic") || root.has("Regions")) {
            return LitematicFormat.read(root);
        }
        if (lowerName.endsWith(".schem") || lowerName.endsWith(".schematic") || root.has("Schematic")
                || root.has("BlockData")) {
            if (root.has("Blocks") && !root.has("Schematic") && !root.has("Version")) {
                throw new IllegalArgumentException("old MCEdit .schematic files (numeric block ids) are not supported");
            }
            return SpongeSchematicFormat.read(root);
        }
        if (lowerName.endsWith(".nbt") || (root.has("palette") || root.has("palettes")) && root.has("blocks")) {
            return StructureNbtFormat.read(root);
        }
        throw new IllegalArgumentException("unknown schematic format of " + fileName
                + " (supported: .schem Sponge v2/v3, .litematic, structure .nbt)");
    }
}
