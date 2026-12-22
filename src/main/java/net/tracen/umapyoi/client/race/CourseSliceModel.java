package net.tracen.umapyoi.client.race;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.GrassColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.common.util.TriState;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.block.CourseSliceBlock;
import net.tracen.umapyoi.block.CourseSliceBlock.Corners;

/** Draws the course surface and the rails on it at the corner heights shared by neighbouring tiles. */
@EventBusSubscriber(modid = Umapyoi.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CourseSliceModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Corners> CORNERS = new ModelProperty<>();
    private final boolean rail;

    private CourseSliceModel(BakedModel base, boolean rail) {
        super(base);
        this.rail = rail;
    }

    /** Keep each surface's and rail's own model for every block state. */
    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        Block rail = BlockRegistry.RACE_RAIL.get();
        for (Block block : List.of(BlockRegistry.COURSE_SLICE.get(), rail))
            for (BlockState state : block.getStateDefinition().getPossibleStates())
                event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                        (key, model) -> new CourseSliceModel(model, block == rail));
    }

    /** Tinted faces take the grass colour of the surrounding biome. */
    @SubscribeEvent
    public static void colour(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> level == null || pos == null
                ? GrassColor.getDefaultColor() : BiomeColors.getAverageGrassColor(level, pos), BlockRegistry.COURSE_SLICE.get());
    }

    /** Shading the side of a block at a change of layer would leave a dark line across the slope. */
    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType layer) {
        return rail ? super.useAmbientOcclusion(state, data, layer) : TriState.FALSE;
    }

    /** A rail follows the tile below it. Rails on ordinary ground keep their original shape. */
    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        BlockPos floor = rail ? pos.below() : pos;
        if (!CourseSliceBlock.isTile(level, floor))
            return data;
        int cut = CourseSliceBlock.cut(level, floor);
        return data.derive().with(CORNERS, CourseSliceBlock.corners(level, floor, cut)).build();
    }

    /** Lower the whole rail or just the top of a tile, leaving its bottom against the soil. */
    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
            @Nullable RenderType layer) {
        List<BakedQuad> quads = super.getQuads(state, side, random, data, layer);
        Corners corners = data.get(CORNERS);
        if (corners == null || quads.isEmpty())
            return quads;
        List<BakedQuad> lowered = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            int[] vertices = quad.getVertices().clone();
            int stride = vertices.length / 4;
            for (int offset = 0; offset < vertices.length; offset += stride) {
                float x = Float.intBitsToFloat(vertices[offset]);
                float y = Float.intBitsToFloat(vertices[offset + 1]);
                float z = Float.intBitsToFloat(vertices[offset + 2]);
                if (rail || y > 0.5F)
                    vertices[offset + 1] = Float.floatToRawIntBits(y - corners.at(x, z));
            }
            lowered.add(new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(),
                    quad.hasAmbientOcclusion()));
        }
        return lowered;
    }
}
