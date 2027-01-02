package net.tracen.umapyoi.race;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.race.track.OvalTrack;
import net.tracen.umapyoi.utils.Surface;

/**
 * What the race world remembers about its course: where it is, its shape, whether it was finished,
 * and how it was last dressed for a race (surface and handedness). The shape stays known while a
 * rebuild runs, so the old area can still be cleared if the server stops halfway; a repaint that
 * stops halfway is done again before the next race.
 */
public class RacecourseData extends SavedData {
    private static final String NAME = "umapyoi_racecourse";
    /** Bumped when the course's shape is read differently or what is built on it changes; an older course counts as unbuilt and gets rebuilt. */
    private static final int VERSION = 10;

    private boolean built;
    private BlockPos origin = BlockPos.ZERO;
    @Nullable
    private OvalTrack track;
    private Surface surface = Surface.TURF;
    private boolean leftHanded;
    /** Where the finish line, goal post and poles were last put: blocks on from the built one. */
    private double finishAt;
    /** A repaint was started and never finished: the course may be a mix. */
    private boolean halfDressed;
    /** A venue built instead of the stadium (new track system), or null; and the meters per block it was built at. */
    @Nullable
    private ResourceLocation course;
    private double courseScale;
    /** The venue's line laid out in full on top now (its main loop: the usual look); with halfDressed, the one being laid out. */
    private String top = "";
    /**
     * What the line on top is painted as for its race when that isn't its own surface (a turf race at a venue with only
     * dirt, a synthetic one anywhere); null: its own surface.
     */
    @Nullable
    private Surface paint;
    /** The checksum of the venue's file as built (a newer file means building it again), and the blocks it covered. */
    private long courseChecksum;
    @Nullable
    private int[] courseArea;

