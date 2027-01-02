package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import org.jetbrains.annotations.Nullable;

import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.block.CourseSliceBlock;
import net.tracen.umapyoi.block.FlagpoleBlock;
import net.tracen.umapyoi.race.terrain.RaceTerrain;
import net.tracen.umapyoi.race.terrain.RaceTerrainGenerator;
import net.tracen.umapyoi.race.track.TrackBuilder;
import net.tracen.umapyoi.race.track.TrackSkirt;
import net.tracen.umapyoi.race.track.VenueSite;
import net.tracen.umapyoi.race.track.CoursePlan;
import net.tracen.umapyoi.race.track.Facilities;
import net.tracen.umapyoi.race.track.OvalTrack;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.race.track.TrackScreens;
import net.tracen.umapyoi.utils.Surface;

/**
 * The race world: a separate dimension (flat, no mobs, the overworld's time of day) where races are run, so race
 * rules never mix with survival. It holds one course, built the first time someone goes there.
 * Going in remembers where the player came from; leaving sends them back. What they carry stays at the
 * door ({@link RaceStash}).
 */
public final class RaceWorld {
    public static final ResourceKey<Level> RACECOURSE = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "racecourse"));
    /** The race world's only biome: plain, nothing spawns, and it can rain. */
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "racecourse"));
    private static final String RETURN_TAG = "umapyoi_race_return";
    private static final String MODE = "mode";
    /** Distance poles stand every this many race meters before the finish. */
    private static final double POLE_METERS = 200;
    /** A race's stalls stand at least this far from either end of a straight. */

    /** What {@link #enter} did. */
    public enum Entry {
        SENT, PREPARING, BUSY, ALREADY_THERE, MISSING
    }

    private RaceWorld() {
    }

    public static boolean isRaceWorld(Level level) {
        return level.dimension() == RACECOURSE;
    }

    @Nullable
    public static ServerLevel level(MinecraftServer server) {
        return server.getLevel(RACECOURSE);
    }

    /** Whether the course is taken: a race meeting, a time trial (or one being set up), or building. */
    public static boolean busy() {
        return RaceMeeting.active() || TimeTrial.setup() != null || RaceSession.current() != null || TrackBuilder.busy();
    }

    /** The race the course is used for now; null if none. */
    @Nullable
    static RaceSetup inUseFor() {
        RaceSetup meeting = RaceMeeting.setup();
        return meeting != null ? meeting : TimeTrial.setup();
    }

    /** The course the config describes. */
    public static OvalTrack configuredTrack() {
        return track(UmapyoiConfig.TRACK_LAP_METERS.get(), UmapyoiConfig.TRACK_STRAIGHT_METERS.get(),
                UmapyoiConfig.TRACK_WIDTH.get());
    }

    public static OvalTrack track(double lapMeters, double straightMeters, int width) {
        return TrackGeometry.fromMeters(lapMeters, straightMeters, width, UmapyoiConfig.TRACK_FINISH_METERS.get(),
                CourseLibrary.METERS_PER_BLOCK);
    }

    /**
     * Sends a player to the course, building it (Nullum) first if nothing is built yet. Nothing in the mod calls it
     * now; the in-game checks (reference/dev-checks) use it to bring their bot in.
     */
    public static Entry enter(ServerPlayer player) {
        ServerLevel race = level(player.server);
        if (race == null)
            return Entry.MISSING;
        RacecourseData data = RacecourseData.get(race);
        if (data.built()) {
            if (isRaceWorld(player.level()))
                return Entry.ALREADY_THERE;
            sendToCourse(player, race, data);
            return Entry.SENT;
        }
        if (TrackBuilder.busy())
            return Entry.BUSY;
        build(race, configuredTrack(),
                percent -> player.displayClientMessage(
                        Component.translatable("umapyoi.command.racetrack.progress", percent), true),
                result -> {
                    if (!player.hasDisconnected())
                        sendToCourse(player, race, data);
                });
        return Entry.PREPARING;
    }

    /** The race field with no venue: the stadium, as the track system was before venues (and where it starts from). */
    public static final ResourceLocation NULLUM = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "nullum");

    /**
     * Builds the stadium (Nullum), replacing the course already there (whose area is cleared too, a venue's whole area
     * with its skirt). The caller checks {@link TrackBuilder#busy()} first.
     */
    public static void build(ServerLevel race, OvalTrack track, IntConsumer onProgress, Consumer<TrackBuilder.Result> onDone) {
        RacecourseData data = RacecourseData.get(race);
        OvalTrack previous = data.baseTrack();
        BlockPos origin = data.built() || previous != null ? data.origin() : groundAtCentre(race);
        int[] oldVenue = data.venue() != null ? data.builtArea() : null;
        RaceWorldEvents.used();
        data.startBuilding(origin);
        TrackBuilder.startStadium(race, origin, track, previous, oldVenue, poleSpacing(), onProgress, result -> {
            data.markBuilt(track);
            onDone.accept(result);
        });
    }

    /**
     * Where a race this many blocks long starts, in blocks on from the goal post: always on a straight
     * (never on a curve), and where it finishes as near the goal post as it can.
     *
     * @param course the course as built: progress 0 at the goal post
     */
    public static double startAt(TrackGeometry course, double distance) {
        return CoursePlan.startAt(course, distance);
    }

    /** Where a race this many blocks long finishes, in blocks on from the goal post (below zero: before it). */
    public static double finishAt(TrackGeometry course, double distance) {
        return CoursePlan.finishAt(course, distance);
    }

    static double blocks(RaceSetup setup) {
        return setup.distanceMeters() / CourseLibrary.METERS_PER_BLOCK;
    }

    /**
     * The venue a field's race meetings are held at: its course file's, if it has one with a stand; else null, and they
     * are held at Nullum (the stadium).
     */
    @Nullable
    public static CourseLibrary.Venue venueFor(@Nullable ResourceLocation field) {
        if (field == null)
            return null;
        CourseLibrary.Venue venue = CourseLibrary.venue(field, CourseLibrary.METERS_PER_BLOCK);
        return venue != null && venue.facilities() != null ? venue : null;
    }

    /**
     * Makes the course the one a field's meetings are held at ({@link #venueFor}), building it in place of what stands
     * there (every course has the same origin). Anyone still in the race world is sent back first. The caller checks
     * {@link #busy()} first.
     *
     * @return false if that course is already there, or nothing is built and it's Nullum (the caller builds it as
     *         before); else onDone is called once it is built
     */
    public static boolean switchTo(ServerLevel race, @Nullable ResourceLocation field, IntConsumer onProgress, Runnable onDone) {
        RacecourseData data = RacecourseData.get(race);
        CourseLibrary.Venue wanted = venueFor(field);
        CourseLibrary.Venue built = data.built() ? data.venue() : null;
        if (wanted == null ? !data.built() || built == null : built != null && built.id().equals(wanted.id()))
            return false;
        sendOut(race, Component.translatable("race." + Umapyoi.MODID + ".field." + (wanted == null ? NULLUM : wanted.id()).getPath()));
        if (wanted != null)
            buildCourse(race, wanted.id(), onProgress, result -> onDone.run());
        else
            build(race, configuredTrack(), onProgress, result -> onDone.run());
        return true;
    }

    /** Everyone still in the race world (normally nobody: a meeting sends its visitors back) back to where they came from. */
    private static void sendOut(ServerLevel race, Component to) {
        for (ServerPlayer player : List.copyOf(race.players()))
            if (leave(player))
                player.sendSystemMessage(Component.translatable("umapyoi.race.switching", to));
    }

    /**
     * Builds a venue's bare track (new track system) at the course's origin in its usual look, replacing what is
     * there. The caller checks {@link TrackBuilder#busy()} first.
     *
     * @return false if there is no such venue
     */
    public static boolean buildCourse(ServerLevel race, ResourceLocation id, IntConsumer onProgress, Consumer<TrackBuilder.Result> onDone) {
        double scale = CourseLibrary.METERS_PER_BLOCK;
        CourseLibrary.Venue venue = CourseLibrary.venue(id, scale);
        if (venue == null)
            return false;
        RacecourseData data = RacecourseData.get(race);
        OvalTrack previous = data.baseTrack();
        BlockPos origin = data.built() || previous != null ? data.origin() : groundAtCentre(race);
        VenueSite site;
        try {
            site = site(race, venue);
            if (site != null && !site.relief().fits(origin.getY(), race.getMinBuildHeight(), race.getMaxBuildHeight()))
                throw new IllegalArgumentException("Course heights outside the buildable range of this world");
        } catch (IllegalArgumentException invalid) {
            LogUtils.getLogger().error("Cannot build {}: {}", id, invalid.getMessage());
            return false;
        }
        RaceWorldEvents.used();
        data.startBuilding(origin);
        String main = venue.main().id();
        List<List<CourseLibrary.Line>> order = venue.order(main);
        List<CourseLibrary.Line> all = new ArrayList<>(venue.loops());
        all.addAll(venue.chutes());
        int[] area = TrackBuilder.venueArea(all.stream().map(CourseLibrary.Line::plan).toList(), site);
        TrackBuilder.startVenue(race, origin, plans(order), surfaces(order, null), all.stream().map(CourseLibrary.Line::plan).toList(), site,
                poleSpacing(), previous, data.builtArea(), onProgress, result -> {
            // the hills blended round it count as its area too: a venue built here later puts them back
            data.markBuiltCourse(id, scale, main, venue.checksum(), new int[] { area[0] - TrackSkirt.SKIRT, area[1] + TrackSkirt.SKIRT,
                    area[2] - TrackSkirt.SKIRT, area[3] + TrackSkirt.SKIRT });
            onDone.accept(result);
        });
        return true;
    }

    /** Where the venue's facilities stand, beside its outermost loop; null if it has none. */
    @Nullable
    private static VenueSite site(ServerLevel race, CourseLibrary.Venue venue) {
        if (venue.facilities() == null)
            return null;
        return new VenueSite(venue.facilities(), venue.main().loop(), venue.relief(race),
                venue.hidden().stream().map(CourseLibrary.Line::loop).toList(), venue.scenery());
    }

    private static List<List<CoursePlan.Line>> plans(List<List<CourseLibrary.Line>> groups) {
        return groups.stream().map(group -> group.stream().map(CourseLibrary.Line::plan).toList()).toList();
    }

    /** What each line is run on, through all the groups in order: the first group painted as given (null: its own). */
    private static List<Surface> surfaces(List<List<CourseLibrary.Line>> groups, @Nullable Surface paint) {
        List<Surface> surfaces = new ArrayList<>();
        for (int g = 0; g < groups.size(); g++)
            for (CourseLibrary.Line line : groups.get(g))
                surfaces.add(g == 0 && paint != null ? paint : line.surface());
        return surfaces;
    }

    /**
     * What a race on this surface paints the line on top as: null if the line is of that surface, else the race's own
     * (a turf race at a venue with only dirt runs on its dirt loop painted as turf; a synthetic race, on turf painted
     * as synthetic), as the stadium is painted for each race.
     */
    @Nullable
    private static Surface paint(CourseLibrary.Venue venue, String top, Surface surface) {
        CourseLibrary.Line line = venue.line(top);
        return line == null || line.surface() == surface ? null : surface;
    }

    /**
     * Lays a venue out with this line on top (a loop, or a chute and its loop), if it isn't already.
     *
     * @return false if nothing needed doing (onDone isn't called then)
     */
    private static boolean lay(ServerLevel race, RacecourseData data, CourseLibrary.Venue venue, String top, @Nullable Surface paint,
            IntConsumer onProgress, Runnable onDone) {
        String now = data.top();
        if (now.equals(top) && data.paint() == paint && !data.halfDressed())
            return false;
        // Only the lines trading places change, unless a layout was cut short: then any may be a mix.
        List<CourseLibrary.Line> lines = new ArrayList<>();
        if (data.halfDressed()) {
            lines.addAll(venue.loops());
            lines.addAll(venue.chutes());
        } else {
            lines.addAll(venue.group(now));
            for (CourseLibrary.Line line : venue.group(top))
                if (!lines.contains(line))
                    lines.add(line);
        }
        List<CoursePlan.Line> touched = lines.stream().map(CourseLibrary.Line::plan).toList();
        RaceWorldEvents.used();
        data.startLaying(top, paint);
        List<List<CourseLibrary.Line>> order = venue.order(top);
        TrackBuilder.layVenue(race, data.origin(), plans(order), surfaces(order, paint), touched, site(race, venue), onProgress, () -> {
            data.markLaid();
            onDone.run();
        });
        return true;
    }

    /**
     * Puts a venue back in its usual look (its main loop on top) after a race, if it isn't. The caller checks
     * {@link #busy()} first.
     */
    static void restore(ServerLevel race) {
        RacecourseData data = RacecourseData.get(race);
        CourseLibrary.Venue venue = data.venue();
        if (venue != null && data.built())
            lay(race, data, venue, venue.main().id(), null, percent -> {
            }, () -> {
            });
    }

    /**
     * The course as a race sees it: progress 0 at its start. On a venue the race runs on its official start's line (a
     * loop, or a chute and its loop) on its loop ({@link RaceSetup#loop}), or else that loop, its finish fixed, and is
     * exactly its distance, started that far before it.
     */
    static TrackGeometry raceTrack(RacecourseData data, RaceSetup setup) {
        CourseLibrary.Venue venue = data.venue();
        if (venue != null) {
            TrackGeometry way = venue.lineFor(setup.surface(), setup.distanceMeters(), setup.loop()).track();
            return way.shifted(way.wrap(-blocks(setup)));
        }
        TrackGeometry course = data.track();
        return course.shifted(startAt(course, blocks(setup)));
    }

    /** Blocks past the join a runner counts as past it; blocks after the join where the layouts may still differ (the merge itself); blocks before the leader reaches the next difference that the switch must be done by. */
    private static final double MERGE_CLEAR = 4, JOIN_CLEAR = 20, DEADLINE_MARGIN = 40;

    /**
     * For a race on a chute that follows another loop's own stretch ({@link CourseLibrary.Line#follows}): what switching
     * it to its own loop's layout changes, and when (just past the join; at the latest before the leader comes round to
     * the first change after it). Null for any other race.
     */
    @Nullable
    static LoopSwitch loopSwitch(ServerLevel race, RaceSetup setup) {
        RacecourseData data = RacecourseData.get(race);
        CourseLibrary.Venue venue = data.venue();
        if (venue == null)
            return null;
        CourseLibrary.Line line = venue.lineFor(setup.surface(), setup.distanceMeters(), setup.loop());
        CourseLibrary.Line own = line.into() == null ? null : venue.loop(line.into());
        if (line.follows() == null || line.route() == null || own == null || venue.loop(line.follows()) == null)
            return null;
        long t0 = System.nanoTime();
        // race progress 0 is the gate, finishAt - distance along the way from the chute's free end; the join is the chute's end
        double mergeAt = line.chute().length() - (line.route().longest() - blocks(setup));
        List<List<CourseLibrary.Line>> from = venue.order(line.follows()), to = venue.order(own.id());
        VenueSite site = site(race, venue);
        int[][] columns = TrackBuilder.switchColumns(plans(from), plans(to), venue.area(2), site);
        TrackGeometry loop = own.loop();
        TrackGeometry.Point end = line.chute().pointAt(line.chute().length(), 0);
        double join = loop.locate(end.x(), end.z()).progress(), first = Double.MAX_VALUE;
        for (int[] c : columns) {
            double after = loop.wrap(loop.locate(c[0] + 0.5, c[1] + 0.5).progress() - join);
            if (after > JOIN_CLEAR && after < loop.lap() - JOIN_CLEAR)
                first = Math.min(first, after);
        }
        double deadlineAt = Math.max(mergeAt + MERGE_CLEAR, first == Double.MAX_VALUE ? Double.MAX_VALUE : mergeAt + first - DEADLINE_MARGIN);
        LogUtils.getLogger().debug("Race on {}: switches from {} to {} past {} blocks, by {} at the latest; {} columns change (worked out in {} ms)",
                line.id(), line.follows(), own.id(), Math.round(mergeAt), Math.round(deadlineAt), columns.length, (System.nanoTime() - t0) / 1_000_000);
        return new LoopSwitch(mergeAt + MERGE_CLEAR, deadlineAt, () -> {
            Surface paint = paint(venue, own.id(), setup.surface());
            data.startLaying(own.id(), paint);
            TrackBuilder.switchVenue(race, data.origin(), plans(to), surfaces(to, paint), columns, site, data::markLaid);
        });
    }

    /**
     * Repaints the course for a race, if it isn't already laid out that way. The caller checks
     * {@link TrackBuilder#busy()} first and that there is a course.
     *
     * @return false if nothing needed doing (onDone isn't called then)
     */
    public static boolean dress(ServerLevel race, RaceSetup setup, IntConsumer onProgress, Runnable onDone) {
        RacecourseData data = RacecourseData.get(race);
        CourseLibrary.Venue venue = data.venue();
        if (venue != null) { // finish lines fixed: the race's line is laid out on top
            // a chute that follows another loop's own stretch starts laid out as that loop (LoopSwitch)
            String top = venue.laidAtStart(venue.lineFor(setup.surface(), setup.distanceMeters(), setup.loop()).id());
            Surface paint = paint(venue, top, setup.surface());
            if (!data.venueStale())
                return lay(race, data, venue, top, paint, onProgress, onDone);
            // Built from another version of its file: built again first (its usual look), then laid out.
            LogUtils.getLogger().info("Racecourse {} was built from another version of its file: building it again", venue.id());
            buildCourse(race, venue.id(), percent -> onProgress.accept(percent / 2), result -> {
                if (!lay(race, data, venue, top, paint, percent -> onProgress.accept(50 + percent / 2), onDone))
                    onDone.run();
            });
            return true;
        }
        OvalTrack track = data.baseTrack();
        if (track == null)
            return false;
        double finish = finishAt(track, blocks(setup));
        if (!data.needsDressing(setup.surface(), setup.leftHanded(), finish))
            return false;
        RaceWorldEvents.used();
        OvalTrack previous = data.dressedTrack();
        data.startDressing();
        // The finish line, goal post and distance poles go where this race finishes.
        TrackBuilder.dressStadium(race, data.origin(), track.withMirrored(setup.leftHanded()).shifted(finish), previous, setup.surface(), poleSpacing(),
                onProgress, () -> {
                    data.markDressed(setup.surface(), setup.leftHanded(), finish);
                    onDone.run();
                });
        return true;
    }

    /** Hoists the flag of a field's country beside the big screen, at Nullum too. */
    static void hoist(ServerLevel race, RacecourseData data, ResourceLocation field) {
        CourseLibrary.Venue venue = data.venue();
        Facilities facilities = venue != null ? venue.facilities() : data.baseTrack() == null ? null : Facilities.of(data.baseTrack());
        if (facilities != null)
            TrackScreens.hoist(race, data.origin(), facilities.screen(), UmapyoiAPI.getRaceFieldRegistry(race).getOptional(field)
                    .flatMap(at -> FlagpoleBlock.FLAG.getValue(at.country())).orElse(FlagpoleBlock.Flag.WHITE));
    }

    private static double poleSpacing() {
        return POLE_METERS / CourseLibrary.METERS_PER_BLOCK;
    }

    /** Puts a player at the start of the home straight, looking down it. */
    public static void sendToCourse(ServerPlayer player, ServerLevel race, RacecourseData data) {
        TrackGeometry track = data.course();
        if (track == null)
            return;
        remember(player);
        TrackGeometry.Point view = track.pointAt(track.homeStraightStart() + 2, track.middle());
        BlockPos origin = data.origin();
        double y = CourseSliceBlock.feet(race, origin, view.x(), view.z());
        player.teleportTo(race, origin.getX() + view.x(), y, origin.getZ() + view.z(), view.yaw(), 0);
    }

    /** Sends a player somewhere in the race world, in adventure mode until they leave. */
    static void visit(ServerPlayer player, ServerLevel race, Vec3 at, float yaw) {
        remember(player);
        player.stopRiding();
        player.teleportTo(race, at.x, at.y, at.z, yaw, 0);
        if (isRaceWorld(player.level()) && player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE)
            player.setGameMode(GameType.ADVENTURE);
    }

    /** Sends a player back to where they came from (or to the world spawn). False if they aren't in the race world. */
    public static boolean leave(ServerPlayer player) {
        if (!isRaceWorld(player.level()))
            return false;
        CompoundTag back = player.getPersistentData().getCompound(RETURN_TAG);
        player.getPersistentData().remove(RETURN_TAG);
        if (back.contains(MODE))
            player.setGameMode(GameType.byId(back.getInt(MODE)));
        ServerLevel target = null;
        ResourceLocation dimension = back.contains("dimension") ? ResourceLocation.tryParse(back.getString("dimension")) : null;
        if (dimension != null)
            target = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        if (target != null && !isRaceWorld(target)) {
            player.teleportTo(target, back.getDouble("x"), back.getDouble("y"), back.getDouble("z"),
                    back.getFloat("yaw"), back.getFloat("pitch"));
            return true;
        }
        ServerLevel overworld = player.server.overworld();
        BlockPos spawn = overworld.getSharedSpawnPos();
        overworld.getChunk(spawn);
        BlockPos top = overworld.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn);
        player.teleportTo(overworld, top.getX() + 0.5, top.getY(), top.getZ() + 0.5, player.getYRot(), 0);
        return true;
    }

    /** Where they came from, and their game mode, to go back to when they leave. */
    private static void remember(ServerPlayer player) {
        if (!isRaceWorld(player.level()))
            saveReturnPoint(player);
        CompoundTag back = player.getPersistentData().getCompound(RETURN_TAG);
        if (!back.contains(MODE)) {
            back.putInt(MODE, player.gameMode.getGameModeForPlayer().getId());
            player.getPersistentData().put(RETURN_TAG, back);
        }
    }

    private static void saveReturnPoint(ServerPlayer player) {
        CompoundTag back = new CompoundTag();
        back.putString("dimension", player.level().dimension().location().toString());
        back.putDouble("x", player.getX());
        back.putDouble("y", player.getY());
        back.putDouble("z", player.getZ());
        back.putFloat("yaw", player.getYRot());
        back.putFloat("pitch", player.getXRot());
        player.getPersistentData().put(RETURN_TAG, back);
    }

    private static BlockPos groundAtCentre(ServerLevel race) {
        // On the race world's terrain courses are built at its base, its builders levelling the hills round them.
        if (RaceTerrainGenerator.ground(race, 0, 0).isPresent())
            return new BlockPos(0, RaceTerrain.BASE, 0);
        race.getChunk(0, 0);
        return new BlockPos(0, race.getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0) - 1, 0);
    }
}
