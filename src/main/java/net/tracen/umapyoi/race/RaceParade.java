package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.race.track.TrackPaddock;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * The computer runners in the paddock before the call to the stalls ({@link RaceMeeting}): a few walk round the
 * ring, in pairs side by side or alone, the others sit on the benches or stand about in twos and threes, and turn
 * their heads now and then. Who does what is drawn when they first come out; a runner who comes back when a player
 * gives up her place sits or stands wherever there's room. A player who takes a runner's place takes her out of
 * the paddock, and does as they like.
 */
final class RaceParade {
    /** How fast the runners walk round the paddock, blocks a second. */
    private static final double PADDOCK_WALK = 1.0;
    /** Ticks between telling clients where the walkers are: they carry them on by themselves in between. */
    private static final int TELL_EVERY = 60;
    /** Ticks between a runner's looks, on average. */
    private static final int LOOK_EVERY = 100;

    /** A computer runner in the paddock: her stall and her soul. */
    record Runner(int lane, ItemStack soul) {
    }

    /** What a computer runner does in the paddock: walks (alone or beside another), sits or stands. */
    private record Role(boolean walking, double share, double offset, @Nullable TrackPaddock.Spot spot) {
    }

    private final ServerLevel level;
    /** The computer runners in the paddock, by lane. */
    private final Map<Integer, RunnerEntity> walkers = new HashMap<>();
    /** What each of them does there, by lane. */
    private final Map<Integer, Role> roles = new HashMap<>();

    RaceParade(ServerLevel level) {
        this.level = level;
    }

    /** One tick, with the computer runners who are in the field now. */
    void tick(List<Runner> computers, int age) {
        RacecourseData data = RacecourseData.get(level);
        RaceGrounds grounds = RaceGrounds.of(data);
        if (grounds == null)
            return;
        RaceGrounds.Paddock paddock = grounds.paddock();
        TrackGeometry ring = paddock.ring();
        BlockPos at = data.origin().offset(paddock.ringX(), 0, paddock.ringZ());
        if (roles.isEmpty() && !computers.isEmpty())
            castRoles(computers, paddock);
        double gone = PADDOCK_WALK * age / 20.0;
        for (Runner runner : computers) {
            Role role = roles.computeIfAbsent(runner.lane(), lane -> spareRole(paddock));
            RunnerEntity walker = walkers.get(runner.lane());
            double progress = ring.lap() * role.share() + (role.walking() ? gone : 0);
            if (walker == null) {
                walker = RaceEntities.RUNNER.get().create(level);
                if (walker == null)
                    continue;
                walker.place(runner.soul(), ring, at);
                walker.setCustomName(UmaSoulUtils.getTranslatedUmaName(runner.soul()));
                walker.setCustomNameVisible(true);
                walker.gate(runner.lane() + 1);
                if (role.walking())
                    walker.stroll(progress, role.offset(), PADDOCK_WALK);
                else {
                    TrackGeometry.Spot spot = ring.locate(role.spot().x(), role.spot().z());
                    walker.still(spot.progress(), spot.offset(), role.spot().yaw(), role.spot().seat());
                }
                level.addFreshEntity(walker);
                walkers.put(runner.lane(), walker);
            } else if (role.walking() && age % TELL_EVERY == 0) {
                walker.stroll(progress, role.offset(), PADDOCK_WALK);
            }
            // Now and then she looks somewhere else, or back ahead.
            if (level.getRandom().nextInt(LOOK_EVERY) == 0) {
                float reach = role.walking() ? 25 : 55;
                walker.look(level.getRandom().nextFloat() < 0.4F ? 0 : (level.getRandom().nextFloat() * 2 - 1) * reach);
            }
        }
        for (Integer lane : List.copyOf(walkers.keySet()))
            if (computers.stream().noneMatch(runner -> runner.lane() == lane)) {
                walkers.remove(lane).discard();
                roles.remove(lane);
            }
    }

    /** Who walks, who sits and who stands, by lot: about a quarter walk, half the rest sit. */
    private void castRoles(List<Runner> computers, RaceGrounds.Paddock paddock) {
        RandomSource random = level.getRandom();
        List<Runner> lot = new ArrayList<>(computers);
        java.util.Collections.shuffle(lot, new java.util.Random(random.nextLong()));
        int n = lot.size();
        int walking = Math.min(5, Math.max(1, Math.round(n * 0.28F)));
        int sitting = Math.round((n - walking) * 0.55F);
        // The walkers in pairs side by side, one alone if they're odd, spread round the ring.
        int units = walking / 2 + walking % 2;
        int next = 0;
        for (int u = 0; u < units; u++) {
            double share = (double) u / units;
            boolean pair = u < walking / 2;
            roles.put(lot.get(next++).lane(), new Role(true, share, pair ? 0 : 0.5, null));
            if (pair)
                roles.put(lot.get(next++).lane(), new Role(true, share, 1, null));
        }
        List<TrackPaddock.Spot> seats = new ArrayList<>(paddock.seats());
        java.util.Collections.shuffle(seats, new java.util.Random(random.nextLong()));
        for (int i = 0; i < sitting && next < n; i++)
            roles.put(lot.get(next++).lane(), new Role(false, 0, 0, seats.get(i)));
        // Those standing fill whole groups where they can, so that nobody stands chatting to no one.
        List<List<TrackPaddock.Spot>> groups = new ArrayList<>(paddock.groups());
        java.util.Collections.shuffle(groups, new java.util.Random(random.nextLong()));
        groups.sort((a, b) -> Integer.compare(b.size(), a.size()));
        for (List<TrackPaddock.Spot> group : groups) {
            int left = n - next;
            if (left <= 0)
                break;
            if (group.size() > left && left == 1 && groups.stream().anyMatch(g -> g.size() == 1))
                continue;
            for (TrackPaddock.Spot spot : group)
                if (next < n)
                    roles.put(lot.get(next++).lane(), new Role(false, 0, 0, spot));
        }
        // Should there be more than places to stand, the rest find a seat.
        for (int i = sitting; next < n && i < seats.size(); i++)
            roles.put(lot.get(next++).lane(), new Role(false, 0, 0, seats.get(i)));
        while (next < n)
            roles.put(lot.get(next++).lane(), new Role(true, random.nextDouble(), 0.5, null));
    }

    /** For a runner who comes back to the paddock later: a free seat, a free place to stand, or a walk. */
    private Role spareRole(RaceGrounds.Paddock paddock) {
        List<TrackPaddock.Spot> taken = roles.values().stream().map(Role::spot).filter(java.util.Objects::nonNull).toList();
        for (TrackPaddock.Spot seat : paddock.seats())
            if (!taken.contains(seat))
                return new Role(false, 0, 0, seat);
        for (List<TrackPaddock.Spot> group : paddock.groups())
            for (TrackPaddock.Spot spot : group)
                if (!taken.contains(spot))
                    return new Role(false, 0, 0, spot);
        return new Role(true, level.getRandom().nextDouble(), 0.5, null);
    }

    /** They all leave the paddock. */
    void end() {
        for (RunnerEntity walker : walkers.values())
            walker.discard();
        walkers.clear();
        roles.clear();
    }
}
