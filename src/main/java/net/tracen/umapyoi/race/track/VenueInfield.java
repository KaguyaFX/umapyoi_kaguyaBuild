package net.tracen.umapyoi.race.track;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IntSummaryStatistics;
import java.util.Map;

import com.google.gson.JsonArray;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.block.CourseSliceBlock;
import net.tracen.umapyoi.utils.Surface;

import static net.tracen.umapyoi.race.track.TrackBlocks.*;

/**
 * What lies inside a venue's courses and round them, as its file lists it, in local block columns: the service road, which
 * encloses a lawn or pond, and the parts, each with its template, centre column and quarter turns from south towards east.
 */
public record VenueInfield(int[][] road, int[][] spur, int[][] yards, JsonArray[] parts, int[][] pond) {
    private static final Rotation[] TURNS = { Rotation.NONE, Rotation.COUNTERCLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.CLOCKWISE_90 };
    /** Twice the courses' stripes. */
    private static final int STRIPE = 8;

    void build(ServerLevel level, BlockPos origin, CourseRelief relief, ColumnSweep.Column take) {
        Map<BlockPos, BlockState> paving = new HashMap<>();
        pave(paving, road, true);
        pave(paving, spur, false);
        for (int[] yard : yards)
            for (BlockPos p : BlockPos.betweenClosed(yard[0], 0, yard[1], yard[2], 0, yard[3]))
                paving.putIfAbsent(p.immutable(), APRON);
        boolean even = paving.keySet().stream().allMatch(p -> relief.cut(p.getX(), p.getZ()) == 0);
        paving.forEach((p, state) -> {
            int x = p.getX(), z = p.getZ(), cut = relief.cut(x, z);
            BlockState material = even ? state : APRON;
            place(level, origin.offset(x, CourseRelief.layer(cut), z), CourseSliceBlock.lower(material, cut));
            take.at(x, z);
        });
        IntSummaryStatistics xs = Arrays.stream(road).mapToInt(p -> p[0]).summaryStatistics(), zs = Arrays.stream(road).mapToInt(p -> p[1]).summaryStatistics();
        Map<BlockPos, Integer> pool = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(xs.getMin(), 0, zs.getMin(), xs.getMax(), 0, zs.getMax())) {
            int x = p.getX(), z = p.getZ(), cut = relief.cut(x, z);
            if (pond != null && inside(pond, x, z))
                pool.put(p.immutable(), cut);
            else if (inside(road, x, z) && !paving.containsKey(p))
                place(level, origin.offset(x, CourseRelief.layer(cut), z), CourseSliceBlock.lower(grass(x, z), cut));
        }
        if (!pool.isEmpty()) {
            int water = Math.floorDiv(-Collections.max(pool.values()), 32);
            pool.forEach((p, cut) -> {
                BlockPos base = origin.offset(p);
                int top = CourseRelief.layer(cut);
                if (!pool.containsKey(p.north()) || !pool.containsKey(p.south())
                        || !pool.containsKey(p.east()) || !pool.containsKey(p.west())) {
                    place(level, base.above(top), CourseSliceBlock.lower(APRON, cut));
                    for (int y = water - 2; y < top; y++)
                        place(level, base.above(y), APRON);
                } else {
                    place(level, base.above(water - 2), SUBSOIL);
                    for (int y = water - 1; y <= water; y++)
                        place(level, base.above(y), Blocks.WATER.defaultBlockState());
                    for (int y = water + 1; y <= top; y++)
                        place(level, base.above(y), AIR);
                }
                take.at(p.getX(), p.getZ());
            });
        }

        for (JsonArray part : parts) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "scenery/" + part.get(0).getAsString());
            StructureTemplate template = level.getStructureManager().get(id).orElseThrow();
            Vec3i size = template.getSize();
            BlockPos pivot = new BlockPos(size.getX() / 2, 0, size.getZ() / 2);
            BlockPos base = new BlockPos(part.get(1).getAsInt(), 0, part.get(2).getAsInt()).subtract(pivot);
            StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(TURNS[part.get(3).getAsInt()])
                    .setRotationPivot(pivot).setKnownShape(true);
            BoundingBox box = template.getBoundingBox(settings, base);
            Iterable<BlockPos> columns = BlockPos.betweenClosed(box.minX(), 0, box.minZ(), box.maxX(), 0, box.maxZ());
            IntSummaryStatistics cuts = new IntSummaryStatistics();
            for (BlockPos p : columns)
                cuts.accept(relief.cut(p.getX(), p.getZ()));
            int y = (int) Math.rint(-(cuts.getMin() + cuts.getMax()) / 64.0);
            for (BlockPos p : columns) {
                int x = p.getX(), z = p.getZ();
                BlockPos ground = origin.offset(x, y, z);
                place(level, ground, grass(x, z));
                if (CourseRelief.layer(relief.cut(x, z)) > y)
                    place(level, ground.above(), AIR);
                take.at(x, z);
            }
            BlockPos at = origin.offset(base).above(y);
            template.placeInWorld(level, at, at, settings, level.getRandom(), TrackBuilder.FLAGS);
        }
    }

    private BlockState grass(int x, int z) {
        return inside(road, x, z) ? stripes(Surface.TURF)[Math.floorMod(Math.floorDiv(x, STRIPE), 2)] : GROUND;
    }

    private static boolean inside(int[][] polygon, int x, int z) {
        boolean inside = false;
        for (int i = 0; i < polygon.length; i++) {
            int[] a = polygon[i], b = polygon[(i + 1) % polygon.length];
            if (a[1] > z != b[1] > z && x < a[0] + (b[0] - a[0]) * (z - a[1]) / (double) (b[1] - a[1]))
                inside = !inside;
        }
        return inside;
    }

    private static void pave(Map<BlockPos, BlockState> paving, int[][] points, boolean closed) {
        for (int i = closed ? 0 : 1; i < points.length; i++) {
            int[] a = points[i == 0 ? points.length - 1 : i - 1], b = points[i];
            int dx = b[0] - a[0], dz = b[1] - a[1];
            int n = Math.max(1, Math.max(Math.abs(dx), Math.abs(dz)));
            for (int t = 0; t <= n; t++) {
                int x = (int) Math.rint(a[0] + dx * t / (double) n);
                int z = (int) Math.rint(a[1] + dz * t / (double) n);
                for (int u = -2; u <= 2; u++)
                    for (int v = -2; v <= 2; v++) {
                        int r2 = u * u + v * v;
                        if (r2 <= 2)
                            paving.put(new BlockPos(x + u, 0, z + v), Blocks.ANDESITE.defaultBlockState());
                        else if (r2 <= 5)
                            paving.putIfAbsent(new BlockPos(x + u, 0, z + v), Blocks.POLISHED_ANDESITE.defaultBlockState());
                    }
            }
        }
    }
}
