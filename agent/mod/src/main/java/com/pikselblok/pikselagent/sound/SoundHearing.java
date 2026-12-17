package com.pikselblok.pikselagent.sound;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.events.EventLog;
import com.pikselblok.pikselagent.events.EventTypes;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Turns every started sound into a {@link HeardSound} in the sound log and a rate-limited "sound" event. */
final class SoundHearing implements SoundPlayObserver {
    private static final long REPEAT_WINDOW_MILLIS = 2000;
    private static final int REPEAT_CELL_BLOCKS = 16;

    private final SoundLog soundLog;
    private final EventLog eventLog;
    private final SoundRepeatLimiter repeatLimiter = new SoundRepeatLimiter(REPEAT_WINDOW_MILLIS);

    SoundHearing(SoundLog soundLog, EventLog eventLog) {
        this.soundLog = soundLog;
        this.eventLog = eventLog;
    }

    @Override
    public void onSoundPlayed(SoundInstance sound, WeighedSoundEvents soundEvent, float range) {
        LocalPlayer player = Minecraft.getInstance().player;
        long now = System.currentTimeMillis();
        @Nullable Component subtitleComponent = soundEvent.getSubtitle();
        @Nullable String subtitle = subtitleComponent == null ? null : subtitleComponent.getString();
        boolean relative = sound.isRelative();
        double deltaX = relative || player == null ? sound.getX() : sound.getX() - player.getX();
        double deltaY = relative || player == null ? sound.getY() : sound.getY() - player.getEyeY();
        double deltaZ = relative || player == null ? sound.getZ() : sound.getZ() - player.getZ();
        boolean positioned = !relative && player != null;
        double distance = positioned ? Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ) : 0;
        double relativeYaw = positioned ? SoundDirection.relativeYawDegrees(player.getYRot(), deltaX, deltaZ) : 0;
        String direction = positioned ? SoundDirection.label(relativeYaw) : "self";
        HeardSound heard = soundLog.add(sequence -> new HeardSound(
                sequence,
                now,
                sound.getIdentifier().toString(),
                sound.getSource().getName(),
                sound.getX(),
                sound.getY(),
                sound.getZ(),
                !positioned,
                distance,
                relativeYaw,
                direction,
                positioned ? deltaY : 0,
                sound.getVolume(),
                sound.getPitch(),
                range,
                sound.isLooping(),
                subtitle));
        OptionalInt skippedRepeats = repeatLimiter.admit(repeatKey(heard), now);
        if (skippedRepeats.isPresent()) {
            JsonObject payload = SoundJson.toJson(heard);
            payload.addProperty("repeats", skippedRepeats.getAsInt());
            eventLog.add(EventTypes.SOUND, payload);
        }
    }

    private static String repeatKey(HeardSound heard) {
        return heard.id() + "@" + Math.floorDiv((long) Math.floor(heard.x()), REPEAT_CELL_BLOCKS)
                + "," + Math.floorDiv((long) Math.floor(heard.y()), REPEAT_CELL_BLOCKS)
                + "," + Math.floorDiv((long) Math.floor(heard.z()), REPEAT_CELL_BLOCKS);
    }
}
