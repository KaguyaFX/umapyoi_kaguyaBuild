package net.tracen.umapyoi.race;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Supplier;
import java.util.zip.CRC32;

import javax.annotation.Nullable;

import com.google.common.base.Suppliers;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.tracen.umapyoi.race.track.CoursePlan;
import net.tracen.umapyoi.race.track.CourseRelief;
import net.tracen.umapyoi.race.track.Facilities;
import net.tracen.umapyoi.race.track.HeightProfile;
import net.tracen.umapyoi.race.track.OpenLine;
import net.tracen.umapyoi.race.track.PathTrack;
import net.tracen.umapyoi.race.track.RouteTrack;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.race.track.VenueInfield;
import net.tracen.umapyoi.utils.Surface;

/**
 * Racecourses drawn as lines (new track system): the venue files under {@code data/<namespace>/race_course/}, made by
 * {@code field_convert.py} from a drawing. Read from the mod's own jar, so the server and every client have the very
 * same venue without sending it (venues from datapacks would need syncing; not yet).
 * <p>
 * A venue holds every running line of a racecourse in one frame, in metres: its loops (each starting at its finish
 * line, in running order) and its chutes (from their free end to where they meet their loop), each as its reference
 * line one block outside the inner rail. It becomes blocks at the meters per block the caller gives, the same on both
 * sides ({@link CourseShape} carries it).
 * <p>
 * The venue's usual look has its loops outer first: each keeps its own place, an inner loop stopping at the outer
 * one's inner rail, and no chute. A race lays its own way out in full on top ({@link Venue#order}): its loop, or a
 * chute and the loop it runs into ({@link RouteTrack}).
 */
public final class CourseLibrary {
    /** How many race metres one block stands for: the venues are drawn for it. */
    public static final double METERS_PER_BLOCK = 3.2;

    /**
     * One running line of a venue: a loop, or a chute (with the way a race runs from it: down the chute and round the
     * loop it runs into).
     *
     * @param heights the line's own height profile, or null if the file gives none
     * @param follows for a chute drawn on another loop's own stretch (Nakayama's Arima Kinen: the outer course from the
     *                gate to where it meets the inner one), that loop: the race is laid out as that loop's until everyone
     *                is past the join ({@link RaceSession}), then as its own loop's; else null
     * @param always  for a chute that lies on the ground in the venue's usual look too (Longchamp's), under the loops
     */
    public record Line(String id, Surface surface, int width, @Nullable PathTrack loop, @Nullable OpenLine chute, @Nullable String into,
            @Nullable RouteTrack route, @Nullable String follows, boolean always, @Nullable HeightProfile heights) {
        public CoursePlan.Line plan() {
            return new CoursePlan.Line(id, surface == Surface.DIRT, loop, chute, route == null ? 0 : route.extraLaps());
        }

        /** What a race on it runs on, progress 0 at the finish line: the loop, or the chute's way. */
        public TrackGeometry track() {
            return loop != null ? loop : route;
        }
    }

    /** An official start: a race of this many metres starts on this line (the distance is measured back from the finish). */
    public record Start(String id, String line, double meters) {
    }

