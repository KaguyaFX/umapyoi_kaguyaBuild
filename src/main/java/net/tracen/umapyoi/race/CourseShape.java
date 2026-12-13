package net.tracen.umapyoi.race;

import javax.annotation.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.tracen.umapyoi.race.track.OvalTrack;
import net.tracen.umapyoi.race.track.PathTrack;
import net.tracen.umapyoi.race.track.RouteTrack;
import net.tracen.umapyoi.race.track.TrackGeometry;

/**
 * A race's course as it travels to clients (in the meeting payload and in each runner entity): what shape it is, and
 * how this race turns and shifts it. Both sides build the same {@link TrackGeometry} from it.
 * <ul>
 * <li>{@link #STADIUM}: the stadium by its numbers.</li>
 * <li>{@link #COURSE}: a venue's loop or chute route ({@link CourseLibrary}) by its name, at a meters per block; both sides read the same
 * file from the mod.</li>
 * </ul>
 *
 * @param finish   for a stadium: its finish (as {@link OvalTrack#finish()}, after the race's shift)
 * @param zero     for courses: the race's shift ({@link PathTrack#zero()})
 * @param mirrored left-handed (a course file is drawn the way it runs, so never for those)
 * @param course   for a course file: its id; else empty
 * @param scale    for a course file: meters per block
 */
public record CourseShape(int kind, double straight, double radius, double width, double finish, double zero, boolean mirrored,
        String course, double scale) {
    /** (2 was the stadium as points, a test while venues were new.) */
    public static final int NONE = 0, STADIUM = 1, COURSE = 3;
    public static final CourseShape EMPTY = new CourseShape(NONE, 0, 0, 0, 0, 0, false, "", 0);

    /** The numbers are rounded to floats, as the network sends them, so every copy of a course is the very same. */
    public static CourseShape of(TrackGeometry track) {
        if (track instanceof OvalTrack oval)
            return new CourseShape(STADIUM, f(oval.straight()), f(oval.radius()), f(oval.width()), f(oval.finish()), 0, oval.mirrored(), "", 0);
        if (track instanceof PathTrack path && path.course() != null)
            return new CourseShape(COURSE, 0, 0, f(path.width()), 0, f(path.zero()), path.mirrored(), path.course(), f(courseScale(path)));
        if (track instanceof RouteTrack route)
            return new CourseShape(COURSE, 0, 0, f(route.width()), 0, f(route.zero()), false, route.course(), f(courseScale(route)));
        throw new IllegalStateException("this course can't be sent yet: " + track);
    }

    private static double f(double value) {
        return (float) value;
    }

    /** The meters per block a venue was loaded at. */
    private static double courseScale(TrackGeometry track) {
        double scale = CourseLibrary.scaleOf(track);
        if (scale <= 0)
            throw new IllegalStateException("course " + CourseLibrary.name(track) + " wasn't loaded from the library");
        return scale;
    }

    /** The last course built, as screens and maps ask for it every frame and points take a moment to build. */
    @Nullable
    private static CourseShape lastShape;
    @Nullable
    private static TrackGeometry lastTrack;

    /** The course, or null for none. */
    @Nullable
    public TrackGeometry track() {
        synchronized (CourseShape.class) {
            if (!equals(lastShape)) {
                lastTrack = build();
                lastShape = this;
            }
            return lastTrack;
        }
    }

    @Nullable
    private TrackGeometry build() {
        return switch (kind) {
            case STADIUM -> new OvalTrack(straight, radius, width, finish, mirrored);
            case COURSE -> {
                TrackGeometry loaded = CourseLibrary.track(course, scale);
                yield loaded == null ? null : loaded.shifted(zero).withMirrored(mirrored);
            }
            default -> null;
        };
    }

    public static CourseShape read(FriendlyByteBuf buf) {
        return new CourseShape(buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readBoolean(), buf.readUtf(), buf.readFloat());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeByte(kind);
        buf.writeFloat((float) straight);
        buf.writeFloat((float) radius);
        buf.writeFloat((float) width);
        buf.writeFloat((float) finish);
        buf.writeFloat((float) zero);
        buf.writeBoolean(mirrored);
        buf.writeUtf(course);
        buf.writeFloat((float) scale);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("kind", kind);
        tag.putDouble("straight", straight);
        tag.putDouble("radius", radius);
        tag.putDouble("width", width);
        tag.putDouble("finish", finish);
        tag.putDouble("zero", zero);
        tag.putBoolean("mirrored", mirrored);
        tag.putString("course", course);
        tag.putDouble("scale", scale);
        return tag;
    }

    public static CourseShape load(CompoundTag tag) {
        if (!tag.contains("kind"))
            return EMPTY;
        return new CourseShape(tag.getInt("kind"), tag.getDouble("straight"), tag.getDouble("radius"), tag.getDouble("width"),
                tag.getDouble("finish"), tag.getDouble("zero"), tag.getBoolean("mirrored"), tag.getString("course"), tag.getDouble("scale"));
    }
}
