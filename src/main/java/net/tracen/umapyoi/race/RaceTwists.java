package net.tracen.umapyoi.race;

import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.SkillRarity;
import net.tracen.umapyoi.registry.skills.SkillType;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.registry.umadata.Motivations;
import net.tracen.umapyoi.utils.UmaSkillUtils;

/**
 * Special conditions for one race. A zero gate wait leaves the maximum to the config.
 *
 * @param copy         a copy of the entrant's horse takes a rival's place
 * @param giftedRivals the rivals' surface and distance aptitudes are one grade higher
 */
public record RaceTwists(List<Motivations> moods, boolean rareRivals, Set<SkillType> locked, boolean lockUnique,
        int aptitudeDrop, boolean scatteredGates, boolean fog, int gateWait, boolean copy, boolean giftedRivals) {
    public static final RaceTwists NONE = new RaceTwists(List.of(), false, Set.of(), false, 0, false, false, 0, false, false);

    private static final Codec<SkillType> TYPE = Codec.STRING.xmap(SkillType::valueOf, SkillType::name);
    static final Codec<RaceTwists> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Motivations.CODEC.listOf().fieldOf("moods").forGetter(RaceTwists::moods),
            Codec.BOOL.fieldOf("rare_rivals").forGetter(RaceTwists::rareRivals),
            TYPE.listOf().xmap(Set::copyOf, List::copyOf).fieldOf("locked").forGetter(RaceTwists::locked),
            Codec.BOOL.fieldOf("lock_unique").forGetter(RaceTwists::lockUnique),
            Codec.intRange(0, 1).fieldOf("aptitude_drop").forGetter(RaceTwists::aptitudeDrop),
            Codec.BOOL.fieldOf("scattered_gates").forGetter(RaceTwists::scatteredGates),
            Codec.BOOL.fieldOf("fog").forGetter(RaceTwists::fog),
            Codec.INT.fieldOf("gate_wait").forGetter(RaceTwists::gateWait),
            Codec.BOOL.optionalFieldOf("copy", false).forGetter(RaceTwists::copy),
            Codec.BOOL.optionalFieldOf("gifted_rivals", false).forGetter(RaceTwists::giftedRivals)
    ).apply(instance, RaceTwists::new));

    /** Of the grades on top of a runner's aptitudes, those these conditions add ({@link RaceSetup#aptitudeShift}). */
    int aptitudeShift(boolean rival) {
        return rival && giftedRivals ? 1 : -aptitudeDrop;
    }

    public boolean allows(UmaSkill skill) {
        return allows(skill, skill.getType());
    }

    public boolean allows(ItemStack soul, ResourceLocation id) {
        return allows(UmaSkillRegistry.REGISTRY.get(id), UmaSkillUtils.type(soul, id));
    }

    private boolean allows(UmaSkill skill, SkillType type) {
        return type == SkillType.WEAKEN || !locked.contains(type) && !(lockUnique && skill.getRarity() == SkillRarity.UNIQUE);
    }
}
