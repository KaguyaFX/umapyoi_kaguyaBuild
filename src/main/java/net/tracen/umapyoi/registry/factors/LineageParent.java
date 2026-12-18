package net.tracen.umapyoi.registry.factors;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

public record LineageParent(ResourceLocation name, List<FactorData> factors) {
    public static final Codec<LineageParent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("name").forGetter(LineageParent::name),
            FactorData.CODEC.listOf().fieldOf("factors").forGetter(LineageParent::factors)
    ).apply(instance, LineageParent::new));

    public static final StreamCodec<ByteBuf, LineageParent> STREAM = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, LineageParent::name,
            FactorData.STREAM.apply(ByteBufCodecs.list()), LineageParent::factors,
            LineageParent::new);
}
