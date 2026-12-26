package net.tracen.umapyoi.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.container.SkillLearningMenu;
import net.tracen.umapyoi.registry.skills.CustomSkill;

/** The skill confirmed on the soul's own skill page. */
public record CustomSkillPacket(CustomSkill skill) implements CustomPacketPayload {
    public static final Type<CustomSkillPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "custom_skill"));
    public static final StreamCodec<ByteBuf, CustomSkillPacket> STREAM_CODEC = CustomSkill.STREAM.map(CustomSkillPacket::new, CustomSkillPacket::skill);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CustomSkillPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof SkillLearningMenu menu)
                menu.setOwn(context.player(), payload.skill());
        });
    }
}