    /**
     * A venue at one scale, as loaded.
     *
     * @param loops  its loops, the outer first (an inner loop is always the shorter one)
     * @param hidden loops nobody sees: one of the loops again with a finish of its own (Longchamp's second post), named by
     *               {@link Line#into} and raced as that loop; or, naming none, one only there for a chute to run into
     *               (its straight course: the small loop the other way round)
     * @param chutes     its chutes that run into one of its loops, as drawn
     * @param starts     its official starts
     * @param facilities where its stand (with the paddock), deck and screen stand; null if the drawing has none yet
     * @param checksum   of its file (and of {@link #BUILT_AS}): a venue built from another version of it is out of date
     */
    public record Venue(ResourceLocation id, List<Line> loops, List<Line> hidden, List<Line> chutes, List<Start> starts, @Nullable Facilities facilities,
            @Nullable VenueInfield scenery, long checksum, double scale, Supplier<CourseRelief> terrain) {
        /** The ground shared by all layouts, built once on the server thread when first needed. */
        public CourseRelief relief(ServerLevel level) {
            if (!level.getServer().isSameThread())
                throw new IllegalStateException("Only the server thread may build course relief");
            return terrain.get();
        }

        /** Blocks the venue's loops (this far round them) and chutes (with their rails) cover: min X, max X, min Z, max Z. */
        public double[] area(double beyond) {
            double[] box = { Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE };
            for (List<Line> lines : List.of(loops, chutes))
                for (Line line : lines) {
                    TrackGeometry.Bounds b = line.loop() != null ? line.loop().bounds(beyond) : line.chute().bounds();
                    box[0] = Math.min(box[0], b.minX());
                    box[1] = Math.max(box[1], b.maxX());
                    box[2] = Math.min(box[2], b.minZ());
                    box[3] = Math.max(box[3], b.maxZ());
                }
            return box;
        }

        /** The main loop: the outermost. Laid out on top, it is the venue's usual look. */
        public Line main() {
            return loops.getFirst();
        }

        /** The loop a race on this surface runs on: the outermost of that surface, or the main loop if there's none. */
        public Line loopFor(Surface surface) {
            for (Line loop : loops)
                if (loop.surface() == runsOn(surface))
                    return loop;
            return main();
        }

        /**
         * Whose lines and starts a race on this surface takes: its own surface's, or where the venue has none of it (turf
         * at a dirt-only venue, synthetic anywhere), the main loop's; its line is painted as the race's surface then.
         */
        public Surface runsOn(Surface surface) {
            for (Line loop : loops)
                if (loop.surface() == surface)
                    return surface;
            return main().surface();
        }

        /** A loop, a hidden one too. */
        @Nullable
        public Line loop(String id) {
            return find(id, loops, hidden);
        }

        /** A loop or a chute. */
        @Nullable
        public Line line(String id) {
            return find(id, loops, hidden, chutes);
        }

        /** The loop a line runs on: the line itself, or the loop a chute runs into. */
        public Line loopOf(Line line) {
            return line.chute() != null ? loop(line.into()) : line;
        }

        /** The loops a race on this surface has to choose from here (with a surface the venue lacks, the main loop's surface's), the longest first. */
        public List<Line> loops(Surface surface) {
            Surface own = runsOn(surface);
            return loops.stream().filter(loop -> loop.surface() == own).toList();
        }

        /** Which of its surface's loops this one is: the longest the outer one, the shortest the inner one; null: none of them. */
        @Nullable
        public RaceLoop which(Line loop) {
            if (hidden.contains(loop))
                return loop.into() == null ? null : which(loop(loop.into()));
            List<Line> own = loops(loop.surface());
            return loop == own.getFirst() ? RaceLoop.OUTER : loop == own.getLast() ? RaceLoop.INNER : RaceLoop.MIDDLE;
        }

        /** The loop of that surface a race on it runs on: the one asked for if there is one, else the outer one. */
        public Line loopFor(Surface surface, @Nullable RaceLoop which) {
            for (Line loop : loops(surface))
                if (which(loop) == which)
                    return loop;
            return loopFor(surface);
        }

        /**
         * Which loop a race of this surface and length runs on, where the venue has several of that surface: the one it
         * asks for, if it is here; else the only one with an official start that far; else, when more have one, any of
         * those at random; else the outer one (its start counted back from the finish). Null where the venue has one loop
         * of that surface (nothing to choose). Decided once for a meeting ({@link RaceSetup#loop}).
         */
        @Nullable
        public RaceLoop choose(Surface surface, double meters, @Nullable RaceLoop wanted, RandomSource random) {
            List<RaceLoop> open = open(surface, meters, wanted);
            return open.isEmpty() ? null : open.get(random.nextInt(open.size()));
        }

        /** The loops {@link #choose} picks from, none where there is nothing to choose; a null among them: a straight course. */
        private List<RaceLoop> open(Surface surface, double meters, @Nullable RaceLoop wanted) {
            List<Line> loops = loops(surface);
            if (loops.size() < 2)
                return List.of();
            if (wanted != null && loops.stream().anyMatch(loop -> which(loop) == wanted))
                return List.of(wanted);
            Surface own = runsOn(surface);
            List<RaceLoop> starting = starts.stream().filter(start -> Math.abs(start.meters() - meters) <= 0.5).map(start -> line(start.line()))
                    .filter(line -> line != null && line.surface() == own).map(line -> which(loopOf(line))).distinct().toList();
            return starting.isEmpty() ? List.of(RaceLoop.OUTER) : starting;
        }

        /**
         * What {@link #choose} comes to before the dice: null where there is nothing to choose, the loop asked for, the
         * only one with an official start that far, any where more have one, else the outer one; or a straight course, if
         * the race never leaves one straight. Race tickets show it.
         */
        @Nullable
        public RaceLoop.Shown shown(Surface surface, double meters, @Nullable RaceLoop wanted) {
            List<RaceLoop> open = open(surface, meters, wanted);
            if (open.size() != 1)
                return open.isEmpty() ? null : RaceLoop.Shown.EITHER;
            TrackGeometry way = lineFor(surface, meters, open.getFirst()).track();
            RaceLayout race = new RaceLayout(way.shifted(way.wrap(-meters / scale)), meters / scale);
            return race.finalStraightFrom() <= 0 ? RaceLoop.Shown.STRAIGHT : RaceLoop.Shown.of(open.getFirst());
        }

        /** How far the official starts for a race on this surface are from the finish, in metres: on the loop asked for, or on any (null). */
        public List<Integer> officialMeters(Surface surface, @Nullable RaceLoop which) {
            Surface own = runsOn(surface);
            return starts.stream().filter(start -> {
                Line line = line(start.line());
                return line != null && line.surface() == own && (which == null || which(loopOf(line)) == which);
            }).map(start -> (int) Math.round(start.meters())).distinct().sorted().toList();
        }

        /** {@link #lineFor(Surface, double, RaceLoop)} on any loop: the first official start of that length. */
        public Line lineFor(Surface surface, double meters) {
            return lineFor(surface, meters, null);
        }

        /**
         * The line a race on this surface and of this length runs on: an official start's (its loop, or its chute if
         * the chute is long enough for the race) on the loop asked for (any if null), else that loop ({@link #loopFor}).
         */
        public Line lineFor(Surface surface, double meters, @Nullable RaceLoop which) {
            surface = runsOn(surface);
            for (Start start : starts) {
                Line line = line(start.line());
                if (line == null || line.surface() != surface || Math.abs(start.meters() - meters) > 0.5)
                    continue;
                if (which != null && which(loopOf(line)) != which)
                    continue;
                if (line.route() == null || line.route().longest() - meters / scale >= CoursePlan.START_MARGIN)
                    return line;
                LogUtils.getLogger().warn("Racecourse {}: the {} m start on {} doesn't fit on its chute's way; run from the loop instead",
                        id, start.meters(), line.id());
            }
            return loopFor(surface, which);
        }

        /**
         * What a race on this line is laid out as at its start: the line itself, or for a chute that follows another
         * loop's own stretch, that loop (the race switches to its own loop once everyone is past the join).
         */
        public String laidAtStart(String line) {
            Line l = line(line);
            return l != null && l.follows() != null && loop(l.follows()) != null ? l.follows() : line;
        }

        /** What is laid out together for a race on this line: its loop, or a chute and the loop it runs into. */
        public List<Line> group(String top) {
            Line line = line(top);
            if (line == null)
                return List.of(main());
            if (line.chute() != null)
                return List.of(line, loop(line.into()));
            return List.of(line);
        }

        /**
         * The lines as planned with this one's group on top ({@link CoursePlan#layered}), then every other loop on its
         * own, the outer first. Chutes are only there when a race starts on them, or below everything if they always are.
         */
        public List<List<Line>> order(String top) {
            List<Line> first = group(top);
            List<List<Line>> order = new ArrayList<>();
            order.add(first);
            for (Line loop : loops)
                if (!first.contains(loop))
                    order.add(List.of(loop));
            for (Line chute : chutes)
                if (chute.always() && !first.contains(chute))
                    order.add(List.of(chute));
            return order;
        }
    }

