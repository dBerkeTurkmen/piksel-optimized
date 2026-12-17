package com.pikselblok.pikselagent.packets.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

// The prediction handler getter is package-private; a hand-built use-item packet needs a real prediction sequence.
@Mixin(ClientLevel.class)
public interface ClientLevelPredictionAccessor {
    @Invoker("getBlockStatePredictionHandler")
    BlockStatePredictionHandler pikselblok$blockStatePredictionHandler();
}
