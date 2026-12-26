package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.tracen.umapyoi.race.RaceEffectsPayload.Row;

/**
 * The local player's race state as the server last sent it, plus the client's own
 * {@link RaceMotion} (started fresh each race), where the player was a tick ago, and how long
 * they've been letting go of the movement keys. Plain data, so it can live outside the client
 * package; only the client ever fills it.
 */
public final class RaceClientState {
    /**
     * How much forward input the coast injects: below 0.8, the amount vanilla needs to start
     * sprinting, so rolling along never wakes a sprint up.
     */
    public static final float COAST_INPUT = 0.79F;
    /** After letting go of all keys one keeps rolling for this long. Fixed: the player's own machine reads it. */
    private static final int COAST_TICKS = 20;
    /** A race whose ground never leaves the finish's height by this much (metres) is level. */
    private static final double LEVEL_METERS = 0.01;

    @Nullable
    private static RaceStatePayload state;
    @Nullable
    private static Course course;
    @Nullable
    private static RaceMotion motion;
    /** How the selected skill stands, while in a race (from the stalls on). */
    @Nullable
    private static RaceSkillPayload skill;
    private static RaceEffectsPayload effects = RaceEffectsPayload.EMPTY;
    private static final int BASE_SCALE = 8 * 20;
    private static int effectScale = BASE_SCALE;
    private static final List<Integer> recent = new ArrayList<>();
    private static double lastX = Double.NaN;
    private static double lastZ;
    /** Whether the player has pressed a movement key since the gates opened. */
    private static boolean movedOnce;
    /** Ticks in a row without any movement input. */
    private static int idleTicks;
    /** The way the player was going when they last pressed something (a unit vector). */
    private static double dirX;
    private static double dirZ;

    private RaceClientState() {
    }

    public static void set(RaceStatePayload payload) {
        if (!payload.active()) {
            reset();
            return;
        }
        if (state == null || motion == null) {
            motion = new RaceMotion(payload.startSpeed());
            resetCoast();
            lastX = Double.NaN;
        }
        state = payload;
    }

    public static void reset() {
        state = null;
        course = null;
        motion = null;
        skill = null;
        effects(RaceEffectsPayload.EMPTY);
        lastX = Double.NaN;
        resetCoast();
    }

    private static void resetCoast() {
        movedOnce = false;
        idleTicks = 0;
        dirX = 0;
        dirZ = 0;
    }

    /** A movement key is down: remember which way the player is going. */
    public static void moving(Player player) {
        movedOnce = true;
        idleTicks = 0;
        Vec3 velocity = player.getDeltaMovement();
        double length = Math.hypot(velocity.x, velocity.z);
        if (length > 0.02) {
            dirX = velocity.x / length;
            dirZ = velocity.z / length;
        }
    }

    /** No movement key down this tick. */
    public static void idleTick() {
        idleTicks++;
    }

    /** Nothing pressed, after having moved since the start. */
    public static boolean idle() {
        return movedOnce && idleTicks > 0;
    }

    /** Still rolling: nothing pressed, but not for longer than {@link #COAST_TICKS}. */
    public static boolean coasting() {
        return idle() && idleTicks <= COAST_TICKS
                && (dirX != 0 || dirZ != 0);
    }

    public static double dirX() {
        return dirX;
    }

    public static double dirZ() {
        return dirZ;
    }

    public static boolean active() {
        return state != null;
    }

    /** The course sent at the gates, with its heights only if the race leaves level ground somewhere. */
    public record Course(CourseShape shape, float distance, @Nullable DoubleUnaryOperator heights) {
    }

    static void course(RaceCoursePayload payload) {
        CourseShape shape = payload.shape();
        DoubleUnaryOperator heights = CourseLibrary.heights(shape.track());
        course = new Course(shape, payload.distance(), heights != null && slopes(heights, payload.distance()) ? heights : null);
    }

    /** Looked at every block from the start to the finish. */
    private static boolean slopes(DoubleUnaryOperator heights, double distance) {
        for (double progress = 0; progress <= distance; progress++)
            if (Math.abs(heights.applyAsDouble(progress)) >= LEVEL_METERS)
                return true;
        return false;
    }

    @Nullable
    public static Course course() {
        return course;
    }

    static void skill(RaceSkillPayload payload) {
        skill = payload;
    }

    /** How the selected skill stands in the race; null when not in one. */
    @Nullable
    public static RaceSkillPayload skill() {
        return skill;
    }

    static void effects(RaceEffectsPayload payload) {
        if (payload.rows().isEmpty())
            effectScale = BASE_SCALE;
        recent.removeIf(cast -> payload.rows().stream().noneMatch(row -> row.cast() == cast));
        int permanent = 0;
        for (Row row : payload.rows()) {
            effectScale = Math.max(effectScale, row.total());
            Row old = effects.rows().stream().filter(r -> r.cast() == row.cast()).findFirst().orElse(null);
            if (old == null || row.total() > 0 && (old.total() != row.total() || tookOver(row, old))) {
                recent.remove(Integer.valueOf(row.cast()));
                recent.add(permanent, row.cast());
            }
            if (row.left() < 0)
                permanent++;
        }
        effects = payload;
    }

    private static boolean tookOver(Row row, Row old) {
        for (var effect : row.effects())
            if (effect.left() > 0 && !effect.overshadowed()
                    && old.effects().stream().anyMatch(before -> before.kind() == effect.kind() && before.overshadowed()))
                return true;
        return false;
    }

    public static RaceEffectsPayload effects() {
        return effects;
    }

    /** After race-wide skills, new hits, casts and effects that just took over have first claim on space. */
    public static boolean showEffect(Row row, int limit) {
        return effects.rows().size() <= limit || recent.indexOf(row.cast()) < limit;
    }

    /** All bars keep the same scale until the panel clears. */
    public static int effectScale() {
        return effectScale;
    }

    /** The last state, or null when not racing. */
    @Nullable
    public static RaceStatePayload current() {
        return state;
    }

    @Nullable
    public static RaceMotion motion() {
        return motion;
    }

    /**
     * How far the player moved since this was last called (blocks), or -1 the first time. Call it
     * once per tick, before the player moves: the game resets its own "previous position" to the
     * current one right before each entity's tick, so that can't be used to measure anything there.
     */
    static double movedSinceLastTick(Player player) {
        double moved = Double.isNaN(lastX) ? -1 : Math.hypot(player.getX() - lastX, player.getZ() - lastZ);
        lastX = player.getX();
        lastZ = player.getZ();
        return moved;
    }

    /** Out of stamina (until some of it is back). */
    public static boolean exhausted() {
        return state != null && state.exhausted();
    }

    /** Saved up for the last leg, 0 to 1. */
    public static float charge() {
        return state == null ? 0 : state.charge();
    }

    public static boolean lostTouch() {
        return state != null && state.lostTouch();
    }

    public static boolean releasing() {
        return state != null && state.releasing();
    }

    public static float stamina() {
        return state == null ? 0 : state.stamina();
    }

    public static float maxStamina() {
        return state == null ? 0 : state.maxStamina();
    }

    /** Below this fraction of the bar the speed bonus drops (their own: lower with more guts). */
    public static float lowLine() {
        return state == null ? 0.5F : state.lowLine();
    }
}
