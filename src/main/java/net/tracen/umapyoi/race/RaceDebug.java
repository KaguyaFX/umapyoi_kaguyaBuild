package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tracen.umapyoi.UmapyoiConfig;

/**
 * The race debug overlay ({@code /umapyoi race debug}, operators, {@code race_ai_debug}): over each computer runner
 * what she's doing, her stamina and what she keeps for the final leg; a line to where across the course she's heading
 * and one to whoever holds her up; the pacemaker marked.
 */
public final class RaceDebug {
    /** How often the overlay's numbers go out, in ticks. */
    static final int EVERY = 4;
    private static final Set<UUID> WATCHING = new HashSet<>();
    /** Who duels whoever is beside them, to try how it feels: so many seconds on and off in turn, 0: all the time. */
    private static final Map<UUID, Integer> DUELING = new HashMap<>();

    private RaceDebug() {
    }

    /** Turns the overlay on or off for a player. @return whether it's on now */
    public static boolean toggle(ServerPlayer player) {
        UUID id = player.getUUID();
        boolean on = !WATCHING.remove(id);
        if (on)
            WATCHING.add(id);
        return on;
    }

    /** A duel without a rival ({@code /umapyoi race duel}), for a player's own races. @return whether it's on now */
    public static boolean duel(ServerPlayer player, int seconds) {
        if (seconds == 0 && DUELING.remove(player.getUUID()) != null)
            return false;
        DUELING.put(player.getUUID(), seconds);
        return true;
    }

    static boolean dueling(Object who) {
        if (DUELING.isEmpty() || !(who instanceof ServerPlayer player) || !UmapyoiConfig.RACE_AI_DEBUG.get())
            return false;
        Integer seconds = DUELING.get(player.getUUID());
        return seconds != null && (seconds == 0 || player.level().getGameTime() / (20 * seconds) % 2 == 0);
    }

    /** Logged out: nothing of this is on for them any more. */
    static void forget(ServerPlayer player) {
        WATCHING.remove(player.getUUID());
        DUELING.remove(player.getUUID());
    }

    /** The server stops: nothing of this is on for anyone. */
    static void clear() {
        WATCHING.clear();
        DUELING.clear();
    }

    /** Sends the overlay's numbers to whoever in the race world has it on (and is still an operator). */
    static void send(ServerLevel level, List<RaceOpponent> opponents, List<RaceTraffic.Body> everyone, @Nullable RacePacemaker pace) {
        if (WATCHING.isEmpty() || !UmapyoiConfig.RACE_AI_DEBUG.get())
            return;
        List<ServerPlayer> to = new ArrayList<>();
        for (ServerPlayer player : level.players())
            if (WATCHING.contains(player.getUUID()) && player.hasPermissions(2))
                to.add(player);
        if (to.isEmpty())
            return;
        Object leader = pace == null || pace.current() == null ? null : pace.current().who();
        Object clear = pace == null ? null : pace.away();
        boolean chased = pace != null && pace.chasing();
        List<RaceDebugPayload.Entry> entries = new ArrayList<>();
        for (RaceTraffic.Body body : everyone) {
            RaceContests.Kind contest = body.runner() == null ? RaceContests.Kind.NONE : body.runner().contest();
            int flags = (body.who() == leader ? RaceDebugPayload.PACEMAKER : 0)
                    | (body.who() == clear ? RaceDebugPayload.CLEAR | (chased ? RaceDebugPayload.CHASED : 0) : 0)
                    | (contest == RaceContests.Kind.FIGHT ? RaceDebugPayload.FIGHT : contest == RaceContests.Kind.DUEL ? RaceDebugPayload.DUEL : 0);
            float stamina = body.runner() == null ? 0 : (float) body.runner().staminaFraction();
            if (body.who() instanceof RaceOpponent opponent) {
                RunnerEntity figure = opponent.entity();
                if (figure == null)
                    continue;
                RaceAiPlan plan = opponent.skills().plan();
                if (plan != null)
                    flags |= (plan.keepsTooLittle() ? RaceDebugPayload.KEEPS_TOO_LITTLE : 0) | (plan.spendsAtOnce() ? RaceDebugPayload.SPENDS_AT_ONCE : 0)
                            | (plan.startsTooLate() ? RaceDebugPayload.STARTS_TOO_LATE : 0)
                            | (plan.restsTooLate() ? RaceDebugPayload.RESTS_TOO_LATE : 0) | (plan.hindersAnybody() ? RaceDebugPayload.HINDERS_ANYBODY : 0);
                entries.add(new RaceDebugPayload.Entry(figure.getId(), opponent.ai().doing().ordinal(), stamina, (float) opponent.ai().keeping(),
                        (float) opponent.aim(), id(opponent.blocker()), flags, plan == null ? -1 : (int) opponent.skills().points(),
                        plan == null ? 0 : (int) plan.kept(), plan == null ? 0 : (int) plan.change()));
            } else if (body.who() instanceof ServerPlayer player) {
                entries.add(new RaceDebugPayload.Entry(player.getId(), -1, stamina, 0, Float.NaN, -1, flags, -1, 0, 0));
            }
        }
        RaceDebugPayload payload = new RaceDebugPayload(entries);
        for (ServerPlayer player : to)
            PacketDistributor.sendToPlayer(player, payload);
    }

    private static int id(@Nullable Object who) {
        if (who instanceof RaceOpponent opponent && opponent.entity() != null)
            return opponent.entity().getId();
        if (who instanceof Entity entity)
            return entity.getId();
        return -1;
    }
}
