package com.pikselblok.pikselagent.combat;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.motion.AgentEntitySelector;
import com.pikselblok.pikselagent.motion.MotionJob;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** One /combat/fight request and its tally. Client thread only. */
final class CombatJob extends MotionJob {
    enum Mode {
        MELEE,
        BOW
    }

    record Settings(AgentEntitySelector selector, Mode mode, long durationMillis, boolean untilDead, boolean strafe,
            double keepDistance, boolean useShield, double retreatHealth, boolean switchWeapon) {}

    final Settings settings;
    @Nullable Integer targetId;
    String targetDescription = "none yet";
    double lastTargetHealth = Double.NaN;
    double targetMaxHealth = Double.NaN;
    double damageObserved;
    int attacks;
    int shots;
    String activity = "starting";
    int strafeSign;
    int ticksOnStrafeSide;
    int strafeSwitchAfterTicks = CombatTactics.MIN_STRAFE_TICKS;
    int sprintResetTicks;
    int ticksSinceRelease = 100;
    boolean weaponChosen;
    int weaponSlot = -1;
    double lastDistance;
    double aimErrorDegrees;
    double lastTargetX = Double.NaN;
    double lastTargetY;
    double lastTargetZ;
    double targetVelocityX;
    double targetVelocityY;
    double targetVelocityZ;

    CombatJob(String id, Settings settings) {
        // The pilot ends the fight at durationMillis itself; the runner's timeout is only a backstop.
        super(id, settings.durationMillis() + 5_000L);
        this.settings = settings;
    }

    @Override
    protected void addDetails(JsonObject status) {
        status.addProperty("mode", settings.mode().name().toLowerCase(Locale.ROOT));
        status.addProperty("until", settings.untilDead() ? "dead" : "timeout");
        status.addProperty("target", targetDescription);
        if (targetId != null) {
            status.addProperty("targetId", targetId);
        }
        if (!Double.isNaN(lastTargetHealth)) {
            status.addProperty("targetHealth", roundToHundredths(lastTargetHealth));
            status.addProperty("targetMaxHealth", roundToHundredths(targetMaxHealth));
        }
        status.addProperty("damageObserved", roundToHundredths(damageObserved));
        status.addProperty("attacks", attacks);
        status.addProperty("shots", shots);
        status.addProperty("activity", activity);
        status.addProperty("distance", roundToHundredths(lastDistance));
        status.addProperty("aimErrorDegrees", roundToHundredths(aimErrorDegrees));
        status.addProperty("weaponSlot", weaponSlot);
    }
}
