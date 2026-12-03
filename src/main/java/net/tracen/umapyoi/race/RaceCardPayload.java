package net.tracen.umapyoi.race;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tracen.umapyoi.Umapyoi;

/**
 * Server to client: a card that slides in at the top right for a few seconds (a race opening, a bet paid out,
 * mail, a whim done or missed).
 *
 * @param kind    one of the constants below
 * @param ranking for a race, its grade as {@code RaceRanking.ordinal()}, and the title is the race's name; -1 otherwise
 */
public record RaceCardPayload(int kind, int ranking, Component title, Component sub) implements CustomPacketPayload {
    public static final int RACE = 0, MAJOR = 1, BET = 2, MAIL = 3, WHIM_DONE = 4, WHIM_FAILED = 5;
    /** In the race world: the race's name over news of the meeting; something gone wrong. */
    public static final int MEETING = 6, BAD = 7;
    /** Not cards: the banners when a career starts and ends, and the fade when the runners are called. */
    public static final int CAREER_START = 8, CAREER_END = 9, CALL = 10;
    public static final Type<RaceCardPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_card"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RaceCardPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RaceCardPayload::kind,
            ByteBufCodecs.VAR_INT, RaceCardPayload::ranking,
            ComponentSerialization.TRUSTED_STREAM_CODEC, RaceCardPayload::title,
            ComponentSerialization.TRUSTED_STREAM_CODEC, RaceCardPayload::sub,
            RaceCardPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void send(ServerPlayer player, int kind, Component title, Component sub) {
        PacketDistributor.sendToPlayer(player, new RaceCardPayload(kind, -1, title, sub));
    }

    public static void handle(RaceCardPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            switch (payload.kind()) {
                case CAREER_START, CAREER_END -> net.tracen.umapyoi.client.race.RaceBanner.show(payload);
                case CALL -> net.tracen.umapyoi.client.race.RaceCallFade.start(payload);
                default -> net.tracen.umapyoi.client.race.RaceCardToast.show(payload);
            }
        });
    }
}