    public static RacecourseData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(RacecourseData::new, RacecourseData::load, null), NAME);
    }

    private static RacecourseData load(CompoundTag tag, HolderLookup.Provider registries) {
        RacecourseData data = new RacecourseData();
        data.built = tag.getBoolean("built") && tag.getInt("version") >= VERSION;
        data.origin = NbtUtils.readBlockPos(tag, "origin").orElse(BlockPos.ZERO);
        try {
            data.surface = Surface.valueOf(tag.getString("surface"));
        } catch (IllegalArgumentException ignored) {
            data.surface = Surface.TURF;
        }
        data.leftHanded = tag.getBoolean("left_handed");
        data.finishAt = tag.getDouble("finish_at");
        data.halfDressed = tag.getBoolean("half_dressed");
        if (tag.contains("course")) {
            data.course = ResourceLocation.tryParse(tag.getString("course"));
            data.courseScale = tag.getDouble("course_scale");
            data.top = tag.getString("course_top");
            try {
                data.paint = tag.contains("course_paint") ? Surface.valueOf(tag.getString("course_paint")) : null;
            } catch (IllegalArgumentException ignored) {
                data.paint = null;
                data.halfDressed = true; // a surface this version doesn't know: lay it out again
            }
            data.courseChecksum = tag.getLong("course_checksum");
            int[] area = tag.getIntArray("course_area");
            data.courseArea = area.length == 4 ? area : null;
        }
        if (tag.contains("track")) {
            CompoundTag t = tag.getCompound("track");
            data.track = new OvalTrack(t.getDouble("straight"), t.getDouble("radius"), t.getDouble("width"), t.getDouble("finish"), false);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("version", VERSION);
        tag.putString("surface", surface.name());
        tag.putBoolean("left_handed", leftHanded);
        tag.putDouble("finish_at", finishAt);
        tag.putBoolean("half_dressed", halfDressed);
        tag.putBoolean("built", built);
        tag.put("origin", NbtUtils.writeBlockPos(origin));
        if (course != null) {
            tag.putString("course", course.toString());
            tag.putDouble("course_scale", courseScale);
            tag.putString("course_top", top);
            if (paint != null)
                tag.putString("course_paint", paint.name());
            tag.putLong("course_checksum", courseChecksum);
            if (courseArea != null)
                tag.putIntArray("course_area", courseArea);
        }
        if (track != null) {
            CompoundTag t = new CompoundTag();
            t.putDouble("straight", track.straight());
            t.putDouble("radius", track.radius());
            t.putDouble("width", track.width());
            t.putDouble("finish", track.finish());
            tag.put("track", t);
        }
        return tag;
    }

    public boolean built() {
        return built && (track != null || venue() != null);
    }

    /** The venue that is built, or null when it's the stadium (or the file is gone). */
    @Nullable
    public CourseLibrary.Venue venue() {
        return course == null ? null : CourseLibrary.venue(course, courseScale);
    }

    /**
     * The venue's line laid out on top now, a loop or a chute (or being laid out: see {@link #halfDressed()}); its main
     * loop if unknown.
     */
    public String top() {
        CourseLibrary.Venue venue = venue();
        return venue == null || venue.line(top) != null ? top : venue.main().id();
    }

    /** What the line on top is painted as, if not its own surface (see {@link #paint}). */
    @Nullable
    public Surface paint() {
        return paint;
    }

    /** A repaint was started and never finished: the course may be a mix. */
    public boolean halfDressed() {
        return halfDressed;
    }

    /** The venue built was made from another version of its file: it must be built again before a race. */
    public boolean venueStale() {
        CourseLibrary.Venue venue = venue();
        return venue != null && (venue.checksum() != courseChecksum || courseScale != CourseLibrary.METERS_PER_BLOCK);
    }

    /** The blocks the venue built covers (min X, max X, min Z, max Z, exclusive maxima), or null if unknown. */
    @Nullable
    public int[] builtArea() {
        return courseArea == null ? null : courseArea.clone();
    }

    /**
     * The course to race on, whatever it is: what a venue has laid out now (a loop or a chute's way, its finish fixed),
     * or the stadium as dressed now. Null if there's none.
     */
    @Nullable
    public TrackGeometry course() {
        CourseLibrary.Venue venue = venue();
        if (venue == null)
            return track();
        CourseLibrary.Line line = venue.line(top());
        return line != null ? line.track() : venue.main().loop();
    }

    /** Where the infield's middle is, at ground height; only meaningful once a course was started. */
    public BlockPos origin() {
        return origin;
    }

    /** The last course built or being replaced, right-handed, or null if there never was one. */
    @Nullable
    public OvalTrack baseTrack() {
        return track;
    }

    /** The stadium as it is dressed now (left-handed if a race last ran that way), or null (also when a course file is built). */
    @Nullable
    public OvalTrack track() {
        return track == null || course != null ? null : track.withMirrored(leftHanded);
    }

    /** Whether the course has to be repainted for a race on this surface and handedness, finishing there. */
    public boolean needsDressing(Surface surface, boolean left, double finishAt) {
        return halfDressed || this.surface != surface || this.leftHanded != left || Math.abs(this.finishAt - finishAt) > 0.01;
    }

    /** The course as it was last painted for a race: progress 0 at that race's finish. */
    @Nullable
    public OvalTrack dressedTrack() {
        return track == null ? null : track.withMirrored(leftHanded).shifted(finishAt);
    }

    void startBuilding(BlockPos origin) {
        this.built = false;
        this.origin = origin;
        setDirty();
    }

    /** A freshly built course is right-handed turf. */
    void markBuilt(OvalTrack track) {
        this.built = true;
        this.course = null;
        this.track = track.withMirrored(false);
        this.surface = Surface.TURF;
        this.leftHanded = false;
        this.finishAt = 0;
        this.halfDressed = false;
        setDirty();
    }

    /** A venue was built in its usual look (the stadium's numbers stay, so the next build knows what to clear). */
    void markBuiltCourse(ResourceLocation id, double scale, String main, long checksum, int[] area) {
        this.built = true;
        this.course = id;
        this.courseScale = scale;
        this.top = main;
        this.paint = null;
        this.courseChecksum = checksum;
        this.courseArea = area.clone();
        this.halfDressed = false;
        setDirty();
    }

    /** A venue's line (a loop, or a chute and its loop) is being laid out on top, painted as given (null: its own surface). */
    void startLaying(String top, @Nullable Surface paint) {
        this.top = top;
        this.paint = paint;
        this.halfDressed = true;
        setDirty();
    }

    /** The line started by {@link #startLaying} is laid out. */
    void markLaid() {
        this.halfDressed = false;
        setDirty();
    }

    void startDressing() {
        this.halfDressed = true;
        setDirty();
    }

    void markDressed(Surface surface, boolean leftHanded, double finishAt) {
        this.surface = surface;
        this.leftHanded = leftHanded;
        this.finishAt = finishAt;
        this.halfDressed = false;
        setDirty();
    }
}
