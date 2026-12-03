package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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

    /** To those who watch; the runners have better things to do. */
    void showLive() {
        RaceLivePayload live = new RaceLivePayload(meeting.session.spots());
        for (ServerPlayer player : meeting.level.players())
            if (!meeting.bound.contains(player.getUUID()))
                PacketDistributor.sendToPlayer(player, live);
    }

    void firework() {
        RacecourseData data = RacecourseData.get(meeting.level);
        TrackGeometry track = data.track();
        RandomSource random = meeting.level.getRandom();
        TrackGeometry.Point at = track.pointAt(track.homeStraightStart() + random.nextDouble() * track.straight(), track.inner() - 5 - random.nextDouble() * 6);
        FireworkExplosion.Shape[] shapes = FireworkExplosion.Shape.values();
        DyeColor[] dyes = DyeColor.values();
        FireworkExplosion explosion = new FireworkExplosion(shapes[random.nextInt(shapes.length - 1)],
                it.unimi.dsi.fastutil.ints.IntList.of(dyes[random.nextInt(dyes.length)].getFireworkColor(), dyes[random.nextInt(dyes.length)].getFireworkColor()),
                it.unimi.dsi.fastutil.ints.IntList.of(dyes[random.nextInt(dyes.length)].getFireworkColor()), random.nextBoolean(), random.nextBoolean());
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        rocket.set(DataComponents.FIREWORKS, new Fireworks(1 + random.nextInt(2), List.of(explosion)));
        meeting.level.addFreshEntity(new FireworkRocketEntity(meeting.level, data.origin().getX() + at.x(), data.origin().getY() + 1.5, data.origin().getZ() + at.z(), rocket));
    }

    // ---- the roster

    RaceMeetingPayload payload() {
        RaceSession session = meeting.session;
        RaceSetup setup = meeting.setup;
        RaceMeetingPayload.Course course = RaceMeetingPayload.Course.NONE;
        if (session != null) {
            RacecourseData data = RacecourseData.get(meeting.level);
            TrackGeometry track = session.track();
            course = new RaceMeetingPayload.Course((float) track.straight(), (float) track.radius(), (float) track.width(),
                    (float) track.finish(), (float) session.distance(), (float) session.layout().finalFrom(), data.origin().asLong());
        }
        return new RaceMeetingPayload(true, meeting.race.id(), meeting.field, meeting.applicantName, meeting.stage.ordinal(),
                meeting.stage == Stage.RUNNING ? session.raceTicks() : meeting.left, meeting.level.getGameTime(),
                UmapyoiConfig.RACE_MEETING_CLOSE_SECONDS.get() * 20, (float) setup.distanceMeters(), setup.surface().ordinal(),
                setup.leftHanded(), setup.weather().ordinal(), meeting.runnerLevel, course, rows());
    }

    private List<RaceMeetingPayload.Row> rows() {
        // A time trial's spare stalls only show once a player is in one.
        List<Slot> all = meeting.slots.stream().filter(slot -> !slot.spare || slot.player() != null)
                .sorted((a, b) -> Integer.compare(a.lane, b.lane)).toList();
        if (meeting.stage.ordinal() < Stage.RUNNING.ordinal())
            meeting.refreshSouls();
        List<Integer> favourites = meeting.bets == null ? List.of() : meeting.bets.favourites();
        List<Slot> running = all.stream().filter(slot -> !slot.scratched).toList();
        List<RacePopularity.Rating> ratings = RacePopularity.rate(running.stream().map(slot -> UmaSoulUtils.getProperty(slot.soul).toArray()).toList());
        List<RaceSession.Place> result = meeting.result;
        List<RaceMeetingPayload.Row> rows = new ArrayList<>();
        for (Slot slot : all) {
            int rated = running.indexOf(slot);
            int place = 0;
            float time = 0;
            for (int i = 0; i < result.size(); i++)
                if (result.get(i).lane() == slot.lane) {
                    place = result.get(i).time() < 0 ? -1 : i + 1;
                    time = (float) result.get(i).time();
                }
            rows.add(new RaceMeetingPayload.Row(slot.lane + 1, UmaSoulUtils.getName(slot.soul), slot.playerName, slot.scratched, form(slot),
                    rated < 0 ? 0 : favourites.contains(slot.lane) ? favourites.indexOf(slot.lane) + 1 : ratings.get(rated).place(), rated < 0 ? new byte[RacePopularity.COLUMNS] : ratings.get(rated).tips(),
                    !result.isEmpty() && place == 0 ? -1 : place, time));
        }
        return rows;
    }

    private RaceMeetingPayload.Form form(Slot slot) {
        RaceSetup setup = meeting.setup;
        int[] stats = UmaSoulUtils.getProperty(slot.soul).toArray();
        byte[] grades = new byte[RaceMeetingPayload.Form.STATS];
        for (int i = 0; i < grades.length; i++)
            grades[i] = (byte) Mth.clamp(stats[i], 0, 39);
        byte[] aptitudes = new byte[RaceMeetingPayload.Form.APTITUDES];
        Distance distance = setup.category();
        aptitudes[RaceMeetingPayload.Form.SURFACE] = (byte) UmaSoulUtils.getSurfaceAptitude(slot.soul)[setup.surface().ordinal()].ordinal();
        aptitudes[RaceMeetingPayload.Form.DISTANCE] = (byte) (distance == null ? Aptitude.C : UmaSoulUtils.getDistanceAptitude(slot.soul)[distance.ordinal()]).ordinal();
        Aptitude[] styles = RaceStyle.aptitudes(slot.soul, meeting.level);
        for (int i = 0; i < styles.length; i++)
            aptitudes[RaceMeetingPayload.Form.STYLES + i] = (byte) styles[i].ordinal();
        return new RaceMeetingPayload.Form(grades, aptitudes, (byte) UmaSoulUtils.getMotivation(slot.soul).ordinal(), List.copyOf(UmaSoulUtils.getSkills(slot.soul)));
    }
}
