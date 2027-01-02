package net.tracen.umapyoi.data;

import net.minecraft.core.Direction;
import cn.mcmod_mmf.mmlib.data.AbstractBlockStateProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.client.model.generators.MultiPartBlockStateBuilder;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.block.FlagpoleBlock;
import net.tracen.umapyoi.block.Gate;
import net.tracen.umapyoi.block.JukeboxBlock;
import net.tracen.umapyoi.block.RaceRailBlock;

public class UmapyoiBlockStateProvider extends AbstractBlockStateProvider {

    public UmapyoiBlockStateProvider(PackOutput gen, ExistingFileHelper exFileHelper) {
        super(gen, Umapyoi.MODID, exFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        horizontalBlock(BlockRegistry.THREE_GODDESS.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/three_goddess")));
        horizontalBlock(BlockRegistry.UMA_STATUES.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/uma_statue")));
        horizontalBlock(BlockRegistry.TRAINING_FACILITY.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/training_facility")));
        horizontalBlock(BlockRegistry.SELF_TRAINING_TERMINAL.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/self_training_terminal")));
        horizontalBlock(BlockRegistry.DISASSEMBLY_BLOCK.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/disassembly_block")));
        horizontalBlock(BlockRegistry.REGISTER_LECTERN.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/register_lectern")));
        horizontalBlock(BlockRegistry.UMA_SELECT_BLOCK.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/uma_select_block")));
        horizontalBlock(BlockRegistry.RACE_REGISTER_BLOCK.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/race_register")));
        horizontalBlock(BlockRegistry.RACE_SELECT_BLOCK.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/race_select_block")));
        horizontalBlock(BlockRegistry.CUP_MACHINE.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/cup_machine")));

        getVariantBuilder(BlockRegistry.GATE.get()).forAllStates(state ->
                ConfiguredModel.builder()
                        .modelFile(models().getExistingFile(
                                ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "block/gate_" + state.getValue(Gate.PART).name().toLowerCase())
                        ))
                        .rotationY((state.getValue(BlockStateProperties.HORIZONTAL_FACING).get2DDataValue() * 90 + 180) % 360)
                        .build());

        simpleBlock(BlockRegistry.SKILL_LEARNING_TABLE.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/skill_learning_table")));

        simpleBlock(BlockRegistry.UMA_PEDESTAL.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/pedestal")));

        simpleBlock(BlockRegistry.SUPPORT_ALBUM_PEDESTAL.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/pedestal")));
        
        simpleBlock(BlockRegistry.SILVER_UMA_PEDESTAL.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/silver_pedestal")));

        simpleBlock(BlockRegistry.SILVER_SUPPORT_ALBUM_PEDESTAL.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/silver_pedestal")));


        simpleBlock(BlockRegistry.THREE_GODDESS_UPPER.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/three_goddess")));
        simpleBlock(BlockRegistry.UMA_STATUES_UPPER.get(),
                models().getExistingFile(ResourceLocation.parse("umapyoi:block/uma_statue")));
        // Grey and empty, grey with a disc in, or lit while a song plays.
        getVariantBuilder(BlockRegistry.JUKEBOX.get()).forAllStates(state -> {
            String model = !state.getValue(JukeboxBlock.HAS_RECORD) ? "jukebox_empty"
                    : state.getValue(JukeboxBlock.LIT) ? "jukebox" : "jukebox_loaded";
            return ConfiguredModel.builder().modelFile(models().getExistingFile(modLoc("block/" + model)))
                    .rotationY(((int) state.getValue(JukeboxBlock.FACING).toYRot() + 180) % 360).build();
        });
        simpleBlock(BlockRegistry.JUKEBOX_UPPER.get(), models().getExistingFile(ResourceLocation.parse("umapyoi:block/jukebox")));
        simpleBlock(BlockRegistry.GATE_DOOR.get(),
                models().getExistingFile(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "block/gate_door")));
        horizontalBlock(BlockRegistry.FACTOR_RESEARCH_TABLE.get(),
                models().getExistingFile(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "block/factor_research_table")));
        horizontalBlock(BlockRegistry.FACTOR_DECOMPOSE_TABLE.get(),
                models().getExistingFile(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "block/factor_decompose_table")));
        getVariantBuilder(BlockRegistry.RACE_RAIL.get()).forAllStatesExcept(this::raceRail, BlockStateProperties.WATERLOGGED);
        flagpole();
    }

    /** The pole's part, and at the top the cloth of its size with the flag on it. Both are drawn flying east. */
    private void flagpole() {
        MultiPartBlockStateBuilder builder = getMultipartBuilder(BlockRegistry.FLAGPOLE.get());
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            int y = ((int) facing.toYRot() + 90) % 360;
            for (FlagpoleBlock.Part part : FlagpoleBlock.Part.values()) {
                String name = part.getSerializedName();
                builder.part().modelFile(flagpoleModel(name.startsWith("top") ? "top" : name)).rotationY(y).addModel()
                        .condition(FlagpoleBlock.FACING, facing).condition(FlagpoleBlock.PART, part).end();
                if (part == FlagpoleBlock.Part.BASE || part == FlagpoleBlock.Part.MIDDLE)
                    continue;
                for (FlagpoleBlock.Flag flag : FlagpoleBlock.Flag.values())
                    builder.part().modelFile(flagpoleModel("cloth_" + name + "_" + flag.getSerializedName())).rotationY(y).addModel()
                            .condition(FlagpoleBlock.FACING, facing).condition(FlagpoleBlock.PART, part).condition(FlagpoleBlock.FLAG, flag).end();
            }
        }
    }

    private ModelFile flagpoleModel(String name) {
        return models().getExistingFile(modLoc("block/flagpole/" + name));
    }

    /**
     * The rail by the sides it joins: a straight run with or without a post, a corner (with a post if one falls there),
     * and for an end, a junction or one alone, a post with a half rail to each side joined. Each model is drawn joining
     * west and east, or north and east for the corner, or west for the end, or west, east and north for the T, and turned.
     */
    private ConfiguredModel[] raceRail(BlockState state) {
        boolean n = state.getValue(BlockStateProperties.NORTH), e = state.getValue(BlockStateProperties.EAST),
                s = state.getValue(BlockStateProperties.SOUTH), w = state.getValue(BlockStateProperties.WEST);
        boolean post = state.getValue(RaceRailBlock.POST);
        int joined = (n ? 1 : 0) + (e ? 1 : 0) + (s ? 1 : 0) + (w ? 1 : 0);
        String model;
        int y;
        if (joined == 2 && (e && w || n && s)) {
            model = post ? "race_rail" : "race_rail_span";
            y = e ? 0 : 90;
        } else if (joined == 2) {
            model = post ? "race_rail_corner_post" : "race_rail_corner";
            y = n && e ? 0 : e && s ? 90 : s && w ? 180 : 270;
        } else if (joined == 1) {
            model = "race_rail_end";
            y = w ? 0 : n ? 90 : e ? 180 : 270;
        } else if (joined == 3) {
            model = "race_rail_tee";
            y = !s ? 0 : !w ? 90 : !n ? 180 : 270;
        } else {
            model = joined == 4 ? "race_rail_cross" : "race_rail_post";
            y = 0;
        }
        return ConfiguredModel.builder().modelFile(models().getExistingFile(modLoc("block/" + model))).rotationY(y).build();
    }

}
