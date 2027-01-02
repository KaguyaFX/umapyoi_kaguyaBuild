package net.tracen.umapyoi.race;

import java.util.List;
import java.util.Set;

import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.curios.UmaSoulCuriosWrapper;
import net.tracen.umapyoi.utils.Aptitude;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.Position;
import net.tracen.umapyoi.utils.Surface;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * What a soul is worth in a race, kept apart from its survival attributes. Every stat goes through
 * the survival curve (the S-shaped curve with SS+ in the middle), with the soul's growth rate and a
 * race mood multiplier; graduated and active souls both count at full strength for now.
 * <ul>
 * <li>Speed: a race sprint is the plain player's sprint plus the Umamusume bonus: the body (the same
 * +5% as in survival) and the speed stat, capped at {@code race_speed_max_bonus} instead of
 * survival's 0.84, times the aptitude for the race's distance.</li>
 * <li>Stamina: blocks of sprinting, from the stamina stat.</li>
 * <li>Power: acceleration, in blocks per second per second, times the aptitude for the surface; how fast
 * they get away from the gates; and how little speed and acceleration they lose uphill.</li>
 * <li>Guts: how low the stamina line is (below it the speed bonus drops), how much of the bonus is left when stamina runs out,
 * and how little more sprinting costs uphill.</li>
 * <li>Wisdom: how fast skill action points come back in the race world, and how much they gain downhill.</li>
 * </ul>
 *
 * @param bonusRatio     the Umamusume bonus as a fraction of the plain sprint (0.4 = 40% faster)
 * @param stamina        full stamina, in blocks of sprinting
 * @param accel          blocks per second per second
 * @param apRegen        fraction of the usual action point recovery
 * @param emptyFloor     share of the bonus kept with no stamina left
 * @param distanceFactor aptitude for the distance
 * @param surfaceFactor  aptitude for the surface
 * @param mood           the race mood multiplier
 * @param startDash      extra acceleration out of the gates, more with power, in blocks per second per second
 * @param lowLine        below this fraction of the bar the speed bonus drops: lower with more guts
 * @param guts           guts, 1 = {@link #BASELINE}, more above it: how much fights for position and duels give, and stamina uphill
 * @param power          power, 1 = {@link #BASELINE}, more above it: speed and acceleration uphill
 * @param wisdom         wisdom, 1 = {@link #BASELINE}, more above it: speed and stamina downhill
 */
public record RaceStats(Position style, double bonusRatio, double stamina, double accel, double apRegen, double emptyFloor,
        double distanceFactor, double surfaceFactor, double mood, double startDash, double lowLine, double guts, double power, double wisdom) {
    private static final int SPEED = 0, STAMINA = 1, POWER = 2, GUTS = 3, WISDOM = 4;
    /** LG-: the level that counts as 100% for guts, power and wisdom. The grades above it give more than 100%. */
    private static final int BASELINE = 39;
    /** Races count half of a soul's growth rate. */
    private static final double RACE_GROWTH_SHARE = 0.5;

    public static RaceStats of(ItemStack soul, Position style, Surface surface, Distance distance) {
        return of(soul, style, surface, distance, 1);
    }

    /**
     * In a race: its surface, distance and the stats it corrects.
     *
     * @param rival a computer runner, not a player
     */
    public static RaceStats of(ItemStack soul, Position style, RaceSetup setup, double boost, boolean rival) {
        return of(soul, style, setup.surface(), setup.category(), boost, setup.corrected(), setup.aptitudeShift(rival));
    }

    /** @param boost multiplies every stat, like the mood does (computer runners get a little) */
    public static RaceStats of(ItemStack soul, Position style, Surface surface, Distance distance, double boost) {
        return of(soul, style, surface, distance, boost, Set.of());
    }

    /** @param corrected the stats the race counts a little higher ({@code race_stat_correction}) */
    public static RaceStats of(ItemStack soul, Position style, Surface surface, Distance distance, double boost, Set<Integer> corrected) {
        return of(soul, style, surface, distance, boost, corrected, 0);
    }

    static Aptitude surfaceGrade(ItemStack soul, Surface surface, int shift) {
        if (surface == Surface.ADAPTIVE)
            surface = Surface.AdaptiveCollapse(soul);
        return grade(UmaSoulUtils.getSurfaceAptitude(soul)[surface.ordinal()], shift);
    }

    static Aptitude distanceGrade(ItemStack soul, Distance distance, int shift) {
        if (distance == Distance.ADAPTIVE)
            distance = Distance.AdaptiveEvaluation(soul);
        return grade(UmaSoulUtils.getDistanceAptitude(soul)[distance.ordinal()], shift);
    }

    private static Aptitude grade(Aptitude aptitude, int shift) {
        return Aptitude.values()[Math.clamp(aptitude.ordinal() + shift, Aptitude.G.ordinal(), Aptitude.S.ordinal())];
    }

    private static RaceStats of(ItemStack soul, Position style, Surface surface, Distance distance, double boost, Set<Integer> corrected, int shift) {
        double lowBonus = UmapyoiConfig.RACE_LOW_BONUS_END.get();
        double apMin = UmapyoiConfig.RACE_ACTION_POINT_REGEN.get();
        if (!UmaSoulUtils.hasSoulData(soul))
            return new RaceStats(style, 0, UmapyoiConfig.RACE_STAMINA_BASE.get(),
                    UmapyoiConfig.RACE_ACCEL_BASE.get(), apMin, lowBonus, 1, 1, 1, UmapyoiConfig.RACE_START_DASH.get(),
                    UmapyoiConfig.RACE_LOW_STAMINA.get(), 0, 0, 0);
        double distanceFactor = distance == null ? 1 : distanceGrade(soul, distance, shift).distanceFactor;
        double surfaceFactor = surfaceGrade(soul, surface, shift).surfaceFactor;
        double mood = mood(soul);
        double bonus = ((1 + UmapyoiConfig.UMA_BASE_SPEED.get())
                * (1 + UmapyoiConfig.RACE_SPEED_MAX_BONUS.get() * boost * curve(soul, SPEED, corrected)) - 1) * distanceFactor;
        double stamina = UmapyoiConfig.RACE_STAMINA_BASE.get() + UmapyoiConfig.RACE_STAMINA_SCALE.get() * boost * curve(soul, STAMINA, corrected);
        double accel = (UmapyoiConfig.RACE_ACCEL_BASE.get() + UmapyoiConfig.RACE_ACCEL_SCALE.get() * boost * curve(soul, POWER, corrected)) * surfaceFactor;
        double floorMax = UmapyoiConfig.RACE_GUTS_FLOOR_MAX.get();
        double guts = share(soul, GUTS, boost, corrected);
        double power = share(soul, POWER, boost, corrected);
        double wisdom = share(soul, WISDOM, boost, corrected);
        double emptyFloor = lowBonus + (floorMax - lowBonus) * guts;
        double lowLine = Math.max(0, UmapyoiConfig.RACE_LOW_STAMINA.get() - UmapyoiConfig.RACE_GUTS_LOW_LINE.get() * guts);
        double startDash = UmapyoiConfig.RACE_START_DASH.get() + UmapyoiConfig.RACE_START_DASH_POWER.get() * boost * curve(soul, POWER, corrected);
        return new RaceStats(style, bonus, stamina, accel, apRegen(soul, corrected), emptyFloor, distanceFactor, surfaceFactor, mood,
                startDash, lowLine, guts, power, wisdom);
    }

    /** Acceleration on this ground before phase and skill effects. */
    double accelOn(RaceGround ground) {
        return accel * ground.accel();
    }

    /** Wisdom's action point rate for a soul, without needing its style. */
    public static double apRegen(ItemStack soul) {
        return apRegen(soul, Set.of());
    }

    private static double apRegen(ItemStack soul, Set<Integer> corrected) {
        double apMin = UmapyoiConfig.RACE_ACTION_POINT_REGEN.get();
        if (!UmaSoulUtils.hasSoulData(soul))
            return apMin;
        return Math.min(UmapyoiConfig.RACE_ACTION_POINT_REGEN_MAX.get(), apMin + (1 - apMin) * curve(soul, WISDOM, corrected));
    }

    /** The race mood multiplier: a much narrower range than survival's. */
    private static double mood(ItemStack soul) {
        java.util.List<?> multipliers = UmapyoiConfig.RACE_MOOD_MULTIPLIERS.get();
        int index = UmaSoulUtils.getMotivation(soul).ordinal();
        return index < multipliers.size() && multipliers.get(index) instanceof Number number ? number.doubleValue() : 1;
    }

    /** A level the race corrects: a couple higher, one from UG- up, never past MAX ({@code race_stat_correction}). */
    public static int corrected(int level) {
        List<? extends Integer> rule = UmapyoiConfig.RACE_STAT_CORRECTION.get();
        int below = rule.size() > 0 ? rule.get(0) : 2, above = rule.size() > 1 ? rule.get(1) : 1, from = rule.size() > 2 ? rule.get(2) : 19;
        return Math.min(UmaSoulUtils.MAX_PROPERTY, level + (level >= from ? above : below));
    }

    /**
     * A stat as a share of the {@link #BASELINE}, with mood, growth rate and boost. There is no ceiling: they can take
     * it past 1 below the baseline too.
     */
    private static double share(ItemStack soul, int stat, double boost, Set<Integer> corrected) {
        return boost * curve(soul, stat, corrected) / UmaSoulCuriosWrapper.propertyPercentageByValue(BASELINE);
    }

    private static int level(ItemStack soul, int stat, Set<Integer> corrected) {
        int level = UmaSoulUtils.getProperty(soul).toArray()[stat];
        return corrected.contains(stat) ? corrected(level) : level;
    }

    /** A stat through the survival curve, with mood and growth rate. */
    private static double curve(ItemStack soul, int stat, Set<Integer> corrected) {
        int rate = UmaSoulUtils.getPropertyRate(soul).toArray()[stat];
        return mood(soul) * (1 + RACE_GROWTH_SHARE * rate / 100.0) * UmaSoulCuriosWrapper.propertyPercentageByValue(level(soul, stat, corrected));
    }

    /**
     * How much of the bonus is left at a stamina level (0 to 1): all of it down to the low line ({@code low}),
     * then a sudden drop, falling further to {@code floor} at empty.
     */
    public static double bonusLeft(double staminaFraction, double floor, double low) {
        if (staminaFraction >= low || low <= 0)
            return 1;
        double start = UmapyoiConfig.RACE_LOW_BONUS_START.get();
        double t = Math.max(0, staminaFraction) / low;
        double bottom = Math.min(start, floor);
        return bottom + (start - bottom) * t;
    }

    /** What is lost of it on the way from the low line down to this fraction of stamina, added up over the stamina used. */
    static double bonusLost(double staminaFraction, double floor, double low) {
        if (staminaFraction >= low || low <= 0)
            return 0;
        return (low - staminaFraction) * (1 - bonusLeft((low + staminaFraction) / 2, floor, low));
    }
}
