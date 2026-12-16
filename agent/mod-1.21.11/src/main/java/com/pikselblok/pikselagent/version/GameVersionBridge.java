package com.pikselblok.pikselagent.version;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.pikselblok.pikselagent.screen.mixin.HudAccessor;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;
import org.jspecify.annotations.Nullable;

/**
 * Every game API call that differs between the supported Minecraft versions. This is the 1.21.11 implementation;
 * agent/mod has the 26.x copy with the same signatures. Keep both in step.
 */
public final class GameVersionBridge {
    private GameVersionBridge() {}

    public static @Nullable Screen currentScreen(Minecraft minecraft) {
        return minecraft.screen;
    }

    public static void setScreen(Minecraft minecraft, @Nullable Screen screen) {
        minecraft.setScreen(screen);
    }

    // 1.21.11 has no Hud object; F1 just flips this option.
    public static boolean isHudHidden(Minecraft minecraft) {
        return minecraft.options.hideGui;
    }

    public static void toggleHud(Minecraft minecraft) {
        minecraft.options.hideGui = !minecraft.options.hideGui;
    }

    public static HudAccessor hudAccessor(Minecraft minecraft) {
        return (HudAccessor) minecraft.gui;
    }

    public static BossHealthOverlay bossOverlay(Minecraft minecraft) {
        return minecraft.gui.getBossOverlay();
    }

    public static PlayerTabOverlay tabList(Minecraft minecraft) {
        return minecraft.gui.getTabList();
    }

    public static void clickContainerSlot(
            MultiPlayerGameMode gameMode,
            int containerId,
            int slot,
            int button,
            ContainerClickType clickType,
            Player player) {
        gameMode.handleInventoryMouseClick(containerId, slot, button, ClickType.valueOf(clickType.name()), player);
    }

    public static IntList removedEntityIds(ClientboundRemoveEntitiesPacket packet) {
        return packet.getEntityIds();
    }

    public static EntityType<?> playerEntityType() {
        return EntityType.PLAYER;
    }

    /** The packet the vanilla client sends when the player attacks; before 26.x that is the arm swing. */
    public static Packet<?> punchPacket() {
        return new ServerboundSwingPacket(InteractionHand.MAIN_HAND);
    }

    public static @Nullable DisplaySlot teamSidebarSlot(PlayerTeam team) {
        ChatFormatting color = team.getColor();
        return color.isColor() ? DisplaySlot.teamColorToSlot(color) : null;
    }

    public static SignText signText(SignBlockEntity sign, boolean front) {
        return sign.getText(front);
    }

    public static void forEachBlockProperty(BlockState state, BiConsumer<String, String> nameAndValue) {
        state.getValues().forEach((property, value) -> nameAndValue.accept(property.getName(), valueName(property, value)));
    }

    private static <T extends Comparable<T>> String valueName(Property<T> property, Comparable<?> value) {
        return property.getName(property.getValueClass().cast(value));
    }

    public static String itemId(ItemStack stack) {
        return stack.getItemHolder().getRegisteredName();
    }

    public static RenderTarget mainRenderTarget(Minecraft minecraft) {
        return minecraft.getMainRenderTarget();
    }

    public static List<RenderSection> visibleSections(LevelRenderer levelRenderer) {
        return levelRenderer.getVisibleSections();
    }

    // 1.21.11 sets a section's mesh only after its upload finished, so a compiled mesh is always on the GPU.
    public static boolean layerUploaded(CompiledSectionMesh mesh, ChunkSectionLayer layer) {
        return true;
    }

    public static boolean hasDayClock(ClientLevel level) {
        return !level.dimensionType().hasFixedTime();
    }

    public static long dayClockTicks(ClientLevel level) {
        return level.getDayTime();
    }

    public static Biome.Precipitation precipitationAt(ClientLevel level, BlockPos position) {
        return level.precipitationAt(position);
    }

    // The 1.21.11 login packet does not carry the online-mode flag.
    public static @Nullable Boolean onlineMode(ClientboundLoginPacket login) {
        return null;
    }

    // A maximized window ignores size requests until it is restored.
    public static void resizeWindow(Window window, int width, int height) {
        GLFW.glfwRestoreWindow(window.handle());
        GLFW.glfwSetWindowSize(window.handle(), width, height);
    }

    // Before 26.x the vanilla client sends the positioned interaction first and the plain one only if that did nothing.
    public static InteractionResult interactWithEntity(
            MultiPlayerGameMode gameMode, Player player, Entity target, EntityHitResult hit, InteractionHand hand) {
        InteractionResult result = gameMode.interactAt(player, target, hit, hand);
        return result.consumesAction() ? result : gameMode.interact(player, target, hand);
    }

    public static void applyGuiScaleOption(Minecraft minecraft) {
        minecraft.resizeDisplay();
    }
}
