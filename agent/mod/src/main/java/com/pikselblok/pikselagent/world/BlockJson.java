package com.pikselblok.pikselagent.world;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Block state to JSON. Client thread only. */
final class BlockJson {
    private BlockJson() {}

    static JsonObject stateOf(BlockState state) {
        JsonObject json = new JsonObject();
        json.addProperty("id", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        json.add("properties", propertiesOf(state));
        return json;
    }

    static JsonObject propertiesOf(BlockState state) {
        JsonObject properties = new JsonObject();
        GameVersionBridge.forEachBlockProperty(state, properties::addProperty);
        return properties;
    }

    static JsonObject at(Level level, BlockPos position) {
        BlockState state = level.getBlockState(position);
        JsonObject json = stateOf(state);
        json.addProperty("x", position.getX());
        json.addProperty("y", position.getY());
        json.addProperty("z", position.getZ());
        BlockEntity blockEntity = level.getBlockEntity(position);
        if (blockEntity != null) {
            json.addProperty("blockEntityType",
                    String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType())));
            if (blockEntity instanceof SignBlockEntity sign) {
                json.add("sign", SignJson.textOf(sign));
            }
        }
        return json;
    }
}
