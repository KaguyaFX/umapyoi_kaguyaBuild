package net.tracen.umapyoi.client.race;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.race.RaceLivePayload.Spot;
import net.tracen.umapyoi.race.RaceLivePayload;
import net.tracen.umapyoi.race.RaceMeetingPayload;
import net.tracen.umapyoi.race.track.TrackGeometry;
import net.tracen.umapyoi.utils.Surface;

/**
 * The course seen from above, standing upright: the home straight on the right. The picture is made once for
 * each race and size, the runners are drawn on top.
 */
public final class RaceMap {
    /** Picture pixels per GUI pixel. */
    private static final int DETAIL = 4;
    private static final int KEEP = 4;
    private static final double RAIL = 1.6;
    public static final int GROUND = 0xFFCFE3B0;
    private static final int RAILS = 0xFFD9C9A0;
    private static final int FINISH = 0xFFD8362E, START = 0xFF2F66C8, FINAL = 0xFFF2B81E;
    /** Where the runners are across the course is shown this much wider than it is, and this far out. */
    private static final double SPREAD = 1.8;

    private record Key(RaceMeetingPayload.Course course, boolean leftHanded, Surface surface, int width, int height) {
    }

    private static final Map<Key, ResourceLocation> PICTURES = new LinkedHashMap<>();
    private static int made;
    /** The chevrons for each map, drawn once at the picture's detail (any angle stays clean) and laid over it. */
    private static final Map<Key, ResourceLocation> ARROWS = new LinkedHashMap<>();
    private static int arrowsMade;

    private final TrackGeometry track;
    private final RaceMeetingPayload held;
    private final int x, y, width, height;
    private final double scale;
    /** The middle of the course's box, which sits in the middle of the map. */
    private final double midX, midZ;

    private RaceMap(TrackGeometry track, RaceMeetingPayload held, int x, int y, int width, int height) {
        this.track = track;
        this.held = held;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        TrackGeometry.Bounds box = track.bounds(RAIL);
        this.scale = Math.min((height - 4) / (2 * box.halfX()), (width - 4) / (2 * box.halfZ()));
        this.midX = box.centerX();
        this.midZ = box.centerZ();
    }

    /** The map of the race being held, in this part of the screen; null while its course isn't laid out. */
    @Nullable
    public static RaceMap of(RaceMeetingPayload held, int x, int y, int width, int height) {
        TrackGeometry track = held.track();
        return track == null ? null : new RaceMap(track, held, x, y, width, height);
    }

    // ---- where things are

    /** On the screen. */
    public double screenX(double progress, double offset) {
        return x + width / 2.0 + (track.pointAt(track.wrap(progress), offset).z() - midZ) * scale;
    }

    public double screenY(double progress, double offset) {
        return y + height / 2.0 - (track.pointAt(track.wrap(progress), offset).x() - midX) * scale;
    }

    public TrackGeometry track() {
        return track;
    }

    public double centerX() {
        return x + width / 2.0;
    }

    public double centerY() {
        return y + height / 2.0;
    }

    // ---- drawing

    public void render(GuiGraphics graphics) {
        Key key = new Key(held.course(), held.leftHanded(), held.surfaceNow(), width, height);
        ResourceLocation picture = PICTURES.get(key);
        if (picture == null) {
            picture = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_map/" + made++ % KEEP);
            ResourceLocation reused = picture;
            PICTURES.values().removeIf(reused::equals);
            Minecraft.getInstance().getTextureManager().register(picture, new DynamicTexture(paint()));
            PICTURES.put(key, picture);
        }
        graphics.blit(picture, x, y, width, height, 0, 0, width * DETAIL, height * DETAIL, width * DETAIL, height * DETAIL);
    }

