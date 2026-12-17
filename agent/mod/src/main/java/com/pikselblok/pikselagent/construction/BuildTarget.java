package com.pikselblok.pikselagent.construction;

import com.google.gson.JsonObject;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** One cell of a build and its progress. Progress fields are touched on the client thread only. */
final class BuildTarget {
    enum Status {
        PENDING,
        DONE,
        FAILED,
        SKIPPED;

        String jsonName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    final BlockPos position;
    final BlockState state;
    final BlockStateText text;
    final BlockStateText firstClickText;
    final Item item;
    final String itemId;
    final int itemCount;
    final BuildOrder.Kind kind;

    Status status = Status.PENDING;
    int placeAttempts;
    int stackClicks;
    boolean repaired;
    /** Set when a wrong block was placed: break it once and place again. */
    boolean breakRequested;
    /** job.placed when no click could give this state; retried once something new is placed. */
    int impossibleAtPlacedCount = -1;
    @Nullable String error;

    BuildTarget(BlockPos position, BlockState state, BlockStateText text, Item item, String itemId,
            BuildOrder.Kind kind) {
        this.position = position;
        this.state = state;
        this.text = text;
        this.firstClickText = BuildStateRules.firstClickState(text);
        this.item = item;
        this.itemId = itemId;
        this.itemCount = BuildStateRules.itemCount(text);
        this.kind = kind;
    }

    boolean isPending() {
        return status == Status.PENDING;
    }

    void fail(Status finalStatus, String reason) {
        status = finalStatus;
        error = reason;
    }

    JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("x", position.getX());
        json.addProperty("y", position.getY());
        json.addProperty("z", position.getZ());
        json.addProperty("block", text.format());
        json.addProperty("item", itemId);
        return json;
    }
}
