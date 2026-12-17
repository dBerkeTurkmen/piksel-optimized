package com.pikselblok.pikselagent.packets.mixin;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Connection has no public getter for its Netty channel; raw packet injection needs the pipeline.
@Mixin(Connection.class)
public interface ConnectionChannelAccessor {
    @Accessor("channel")
    Channel pikselblok$channel();
}
