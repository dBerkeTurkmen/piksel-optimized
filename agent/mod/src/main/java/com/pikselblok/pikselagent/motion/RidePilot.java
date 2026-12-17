package com.pikselblok.pikselagent.motion;

import java.util.Locale;
import java.util.SplittableRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ItemSteerable;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * Steers the ridden vehicle with the rider's keys and look: boats turn with left/right, horses, camels, pigs and
 * striders go where the rider looks. Horses and camels jump (charged jump key) when blocked. Client thread only.
 */
final class RidePilot implements MotionJobRunner.Ticker<RideJob> {
    enum VehicleKind {
        BOAT,
        JUMPING_MOUNT,
        ITEM_STEERED
    }

    private static final int MAX_DISMOUNT_TICKS = 20;
    private static final int DISMOUNT_SNEAK_TICKS = 3;
    private static final int NO_PROGRESS_TICKS_BEFORE_FAIL = 160;

    private final SplittableRandom random = new SplittableRandom();

    static @Nullable VehicleKind classify(Entity vehicle) {
        if (vehicle instanceof AbstractBoat) {
            return VehicleKind.BOAT;
        }
        if (vehicle instanceof PlayerRideableJumping) {
            return VehicleKind.JUMPING_MOUNT;
        }
        if (vehicle instanceof ItemSteerable) {
            return VehicleKind.ITEM_STEERED;
        }
        return null;
    }

    @Override
    public void tick(Minecraft minecraft, LocalPlayer player, RideJob job, HeldKeys keys) {
        Options options = minecraft.options;
        Entity vehicle = player.getVehicle();
        if (job.settings.mode() == RideJob.Mode.DISMOUNT) {
            if (vehicle == null) {
                job.finish(MotionJob.State.DONE, "dismounted");
                return;
            }
            if (++job.dismountTicks > MAX_DISMOUNT_TICKS) {
                job.finish(MotionJob.State.FAILED, "still riding after sneaking (the server or vehicle prevents it)");
                return;
            }
            keys.set(options.keyShift, job.dismountTicks <= DISMOUNT_SNEAK_TICKS);
            return;
        }
        if (vehicle == null) {
            job.finish(MotionJob.State.FAILED, "not riding anything (dismounted or thrown off)");
            return;
        }
        VehicleKind kind = classify(vehicle);
        job.vehicleDescription = AgentEntitySelector.typeId(vehicle) + " (id " + vehicle.getId() + ")";
        if (kind == null) {
            job.finish(MotionJob.State.FAILED, "cannot steer " + AgentEntitySelector.typeId(vehicle)
                    + ": only boats, horses/donkeys/mules/camels, pigs and striders take rider steering");
            return;
        }
        if (kind == VehicleKind.ITEM_STEERED && !holdsSteeringItem(player)) {
            job.finish(MotionJob.State.FAILED, "hold a carrot on a stick (pig) or warped fungus on a stick (strider)");
            return;
        }
        double dx = job.settings.targetX() - vehicle.getX();
        double dz = job.settings.targetZ() - vehicle.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        job.lastX = vehicle.getX();
        job.lastZ = vehicle.getZ();
        job.lastDistance = distance;
        job.lastSpeed = vehicle.getDeltaMovement().horizontalDistance();
        if (distance <= job.settings.tolerance()) {
            job.finish(MotionJob.State.ARRIVED, "within tolerance of the target");
            return;
        }
        if (distance < job.bestDistance - 0.1) {
            job.bestDistance = distance;
            job.noProgressTicks = 0;
        } else if (++job.noProgressTicks > NO_PROGRESS_TICKS_BEFORE_FAIL) {
            job.finish(MotionJob.State.FAILED, String.format(Locale.ROOT, "no progress for 8 s, %.1f blocks from the"
                    + " target (blocked, unsaddled or untamed mount?)", distance));
            return;
        }
        double desiredYaw = AimMath.rotationTowards(dx, 0, dz).yaw();
        RideSteering.RideKeys rideKeys;
        if (kind == VehicleKind.BOAT) {
            double boatYaw = vehicle.getYRot();
            double turnRate = Double.isNaN(job.lastVehicleYaw) ? 0 : AimMath.wrapDegrees(boatYaw - job.lastVehicleYaw);
            job.lastVehicleYaw = boatYaw;
            rideKeys = RideSteering.boatKeys(AimMath.wrapDegrees(desiredYaw - boatYaw), turnRate, distance,
                    job.lastSpeed, job.settings.tolerance());
            look(player, desiredYaw);
        } else {
            AimRotation aim = look(player, desiredYaw);
            rideKeys = RideSteering.lookSteeredKeys(AimMath.wrapDegrees(desiredYaw - aim.yaw()), distance,
                    job.settings.tolerance());
        }
        boolean jump = false;
        if (kind == VehicleKind.JUMPING_MOUNT) {
            RideSteering.JumpCharge previous = job.jumpCharge;
            job.jumpCharge = RideSteering.nextJumpCharge(previous,
                    vehicle.horizontalCollision && rideKeys.forward(), vehicle.onGround());
            if (previous.chargeTicks() == 0 && job.jumpCharge.chargeTicks() > 0) {
                job.jumps++;
            }
            jump = job.jumpCharge.holdJump();
        }
        keys.set(options.keyUp, rideKeys.forward());
        keys.set(options.keyDown, rideKeys.back());
        keys.set(options.keyLeft, rideKeys.left());
        keys.set(options.keyRight, rideKeys.right());
        keys.set(options.keyJump, jump);
    }

    private AimRotation look(LocalPlayer player, double desiredYaw) {
        AimRotation aim = AimMath.trackStep(new AimRotation(player.getYRot(), player.getXRot()),
                new AimRotation(desiredYaw, 10.0), 0.3, 15, 0, random);
        player.setYRot((float) aim.yaw());
        player.setXRot((float) aim.pitch());
        return aim;
    }

    private static boolean holdsSteeringItem(LocalPlayer player) {
        return player.getMainHandItem().is(Items.CARROT_ON_A_STICK)
                || player.getMainHandItem().is(Items.WARPED_FUNGUS_ON_A_STICK)
                || player.getOffhandItem().is(Items.CARROT_ON_A_STICK)
                || player.getOffhandItem().is(Items.WARPED_FUNGUS_ON_A_STICK);
    }
}
