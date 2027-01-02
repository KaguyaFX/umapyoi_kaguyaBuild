package net.tracen.umapyoi.race;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.Umapyoi;

/** A sentence before the race. The same index picks its translation in every language. */
public record RaceTalkPayload(String cell, String kind, int index, int gate, Map<String, Component> slots, int ticks) implements CustomPacketPayload {
    public static final Type<RaceTalkPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "race_talk"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RaceTalkPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, RaceTalkPayload::cell,
            ByteBufCodecs.STRING_UTF8, RaceTalkPayload::kind,
            ByteBufCodecs.VAR_INT, RaceTalkPayload::index,
            ByteBufCodecs.VAR_INT, RaceTalkPayload::gate,
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ComponentSerialization.TRUSTED_STREAM_CODEC), RaceTalkPayload::slots,
            ByteBufCodecs.VAR_INT, RaceTalkPayload::ticks,
            RaceTalkPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