    private static final Map<String, Venue> LOADED = new HashMap<>();
    /**
     * How venues are built, folded into each venue's checksum: raise it when building changes, and venues built the old
     * way are built again before their next race (2: with their facilities; 3: with their poles, lights, lamps and trees; 4: cherry trees only where their crowns stay clear;
     * 5: the racecourse rail and the new deck; 6: trees on slopes and the original hill boundary).
     */
    private static final int BUILT_AS = 6;
    /** What separates a venue's id and a line's in a loop's name ({@link PathTrack#course()}). */
    private static final char LINE = '#';

    private CourseLibrary() {
    }

    /** The line of that name in these lists, or null. */
    @Nullable
    @SafeVarargs
    private static Line find(@Nullable String id, List<Line>... lists) {
        for (List<Line> lines : lists)
            for (Line line : lines)
                if (line.id().equals(id))
                    return line;
        return null;
    }

    /** A venue's loop or route by its name ({@link #track}), or null if it isn't one. */
    @Nullable
    public static String name(TrackGeometry track) {
        if (track instanceof PathTrack path)
            return path.course();
        if (track instanceof RouteTrack route)
            return route.course();
        return null;
    }

    /** The meters per block a venue's loop or route was loaded at (any shift of it), or 0 if it isn't one of ours. */
    public static synchronized double scaleOf(TrackGeometry track) {
        String name = name(track);
        if (name == null)
            return 0;
        for (Venue venue : LOADED.values())
            for (List<Line> lines : List.of(venue.loops(), venue.hidden(), venue.chutes()))
                for (Line line : lines)
                    if (name.equals(name(line.track())) && Math.abs(line.track().lap() - track.lap()) < 1e-9)
                        return venue.scale();
        return 0;
    }

