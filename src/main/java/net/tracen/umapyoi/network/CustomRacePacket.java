package net.tracen.umapyoi.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.container.RaceCustomMenu;
import net.tracen.umapyoi.race.CustomRace;

/** What the player chose on the custom race page. */
public record CustomRacePacket(CustomRace settings) implements CustomPacketPayload {
    public static final Type<CustomRacePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "custom_race"));
    public static final StreamCodec<ByteBuf, CustomRacePacket> STREAM_CODEC = CustomRace.STREAM_CODEC.map(CustomRacePacket::new, CustomRacePacket::settings);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CustomRacePacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof RaceCustomMenu menu)
                menu.choose(payload.settings());
        });
    }
}
