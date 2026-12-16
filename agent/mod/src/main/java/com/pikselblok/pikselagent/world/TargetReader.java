package com.pikselblok.pikselagent.world;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What the crosshair points at, optionally with a longer reach than the game's own pick. Client thread only. */
final class TargetReader {
    private TargetReader() {}

    static JsonObject read(Minecraft minecraft, double reach) {
        ClientLevel level = WorldAccess.requireLevel(minecraft);
        Entity viewer = minecraft.getCameraEntity();
        if (viewer == null) {
            throw new IllegalStateException("no camera entity");
        }
        // Without a reach the game's own pick is what the player sees; it may be null before the first tick.
        HitResult hit = reach <= 0 ? minecraft.hitResult : rayCast(level, viewer, reach);
        JsonObject json = new JsonObject();
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            json.addProperty("type", "block");
            json.add("block", BlockJson.at(level, blockHit.getBlockPos()));
            json.addProperty("face", blockHit.getDirection().getName());
        } else if (hit instanceof EntityHitResult entityHit) {
            json.addProperty("type", "entity");
            json.add("entity", EntityJson.of(entityHit.getEntity(), viewer));
        } else {
            json.addProperty("type", "miss");
            return json;
        }
        Vec3 location = hit.getLocation();
        JsonObject hitPoint = new JsonObject();
        hitPoint.addProperty("x", location.x);
        hitPoint.addProperty("y", location.y);
        hitPoint.addProperty("z", location.z);
        json.add("hitPoint", hitPoint);
        json.addProperty("distance", viewer.getEyePosition().distanceTo(location));
        return json;
    }

    private static HitResult rayCast(ClientLevel level, Entity viewer, double reach) {
        Vec3 from = viewer.getEyePosition();
        Vec3 look = viewer.getViewVector(1.0F);
        Vec3 to = from.add(look.scale(reach));
        BlockHitResult blockHit = level.clip(
                new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, viewer));
        double blockDistanceSquared = blockHit.getType() == HitResult.Type.MISS
                ? reach * reach
                : from.distanceToSqr(blockHit.getLocation());
        AABB searchArea = viewer.getBoundingBox().expandTowards(look.scale(reach)).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                viewer, from, to, searchArea, entity -> !entity.isSpectator() && entity.isPickable(),
                blockDistanceSquared);
        return entityHit != null ? entityHit : blockHit;
    }
}
