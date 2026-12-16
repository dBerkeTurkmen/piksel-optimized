package com.pikselblok.pikselagent.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;

/** Sign block entity to JSON. Client thread only. */
final class SignJson {
    private SignJson() {}

    static JsonObject textOf(SignBlockEntity sign) {
        JsonObject json = new JsonObject();
        json.add("front", side(GameVersionBridge.signText(sign, true)));
        json.add("back", side(GameVersionBridge.signText(sign, false)));
        json.addProperty("waxed", sign.isWaxed());
        return json;
    }

    static JsonObject located(SignBlockEntity sign, double distance) {
        BlockPos position = sign.getBlockPos();
        JsonObject json = textOf(sign);
        json.addProperty("block", BuiltInRegistries.BLOCK.getKey(sign.getBlockState().getBlock()).toString());
        json.addProperty("x", position.getX());
        json.addProperty("y", position.getY());
        json.addProperty("z", position.getZ());
        json.addProperty("distance", distance);
        return json;
    }

    private static JsonObject side(SignText text) {
        JsonObject json = new JsonObject();
        JsonArray lines = new JsonArray();
        for (Component line : text.getMessages(false)) {
            lines.add(line.getString());
        }
        json.add("lines", lines);
        json.addProperty("color", text.getColor().getName());
        json.addProperty("glowing", text.hasGlowingText());
        return json;
    }
}
