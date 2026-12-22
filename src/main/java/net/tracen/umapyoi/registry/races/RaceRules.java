package net.tracen.umapyoi.registry.races;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

/** A race's runner count, ticket flag and skills for every runner. */
public record RaceRules(int runners, Optional<String> flag, List<ResourceLocation> skills) {
    public static final RaceRules NONE = new RaceRules(0, Optional.empty(), List.of());
    public static final MapCodec<RaceRules> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.INT.optionalFieldOf("runners", 0).forGetter(RaceRules::runners),
            Codec.STRING.optionalFieldOf("flag").forGetter(RaceRules::flag),
            ResourceLocation.CODEC.listOf().optionalFieldOf("skills", List.of()).forGetter(RaceRules::skills)
    ).apply(instance, RaceRules::new));
}
