package net.tracen.umapyoi.registry.races;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

/**
 * A race's runner count, ticket flag and skills for every runner.
 *
 * @param inThunder metres it is run over when it thunders, where its own course is closed then; 0: as ever
 */
public record RaceRules(int runners, Optional<String> flag, List<ResourceLocation> skills, int inThunder) {
    public static final RaceRules NONE = new RaceRules(0, Optional.empty(), List.of(), 0);
    public static final MapCodec<RaceRules> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.INT.optionalFieldOf("runners", 0).forGetter(RaceRules::runners),
            Codec.STRING.optionalFieldOf("flag").forGetter(RaceRules::flag),
            ResourceLocation.CODEC.listOf().optionalFieldOf("skills", List.of()).forGetter(RaceRules::skills),
            Codec.INT.optionalFieldOf("in_thunder", 0).forGetter(RaceRules::inThunder)
    ).apply(instance, RaceRules::new));

    /** How far the race is run today, if it is usually this far. */
    public int meters(boolean thunder, int usual) {
        return thunder && inThunder > 0 ? inThunder : usual;
    }
}
