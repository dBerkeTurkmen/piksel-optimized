package com.pikselblok.pikselagent.events;

import java.util.LinkedHashMap;
import java.util.Map;

/** Every event type name with the payload fields an agent can expect. */
public final class EventTypes {
    static final String CHAT = "chat";
    static final String SYSTEM_MESSAGE = "system_message";
    static final String ACTION_BAR = "action_bar";
    static final String JOINED = "joined";
    static final String DISCONNECTED = "disconnected";
    static final String DIMENSION_CHANGE = "dimension_change";
    static final String RESPAWN = "respawn";
    static final String PLAYER_LISTED = "player_listed";
    static final String PLAYER_UNLISTED = "player_unlisted";
    static final String TITLE = "title";
    static final String SUBTITLE = "subtitle";
    static final String TITLE_CLEARED = "title_cleared";
    static final String DEATH = "death";
    static final String HEALTH_CHANGE = "health_change";
    static final String TELEPORTED = "teleported";
    static final String GAME_MODE_CHANGE = "game_mode_change";
    static final String LEVEL_UP = "level_up";
    static final String SCREEN_OPENED = "screen_opened";
    static final String SCREEN_CLOSED = "screen_closed";
    static final String PLAYER_ENTITY_SPAWNED = "player_entity_spawned";
    static final String PLAYER_ENTITY_REMOVED = "player_entity_removed";
    public static final String SOUND = "sound";

    static final Map<String, String> DESCRIPTIONS = describeAll();

    private EventTypes() {}

    private static Map<String, String> describeAll() {
        Map<String, String> descriptions = new LinkedHashMap<>();
        descriptions.put(CHAT, "Player chat message. {text}");
        descriptions.put(SYSTEM_MESSAGE, "Server/system message in the chat window (plugins, commands, join/quit lines). {text}");
        descriptions.put(ACTION_BAR, "Action-bar (overlay) message. {text}");
        descriptions.put(JOINED, "Entered a server or world. {address, dimension}");
        descriptions.put(DISCONNECTED, "Connection ended. {reason}: kick/disconnect text if the server sent one");
        descriptions.put(DIMENSION_CHANGE, "Moved to another dimension/world via respawn packet. {from, to}");
        descriptions.put(RESPAWN, "Respawn packet received, after death or dimension change. {dimension}");
        descriptions.put(PLAYER_LISTED, "A player appeared in the tab list. {name, uuid}");
        descriptions.put(PLAYER_UNLISTED, "A player left the tab list. {name, uuid}");
        descriptions.put(TITLE, "Title text shown on screen. {text}");
        descriptions.put(SUBTITLE, "Subtitle text shown on screen. {text}");
        descriptions.put(TITLE_CLEARED, "Server cleared or reset titles. {resetTimes}");
        descriptions.put(DEATH, "This player died. {message}: death message");
        descriptions.put(HEALTH_CHANGE,
                "Health changed (small changes within about 0.25 s are merged). {from, to, delta}: half-hearts, negative = damage");
        descriptions.put(TELEPORTED, "Server set the player's position (teleport, rubber-banding, join). {x, y, z, relative}");
        descriptions.put(GAME_MODE_CHANGE, "Server changed this player's game mode. {gameMode}");
        descriptions.put(LEVEL_UP, "Experience level increased. {level}");
        descriptions.put(SCREEN_OPENED, "Server opened a container screen. {containerId, menuType, title}");
        descriptions.put(SCREEN_CLOSED, "Container closed by server or client. {containerId, by: server|client}");
        descriptions.put(PLAYER_ENTITY_SPAWNED, "Another player came into render range. {name, uuid, x, y, z}");
        descriptions.put(PLAYER_ENTITY_REMOVED, "Another player left render range or despawned. {name, uuid}");
        descriptions.put(SOUND,
                "The client started a sound; the same sound id within about 16 blocks is reported at most every 2 s"
                        + " (repeats = how many were skipped since the last report; /sounds has every one)."
                        + " {id, category, subtitle?, x, y, z, distance, direction, relativeYaw, volume, pitch, repeats}");
        return descriptions;
    }
}
