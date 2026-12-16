package com.pikselblok.pikselagent.version;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.pikselblok.pikselagent.screen.mixin.HudAccessor;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.TeamColor;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.sdl.SDLVideo;
import org.jspecify.annotations.Nullable;

/**
 * Game API calls that differed between 1.21.11 and 26.x, kept in one place from when a 1.21.11 build shared
 * these sources. Compiles for 26.3 and 26.4.
 */
public final class GameVersionBridge {
    private GameVersionBridge() {}

    public static @Nullable Screen currentScreen(Minecraft minecraft) {
        return minecraft.gui.screen();
    }

    public static void setScreen(Minecraft minecraft, @Nullable Screen screen) {
        minecraft.gui.setScreen(screen);
    }

    public static boolean isHudHidden(Minecraft minecraft) {
        return minecraft.gui.hud.isHidden();
    }

    public static void toggleHud(Minecraft minecraft) {
        minecraft.gui.hud.toggle();
    }

    public static HudAccessor hudAccessor(Minecraft minecraft) {
        return (HudAccessor) minecraft.gui.hud;
    }

    public static BossHealthOverlay bossOverlay(Minecraft minecraft) {
        return minecraft.gui.hud.getBossOverlay();
    }

    public static PlayerTabOverlay tabList(Minecraft minecraft) {
        return minecraft.gui.hud.getTabList();
    }

    public static void clickContainerSlot(
            MultiPlayerGameMode gameMode,
            int containerId,
            int slot,
            int button,
            ContainerClickType clickType,
            Player player) {
        gameMode.handleContainerInput(containerId, slot, button, ContainerInput.valueOf(clickType.name()), player);
    }

    public static IntList removedEntityIds(ClientboundRemoveEntitiesPacket packet) {
        return packet.entityIds();
    }

    public static EntityType<?> playerEntityType() {
        return EntityTypes.PLAYER;
    }

    /** The packet the vanilla client sends when the player attacks. */
    public static Packet<?> punchPacket() {
        return ServerboundPunchPacket.INSTANCE;
    }

    public static @Nullable DisplaySlot teamSidebarSlot(PlayerTeam team) {
        Optional<TeamColor> color = team.getColor();
        return color.map(TeamColor::displaySlot).orElse(null);
    }

    public static SignText signText(SignBlockEntity sign, boolean front) {
        return sign.getText(front ? SignTextSlot.FRONT : SignTextSlot.BACK);
    }

    public static void forEachBlockProperty(BlockState state, BiConsumer<String, String> nameAndValue) {
        state.getValues().forEach(value -> nameAndValue.accept(value.property().getName(), value.valueName()));
    }

    public static String itemId(ItemStack stack) {
        return stack.typeHolder().getRegisteredName();
    }

    public static RenderTarget mainRenderTarget(Minecraft minecraft) {
        return minecraft.gameRenderer.mainRenderTarget();
    }

    public static List<RenderSection> visibleSections(LevelRenderer levelRenderer) {
        return levelRenderer.visibleSections();
    }

    public static boolean layerUploaded(CompiledSectionMesh mesh, ChunkSectionLayer layer) {
        return mesh.isVertexBufferUploaded(layer);
    }

    public static boolean hasDayClock(ClientLevel level) {
        return level.dimensionType().defaultClock().isPresent();
    }

    public static long dayClockTicks(ClientLevel level) {
        return level.getDefaultClockTime();
    }

    public static Biome.Precipitation precipitationAt(ClientLevel level, BlockPos position) {
        return level.getPrecipitationAt(position);
    }

    public static @Nullable Boolean onlineMode(ClientboundLoginPacket login) {
        return login.onlineMode();
    }

    // A maximized window ignores size requests until it is restored.
    public static void resizeWindow(Window window, int width, int height) {
        SDLVideo.SDL_RestoreWindow(window.handle());
        SDLVideo.SDL_SetWindowSize(window.handle(), width, height);
    }

    public static InteractionResult interactWithEntity(
            MultiPlayerGameMode gameMode, Player player, Entity target, EntityHitResult hit, InteractionHand hand) {
        return gameMode.interact(player, target, hit, hand);
    }

    public static void applyGuiScaleOption(Minecraft minecraft) {
        minecraft.resizeGui();
    }
}