    /** The facilities of the venue a line belongs to, by the line's name ({@link #track}); null if none. */
    @Nullable
    public static Facilities facilities(String name, double metersPerBlock) {
        int at = name.indexOf(LINE);
        ResourceLocation id = at < 0 ? null : ResourceLocation.tryParse(name.substring(0, at));
        Venue venue = id == null ? null : venue(id, metersPerBlock);
        return venue == null ? null : venue.facilities();
    }

    /**
     * What a race on a venue's line runs on, by its name (the venue's id, '#', the line's), progress 0 at the finish
     * line: a loop, or a chute's way. Null if there's none.
     */
    @Nullable
    public static TrackGeometry track(String name, double metersPerBlock) {
        Line line = line(name, metersPerBlock);
        return line == null ? null : line.track();
    }

    @Nullable
    private static Line line(String name, double metersPerBlock) {
        int at = name.indexOf(LINE);
        ResourceLocation id = at < 0 ? null : ResourceLocation.tryParse(name.substring(0, at));
        Venue venue = id == null ? null : venue(id, metersPerBlock);
        return venue == null ? null : venue.line(name.substring(at + 1));
    }

    /**
     * Metres above the finish along a race's track (a venue's loop or a chute's way, as the race shifts it), by blocks from
     * the race's start; null if its lines have no heights (the stadium, a level venue).
     */
    @Nullable
    public static DoubleUnaryOperator heights(TrackGeometry track) {
        double scale = scaleOf(track);
        if (scale == 0)
            return null;
        HeightProfile own = line(name(track), scale).heights();
        if (own == null)
            return null;
        if (track instanceof PathTrack path)
            return progress -> own.height(path.wrap(progress + path.zero()));
        RouteTrack route = (RouteTrack) track;
        HeightProfile loop = line(name(route.loop()), scale).heights();
        if (loop == null)
            return null;
        double join = route.chute().length();
        return progress -> {
            double way = route.wayAt(progress);
            return way < join ? own.height(way) : loop.height(route.loopAt(way));
        };
    }

