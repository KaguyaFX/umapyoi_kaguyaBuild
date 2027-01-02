package net.tracen.umapyoi.race;

import static net.tracen.umapyoi.race.CourseLibrary.METERS_PER_BLOCK;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.race.RaceMeeting.Slot;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.registry.races.UmaRaceHistory;
import net.tracen.umapyoi.registry.races.tags.RaceTagRegistry;
import net.tracen.umapyoi.utils.Position;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * What {@link RaceTalk} is told about a {@link RaceMeeting}: the race, its course with the slopes that are worth a word, and
 * everybody who runs.
 */
final class RaceTalkFacts {
    private final RaceMeeting meeting;
    private final RaceMeetingView view;
    /** The other races of each crown today's race belongs to. */
    private final Map<String, List<ResourceLocation>> crowns = new HashMap<>();

    RaceTalkFacts(RaceMeeting meeting, RaceMeetingView view) {
        this.meeting = meeting;
        this.view = view;
    }

    /** The race, its course, and how things stand with the crowd. */
    Map<String, Object> race() {
        Map<String, Object> facts = new HashMap<>();
        RaceSetup setup = meeting.setup;
        // A circuit saves the id and grade, but the calendar and tags belong to the registered race.
        var registry = UmapyoiAPI.getRaceRegistry(meeting.level);
        Race race = registry.getOptional(meeting.race.id()).orElse(meeting.race);
        List<String> tags = new ArrayList<>();
        race.tags.forEach(tag -> tags.add(tag.getPath()));
        if (meeting.zodiac())
            tags.add(Race.ZODIAC_CUPS.location().getPath());
        facts.put("race", race.id().getPath());
        facts.put("tag", tags);
        facts.put("grade", race.ranking().name().toLowerCase(Locale.ROOT));
        facts.put("venue", meeting.field.getPath());
        UmapyoiAPI.getRaceFieldRegistry(meeting.level).getOptional(meeting.field).ifPresent(field -> facts.put("country", field.country()));
        facts.put("surface", setup.surface().name().toLowerCase(Locale.ROOT));
        facts.put("metres", (int) Math.round(setup.distanceMeters()));
        facts.put("ground", setup.ground().name().toLowerCase(Locale.ROOT));
        facts.put("turn", setup.leftHanded() ? "left" : "right");
        if (RaceWorld.venueFor(meeting.field) != null) {
            RaceLayout layout = meeting.session.layout();
            double straight = layout.finalStraightLength() * METERS_PER_BLOCK;
            facts.put("straight", straight);
            facts.put("corners", layout.lastCorner);
            if (layout.lastCorner == 0)
                facts.put("turn", "straight");
            slopes(layout, straight, facts);
        }

        for (var tag : List.of(RaceTagRegistry.TRIPLE_CROWN, RaceTagRegistry.TRIPLE_TIARA,
                RaceTagRegistry.SENIOR_SPRING_TRIPLE_CROWN, RaceTagRegistry.SENIOR_AUTUMN_TRIPLE_CROWN)) {
            if (!race.tags.contains(tag.location()))
                continue;
            List<Race> others = registry.stream().filter(r -> r.tags.contains(tag.location()) && !r.id().equals(race.id())).toList();
            crowns.put(tag.location().getPath(), others.stream().map(Race::id).toList());
            if (tag == RaceTagRegistry.SENIOR_SPRING_TRIPLE_CROWN || tag == RaceTagRegistry.SENIOR_AUTUMN_TRIPLE_CROWN)
                facts.put("nth", 1 + others.stream().filter(r -> r.time() < race.time()).count());
        }
        CupRun cup = meeting.cup;
        if (cup != null) {
            int leg = cup.results().size() + 1, legs = cup.legs().size();
            facts.put(leg == 1 ? "leg_first" : leg == legs ? "leg_last" : "leg_middle", 1);
            facts.put("leg", leg);
            facts.put("legs", legs);
            facts.put("points", cup.total());
        }
        List<Integer> favourites = meeting.bets.favourites();
        if (favourites.size() >= 2) {
            double chance = meeting.bets.winPercent(favourites.getFirst());
            facts.put("favourite", chance);
            facts.put("lead", chance - meeting.bets.winPercent(favourites.get(1)));
        }
        List<Slot> field = meeting.slots.stream().filter(Slot::runs).toList();
        facts.put("field", field.size());
        facts.put("players", field.stream().filter(slot -> slot.player() != null).count());
        facts.put("fronts", field.stream().filter(slot -> style(RaceStyle.of(slot.soul, meeting.level)).equals("front")).count());
        return facts;
    }

