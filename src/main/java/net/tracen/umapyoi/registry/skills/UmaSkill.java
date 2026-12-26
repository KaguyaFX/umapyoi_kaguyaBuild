package net.tracen.umapyoi.registry.skills;

import java.util.List;

import net.minecraft.Util;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.registry.UmaSkillRegistry;

public class UmaSkill{
    private final SkillType type;
    private final int requiredWisdom;
    private final int actionPoint;
    private final int level;
    private final SoundEvent sound;
    private final ResourceLocation upperSkill;
    /** What it can evolve into with a strange carrot jewel, or null. */
    private final ResourceLocation evolution;
    private final List<ResourceLocation> includedSkills;
    private final boolean inheritable;
    private final SkillRarity rarity;
    private final boolean sold;
    private final boolean bookLoot;
    private final boolean learnable;
    private final boolean oncePerRace;
    private String descriptionId;

    public static final ResourceKey<Registry<UmaSkill>> REGISTRY_KEY = ResourceKey
            .createRegistryKey(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "skill"));

    public UmaSkill(Builder builder) {
        this.type = builder.type;
        this.requiredWisdom = builder.requiredWisdom;
        this.level = builder.level;
        this.actionPoint = builder.actionPoint;
        this.sound = builder.sound;
        this.upperSkill = builder.upperSkill;
        this.evolution = builder.evolution;
        this.includedSkills = builder.includedSkills;
        this.inheritable = builder.inheritable;
        this.rarity = builder.rarity != null ? builder.rarity : SkillRarity.ofLevel(builder.level);
        this.sold = builder.sold;
        this.bookLoot = builder.bookLoot && this.rarity != SkillRarity.EVOLVED;
        this.learnable = builder.learnable;
        this.oncePerRace = builder.oncePerRace;
    }

    /** Whether trainers sell its book (not the computer runners' own skills, nor ones got some other way). */
    public boolean isSold() {
        return sold;
    }

    /** Whether its book can turn up in random loot. */
    public boolean isBookLoot() {
        return bookLoot;
    }

    /** Whether the skill learning table can teach it. */
    public boolean isLearnable() {
        return learnable;
    }

    /** Whether a runner can use it only once in a race. */
    public boolean isOncePerRace() {
        return oncePerRace;
    }

    /** Which frame and fire it gets: by its level unless it was said. */
    public SkillRarity getRarity() {
        return rarity;
    }

    public SkillType getType() {
        return type;
    }

    public int getRequiredWisdom() {
        return requiredWisdom;
    }
    
    public int getSkillLevel() {
        return level;
    }

    public int getActionPoint() {
        return actionPoint;
    }

    public Component getDescription() {
        return Component.translatable(this.getDescriptionId());
    }

    public String toString() {
        return UmaSkillRegistry.REGISTRY.getKey(this).toString();
    }

    protected String getOrCreateDescriptionId() {
        if (this.descriptionId == null) {
            this.descriptionId = Util.makeDescriptionId("uma_skill", UmaSkillRegistry.REGISTRY.getKey(this));
        }
        return this.descriptionId;
    }

    public String getDescriptionId() {
        return this.getOrCreateDescriptionId();
    }

    public Component getDescriptionDetail() {
        return Component.translatable(this.getDetailDescriptionId());
    }

    protected String getOrCreateDescriptionDetail() {
        return this.getDescriptionId()+".desc";
    }

    public String getDetailDescriptionId() {
        return this.getOrCreateDescriptionDetail();
    }

    public void applySkill(Level level, LivingEntity user) {
        if (!SurvivalSkills.apply(this, level, user))
            Umapyoi.getLogger().error(String.format("Wait, %s is an empty skill! Call the dev!", this.toString()));
    }

    public SoundEvent getSound() {
        return sound;
    }

    public ResourceLocation getUpperSkill() {
        return upperSkill;
    }

    public ResourceLocation getEvolution() {
        return evolution;
    }

    /** Skills whose survival effects this skill includes directly. */
    public List<ResourceLocation> getIncludedSkills() {
        return includedSkills;
    }
    
    public boolean isInheritable() {
		return inheritable;
	}

	public static class Builder {
        private SkillType type = SkillType.BUFF;
        private int requiredWisdom = 0;
        private int actionPoint = 200;
        private int level = 1;
        private SoundEvent sound = SoundEvents.PLAYER_ATTACK_SWEEP;
        private ResourceLocation upperSkill;
        private ResourceLocation evolution;
        private List<ResourceLocation> includedSkills = List.of();
        private boolean inheritable = true;
        private SkillRarity rarity;
        private boolean sold = true;
        private boolean bookLoot = true;
        private boolean learnable = true;
        private boolean oncePerRace;

        public Builder type(SkillType type) {
            this.type = type;
            return this;
        }

        public Builder requiredWisdom(int requiredWisdom) {
            this.requiredWisdom = requiredWisdom;
            return this;
        }

        public Builder sound(SoundEvent sound) {
            this.sound = sound;
            return this;
        }

        public Builder actionPoint(int ap) {
            this.actionPoint = ap;
            return this;
        }
        
        public Builder level(int level) {
            this.level = level;
            return this;
        }
        
        /** A rarity other than its level's. */
        public Builder rarity(SkillRarity rarity) {
            this.rarity = rarity;
            return this;
        }

        /** Trainers don't sell its book. */
        public Builder notSold() {
            this.sold = false;
            return this;
        }

        public Builder nonInheritable() {
            this.inheritable = false;
            return this;
        }

        /** Keep its book out of random loot. */
        public Builder noBookLoot() {
            this.bookLoot = false;
            return this;
        }

        /** The skill learning table can't teach it. */
        public Builder unlearnable() {
            this.learnable = false;
            return this;
        }

        /** A runner can use it only once in a race. */
        public Builder oncePerRace() {
            this.oncePerRace = true;
            return this;
        }

        /** No book of it: a race gives it, or every horse has it. */
        public Builder raceImposed() {
            return notSold().nonInheritable().noBookLoot().unlearnable();
        }

        public Builder upperSkill(ResourceLocation upperSkill) {
            this.upperSkill = upperSkill;
            return this;
        }

        public Builder evolution(ResourceLocation evolution) {
            this.evolution = evolution;
            return this;
        }

        /** Also grants these skills' survival effects. */
        public Builder includes(ResourceLocation... skills) {
            this.includedSkills = List.of(skills);
            return this;
        }
    }

}