    /** The venue, or null if there is no such file (or it can't be read: logged). */
    @Nullable
    public static synchronized Venue venue(ResourceLocation id, double metersPerBlock) {
        String key = id + "@" + metersPerBlock;
        Venue known = LOADED.get(key);
        if (known != null)
            return known;
        String path = "/data/" + id.getNamespace() + "/race_course/" + id.getPath() + ".json";
        try (InputStream in = CourseLibrary.class.getResourceAsStream(path)) {
            if (in == null)
                return null;
            byte[] bytes = in.readAllBytes();
            CRC32 crc = new CRC32();
            crc.update(bytes);
            crc.update(BUILT_AS);
            JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            List<Line> loops = new ArrayList<>(), hidden = new ArrayList<>(), drawn = new ArrayList<>();
            for (JsonElement element : json.getAsJsonArray("lines")) {
                JsonObject line = element.getAsJsonObject();
                String lineId = line.get("id").getAsString();
                JsonArray points = line.getAsJsonArray("points_m");
                double[] xs = new double[points.size()], zs = new double[points.size()];
                for (int i = 0; i < xs.length; i++) {
                    JsonArray p = points.get(i).getAsJsonArray();
                    xs[i] = p.get(0).getAsDouble() / metersPerBlock;
                    zs[i] = p.get(1).getAsDouble() / metersPerBlock;
                }
                Surface surface = switch (line.get("surface").getAsString()) {
                    case "dirt" -> Surface.DIRT;
                    case "synthetic" -> Surface.SYNTHETIC;
                    default -> Surface.TURF;
                };
                int width = line.get("width").getAsInt();
                boolean closed = line.get("closed").getAsBoolean();
                HeightProfile heights = line.has("heights_m")
                        ? new HeightProfile(line.getAsJsonArray("heights_m"), metersPerBlock, closed) : null;
                String into = text(line, "into");
                if (closed) {
                    PathTrack loop = PathTrack.course(id.toString() + LINE + lineId, xs, zs, width, marks(line, metersPerBlock));
                    (line.has("hidden") ? hidden : loops).add(new Line(lineId, surface, width, loop, null, into, null, null, false, heights));
                } else {
                    boolean outerRight = !line.has("outer") || !"left".equals(line.get("outer").getAsString());
                    drawn.add(new Line(lineId, surface, width, null, new OpenLine(lineId, xs, zs, width, outerRight, marks(line, metersPerBlock)),
                            into, null, text(line, "follows"), line.has("always") && line.get("always").getAsBoolean(), heights));
                }
            }
            if (loops.isEmpty())
                throw new IllegalArgumentException("no loop in it");
            loops.sort(Comparator.comparingDouble((Line loop) -> loop.loop().lap()).reversed());
            List<Start> starts = new ArrayList<>();
            if (json.has("starts"))
                for (JsonElement element : json.getAsJsonArray("starts")) {
                    JsonObject start = element.getAsJsonObject();
                    starts.add(new Start(start.get("id").getAsString(), start.get("path").getAsString(), start.get("distance").getAsDouble()));
                }
            List<Line> chutes = new ArrayList<>();
            for (Line chute : drawn) {
                Line into = find(chute.into(), loops, hidden);
                if (into == null) {
                    LogUtils.getLogger().warn("Racecourse {}: chute {} runs into no loop of it, left out", id, chute.id());
                    continue;
                }
                // Long enough for the longest official race up it, once more round the loop or more if it needs to be.
                double longest = 0;
                for (Start start : starts)
                    if (start.line().equals(chute.id()))
                        longest = Math.max(longest, start.meters() / metersPerBlock);
                RouteTrack route = new RouteTrack(id.toString() + LINE + chute.id(), chute.chute(), into.loop(), longest);
                chutes.add(new Line(chute.id(), chute.surface(), chute.width(), null, chute.chute(), chute.into(), route,
                        chute.follows(), chute.always(), chute.heights()));
            }
            Map<String, double[]> boxes = new HashMap<>();
            if (json.has("facilities"))
                for (JsonElement element : json.getAsJsonArray("facilities")) {
                    JsonObject box = element.getAsJsonObject();
                    boxes.put(box.get("kind").getAsString(), new double[] { box.get("x0").getAsDouble(), box.get("x1").getAsDouble(),
                            box.get("z0").getAsDouble(), box.get("z1").getAsDouble() });
                }
            Facilities facilities = Facilities.fromBoxes(boxes.get("stand"), boxes.get("deck"), boxes.get("screen"), metersPerBlock);
            List<CourseRelief.Line> slopes = new ArrayList<>();
            for (List<Line> lines : List.of(loops, chutes))
                for (Line line : lines)
                    if (line.heights() != null && find(line.into(), hidden) == null) // a way into a hidden loop runs on ground drawn already
                        slopes.add(new CourseRelief.Line(line.plan(), line.heights()));
            TrackGeometry main = loops.getFirst().loop();
            Supplier<CourseRelief> relief = Suppliers.memoize(() -> relief(id, main, slopes, facilities, metersPerBlock, json.has("banks")));
            Venue venue = new Venue(id, List.copyOf(loops), List.copyOf(hidden), List.copyOf(chutes), List.copyOf(starts), facilities,
                    new Gson().fromJson(json.get("scenery"), VenueInfield.class), crc.getValue(), metersPerBlock, relief);
            LOADED.put(key, venue);
            return venue;
        } catch (Exception e) {
            LogUtils.getLogger().error("Can't read racecourse {}", path, e);
            return null;
        }
    }

