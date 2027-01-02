package net.tracen.umapyoi.race;

import java.util.List;

import net.minecraft.util.Mth;
import net.tracen.umapyoi.UmapyoiConfig;

/** What one percent of grade does to this runner's speed, acceleration and sprint cost, as fractions. */
record RaceSlope(double upSpeed, double upAccel, double upCost, double downSpeed, double downCost) {
    /**
     * @param climbSpeed the speed lost uphill is multiplied by this (skills)
     * @param climbCost  and the extra stamina spent there by this
     */
    static RaceSlope of(RaceStats stats, double climbSpeed, double climbCost) {
        return new RaceSlope(climbSpeed * rate(UmapyoiConfig.RACE_SLOPE_UP_SPEED.get(), stats.power()),
                rate(UmapyoiConfig.RACE_SLOPE_UP_ACCEL.get(), stats.power()),
                climbCost * rate(UmapyoiConfig.RACE_SLOPE_UP_COST.get(), stats.guts()),
                rate(UmapyoiConfig.RACE_SLOPE_DOWN_SPEED.get(), stats.wisdom()),
                rate(UmapyoiConfig.RACE_SLOPE_DOWN_COST.get(), stats.wisdom()));
    }

    /** @param percents at the lowest stat and at 1; a stat above 1 goes on, but never past 0 */
    private static double rate(List<? extends Double> percents, double stat) {
        return Math.max(0, Mth.lerp(stat, UmapyoiConfig.entry(percents, 0, 0), UmapyoiConfig.entry(percents, 1, 0))) / 100;
    }

    double speed(double grade) {
        return 1 - grade * (grade > 0 ? upSpeed : downSpeed);
    }

    double accel(double grade) {
        return grade > 0 ? Math.max(0.3, 1 - grade * upAccel) : 1;
    }

    double cost(double grade) {
        return grade > 0 ? 1 + grade * upCost : Math.max(0.4, 1 + grade * downCost);
    }
}
