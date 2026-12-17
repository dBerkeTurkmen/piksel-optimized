package com.pikselblok.pikselagent.combat;

import com.pikselblok.pikselagent.motion.AgentEntitySelector;
import com.pikselblok.pikselagent.motion.AimMath;
import com.pikselblok.pikselagent.motion.AimRotation;
import com.pikselblok.pikselagent.motion.HeldKeys;
import com.pikselblok.pikselagent.motion.MotionJob;
import com.pikselblok.pikselagent.motion.MotionJobRunner;
import java.util.SplittableRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Fights one entity with real inputs: tracks it with smooth aim every tick, clicks the attack key only when the
 * crosshair is on it, it is in reach and the cooldown is (nearly) full, W-taps between hits, strafes, blocks with an
 * offhand shield during the cooldown, backs off at low health. Bow mode draws fully and releases with lead and gravity
 * compensation. Movement keys and the shared target bookkeeping live here; archery details in {@link ArcheryPilot}.
 */
final class CombatPilot implements MotionJobRunner.Ticker<CombatJob> {
    private static final double TARGET_SEARCH_RADIUS = 32;
    private static final double TARGET_ESCAPE_DISTANCE = 48;
    private static final double FACING_TOLERANCE_DEGREES = 25;

    private final SplittableRandom random = new SplittableRandom();

    @Override
    public void tick(Minecraft minecraft, LocalPlayer player, CombatJob job, HeldKeys keys) {
        ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        if (job.elapsedMillis() >= job.settings.durationMillis()) {
            job.finish(job.settings.untilDead() ? MotionJob.State.FAILED : MotionJob.State.DONE,
                    job.settings.untilDead() ? "duration ended before the target died" : "duration elapsed");
            return;
        }
        Entity target = resolveTarget(level, player, job);
        if (target == null) {
            return;
        }
        Vec3 centre = target.getBoundingBox().getCenter();
        trackTargetMotion(job, centre);
        job.lastDistance = player.distanceTo(target);
        if (job.lastDistance > TARGET_ESCAPE_DISTANCE) {
            job.finish(MotionJob.State.FAILED, "target got away (more than 48 blocks)");
            return;
        }
        boolean lowHealth = job.settings.retreatHealth() > 0 && player.getHealth() <= job.settings.retreatHealth();
        updateStrafe(job);
        if (job.settings.mode() == CombatJob.Mode.BOW) {
            ArcheryPilot.tick(minecraft.options, player, job, keys, centre, lowHealth, random);
        } else {
            fightInMelee(minecraft, player, job, keys, target, centre, lowHealth);
        }
    }

    private void fightInMelee(Minecraft minecraft, LocalPlayer player, CombatJob job, HeldKeys keys, Entity target,
            Vec3 centre, boolean lowHealth) {
        Options options = minecraft.options;
        if (job.settings.switchWeapon() && !job.weaponChosen) {
            job.weaponSlot = WeaponChooser.bestMeleeSlot(player);
            player.getInventory().setSelectedSlot(job.weaponSlot);
            job.weaponChosen = true;
        }
        Vec3 eye = player.getEyePosition();
        AimRotation wanted = AimMath.rotationTowards(centre.x - eye.x, centre.y - eye.y, centre.z - eye.z);
        AimRotation aim = AimMath.trackStep(new AimRotation(player.getYRot(), player.getXRot()), wanted, 0.5, 35,
                0.4, random);
        player.setYRot((float) aim.yaw());
        player.setXRot((float) aim.pitch());
        job.aimErrorDegrees = AimMath.angularDistance(aim, wanted);

        // hitResult was picked this tick from last tick's rotation; the click is handled next tick.
        boolean crosshairOnTarget = minecraft.hitResult instanceof EntityHitResult entityHit
                && entityHit.getEntity() == target;
        boolean inReach = player.isWithinEntityInteractionRange(target, 0);
        float strength = player.getAttackStrengthScale(0.5f);
        double reach = player.entityInteractionRange();
        boolean raiseShield = CombatTactics.shouldRaiseShield(player.getOffhandItem().is(Items.SHIELD),
                job.settings.useShield(), strength, job.lastDistance, reach);
        keys.set(options.keyUse, raiseShield);
        if (CombatTactics.shouldAttack(strength, crosshairOnTarget, inReach, player.isUsingItem())) {
            HeldKeys.click(options.keyAttack);
            job.attacks++;
            job.sprintResetTicks = player.isSprinting() ? 2 : 0;
        }
        CombatTactics.Movement movement = CombatTactics.melee(job.lastDistance, reach, job.settings.keepDistance(),
                lowHealth, job.settings.strafe() ? job.strafeSign : 0, job.sprintResetTicks > 0,
                job.aimErrorDegrees < FACING_TOLERANCE_DEGREES);
        if (job.sprintResetTicks > 0) {
            job.sprintResetTicks--;
        }
        job.activity = lowHealth ? "retreating" : raiseShield ? "blocking" : inReach ? "attacking" : "closing in";
        applyMovement(options, keys, movement);
    }

