package com.pikselblok.pikselagent.combat;

import com.pikselblok.pikselagent.motion.AimMath;
import com.pikselblok.pikselagent.motion.AimRotation;
import com.pikselblok.pikselagent.motion.HeldKeys;
import com.pikselblok.pikselagent.motion.MotionJob;
import java.util.random.RandomGenerator;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Bow mode of /combat/fight: hold the use key to a full draw, aim with lead, release only when on the solution. */
final class ArcheryPilot {
    private static final int FULL_DRAW_TICKS = 20;
    private static final int TICKS_BETWEEN_SHOTS = 3;
    private static final double RELEASE_AIM_ERROR_DEGREES = 1.0;
    /** Arrows leave from just below the eyes. */
    private static final double ARROW_SPAWN_BELOW_EYE = 0.1;

    private ArcheryPilot() {}

    static void tick(Options options, LocalPlayer player, CombatJob job, HeldKeys keys, Vec3 centre,
            boolean lowHealth, RandomGenerator random) {
        int bowSlot = WeaponChooser.hotbarSlotOf(player, Items.BOW);
        if (bowSlot < 0) {
            job.finish(MotionJob.State.FAILED, "bow mode needs a bow in the hotbar");
            return;
        }
        if (player.getInventory().getSelectedSlot() != bowSlot) {
            player.getInventory().setSelectedSlot(bowSlot);
        }
        job.weaponSlot = bowSlot;
        ItemStack bow = player.getInventory().getItem(bowSlot);
        if (player.getProjectile(bow).isEmpty()) {
            job.finish(MotionJob.State.FAILED, "bow mode needs arrows in the inventory");
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 shooterVelocity = player.getDeltaMovement();
        BallisticSolver.Solution solution = BallisticSolver.solve(
                centre.x - eye.x, centre.y - (eye.y - ARROW_SPAWN_BELOW_EYE), centre.z - eye.z,
                job.targetVelocityX, job.targetVelocityY, job.targetVelocityZ,
                shooterVelocity.x, player.onGround() ? 0.0 : shooterVelocity.y, shooterVelocity.z,
                BallisticSolver.FULL_DRAW_ARROW_SPEED);
        AimRotation wanted = solution == null
                ? AimMath.rotationTowards(centre.x - eye.x, centre.y - eye.y, centre.z - eye.z)
                : new AimRotation(solution.yaw(), solution.pitch());
        AimRotation aim = AimMath.trackStep(new AimRotation(player.getYRot(), player.getXRot()), wanted, 0.5, 30,
                0.0, random);
        player.setYRot((float) aim.yaw());
        player.setXRot((float) aim.pitch());
        job.aimErrorDegrees = AimMath.angularDistance(aim, wanted);

        job.ticksSinceRelease++;
        boolean fullyDrawn = player.isUsingItem() && player.getTicksUsingItem() >= FULL_DRAW_TICKS;
        boolean release = fullyDrawn && solution != null && job.aimErrorDegrees < RELEASE_AIM_ERROR_DEGREES;
        if (release) {
            // Letting go of the use key is what fires: the game releases the bow when the key is up.
            keys.set(options.keyUse, false);
            job.shots++;
            job.ticksSinceRelease = 0;
        } else {
            keys.set(options.keyUse, job.ticksSinceRelease >= TICKS_BETWEEN_SHOTS);
        }
        // Out of range: walk in while drawing rather than holding still.
        double keepDistance = solution == null
                ? Math.max(4.0, Math.min(job.lastDistance - 5.0, 15.0))
                : job.settings.keepDistance();
        CombatTactics.Movement movement = CombatTactics.archery(job.lastDistance, keepDistance, lowHealth,
                job.settings.strafe() ? job.strafeSign : 0);
        job.activity = lowHealth ? "retreating" : solution == null ? "out of range, closing in"
                : fullyDrawn ? "aiming" : "drawing";
        CombatPilot.applyMovement(options, keys, movement);
    }
}
