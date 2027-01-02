package net.tracen.umapyoi.registry;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.registry.skills.RaceOnlySkill;
import net.tracen.umapyoi.registry.skills.SkillRarity;
import net.tracen.umapyoi.registry.skills.SkillType;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.registry.skills.passive.PassiveSkill;
import net.tracen.umapyoi.registry.skills.passive.WeakenSkill;

public class UmaSkillRegistry {
    public static final DeferredRegister<UmaSkill> SKILLS = DeferredRegister.create(UmaSkill.REGISTRY_KEY,
            Umapyoi.MODID);

    public static final Registry<UmaSkill> REGISTRY = SKILLS.makeRegistry(builder->{
    	builder.defaultKey(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "basic_pace"));
    });

    public static final DeferredHolder<UmaSkill, UmaSkill> BASIC_PACE = SKILLS.register("basic_pace",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).type(SkillType.BUFF).actionPoint(400)));

    public static final DeferredHolder<UmaSkill, UmaSkill> CUSTOM_SKILL = SKILLS.register("custom_skill",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).type(SkillType.BUFF).actionPoint(400).rarity(SkillRarity.UNIQUE).oncePerRace().raceImposed()));

    public static final DeferredHolder<UmaSkill, UmaSkill> LAST_LEG = SKILLS.register("last_leg",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "heart_and_soul")).type(SkillType.BUFF).actionPoint(350).requiredWisdom(2)));
    public static final DeferredHolder<UmaSkill, UmaSkill> HEART_AND_SOUL = SKILLS.register("heart_and_soul",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).type(SkillType.BUFF).actionPoint(650).requiredWisdom(4)));

    public static final DeferredHolder<UmaSkill, UmaSkill> DEEP_BREATHS = SKILLS.register("deep_breaths",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "cooldown")).type(SkillType.HEAL).actionPoint(400).requiredWisdom(2)));
    public static final DeferredHolder<UmaSkill, UmaSkill> COOLDOWN = SKILLS.register("cooldown",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).type(SkillType.HEAL).actionPoint(700).requiredWisdom(4)));

    public static final DeferredHolder<UmaSkill, UmaSkill> LOW_HEALTH_HEAL = SKILLS.register("low_health_heal",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "adv_low_health_heal")).type(SkillType.HEAL).actionPoint(400).requiredWisdom(2)));
    public static final DeferredHolder<UmaSkill, UmaSkill> ADV_LOWHEALTH_HEAL = SKILLS.register("adv_low_health_heal",
            () -> new UmaSkill(new UmaSkill.Builder().evolution(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "trinitas")).level(2).type(SkillType.HEAL).actionPoint(650).requiredWisdom(4)));

    public static final DeferredHolder<UmaSkill, UmaSkill> LOW_HEALTH_BUFF = SKILLS.register("low_health_buff",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "adv_low_health_buff")).type(SkillType.BUFF).actionPoint(400).requiredWisdom(2)));
    public static final DeferredHolder<UmaSkill, UmaSkill> ADV_LOWHEALTH_BUFF = SKILLS.register("adv_low_health_buff",
            () -> new UmaSkill(new UmaSkill.Builder().evolution(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "determination")).level(2).type(SkillType.BUFF).actionPoint(700).requiredWisdom(4)));


    public static final DeferredHolder<UmaSkill, UmaSkill> NUTRITIONAL_SUPPLEMENTS = SKILLS.register("nutritional_supplements",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "big_eater")).type(SkillType.HEAL).actionPoint(350).requiredWisdom(3)
                    .sound(SoundEvents.PLAYER_BURP)));
    public static final DeferredHolder<UmaSkill, UmaSkill> BIG_EATER = SKILLS.register("big_eater",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).type(SkillType.HEAL).actionPoint(600).requiredWisdom(5)
                    .sound(SoundEvents.PLAYER_BURP)));

    public static final DeferredHolder<UmaSkill, UmaSkill> SERENE = SKILLS.register("serene",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "steel_will")).type(SkillType.HEAL).actionPoint(350).requiredWisdom(2)
                    .sound(SoundEvents.EXPERIENCE_ORB_PICKUP)));

    public static final DeferredHolder<UmaSkill, UmaSkill> STEEL_WILL = SKILLS.register("steel_will",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).type(SkillType.HEAL).actionPoint(650).requiredWisdom(8).nonInheritable()));

    public static final DeferredHolder<UmaSkill, UmaSkill> MOUNTAIN_CLIMBER = SKILLS.register("mountain_climber",
            () -> new PassiveSkill(new UmaSkill.Builder().upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "mountaintop")).level(1).requiredWisdom(2)));

    /** Highlander's upper level, and what evolves into I Haven't Lost Yet. */
    public static final DeferredHolder<UmaSkill, UmaSkill> MOUNTAINTOP = SKILLS.register("mountaintop",
            () -> new PassiveSkill(new UmaSkill.Builder().evolution(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "havent_lost_yet"))
                    .level(2).type(SkillType.PASSIVE).actionPoint(0).requiredWisdom(4).includes(MOUNTAIN_CLIMBER.getId())));

    public static final DeferredHolder<UmaSkill, UmaSkill> DIG_SPEED = SKILLS.register("dig_speed",
            () -> new PassiveSkill(new UmaSkill.Builder().level(1).requiredWisdom(2)));

    public static final DeferredHolder<UmaSkill, UmaSkill> TURF_RUNNER = SKILLS.register("turf_runner",
            () -> new PassiveSkill(new UmaSkill.Builder().level(1).requiredWisdom(2)));

    public static final DeferredHolder<UmaSkill, UmaSkill> DIRT_RUNNER = SKILLS.register("dirt_runner",
            () -> new PassiveSkill(new UmaSkill.Builder().level(1).requiredWisdom(2)));

    public static final DeferredHolder<UmaSkill, UmaSkill> SNOW_RUNNER = SKILLS.register("snow_runner",
            () -> new PassiveSkill(new UmaSkill.Builder().level(1).requiredWisdom(2)));

    public static final DeferredHolder<UmaSkill, UmaSkill> IMPULSE = SKILLS.register("impulse",
            () -> new PassiveSkill(new UmaSkill.Builder().level(1).type(SkillType.PASSIVE).actionPoint(0).requiredWisdom(18).nonInheritable()
                    .includes(MOUNTAIN_CLIMBER.getId(), DIRT_RUNNER.getId(), TURF_RUNNER.getId(), SNOW_RUNNER.getId(), DIG_SPEED.getId())));

    public static final DeferredHolder<UmaSkill, UmaSkill> RAPID = SKILLS.register("rapid",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).requiredWisdom(2).upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "divine_speed")).type(SkillType.BUFF).actionPoint(450)));

    public static final DeferredHolder<UmaSkill, UmaSkill> DIVINE_SPEED = SKILLS.register("divine_speed",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).requiredWisdom(5).actionPoint(1000).type(SkillType.BUFF)));

    /** Faster on a straight (in a race); Speed II for 30 s outside one. */
    public static final DeferredHolder<UmaSkill, UmaSkill> STRAIGHTAWAY_ADEPT = SKILLS.register("straightaway_adept",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).requiredWisdom(2).actionPoint(450).type(SkillType.BUFF)
                    .upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "beeline_burst"))));
    public static final DeferredHolder<UmaSkill, UmaSkill> BEELINE_BURST = SKILLS.register("beeline_burst",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).requiredWisdom(4).actionPoint(750).type(SkillType.BUFF)));

    /** Corners, one line for each running style, and one for whoever is behind in a long race. */
    public static final DeferredHolder<UmaSkill, UmaSkill> CORNER_ADEPT = SKILLS.register("corner_adept",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).requiredWisdom(6).actionPoint(400).type(SkillType.BUFF)
                    .upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "professor_of_curvature"))));
    public static final DeferredHolder<UmaSkill, UmaSkill> PROFESSOR_OF_CURVATURE = SKILLS.register("professor_of_curvature",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).requiredWisdom(8).actionPoint(750).type(SkillType.BUFF)));
    public static final DeferredHolder<UmaSkill, UmaSkill> EARLY_LEAD = SKILLS.register("early_lead",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).requiredWisdom(2).actionPoint(300).type(SkillType.BUFF)
                    .upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "taking_the_lead"))));
    public static final DeferredHolder<UmaSkill, UmaSkill> TAKING_THE_LEAD = SKILLS.register("taking_the_lead",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).requiredWisdom(4).actionPoint(500).type(SkillType.BUFF)));
    public static final DeferredHolder<UmaSkill, UmaSkill> PREPARED_TO_PASS = SKILLS.register("prepared_to_pass",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).requiredWisdom(4).actionPoint(500).type(SkillType.BUFF)
                    .upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "speed_star"))));
    public static final DeferredHolder<UmaSkill, UmaSkill> SPEED_STAR = SKILLS.register("speed_star",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).requiredWisdom(6).actionPoint(900).type(SkillType.BUFF)));
    public static final DeferredHolder<UmaSkill, UmaSkill> POSITION_PILFER = SKILLS.register("position_pilfer",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).requiredWisdom(2).actionPoint(400).type(SkillType.BUFF)
                    .upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "fast_and_furious"))));
    public static final DeferredHolder<UmaSkill, UmaSkill> FAST_AND_FURIOUS = SKILLS.register("fast_and_furious",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).requiredWisdom(4).actionPoint(700).type(SkillType.BUFF)));
    public static final DeferredHolder<UmaSkill, UmaSkill> EARLY_START = SKILLS.register("early_start",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).requiredWisdom(2).actionPoint(350).type(SkillType.BUFF)
                    .upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "daring_strike"))));
    public static final DeferredHolder<UmaSkill, UmaSkill> DARING_STRIKE = SKILLS.register("daring_strike",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).requiredWisdom(4).actionPoint(650).type(SkillType.BUFF)));
    public static final DeferredHolder<UmaSkill, UmaSkill> STAMINA_EATER = SKILLS.register("stamina_eater",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).requiredWisdom(6).actionPoint(600).type(SkillType.HINDER)
                    .upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "stamina_siphon"))));
    public static final DeferredHolder<UmaSkill, UmaSkill> STAMINA_SIPHON = SKILLS.register("stamina_siphon",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).requiredWisdom(8).actionPoint(950).type(SkillType.HINDER)));

    public static final DeferredHolder<UmaSkill, UmaSkill> TOP_UMAMUSUME = SKILLS.register("top_umamusme",
            () -> new UmaSkill(new UmaSkill.Builder().level(3).type(SkillType.BUFF).actionPoint(1000).requiredWisdom(8).nonInheritable()));

    public static final DeferredHolder<UmaSkill, UmaSkill> INQUISITIVE_MIND = SKILLS.register("inquisitive_mind",
            () -> new PassiveSkill(new UmaSkill.Builder().level(1).requiredWisdom(2)));

    public static final DeferredHolder<UmaSkill, UmaSkill> TETHER = SKILLS.register("tether",
            () -> new UmaSkill(new UmaSkill.Builder().level(1).upperSkill(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "dominator")).type(SkillType.HINDER).actionPoint(350).requiredWisdom(2)));
    public static final DeferredHolder<UmaSkill, UmaSkill> DOMINATOR = SKILLS.register("dominator",
            () -> new UmaSkill(new UmaSkill.Builder().evolution(ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "requiem")).level(2).type(SkillType.HINDER).actionPoint(550).requiredWisdom(4)));

    /** The zodiac cups' computer runners' skills, for races only; players get them by command or in creative. */
    public static final DeferredHolder<UmaSkill, UmaSkill> CONQUEROR_OF_STARS = SKILLS.register("conqueror_of_stars",
            () -> new RaceOnlySkill(new UmaSkill.Builder().level(3).type(SkillType.BUFF).actionPoint(750).requiredWisdom(15).nonInheritable().notSold()));
    public static final DeferredHolder<UmaSkill, UmaSkill> GALAXY_DESTROYER = SKILLS.register("galaxy_destroyer",
            () -> new RaceOnlySkill(new UmaSkill.Builder().level(3).type(SkillType.BUFF).actionPoint(700).requiredWisdom(15).nonInheritable().notSold()));
    /** From a zodiac cup won by whoever held it (a skill book, now and then); for races only. */
    public static final DeferredHolder<UmaSkill, UmaSkill> BLUESHIFT = SKILLS.register("blueshift",
            () -> new RaceOnlySkill(new UmaSkill.Builder().level(3).type(SkillType.BUFF).actionPoint(1000).requiredWisdom(15).nonInheritable().notSold()));
    public static final DeferredHolder<UmaSkill, UmaSkill> REDSHIFT = SKILLS.register("redshift",
            () -> new RaceOnlySkill(new UmaSkill.Builder().level(3).type(SkillType.HINDER).actionPoint(1050).requiredWisdom(15).nonInheritable().notSold()));
    /** From a zodiac cup too. */
    public static final DeferredHolder<UmaSkill, UmaSkill> NAME_OF_SIN = SKILLS.register("name_of_sin",
            () -> new UmaSkill(new UmaSkill.Builder().level(3).type(SkillType.HEAL).actionPoint(2300).requiredWisdom(15).nonInheritable().notSold()));
    /** Evolved skills: an upper skill evolves into one at the skill learning table, with a strange carrot jewel. */
    public static final DeferredHolder<UmaSkill, UmaSkill> REQUIEM = SKILLS.register("requiem",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).rarity(SkillRarity.EVOLVED).type(SkillType.HINDER).actionPoint(700).requiredWisdom(13)
                    .nonInheritable().notSold()));
    public static final DeferredHolder<UmaSkill, UmaSkill> TRINITAS = SKILLS.register("trinitas",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).rarity(SkillRarity.EVOLVED).type(SkillType.HEAL).actionPoint(1250).requiredWisdom(13)
                    .nonInheritable().notSold()));
    public static final DeferredHolder<UmaSkill, UmaSkill> DETERMINATION = SKILLS.register("determination",
            () -> new UmaSkill(new UmaSkill.Builder().level(2).rarity(SkillRarity.EVOLVED).type(SkillType.BUFF).actionPoint(1400).requiredWisdom(13)
                    .nonInheritable().notSold()));
    public static final DeferredHolder<UmaSkill, UmaSkill> HAVENT_LOST_YET = SKILLS.register("havent_lost_yet",
            () -> new PassiveSkill(new UmaSkill.Builder().level(2).rarity(SkillRarity.EVOLVED).type(SkillType.PASSIVE).actionPoint(0).requiredWisdom(15)
                    .nonInheritable().notSold().includes(MOUNTAINTOP.getId())));

    public static final DeferredHolder<UmaSkill, UmaSkill> MALACCLIMATIZATION = SKILLS.register("malacclimatization", WeakenSkill::new);
    public static final DeferredHolder<UmaSkill, UmaSkill> DECOMPENSATION = SKILLS.register("decompensation", WeakenSkill::new);
    public static final DeferredHolder<UmaSkill, UmaSkill> AMAZING_FAVOURITE = SKILLS.register("amazing_favourite", WeakenSkill::new);
    public static final DeferredHolder<UmaSkill, UmaSkill> WHERE_AM_I = SKILLS.register("where_am_i", WeakenSkill::new);
}
