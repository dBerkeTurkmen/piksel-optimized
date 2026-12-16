package com.pikselblok.pikselagent.events;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.PacketDirection;
import com.pikselblok.pikselagent.PacketTap;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.level.GameType;

/** Events derived from packets; runs on Netty threads, so it only reads packet fields. */
final class PacketEventSource implements PacketTap.Listener {
    private final EventLog log;
    private final PacketEventState state;

    PacketEventSource(EventLog log, PacketEventState state) {
        this.log = log;
        this.state = state;
    }

    void register() {
        PacketTap.addListener(this);
    }

    @Override
    public void onPacket(PacketDirection direction, String phase, Packet<?> packet) {
        if (direction == PacketDirection.OUTBOUND) {
            if (packet instanceof ServerboundContainerClosePacket close) {
                log.add(EventTypes.SCREEN_CLOSED, containerClosed(close.getContainerId(), "client"));
            }
            return;
        }
        switch (packet) {
            case ClientboundLoginPacket login -> state.startNewConnection(
                    login.commonPlayerSpawnInfo().dimension().identifier().toString());
            case ClientboundDisconnectPacket disconnect -> state.rememberDisconnectReason(disconnect.reason().getString());
            case ClientboundRespawnPacket respawn -> onRespawn(respawn);
            case ClientboundPlayerInfoUpdatePacket update -> onPlayerInfoUpdate(update);
            case ClientboundPlayerInfoRemovePacket remove -> remove.profileIds().forEach(this::onPlayerUnlisted);
            case ClientboundSetTitleTextPacket title -> log.add(EventTypes.TITLE, textOf(title.text()));
            case ClientboundSetSubtitleTextPacket subtitle -> log.add(EventTypes.SUBTITLE, textOf(subtitle.text()));
            case ClientboundSetActionBarTextPacket actionBar -> log.add(EventTypes.ACTION_BAR, textOf(actionBar.text()));
            case ClientboundClearTitlesPacket clear -> onTitlesCleared(clear);
            case ClientboundPlayerCombatKillPacket kill -> onDeath(kill);
            case ClientboundPlayerPositionPacket position -> onTeleported(position);
            case ClientboundGameEventPacket gameEvent -> onGameEvent(gameEvent);
            case ClientboundSetExperiencePacket experience -> onExperience(experience);
            case ClientboundOpenScreenPacket open -> onScreenOpened(open);
            case ClientboundContainerClosePacket close ->
                    log.add(EventTypes.SCREEN_CLOSED, containerClosed(close.getContainerId(), "server"));
            case ClientboundAddEntityPacket add -> onEntityAdded(add);
            case ClientboundRemoveEntitiesPacket remove -> GameVersionBridge.removedEntityIds(remove).forEach(this::onEntityRemoved);
            default -> {}
        }
    }

    private void onRespawn(ClientboundRespawnPacket respawn) {
        String dimension = respawn.commonPlayerSpawnInfo().dimension().identifier().toString();
        String previous = state.dimension.getAndSet(dimension);
        state.playerEntityUuidsById.clear();
        JsonObject respawned = new JsonObject();
        respawned.addProperty("dimension", dimension);
        log.add(EventTypes.RESPAWN, respawned);
        if (!previous.equals(dimension)) {
            JsonObject changed = new JsonObject();
            changed.addProperty("from", previous);
            changed.addProperty("to", dimension);
            log.add(EventTypes.DIMENSION_CHANGE, changed);
        }
    }

    private void onPlayerInfoUpdate(ClientboundPlayerInfoUpdatePacket update) {
        if (!update.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER)) {
            return;
        }
        for (ClientboundPlayerInfoUpdatePacket.Entry entry : update.newEntries()) {
            String name = entry.profile().name();
            state.playerNamesByUuid.put(entry.profileId(), name);
            log.add(EventTypes.PLAYER_LISTED, playerPayload(name, entry.profileId()));
        }
    }

    private void onPlayerUnlisted(UUID uuid) {
        String name = state.nameOf(uuid);
        state.playerNamesByUuid.remove(uuid);
        log.add(EventTypes.PLAYER_UNLISTED, playerPayload(name, uuid));
    }

    private void onTitlesCleared(ClientboundClearTitlesPacket clear) {
        JsonObject payload = new JsonObject();
        payload.addProperty("resetTimes", clear.shouldResetTimes());
        log.add(EventTypes.TITLE_CLEARED, payload);
    }

    private void onDeath(ClientboundPlayerCombatKillPacket kill) {
        JsonObject payload = new JsonObject();
        payload.addProperty("message", kill.message().getString());
        log.add(EventTypes.DEATH, payload);
    }

    private void onTeleported(ClientboundPlayerPositionPacket position) {
        JsonObject payload = new JsonObject();
        payload.addProperty("x", position.change().position().x());
        payload.addProperty("y", position.change().position().y());
        payload.addProperty("z", position.change().position().z());
        payload.addProperty("relative", !position.relatives().isEmpty());
        log.add(EventTypes.TELEPORTED, payload);
    }

    private void onGameEvent(ClientboundGameEventPacket gameEvent) {
        if (gameEvent.getEvent() != ClientboundGameEventPacket.CHANGE_GAME_MODE) {
            return;
        }
        JsonObject payload = new JsonObject();
        payload.addProperty("gameMode", GameType.byId((int) gameEvent.getParam()).getName());
        log.add(EventTypes.GAME_MODE_CHANGE, payload);
    }

    private void onExperience(ClientboundSetExperiencePacket experience) {
        int previousLevel = state.experienceLevel.getAndSet(experience.getExperienceLevel());
        if (experience.getExperienceLevel() > previousLevel && previousLevel > 0) {
            JsonObject payload = new JsonObject();
            payload.addProperty("level", experience.getExperienceLevel());
            log.add(EventTypes.LEVEL_UP, payload);
        }
    }

    private void onScreenOpened(ClientboundOpenScreenPacket open) {
        JsonObject payload = new JsonObject();
        payload.addProperty("containerId", open.getContainerId());
        payload.addProperty("menuType", String.valueOf(BuiltInRegistries.MENU.getKey(open.getType())));
        payload.addProperty("title", open.getTitle().getString());
        log.add(EventTypes.SCREEN_OPENED, payload);
    }

    private void onEntityAdded(ClientboundAddEntityPacket add) {
        if (add.getType() != GameVersionBridge.playerEntityType()) {
            return;
        }
        state.playerEntityUuidsById.put(add.getId(), add.getUUID());
        JsonObject payload = playerPayload(state.nameOf(add.getUUID()), add.getUUID());
        payload.addProperty("x", add.getX());
        payload.addProperty("y", add.getY());
        payload.addProperty("z", add.getZ());
        log.add(EventTypes.PLAYER_ENTITY_SPAWNED, payload);
    }

    private void onEntityRemoved(int entityId) {
        UUID uuid = state.playerEntityUuidsById.remove(entityId);
        if (uuid != null) {
            log.add(EventTypes.PLAYER_ENTITY_REMOVED, playerPayload(state.nameOf(uuid), uuid));
        }
    }

    private static JsonObject containerClosed(int containerId, String closedBy) {
        JsonObject payload = new JsonObject();
        payload.addProperty("containerId", containerId);
        payload.addProperty("by", closedBy);
        return payload;
    }

    private static JsonObject playerPayload(String name, UUID uuid) {
        JsonObject payload = new JsonObject();
        payload.addProperty("name", name);
        payload.addProperty("uuid", uuid.toString());
        return payload;
    }

    private static JsonObject textOf(Component text) {
        return ClientEventSource.textPayload(text.getString());
    }
}
