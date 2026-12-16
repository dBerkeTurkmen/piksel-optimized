package com.pikselblok.pikselagent.screen.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read access to the HUD's private title, action bar and item-name state; on 1.21.11 they live on Gui. */
@Mixin(Gui.class)
public interface HudAccessor {
    @Accessor("title")
    @Nullable Component pikselblok$title();

    @Accessor("subtitle")
    @Nullable Component pikselblok$subtitle();

    @Accessor("titleTime")
    int pikselblok$titleTime();

    @Accessor("titleFadeInTime")
    int pikselblok$titleFadeInTime();

    @Accessor("titleStayTime")
    int pikselblok$titleStayTime();

    @Accessor("titleFadeOutTime")
    int pikselblok$titleFadeOutTime();

    @Accessor("overlayMessageString")
    @Nullable Component pikselblok$overlayMessage();

    @Accessor("overlayMessageTime")
    int pikselblok$overlayMessageTime();

    @Accessor("toolHighlightTimer")
    int pikselblok$toolHighlightTimer();

    @Accessor("lastToolHighlight")
    ItemStack pikselblok$lastToolHighlight();
}
