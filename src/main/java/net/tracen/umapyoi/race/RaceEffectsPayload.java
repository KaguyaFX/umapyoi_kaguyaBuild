package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/** Server to one runner when the effects on her change, in cast order. */
public record RaceEffectsPayload(long time, double bonusFactor, List<Row> rows) implements CustomPacketPayload {
    public enum Kind {
        SPEED, SLOW, ACCEL, FLAT, RELEASE, CHARGE, DRAIN, FREE, NO_TOUCH, KEEP_BONUS, STAMINA_BACK, UPHILL, LASTING
    }

    public record Effect(Kind kind, double amount, double grow, int left, boolean untilSpent, boolean overshadowed) {
        private static Effect read(FriendlyByteBuf buf) {
            return new Effect(Kind.values()[buf.readByte()], buf.readDouble(), buf.readDouble(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean());
        }

        private static void write(FriendlyByteBuf buf, Effect effect) {
            buf.writeByte(effect.kind.ordinal());
            buf.writeDouble(effect.amount);
            buf.writeDouble(effect.grow);
            buf.writeVarInt(effect.left);
            buf.writeBoolean(effect.untilSpent);
            buf.writeBoolean(effect.overshadowed);
        }
    }

    /** Gate zero is the runner herself. Zero ticks left means a reminder, negative means the whole race. */
    public record Row(int cast, RaceSkillInfo skill, int gate, int left, int total, List<Effect> effects) {
        private static Row read(FriendlyByteBuf buf) {
            return new Row(buf.readVarInt(), RaceSkillInfo.STREAM.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readCollection(ArrayList::new, Effect::read));
        }

        private static void write(FriendlyByteBuf buf, Row row) {
            buf.writeVarInt(row.cast);
            RaceSkillInfo.STREAM.encode(buf, row.skill);
            buf.writeVarInt(row.gate);
            buf.writeVarInt(row.left);
            buf.writeVarInt(row.total);
            buf.writeCollection(row.effects, Effect::write);
        }
    }

    public static final RaceEffectsPayload EMPTY = new RaceEffectsPayload(0, 1, List.of());
    public static final Type<RaceEffectsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_effects"));
    public static final StreamCodec<FriendlyByteBuf, RaceEffectsPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarLong(p.time);
                buf.writeDouble(p.bonusFactor);
                buf.writeCollection(p.rows, Row::write);
            },
            buf -> new RaceEffectsPayload(buf.readVarLong(), buf.readDouble(), buf.readCollection(ArrayList::new, Row::read)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RaceEffectsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> RaceClientState.effects(payload));
    }
}