    static void applyMovement(Options options, HeldKeys keys, CombatTactics.Movement movement) {
        keys.set(options.keyUp, movement.forward());
        keys.set(options.keyDown, movement.back());
        keys.set(options.keyLeft, movement.left());
        keys.set(options.keyRight, movement.right());
        keys.set(options.keySprint, movement.sprint());
    }

    private static @Nullable Entity resolveTarget(ClientLevel level, LocalPlayer player, CombatJob job) {
        Integer lockedId = job.targetId;
        if (lockedId == null) {
            Entity found = job.settings.selector().findNearest(level, player, TARGET_SEARCH_RADIUS);
            if (found == null) {
                job.finish(MotionJob.State.FAILED, "no matching entity within 32 blocks");
                return null;
            }
            job.targetId = found.getId();
            job.targetDescription = AgentEntitySelector.typeId(found) + " \"" + found.getDisplayName().getString()
                    + "\"";
            return found;
        }
        Entity target = level.getEntity(lockedId);
        boolean diedEarlier = !Double.isNaN(job.lastTargetHealth) && job.lastTargetHealth <= 0;
        if (target == null) {
            if (diedEarlier) {
                job.finish(MotionJob.State.DONE, "target died");
            } else {
                job.finish(MotionJob.State.FAILED, "target lost (despawned, teleported or out of view)");
            }
            return null;
        }
        if (target instanceof LivingEntity living) {
            double health = living.getHealth();
            if (!Double.isNaN(job.lastTargetHealth) && health < job.lastTargetHealth) {
                job.damageObserved += job.lastTargetHealth - health;
            }
            job.lastTargetHealth = health;
            job.targetMaxHealth = living.getMaxHealth();
            if (living.isDeadOrDying()) {
                job.finish(MotionJob.State.DONE, "target died");
                return null;
            }
        }
        if (!target.isAlive()) {
            job.finish(MotionJob.State.DONE, "target died");
            return null;
        }
        return target;
    }

    /** Other entities are interpolated on the client, so their delta movement is unreliable: measure it instead. */
    private static void trackTargetMotion(CombatJob job, Vec3 centre) {
        if (!Double.isNaN(job.lastTargetX)) {
            job.targetVelocityX = job.targetVelocityX * 0.5 + (centre.x - job.lastTargetX) * 0.5;
            job.targetVelocityY = job.targetVelocityY * 0.5 + (centre.y - job.lastTargetY) * 0.5;
            job.targetVelocityZ = job.targetVelocityZ * 0.5 + (centre.z - job.lastTargetZ) * 0.5;
        }
        job.lastTargetX = centre.x;
        job.lastTargetY = centre.y;
        job.lastTargetZ = centre.z;
    }

    private void updateStrafe(CombatJob job) {
        if (!job.settings.strafe()) {
            job.strafeSign = 0;
            return;
        }
        int next = CombatTactics.nextStrafeSign(job.strafeSign, job.ticksOnStrafeSide, job.strafeSwitchAfterTicks);
        if (next != job.strafeSign) {
            job.strafeSign = next;
            job.ticksOnStrafeSide = 0;
            job.strafeSwitchAfterTicks = CombatTactics.randomStrafeDuration(random);
        } else {
            job.ticksOnStrafeSide++;
        }
    }
}