    /** Everybody who runs, as things stand now: the bets and the souls may still change. */
    List<Map<String, Object>> runners() {
        List<Map<String, Object>> runners = new ArrayList<>();
        var standings = view.standings();
        standings.forEach((slot, standing) -> {
            Map<String, Object> facts = new HashMap<>();
            int pop = standing.pop();
            boolean player = slot.player() != null;
            RaceSkills.Start start = RaceSkills.Start.of(slot.soul, meeting.setup, meeting.level, pop == 1);
            facts.put("gate", slot.lane + 1);
            facts.put("pop", pop);
            facts.put("paper", standing.paper());
            facts.put("gap", pop - standing.paper());
            facts.put("tail", pop == standings.size() ? 1 : 0);
            facts.put("player", player ? 1 : 0);
            facts.put("mood", 5 - UmaSoulUtils.getMotivation(slot.soul).ordinal());
            facts.put("style", style(start.style()));
            facts.put("climber", RaceSkills.passives(start).stream().anyMatch(p -> p.bonus() == RaceSkills.Bonus.UPHILL_SPEED) ? 1 : 0);
            byte[] grades = view.aptitudes(slot.soul, !player);
            facts.put("surface_grade", (int) grades[RaceMeetingPayload.Form.SURFACE]);
            facts.put("distance_grade", (int) grades[RaceMeetingPayload.Form.DISTANCE]);
            if (player) {
                if (meeting.cup != null && meeting.applicant.equals(slot.player()))
                    facts.put("leader", 1);
                UmaRaceHistory history = slot.soul.getOrDefault(DataComponentsTypeRegistry.UMA_RACE_HISTORY, UmaRaceHistory.DEFAULT);
                int runs = history.attended().getOrDefault(meeting.race.id(), 0);
                int starts = history.attended().values().stream().mapToInt(Integer::intValue).sum();
                facts.put("runs", runs);
                facts.put("first", runs == 0 ? 1 : 0);
                boolean won = history.historyWon().contains(meeting.race.id());
                facts.put("won", won ? 1 : 0);
                facts.put("starts", starts);
                if (starts == history.historyWon().size())
                    facts.put("unbeaten", starts);
                facts.put("holds", history.historyWon().stream().map(ResourceLocation::getPath).toList());
                crowns.forEach((tag, others) -> {
                    if (!won && history.historyWon().containsAll(others))
                        facts.put("crown", tag);
                });
            }
            runners.add(facts);
        });
        return runners;
    }

    private static String style(Position style) {
        return switch (style) {
            case FRONT_RUNNER, RUNAWAY -> "front";
            case PACE_CHASER -> "pace";
            case LATE_SURGER, END_CLOSER -> "late";
        };
    }

    /** Distances to the finish and height in metres, grade in percent. */
    private record Slope(double start, double end, double rise, double grade) {
        boolean followedBy(Slope down) {
            return down.rise <= -2 && end >= down.start && end - down.start <= 100;
        }
    }

    private static double tenth(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private static List<Slope> stretches(RaceLayout layout, int sign) {
        List<Slope> slopes = new ArrayList<>();
        double[] grades = layout.grades;
        for (int i = 0; i < grades.length; i++) {
            if (grades[i] * sign < 0.4)
                continue;
            int from = i, last = i;
            double rise = 0, steepest = 0;
            for (; i < grades.length && i - last <= 3; i++)
                if (grades[i] * sign >= 0.4) {
                    last = i;
                    rise += grades[i] / 100 * METERS_PER_BLOCK;
                    steepest = Math.max(steepest, grades[i] * sign);
                }
            if (Math.abs(rise) >= 0.4)
                slopes.add(new Slope(tenth((layout.distance() - from) * METERS_PER_BLOCK),
                        tenth((layout.distance() - last - 1) * METERS_PER_BLOCK), tenth(rise), tenth(steepest)));
        }
        return slopes;
    }

    static void slopes(RaceLayout layout, double straight, Map<String, Object> facts) {
        List<String> kinds = new ArrayList<>();
        facts.put("slope", kinds);
        if (layout.lastCorner == 0)
            return;
        List<Slope> up = stretches(layout, 1), down = stretches(layout, -1);
        double rise = 0;
        for (Slope slope : up)
            if (slope.start <= straight) {
                rise = slope.rise;
                if (slope.end <= 100)
                    kinds.add(slope.grade >= 1.3 ? "finish_steep" : "finish_mild");
                else {
                    kinds.add("early");
                    facts.put("after", (int) Math.rint(slope.end / 10) * 10);
                }
            }
        if (kinds.isEmpty() && !down.isEmpty() && down.getLast().end <= 100)
            kinds.add("down_finish");
        if (kinds.isEmpty()) {
            int hills = 0;
            for (Slope hill : up) {
                if (hill.rise < 2.5 || hill.start <= straight || down.stream().noneMatch(hill::followedBy))
                    continue;
                hills++;
                if (down.stream().anyMatch(d -> hill.followedBy(d) && d.end <= straight + 300))
                    rise = hill.rise;
            }
            if (rise > 0)
                kinds.add(hills > 1 ? "hill_twice" : "hill");
            if (up.isEmpty())
                kinds.add(down.isEmpty() ? "flat" : "down_start");
        }
        if (rise > 0)
            facts.put("rise", rise == (int) rise ? Integer.toString((int) rise) : Double.toString(rise));
    }
}