    private NativeImage paint() {
        NativeImage image = new NativeImage(width * DETAIL, height * DETAIL, false);
        double lap = track.lap();
        double distance = held.course().distance();
        double half = 0.6 / scale;
        boolean turf = held.surfaceNow() == Surface.TURF;
        double finish = track.wrap(distance);
        double last = track.wrap(held.course().finalFrom());
        boolean apart = Math.min(finish, lap - finish) > 1;
        for (int j = 0; j < image.getHeight(); j++)
            for (int i = 0; i < image.getWidth(); i++) {
                double z = midZ + ((i + 0.5) / DETAIL - width / 2.0) / scale;
                double cx = midX - ((j + 0.5) / DETAIL - height / 2.0) / scale;
                TrackGeometry.Spot spot = track.locate(cx, z);
                if (!track.onSurface(spot.offset())) { // just off a chute, but run on when the race comes round again
                    TrackGeometry.Spot later = track.locate(cx, z, finish);
                    if (track.beyondSurface(later.offset()) < track.beyondSurface(spot.offset()))
                        spot = later;
                }
                int color = GROUND;
                if (track.onSurface(spot.offset())) {
                    boolean stripe = (int) (spot.progress() / lap * 40) % 2 == 0;
                    color = turf ? stripe ? 0xFF8CC447 : 0xFF7FB83A : held.surfaceNow() == Surface.DIRT ? stripe ? 0xFFC9A878 : 0xFFBF9C6A : stripe ? 0xFFB8A0C0 : 0xFFAE94B8;
                    if (distance < lap - 1 && spot.progress() > distance)
                        color = mix(color, GROUND, 0.62);
                    if (near(track, spot.progress(), last, half))
                        color = FINAL;
                    if (apart && near(track, spot.progress(), 0, half))
                        color = START;
                    if (near(track, spot.progress(), finish, half))
                        color = FINISH;
                } else if (track.beyondSurface(spot.offset()) < RAIL) {
                    color = RAILS;
                }
                image.setPixelRGBA(i, j, (color & 0xFF00FF00) | (color & 0xFF) << 16 | (color >> 16 & 0xFF));
            }
        return image;
    }

    /** Whether a spot is this close to a line across the course (on a way round the loop more than once, any time round). */
    private static boolean near(TrackGeometry track, double progress, double line, double within) {
        return Math.abs(track.step(line, progress)) < within;
    }

