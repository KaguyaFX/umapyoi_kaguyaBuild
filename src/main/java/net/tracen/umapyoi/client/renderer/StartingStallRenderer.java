package net.tracen.umapyoi.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import cn.mcmod_mmf.mmlib.client.model.SimpleBedrockModel;
import cn.mcmod_mmf.mmlib.client.model.pojo.BedrockModelPOJO;
import cn.mcmod_mmf.mmlib.utils.ClientUtil;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.tracen.umapyoi.utils.ThreeBlockPart;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.block.BlockRegistry;
import net.tracen.umapyoi.block.Gate;
import net.tracen.umapyoi.client.race.RaceHeads;
import net.tracen.umapyoi.client.renderer.blockentity.GateRender;
import net.tracen.umapyoi.race.StartingStall;

/**
 * A starting stall at any angle: the stadium's stall blocks (frame, three high) drawn as they would stand facing south,
 * and the door's model in front as {@link GateRender} draws it, turned together to the way the race runs.
 */
public class StartingStallRenderer extends EntityRenderer<StartingStall> {
    private final BlockRenderDispatcher blocks;
    private final SimpleBedrockModel door = new SimpleBedrockModel();
    private final BlockState[] frame = new BlockState[3];

    public StartingStallRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blocks = context.getBlockRenderDispatcher();
        ThreeBlockPart[] parts = ThreeBlockPart.values();
        for (int h = 0; h < parts.length; h++)
            frame[h] = BlockRegistry.GATE.get().defaultBlockState().setValue(Gate.FACING, Direction.SOUTH).setValue(Gate.PART, parts[h]);
    }

    @Override
    public void render(StartingStall stall, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        // Turned from facing south (yaw 0) to the way it faces.
        pose.mulPose(Axis.YP.rotationDegrees(-stall.getYRot()));
        for (int h = 0; h < frame.length; h++) {
            pose.pushPose();
            pose.translate(-0.5, h, -0.5);
            blocks.renderSingleBlock(frame[h], pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        // The door, a block in front, as the stadium's door block draws it facing south.
        pose.translate(0, 1.75, 1);
        pose.mulPose(Axis.YN.rotationDegrees(180));
        pose.mulPose(Axis.XP.rotationDegrees(180));
        BedrockModelPOJO pojo = ClientUtil.getModelPOJO(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "gate_door"));
        if (door.needRefresh(pojo))
            door.loadModel(pojo);
        float tune = stall.isOpen() ? partialTick : -partialTick;
        float progress = Mth.clamp(stall.open + tune, 0f, StartingStall.OPENING) / StartingStall.OPENING;
        float angle = (float) Math.toRadians(Mth.rotLerp(progress, 15f, 90f));
        door.getChild("door_left").yRot = -angle;
        door.getChild("door_right").yRot = angle;
        door.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutout(GateRender.TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        RaceHeads.stall(pose, buffers, getFont(), entityRenderDispatcher.cameraOrientation(), stall.gate());
        super.render(stall, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(StartingStall stall) {
        return GateRender.TEXTURE;
    }
}
