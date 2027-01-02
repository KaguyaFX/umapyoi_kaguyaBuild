package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.race.RaceMeeting.Slot;
import net.tracen.umapyoi.race.RaceMeeting.Stage;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.utils.Aptitude;
import net.tracen.umapyoi.utils.Distance;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * What a {@link RaceMeeting} shows: the plate at the top, where everyone is for those who watch, the roster for the
 * terminal and the phone, and the fireworks. It only reads the meeting.
 */
final class RaceMeetingView {
    private final RaceMeeting meeting;
    private RacePlatePayload plate = RacePlatePayload.NONE;
    @Nullable
    private RaceTalk talk;
    @Nullable
    private RaceCommentary commentary;

    RaceMeetingView(RaceMeeting meeting) {
        this.meeting = meeting;
    }

    // ---- the plate at the top of the screen

    /** Someone left the race world. */
    void hideBar(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, RacePlatePayload.NONE);
    }

    void hideBar() {
        for (ServerPlayer player : meeting.level.players())
            hideBar(player);
    }

    /** What the plate says now, to everyone in the race world. */
    void updateBar() {
        Stage stage = meeting.stage;
        int left = meeting.left;
        Component status = null;
        int color = 0;
        float progress = 1;
        switch (stage) {
            case OPEN, CLOSED -> {
                // Once the clock is out the runners are told to keep still; when the gates open nobody knows.
                if (stage == Stage.CLOSED && left <= 0) {
                    status = Component.translatable("umapyoi.meeting.bar.gate");
                    color = 2;
                } else {
                    status = Component.translatable(stage == Stage.OPEN ? "umapyoi.meeting.bar.open" : "umapyoi.meeting.bar.closed", RaceMeeting.clock(left));
                    color = stage == Stage.OPEN ? 0 : 1;
                    progress = Mth.clamp(left / (float) (UmapyoiConfig.RACE_MEETING_OPEN_SECONDS.get() * 20), 0, 1);
                }
            }
            case RUNNING -> {
                RaceSession session = meeting.session;
                int late = session.stragglerTicksLeft();
                List<RaceSession.Place> places = session.places();
                if (late >= 0) {
                    status = Component.translatable("umapyoi.meeting.bar.stragglers", RaceMeeting.clock(late));
                    color = 1;
                    progress = Mth.clamp(late / (float) Math.max(1, UmapyoiConfig.RACE_MEETING_STRAGGLER_SECONDS.get() * 20), 0, 1);
                } else if (!places.isEmpty() && places.getFirst().time() < 0) {
                    RaceSession.Place lead = places.getFirst();
                    double run = Mth.clamp(lead.progress() / session.distance(), 0, 1);
                    status = Component.translatable("umapyoi.meeting.bar.running", lead.name(), String.format("%.0f", (1 - run) * meeting.setup.distanceMeters()));
                    progress = (float) run;
                }
            }
            case RESULTS -> {
                status = Component.translatable("umapyoi.meeting.bar.results", ".".repeat(1 + meeting.age / 10 % 3));
                color = 3;
            }
            case LEAVING -> {
                status = Component.translatable("umapyoi.meeting.bar.leaving", RaceMeeting.clock(left));
                color = 3;
                progress = Mth.clamp(left / (float) Math.max(1, UmapyoiConfig.RACE_MEETING_LEAVE_SECONDS.get() * 20), 0, 1);
            }
            default -> {
            }
        }
        if (status != null)
            plate = new RacePlatePayload(true, meeting.name().plainCopy(), meeting.race.ranking().ordinal(), status, color, progress);
        for (ServerPlayer player : meeting.level.players())
            PacketDistributor.sendToPlayer(player, plate);
    }

    // ---- the race

    void startTalk() {
        RaceTalkFacts facts = new RaceTalkFacts(meeting, this);
        talk = new RaceTalk(facts.race(), facts::runners, RandomSource.create(meeting.meetingId));
        horn(1);
    }

    void horn(int variant) {
        if (talk != null)
            for (ServerPlayer player : meeting.level.players())
                player.playNotifySound(SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(variant).value(), SoundSource.RECORDS, 1, 1);
    }

    void talk(int callAt, boolean called, boolean loaded) {
        if (talk == null)
            return;
        RaceTalk.Line line = talk.tick(meeting.left, callAt, meeting.bets.closed(), called, loaded);
        if (line == null)
            return;
        Map<String, Component> slots = new HashMap<>();
        line.slots().forEach((key, value) -> slots.put(key, switch (key) {
            case "race" -> meeting.name().plainCopy();
            case "venue" -> CustomRace.fieldName(meeting.field, null);
            case "surface" -> Component.translatable("race.umapyoi.surface." + value);
            default -> Component.literal(value.toString());
        }));
        RaceTalkPayload payload = new RaceTalkPayload(line.cell(), line.kind(), line.index(), line.gate(), slots, line.ticks());
        for (ServerPlayer player : meeting.level.players())
            PacketDistributor.sendToPlayer(player, payload);
    }

    void startCommentary() {
        commentary = meeting.session.commentary();
    }

    void commentate() {
        if (commentary == null)
            return;
        RaceSession session = meeting.session;
        List<RaceSession.Place> places = meeting.result.isEmpty() ? session.places() : meeting.result;
        RaceCommentary.Line line = commentary.update(session.raceTicks(), places, meeting.stage != Stage.RUNNING, meeting.stage == Stage.LEAVING);
        if (line == null)
            return;
        // Leave room for the turn even when the meeting drew the largest possible number.
        int pick = (meeting.meetingId >>> 2) + line.turn();
        RaceSayPayload say = new RaceSayPayload(line.kind().name().toLowerCase(Locale.ROOT), line.how(), pick, line.gates(), line.numbers(), line.loud());
        for (ServerPlayer player : meeting.level.players())
            if (say.loud() || line.kind() == RaceCommentary.Kind.PLACES || !session.running(player))
                PacketDistributor.sendToPlayer(player, say);
    }

    /** To those who watch; the runners have better things to do. */
    void showLive() {
        RaceLivePayload live = new RaceLivePayload(meeting.session.spots());
        for (ServerPlayer player : meeting.level.players())
            if (!meeting.bound.contains(player.getUUID()))
                PacketDistributor.sendToPlayer(player, live);
    }

    void firework() {
        RacecourseData data = RacecourseData.get(meeting.level);
        RaceGrounds grounds = RaceGrounds.of(data);
        if (grounds == null)
            return;
        RandomSource random = meeting.level.getRandom();
        TrackGeometry.Point at = grounds.firework(random);
        FireworkExplosion.Shape[] shapes = FireworkExplosion.Shape.values();
        DyeColor[] dyes = DyeColor.values();
        FireworkExplosion explosion = new FireworkExplosion(shapes[random.nextInt(shapes.length - 1)],
                it.unimi.dsi.fastutil.ints.IntList.of(dyes[random.nextInt(dyes.length)].getFireworkColor(), dyes[random.nextInt(dyes.length)].getFireworkColor()),
                it.unimi.dsi.fastutil.ints.IntList.of(dyes[random.nextInt(dyes.length)].getFireworkColor()), random.nextBoolean(), random.nextBoolean());
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        rocket.set(DataComponents.FIREWORKS, new Fireworks(1 + random.nextInt(2), List.of(explosion)));
        // From above anything in the infield.
        meeting.level.addFreshEntity(new FireworkRocketEntity(meeting.level, data.origin().getX() + at.x(), data.origin().getY() + 4, data.origin().getZ() + at.z(), rocket));
    }

    // ---- the roster

    RaceMeetingPayload payload() {
        RaceSession session = meeting.session;
        RaceSetup setup = meeting.setup;
        RaceMeetingPayload.Course course = RaceMeetingPayload.Course.NONE;
        if (session != null) {
            RacecourseData data = RacecourseData.get(meeting.level);
            course = new RaceMeetingPayload.Course(CourseShape.of(session.track()), (float) session.distance(),
                    (float) session.layout().finalFrom(), data.origin().asLong());
        }
        return new RaceMeetingPayload(true, meeting.race.id(), meeting.field, meeting.applicantName, meeting.stage.ordinal(),
                meeting.stage == Stage.RUNNING ? session.raceTicks() : meeting.left, meeting.level.getGameTime(),
                UmapyoiConfig.RACE_MEETING_CLOSE_SECONDS.get() * 20, (float) setup.distanceMeters(), setup.surface().ordinal(),
                setup.leftHanded(), setup.weather().ordinal(), meeting.runnerLevel, course, rows());
    }

    private List<Slot> roster() {
        // A time trial's spare stalls only show once a player is in one.
        if (meeting.stage.ordinal() < Stage.RUNNING.ordinal())
            meeting.refreshSouls();
        return meeting.slots.stream().filter(slot -> !slot.spare || slot.player() != null)
                .sorted((a, b) -> Integer.compare(a.lane, b.lane)).toList();
    }

    /** Where she stands with the crowd: her popularity, and what it would be by her stats alone. */
    record Standing(int pop, int paper, byte[] tips) {
    }

    /** Of everybody who runs, by stall. */
    Map<Slot, Standing> standings() {
        return standings(roster());
    }

    private Map<Slot, Standing> standings(List<Slot> all) {
        List<Integer> favourites = meeting.bets == null ? List.of() : meeting.bets.favourites();
        List<Slot> running = all.stream().filter(Slot::runs).toList();
        List<RacePopularity.Rating> ratings = RacePopularity.rate(running.stream().map(slot -> UmaSoulUtils.getProperty(slot.soul).toArray()).toList());
        Map<Slot, Standing> standings = new LinkedHashMap<>();
        for (int i = 0; i < running.size(); i++) {
            Slot slot = running.get(i);
            RacePopularity.Rating rating = ratings.get(i);
            int rank = favourites.indexOf(slot.lane);
            standings.put(slot, new Standing(rank < 0 ? rating.place() : rank + 1, rating.place(), rating.tips()));
        }
        return standings;
    }

    private List<RaceMeetingPayload.Row> rows() {
        List<Slot> all = roster();
        var standings = standings(all);
        List<RaceSession.Place> result = meeting.result;
        List<RaceMeetingPayload.Row> rows = new ArrayList<>();
        for (Slot slot : all) {
            Standing standing = standings.get(slot);
            int place = 0;
            float time = 0;
            for (int i = 0; i < result.size(); i++)
                if (result.get(i).lane() == slot.lane) {
                    place = result.get(i).time() < 0 ? -1 : i + 1;
                    time = (float) result.get(i).time();
                }
            rows.add(new RaceMeetingPayload.Row(slot.lane + 1, UmaSoulUtils.getName(slot.soul), slot.playerName, slot.scratched, form(slot.soul, slot.player() == null),
                    standing == null ? 0 : standing.pop(), standing == null ? new byte[RacePopularity.COLUMNS] : standing.tips(),
                    !result.isEmpty() && place == 0 ? -1 : place, time));
        }
        return rows;
    }

    RaceMeetingPayload.Form form(ItemStack soul, boolean rival) {
        int[] stats = UmaSoulUtils.getProperty(soul).toArray();
        byte[] grades = new byte[RaceMeetingPayload.Form.STATS];
        for (int i = 0; i < grades.length; i++)
            grades[i] = (byte) Mth.clamp(stats[i], 0, UmaSoulUtils.MAX_PROPERTY);
        return new RaceMeetingPayload.Form(grades, aptitudes(soul, rival), (byte) UmaSoulUtils.getMotivation(soul).ordinal(),
                RaceSkills.carried(soul, meeting.setup).stream().map(id -> RaceSkillInfo.of(soul, id)).toList());
    }

    byte[] aptitudes(ItemStack soul, boolean rival) {
        RaceSetup setup = meeting.setup;
        byte[] aptitudes = new byte[RaceMeetingPayload.Form.APTITUDES];
        Distance distance = setup.category();
        int shift = setup.aptitudeShift(rival);
        aptitudes[RaceMeetingPayload.Form.SURFACE] = (byte) RaceStats.surfaceGrade(soul, setup.surface(), shift).ordinal();
        aptitudes[RaceMeetingPayload.Form.DISTANCE] = (byte) (distance == null ? Aptitude.C : RaceStats.distanceGrade(soul, distance, shift)).ordinal();
        Aptitude[] styles = RaceStyle.aptitudes(soul, meeting.level);
        for (int i = 0; i < styles.length; i++)
            aptitudes[RaceMeetingPayload.Form.STYLES + i] = (byte) styles[i].ordinal();
        return aptitudes;
    }
}