    private static int mix(int a, int b, double part) {
        int color = 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8)
            color |= (int) Math.round((a >> shift & 0xFF) * (1 - part) + (b >> shift & 0xFF) * part) << shift;
        return color;
    }

    /**
     * Drawn this far in front of the course picture, so they show whatever order the HUD is drawn in (some mods
     * batch it, and the picture could otherwise come out on top).
     */
    private static final float ABOVE = 10;

    /** Map pixels between the chevrons of a group, and how close two groups may come (a second lap over the first). */
    private static final double CHEVRON_GAP = 5, GROUPS_APART = 12;
    /** A chevron's shape in map pixels: its point this far ahead of where it sits, its arms this long (at 45 degrees), half their width. */
    private static final double CHEVRON_TIP = 1.6, CHEVRON_ARM = 3.2, CHEVRON_HALF = 0.62;
    private static final int CHEVRON = 0xFFF4FBE6;

    /**
     * Chevrons pointing the way round: three on every stretch the race runs that is long enough on the map, straight
     * or bend (the home straight's early, clear of the finish), each turned along the course where it sits.
     */
    public void arrows(GuiGraphics graphics) {
        Key key = new Key(held.course(), held.leftHanded(), held.surfaceNow(), width, height);
        ResourceLocation picture = ARROWS.get(key);
        if (picture == null) {
            picture = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_map_arrows/" + arrowsMade++ % KEEP);
            ResourceLocation reused = picture;
            ARROWS.values().removeIf(reused::equals);
            Minecraft.getInstance().getTextureManager().register(picture, new DynamicTexture(paintArrows()));
            ARROWS.put(key, picture);
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, ABOVE);
        graphics.blit(picture, x, y, width, height, 0, 0, width * DETAIL, height * DETAIL, width * DETAIL, height * DETAIL);
        graphics.pose().popPose();
    }

    /** Where the chevrons go (map pixels from the map's corner) and which way each points: x, y, dx, dy. */
    private List<double[]> chevrons() {
        double step = CHEVRON_GAP / scale;
        List<double[]> placed = new ArrayList<>(), chevrons = new ArrayList<>();
        // the start and finish lines count as placed: no group drawn over them
        placed.add(new double[] { screenX(0, track.middle()), screenY(0, track.middle()) });
        placed.add(new double[] { screenX(held.course().distance(), track.middle()), screenY(held.course().distance(), track.middle()) });
        for (TrackGeometry.Section section : track.sections()) {
            if (section.length() * scale < 3 * CHEVRON_GAP + 4)
                continue;
            double from = section.home() ? section.start() + section.length() * 0.2 : section.start() + section.length() / 2 - step;
            if (held.course().distance() < track.lap() - 1 && track.wrap(from) > held.course().distance())
                continue;
            double cx = screenX(from + step, track.middle()), cy = screenY(from + step, track.middle());
            if (placed.stream().anyMatch(p -> Math.hypot(p[0] - cx, p[1] - cy) < GROUPS_APART))
                continue;
            placed.add(new double[] { cx, cy });
            for (int i = 0; i < 3; i++) {
                double at = from + i * step;
                double px = screenX(at, track.middle()), py = screenY(at, track.middle());
                double dx = screenX(at + 1, track.middle()) - px, dy = screenY(at + 1, track.middle()) - py, len = Math.hypot(dx, dy);
                if (len > 0)
                    chevrons.add(new double[] { px - x, py - y, dx / len, dy / len });
            }
        }
        return chevrons;
    }

    /** The chevrons, drawn at the picture's detail: every pixel near one of a chevron's two arms. */
    private NativeImage paintArrows() {
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, width * DETAIL, height * DETAIL, true);
        int color = (CHEVRON & 0xFF00FF00) | (CHEVRON & 0xFF) << 16 | (CHEVRON >> 16 & 0xFF);
        for (double[] c : chevrons()) {
            double dx = c[2], dy = c[3], nx = -dy, ny = dx;
            double tx = c[0] + dx * CHEVRON_TIP, ty = c[1] + dy * CHEVRON_TIP;
            double ax = tx - dx * CHEVRON_ARM + nx * CHEVRON_ARM, ay = ty - dy * CHEVRON_ARM + ny * CHEVRON_ARM;
            double bx = tx - dx * CHEVRON_ARM - nx * CHEVRON_ARM, by = ty - dy * CHEVRON_ARM - ny * CHEVRON_ARM;
            int i0 = Math.max(0, (int) Math.floor((c[0] - 6) * DETAIL)), i1 = Math.min(image.getWidth(), (int) Math.ceil((c[0] + 6) * DETAIL));
            int j0 = Math.max(0, (int) Math.floor((c[1] - 6) * DETAIL)), j1 = Math.min(image.getHeight(), (int) Math.ceil((c[1] + 6) * DETAIL));
            for (int j = j0; j < j1; j++)
                for (int i = i0; i < i1; i++) {
                    double px = (i + 0.5) / DETAIL, py = (j + 0.5) / DETAIL;
                    if (Math.min(toSegment(px, py, tx, ty, ax, ay), toSegment(px, py, tx, ty, bx, by)) <= CHEVRON_HALF)
                        image.setPixelRGBA(i, j, color);
                }
        }
        return image;
    }

    private static double toSegment(double px, double py, double ax, double ay, double bx, double by) {
        double vx = bx - ax, vy = by - ay;
        double t = Math.max(0, Math.min(1, ((px - ax) * vx + (py - ay) * vy) / (vx * vx + vy * vy)));
        return Math.hypot(px - ax - t * vx, py - ay - t * vy);
    }

    /** Everyone where they are; those in front on top. */
    public void runners(GuiGraphics graphics, List<Spot> spots) {
        int field = held.rows().size();
        for (Spot spot : spots.stream().sorted((a, b) -> Float.compare(a.progress(), b.progress())).toList()) {
            if (spot.state() == RaceLivePayload.OUT)
                continue;
            RaceMeetingPayload.Row row = held.row(spot.gate());
            boolean player = row != null && !row.player().isEmpty();
            double offset = Math.min(track.outer() - 1, Math.max(track.inner() + 1, spot.offset() * SPREAD + 1));
            graphics.pose().pushPose();
            graphics.pose().translate(screenX(spot.progress(), offset), screenY(spot.progress(), offset), ABOVE);
            graphics.fill(-2, -3, 2, 3, player ? 0xFFFFFFFF : 0xFF303030);
            graphics.fill(-3, -2, 3, 2, player ? 0xFFFFFFFF : 0xFF303030);
            graphics.fill(-2, -2, 2, 2, RaceArt.bracketColor(spot.gate(), field));
            graphics.pose().popPose();
        }
    }
}