    @Nullable
    private static String text(JsonObject line, String key) {
        return line.has(key) && !line.get(key).isJsonNull() ? line.get(key).getAsString() : null;
    }

    /** Works out a venue's ground; the log says how long it took and whether some line can't have its drawn height. */
    private static CourseRelief relief(ResourceLocation id, TrackGeometry main, List<CourseRelief.Line> slopes,
            @Nullable Facilities facilities, double metersPerBlock, boolean steepBanks) {
        long start = System.nanoTime();
        CourseRelief relief = CourseRelief.build(main, slopes, facilities, metersPerBlock, steepBanks);
        if (relief != CourseRelief.FLAT)
            LogUtils.getLogger().info("Built course relief {} in {} ms, cuts [{}, {}]/32", id, (System.nanoTime() - start) / 1_000_000,
                    relief.highest(), relief.lowest());
        CourseRelief.Miss miss = relief.miss();
        if (miss != null)
            LogUtils.getLogger().warn("Course relief {} differs from {} at {} m by {}/32 block", id, miss.line(),
                    Math.round(miss.along() * metersPerBlock), Math.round(miss.steps() * 100) / 100.0);
        return relief;
    }

    /** Where a line's sections begin, if its file marks them ({@code sections}: metres on from its first point, kind). */
    @Nullable
    private static List<PathTrack.Mark> marks(JsonObject line, double metersPerBlock) {
        if (!line.has("sections"))
            return null;
        List<PathTrack.Mark> marks = new ArrayList<>();
        for (JsonElement element : line.getAsJsonArray("sections")) {
            JsonArray mark = element.getAsJsonArray();
            marks.add(new PathTrack.Mark(mark.get(0).getAsDouble() / metersPerBlock,
                    PathTrack.Mark.Kind.valueOf(mark.get(1).getAsString().toUpperCase(Locale.ROOT))));
        }
        return marks;
    }
}
