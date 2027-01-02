package net.tracen.umapyoi.client.race;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.tracen.umapyoi.race.RaceDebugClient;
import net.tracen.umapyoi.race.RaceDebugPayload;
import net.tracen.umapyoi.race.RunnerEntity;

/**
 * The race debug overlay ({@code /umapyoi race debug}), drawn with each runner: over her head what she's doing, her
 * stamina and what she keeps for the final leg, the pacemaker marked; on the ground a line to where across the course
 * she's heading (yellow while changing lanes) and a red one to whoever holds her up.
 */
public final class RaceDebugDraw {
    private static final float SCALE = 0.025F;
    /** Above the name and the skill shown. */
    private static final float ABOVE = 1.35F;
    /** How far ahead the line to where she's heading reaches, in blocks. */
    private static final double AHEAD = 4;
    private static final int LIGHT = LightTexture.FULL_BRIGHT;
    private static final int BACKGROUND = 0x80000000;

    private RaceDebugDraw() {
    }

    /** A computer runner: her label and lines. */
    public static void runner(RunnerEntity entity, float partialTick, PoseStack poseStack, MultiBufferSource buffer, Font font, Quaternionf camera) {
        RaceDebugPayload.Entry entry = RaceDebugClient.get(entity.getId());
        if (entry == null)
            return;
        label(poseStack, buffer, font, camera, entity.getBbHeight() + ABOVE, entry);
        Vec3 here = entity.getPosition(partialTick);
        if (!Float.isNaN(entry.aim())) {
            Vec3 to = entity.courseAhead(AHEAD, entry.aim());
            if (to != null) {
                boolean moving = Math.abs(entry.aim() - entity.courseOffset()) > 0.3;
                line(poseStack, buffer, new Vec3(0, 0.1, 0), to.subtract(here).add(0, 0.1, 0), moving ? 0xFFFFD020 : 0xFF60E060);
            }
        }
        if (entry.blocker() >= 0) {
            Entity other = entity.level().getEntity(entry.blocker());
            if (other != null)
                line(poseStack, buffer, new Vec3(0, 1.0, 0), other.getPosition(partialTick).subtract(here).add(0, 1.0, 0), 0xFFFF3030);
        }
    }

    /** A player running: only whether she's the pacemaker or clear of the field. */
    public static void player(Player player, PoseStack poseStack, MultiBufferSource buffer, Font font, Quaternionf camera) {
        RaceDebugPayload.Entry entry = RaceDebugClient.get(player.getId());
        if (entry == null || entry.flags() == 0)
            return;
        label(poseStack, buffer, font, camera, player.getBbHeight() + ABOVE, entry);
    }

    private static void label(PoseStack poseStack, MultiBufferSource buffer, Font font, Quaternionf camera, float height, RaceDebugPayload.Entry entry) {
        MutableComponent first = Component.empty();
        if ((entry.flags() & RaceDebugPayload.PACEMAKER) != 0)
            first.append(Component.translatable("umapyoi.race.debug.pacemaker")).append(" ");
        if (entry.doing() >= 0)
            first.append(Component.translatable(RaceDebugClient.doingKey(entry.doing())));
        if ((entry.flags() & RaceDebugPayload.FIGHT) != 0)
            first.append(" ").append(Component.translatable("umapyoi.race.contest.fight"));
        if ((entry.flags() & RaceDebugPayload.DUEL) != 0)
            first.append(" ").append(Component.translatable("umapyoi.race.contest.duel"));
        if ((entry.flags() & RaceDebugPayload.CLEAR) != 0)
            first.append(" ").append(Component.translatable((entry.flags() & RaceDebugPayload.CHASED) != 0
                    ? "umapyoi.race.debug.chased" : "umapyoi.race.debug.let_go"));
        Component second = entry.doing() < 0
                ? Component.translatable("umapyoi.race.debug.stamina_only", Math.round(entry.stamina() * 100))
                : Component.translatable("umapyoi.race.debug.stamina", Math.round(entry.stamina() * 100), Math.round(entry.keeping() * 100));
        poseStack.pushPose();
        poseStack.translate(0, height, 0);
        poseStack.mulPose(camera);
        poseStack.scale(SCALE, -SCALE, SCALE);
        Matrix4f pose = poseStack.last().pose();
        int color = color(entry.doing());
        if (entry.points() >= 0) {
            MutableComponent third = Component.translatable("umapyoi.race.debug.points", entry.points(), entry.kept(), entry.change());
            if ((entry.flags() & RaceDebugPayload.KEEPS_TOO_LITTLE) != 0)
                third.append(" ").append(Component.translatable("umapyoi.race.debug.keeps_too_little"));
            if ((entry.flags() & RaceDebugPayload.STARTS_TOO_LATE) != 0)
                third.append(" ").append(Component.translatable("umapyoi.race.debug.starts_too_late"));
            if ((entry.flags() & RaceDebugPayload.SPENDS_AT_ONCE) != 0)
                third.append(" ").append(Component.translatable("umapyoi.race.debug.spends_at_once"));
            if ((entry.flags() & RaceDebugPayload.RESTS_TOO_LATE) != 0)
                third.append(" ").append(Component.translatable("umapyoi.race.debug.rests_too_late"));
            if ((entry.flags() & RaceDebugPayload.HINDERS_ANYBODY) != 0)
                third.append(" ").append(Component.translatable("umapyoi.race.debug.hinders_anybody"));
            font.drawInBatch(third, -font.width(third) / 2F, -20, 0xFF9FE0FF, false, pose, buffer, Font.DisplayMode.SEE_THROUGH, BACKGROUND, LIGHT);
        }
        font.drawInBatch(first, -font.width(first) / 2F, -10, color, false, pose, buffer, Font.DisplayMode.SEE_THROUGH, BACKGROUND, LIGHT);
        font.drawInBatch(second, -font.width(second) / 2F, 0, 0xFFFFFFFF, false, pose, buffer, Font.DisplayMode.SEE_THROUGH, BACKGROUND, LIGHT);
        poseStack.popPose();
    }

    /** Sprinting orange, holding back blue, saving grey, the last sprint red. */
    private static int color(int doing) {
        String key = RaceDebugClient.doingKey(doing);
        String name = key.substring(key.lastIndexOf('.') + 1);
        return switch (name) {
            case "go" -> 0xFFFF5050;
            case "chase", "pursue", "fight", "retake", "open", "move_up", "keep_lead" -> 0xFFFFA030;
            case "ease" -> 0xFF60A0FF;
            case "saving", "wait", "done", "old" -> 0xFFB0B0B0;
            default -> 0xFFFFFFFF;
        };
    }

    private static void line(PoseStack poseStack, MultiBufferSource buffer, Vec3 from, Vec3 to, int argb) {
        VertexConsumer lines = buffer.getBuffer(RenderType.lines());
        PoseStack.Pose last = poseStack.last();
        Vector3f normal = new Vector3f((float) (to.x - from.x), (float) (to.y - from.y), (float) (to.z - from.z));
        if (normal.lengthSquared() < 1e-6)
            return;
        normal.normalize();
        lines.addVertex(last, (float) from.x, (float) from.y, (float) from.z).setColor(argb).setNormal(last, normal.x(), normal.y(), normal.z());
        lines.addVertex(last, (float) to.x, (float) to.y, (float) to.z).setColor(argb).setNormal(last, normal.x(), normal.y(), normal.z());
    }
}
