package net.tracen.umapyoi.race;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.race.RaceMeetingPayload.Form;
import net.tracen.umapyoi.race.RaceSkills.Passive;
import net.tracen.umapyoi.utils.Position;

/** Server to one runner: what this meeting makes of her soul. */
public record RaceDetailPayload(ResourceLocation race, int gate, Form form, Position style, double mood, double groundAccel, double drain,
        List<Integer> corrected, List<Passive> passives, double bonusRatio, double accel, double stamina, double emptyFloor) implements CustomPacketPayload {
    public static final Type<RaceDetailPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_detail"));
    public static final StreamCodec<FriendlyByteBuf, RaceDetailPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeResourceLocation(p.race);
                buf.writeVarInt(p.gate);
                Form.write(buf, p.form);
                buf.writeByte(p.style.ordinal());
                buf.writeDouble(p.mood);
                buf.writeDouble(p.groundAccel);
                buf.writeDouble(p.drain);
                buf.writeCollection(p.corrected, (b, stat) -> b.writeVarInt(stat));
                buf.writeCollection(p.passives, (b, passive) -> {
                    b.writeResourceLocation(passive.skill());
                    b.writeByte(passive.bonus().ordinal());
                    b.writeDouble(passive.amount());
                });
                buf.writeDouble(p.bonusRatio);
                buf.writeDouble(p.accel);
                buf.writeDouble(p.stamina);
                buf.writeDouble(p.emptyFloor);
            },
            buf -> new RaceDetailPayload(buf.readResourceLocation(), buf.readVarInt(), Form.read(buf), Position.values()[buf.readByte()],
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readCollection(ArrayList::new, FriendlyByteBuf::readVarInt),
                    buf.readCollection(ArrayList::new, b -> new Passive(b.readResourceLocation(), RaceSkills.Bonus.values()[b.readByte()], b.readDouble())),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RaceDetailPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> net.tracen.umapyoi.client.screen.RacePhoneScreen.showDetails(payload));
    }
}
