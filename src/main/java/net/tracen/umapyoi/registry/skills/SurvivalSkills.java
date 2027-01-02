package net.tracen.umapyoi.registry.skills;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.tracen.umapyoi.api.TargetSelector;
import net.tracen.umapyoi.api.UmapyoiAPI;
import net.tracen.umapyoi.effect.MobEffectRegistry;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.utils.UmaSoulUtils;
import net.tracen.umapyoi.utils.UmaStatusUtils;
import net.tracen.umapyoi.utils.UmaStatusUtils.StatusType;

/**
 * What the Umamusume skills do outside races, one definition per skill: each part both applies itself and
 * describes itself for the skill book. Always-on passives are applied by {@code PassiveSkillEvents}, which reads
 * the numbers here.
 */
public final class SurvivalSkills {
    public static final double TERRAIN_SPEED = 0.1;
    public static final double STEP_HEIGHT = 0.5;
    public static final float DIG_SPEED = 1.1F;
    public static final double ATTACK_SPEED = 0.05, BETTER_ATTACK_SPEED = 0.075;
    public static final int ATTACK_SPEED_THRESHOLD = 12;

    private static final double LOW_HEALTH = 0.6;

    private SurvivalSkills() {
    }

    /** One effect and any conditions or changes to its base values. */
    public record Line(Component label, Component value, List<Component> notes, boolean harmful) {
        private Line withNote(Component note) {
            List<Component> all = new ArrayList<>(notes);
            all.add(note);
            return new Line(label, value, List.copyOf(all), harmful);
        }
    }

    /** One use of a skill: the stats and health it is decided by are read once, when first needed. */
    private static final class Use {
        private final Level level;
        private final LivingEntity user;
        private int[] stats;
        private Float health;

        private Use(Level level, LivingEntity user) {
            this.level = level;
            this.user = user;
        }

        int stat(StatusType stat) {
            if (stats == null)
                stats = UmaSoulUtils.getProperty(UmapyoiAPI.getUmaSoul(user)).toArray();
            return stats[stat.getId()];
        }

        float health() {
            if (health == null)
                health = user.getHealth() / user.getMaxHealth();
            return health;
        }
    }

    /** One part of a skill, applied and described. */
    private record Part(Consumer<Use> action, Consumer<List<Line>> description) {
    }

    /** A condition and its text; a stat condition also gives the stat and grade, to put steps of one stat together. */
    private record Check(Predicate<Use> test, Component text, @Nullable Component stat, Object threshold) {
        /** At least this grade in the worn soul's stat. */
        static Check stat(StatusType stat, int level) {
            Component name = Component.translatable("gui.umapyoi.phone.stat." + stat.name().toLowerCase(Locale.ROOT));
            Component grade = UmaStatusUtils.getStatusLevel(level);
            return new Check(use -> use.stat(stat) >= level, SurvivalSkills.text("stat", name, grade), name, grade);
        }

        /** Less than this share of the maximum health. */
        static Check healthBelow(double fraction) {
            String percent = number(fraction * 100);
            return new Check(use -> use.health() < fraction, SurvivalSkills.text("check.health", percent), null, percent);
        }

        /** How it reads when it changes a value to this. */
        Component note(Object value) {
            return stat != null ? SurvivalSkills.text("scaled", stat, threshold, value) : SurvivalSkills.text("health", threshold, value);
        }
    }

    /** A replacement for a base value when the condition holds. */
    private record Step(Check check, int value) {
    }

    /** A level or duration; the last step whose condition holds replaces the base. */
    private record Value(int base, List<Step> steps) {
        static Value of(int base, Step... steps) {
            return new Value(base, List.of(steps));
        }

        /** Every number halved, in whole ticks. */
        Value half() {
            return new Value(base / 2, steps.stream().map(step -> new Step(step.check(), step.value() / 2)).toList());
        }

        int value(Use use) {
            for (Step step : steps.reversed())
                if (step.check().test().test(use))
                    return step.value();
            return base;
        }

        /** One note per step, or one for all of them when they are grades of one stat: "wisdom D / C+ or higher: 6 s / 9 s". */
        void describe(List<Component> notes, IntFunction<Component> format) {
            if (steps.isEmpty())
                return;
            Check first = steps.getFirst().check();
            if (first.stat() == null || steps.stream().anyMatch(step -> !first.stat().equals(step.check().stat()))) {
                for (Step step : steps)
                    notes.add(step.check().note(format.apply(step.value())));
                return;
            }
            Object grades = first.threshold(), changed = format.apply(steps.getFirst().value());
            for (Step step : steps.subList(1, steps.size())) {
                grades = Component.translatable("tooltip.umapyoi.skill_book.or", grades, step.check().threshold());
                changed = Component.translatable("tooltip.umapyoi.skill_book.or", changed, format.apply(step.value()));
            }
            notes.add(SurvivalSkills.text("scaled", first.stat(), grades, changed));
        }
    }

    /** One skill's parts, or the line of an always-on passive. */
    private static final class Definition {
        private List<Part> parts = List.of();
        @Nullable
        private Line passive;

        void active(Part... parts) {
            this.parts = List.of(parts);
        }

        void active(List<Part> parts) {
            this.parts = parts;
        }

        void passive(String label, Component value, Component... notes) {
            passive = new Line(text(label), value, List.of(notes), false);
        }

        void terrain(String label) {
            passive(label, plusPercent(TERRAIN_SPEED), text("outside_races"));
        }

        void describe(List<Line> out) {
            for (Part part : parts)
                part.description().accept(out);
            if (passive != null)
                out.add(passive);
        }
    }

    private static final Map<ResourceLocation, Definition> DEFINITIONS = new LinkedHashMap<>();

    private static Definition define(ResourceLocation id) {
        Definition definition = new Definition();
        DEFINITIONS.put(id, definition);
        return definition;
    }

    static {
        define(UmaSkillRegistry.BASIC_PACE.getId()).active(self(MobEffects.MOVEMENT_SPEED, Value.of(1),
                Value.of(400, new Step(Check.stat(StatusType.WISDOM, 10), 480))));
        define(UmaSkillRegistry.LAST_LEG.getId()).active(lastLeg(1));
        define(UmaSkillRegistry.HEART_AND_SOUL.getId()).active(lastLeg(2));
        define(UmaSkillRegistry.DEEP_BREATHS.getId()).active(recover(1));
        define(UmaSkillRegistry.COOLDOWN.getId()).active(recover(2));

        define(UmaSkillRegistry.LOW_HEALTH_HEAL.getId()).active(heal(Check.healthBelow(LOW_HEALTH), 1, 100, 200));
        define(UmaSkillRegistry.ADV_LOWHEALTH_HEAL.getId()).active(heal(Check.healthBelow(LOW_HEALTH), 2, 200, 400));
        define(UmaSkillRegistry.LOW_HEALTH_BUFF.getId()).active(lowHealthBuff(1));
        define(UmaSkillRegistry.ADV_LOWHEALTH_BUFF.getId()).active(lowHealthBuff(2));
        define(UmaSkillRegistry.NUTRITIONAL_SUPPLEMENTS.getId()).active(nutrition(1));
        define(UmaSkillRegistry.BIG_EATER.getId()).active(nutrition(2));
        define(UmaSkillRegistry.SERENE.getId()).active(
                self(MobEffects.REGENERATION, 1, 160), cure(MobEffectRegistry.PANICKING));
        define(UmaSkillRegistry.STEEL_WILL.getId()).active(motivation(), self(MobEffects.ABSORPTION, 2, 300),
                self(MobEffects.DAMAGE_RESISTANCE, 2, 300), cure(MobEffectRegistry.PANICKING));

        define(UmaSkillRegistry.RAPID.getId()).active(
                self(MobEffects.MOVEMENT_SPEED, 1, 200), self(MobEffects.SATURATION, 1, 10));
        define(UmaSkillRegistry.DIVINE_SPEED.getId()).active(
                self(MobEffects.MOVEMENT_SPEED, 2, 400), self(MobEffects.SATURATION, 2, 20));
        define(UmaSkillRegistry.STRAIGHTAWAY_ADEPT.getId()).active(self(MobEffects.MOVEMENT_SPEED, 2, 600));
        define(UmaSkillRegistry.BEELINE_BURST.getId()).active(self(MobEffects.MOVEMENT_SPEED, 2, 1200));
        define(UmaSkillRegistry.CORNER_ADEPT.getId()).active(self(MobEffects.MOVEMENT_SPEED, 2, 600));
        define(UmaSkillRegistry.PROFESSOR_OF_CURVATURE.getId()).active(self(MobEffects.MOVEMENT_SPEED, 2, 1200));
        define(UmaSkillRegistry.EARLY_LEAD.getId()).active(self(MobEffects.MOVEMENT_SPEED, 2, 200));
        define(UmaSkillRegistry.TAKING_THE_LEAD.getId()).active(self(MobEffects.MOVEMENT_SPEED, 3, 200));
        define(UmaSkillRegistry.PREPARED_TO_PASS.getId()).active(self(MobEffects.MOVEMENT_SPEED, 1, 300), self(MobEffects.DAMAGE_BOOST, 1, 300));
        define(UmaSkillRegistry.SPEED_STAR.getId()).active(self(MobEffects.MOVEMENT_SPEED, 2, 300), self(MobEffects.DAMAGE_BOOST, 2, 300));
        define(UmaSkillRegistry.POSITION_PILFER.getId()).active(self(MobEffects.MOVEMENT_SPEED, 1, 400), self(MobEffects.DIG_SPEED, 1, 400));
        define(UmaSkillRegistry.FAST_AND_FURIOUS.getId()).active(self(MobEffects.MOVEMENT_SPEED, 2, 400), self(MobEffects.DIG_SPEED, 2, 400));
        define(UmaSkillRegistry.EARLY_START.getId()).active(self(MobEffects.MOVEMENT_SPEED, 1, 800));
        define(UmaSkillRegistry.DARING_STRIKE.getId()).active(self(MobEffects.MOVEMENT_SPEED, 1, 1200), self(MobEffects.DAMAGE_BOOST, 1, 1200));
        define(UmaSkillRegistry.STAMINA_EATER.getId()).active(others(16, 23, MobEffects.WEAKNESS, 1, 300), self(MobEffects.SATURATION, 1, 10));
        define(UmaSkillRegistry.STAMINA_SIPHON.getId()).active(others(16, 23, MobEffects.WEAKNESS, 2, 400), self(MobEffects.SATURATION, 2, 20));
        define(UmaSkillRegistry.TOP_UMAMUSUME.getId()).active(motivation(), self(MobEffects.DAMAGE_BOOST, 2, 300),
                self(MobEffects.MOVEMENT_SPEED, 2, 100));
        define(UmaSkillRegistry.TETHER.getId()).active(others(25, 32, MobEffects.MOVEMENT_SLOWDOWN, 2, 400));
        define(UmaSkillRegistry.DOMINATOR.getId()).active(others(25, 32, MobEffects.MOVEMENT_SLOWDOWN, 3, 600));
        define(UmaSkillRegistry.REQUIEM.getId()).active(others(35, 42, MobEffects.MOVEMENT_SLOWDOWN, 3, 1200));
        define(UmaSkillRegistry.TRINITAS.getId()).active(heal(Check.healthBelow(0.75), 2, 600, 800));
        define(UmaSkillRegistry.DETERMINATION.getId()).active(
                self(MobEffects.MOVEMENT_SPEED, 3, 300), self(MobEffects.DAMAGE_BOOST, 3, 300));

        define(UmaSkillRegistry.NAME_OF_SIN.getId()).active(self(MobEffects.MOVEMENT_SPEED, 5, 300), self(MobEffects.DAMAGE_BOOST, 5, 300),
                self(MobEffects.REGENERATION, 2, 300), self(MobEffects.JUMP, 5, 300), self(MobEffects.HUNGER, 10, 300));

        define(UmaSkillRegistry.TURF_RUNNER.getId()).terrain("terrain_turf");
        define(UmaSkillRegistry.DIRT_RUNNER.getId()).terrain("terrain_dirt");
        define(UmaSkillRegistry.SNOW_RUNNER.getId()).terrain("terrain_snow");
        define(UmaSkillRegistry.MOUNTAIN_CLIMBER.getId()).passive("step_height", text("blocks", number(STEP_HEIGHT)));
        define(UmaSkillRegistry.DIG_SPEED.getId()).passive("dig_speed", text("times", Float.toString(DIG_SPEED)));
        Component both = Component.translatable("tooltip.umapyoi.skill_book.join",
                Check.stat(StatusType.SPEED, ATTACK_SPEED_THRESHOLD).text(), Check.stat(StatusType.WISDOM, ATTACK_SPEED_THRESHOLD).text());
        define(UmaSkillRegistry.INQUISITIVE_MIND.getId()).passive("attack_speed", plusPercent(ATTACK_SPEED),
                text("better", both, plusPercent(BETTER_ATTACK_SPEED)));
    }

    private static Definition custom(ItemStack soul) {
        CustomSkill skill = CustomSkill.of(soul);
        if (skill == CustomSkill.PLAIN)
            return DEFINITIONS.get(UmaSkillRegistry.BASIC_PACE.getId());
        Definition definition = new Definition();
        definition.active(self(skill.survival().effect, 1, skill.survival().ticks));
        return definition;
    }

    /** Applies the skill's parts in order; false if it has none here (an addon's own skill, say). */
    static boolean apply(UmaSkill skill, Level level, LivingEntity user) {
        Definition definition = skill == UmaSkillRegistry.CUSTOM_SKILL.get() ? custom(UmapyoiAPI.getUmaSoul(user))
                : DEFINITIONS.get(UmaSkillRegistry.REGISTRY.getKey(skill));
        if (definition == null)
            return false;
        Use use = new Use(level, user);
        for (Part part : definition.parts)
            part.action().accept(use);
        return true;
    }

    /** The skill's effects followed by each included skill's effects once, in inclusion order; null if none. */
    @Nullable
    public static List<Line> card(ResourceLocation skill) {
        return card(ItemStack.EMPTY, skill);
    }

    @Nullable
    public static List<Line> card(ItemStack soul, ResourceLocation skill) {
        List<Line> lines = new ArrayList<>();
        describe(soul, skill, new HashSet<>(), lines);
        return lines.isEmpty() ? null : List.copyOf(lines);
    }

    private static void describe(ItemStack soul, ResourceLocation id, Set<ResourceLocation> seen, List<Line> lines) {
        if (!seen.add(id))
            return;
        Definition definition = id.equals(UmaSkillRegistry.CUSTOM_SKILL.getId()) ? custom(soul) : DEFINITIONS.get(id);
        if (definition != null)
            definition.describe(lines);
        UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
        if (skill != null)
            for (ResourceLocation included : skill.getIncludedSkills())
                describe(soul, included, seen, lines);
    }

    /** Regeneration and nutrition last longer with wisdom. */
    private static Value byWisdom(int base, int atSeven, int atTen) {
        return Value.of(base, new Step(Check.stat(StatusType.WISDOM, 7), atSeven), new Step(Check.stat(StatusType.WISDOM, 10), atTen));
    }

    private static List<Part> recover(int level) {
        return List.of(self(MobEffects.REGENERATION, Value.of(level), byWisdom(120, 160, 200)));
    }

    /** Speed and strength, both a level higher from strength B and two from A. */
    private static List<Part> lastLeg(int n) {
        Value level = Value.of(n, new Step(Check.stat(StatusType.STRENGTH, 11), n + 1), new Step(Check.stat(StatusType.STRENGTH, 13), n + 2));
        return List.of(self(MobEffects.MOVEMENT_SPEED, level, Value.of(100)), self(MobEffects.DAMAGE_BOOST, level, Value.of(100)));
    }

    /** Resistance and regeneration, a level higher when hurt, and then an instant heal too. */
    private static List<Part> heal(Check hurt, int n, int resistance, int regeneration) {
        Value level = Value.of(n, new Step(hurt, n + 1));
        return List.of(self(MobEffects.DAMAGE_RESISTANCE, level, Value.of(resistance)),
                self(MobEffects.REGENERATION, level, Value.of(regeneration)), when(hurt, self(MobEffects.HEAL, n, 1)));
    }

    /** Speed and strength, a level higher at low health. */
    private static List<Part> lowHealthBuff(int n) {
        Value level = Value.of(n, new Step(Check.healthBelow(LOW_HEALTH), n + 1));
        return List.of(self(MobEffects.MOVEMENT_SPEED, level, Value.of(100 * n)), self(MobEffects.DAMAGE_BOOST, level, Value.of(100 * n)));
    }

    /** Saturation and slowness last half as long as the health boost. */
    private static List<Part> nutrition(int n) {
        Value ticks = byWisdom(80, 120, 180);
        return List.of(self(MobEffects.HEALTH_BOOST, Value.of(n), ticks), self(MobEffects.SATURATION, Value.of(n), ticks.half()),
                self(MobEffects.MOVEMENT_SLOWDOWN, Value.of(1), ticks.half()));
    }

    private static Part self(Holder<MobEffect> effect, int level, int ticks) {
        return self(effect, Value.of(level), Value.of(ticks));
    }

    /** An effect on the user (levels from 1). */
    private static Part self(Holder<MobEffect> effect, Value level, Value ticks) {
        return new Part(use -> use.user.addEffect(instance(effect, level, ticks, use)), out -> out.add(effectLine(effect, level, ticks, 0)));
    }

    /** An effect on every living thing the user could target around it. */
    private static Part others(double inflate, double extraReach, Holder<MobEffect> effect, int level, int ticks) {
        Value levels = Value.of(level), duration = Value.of(ticks);
        return new Part(use -> {
            for (Entity target : TargetSelector.getTargettableEntitiesWithinAABB(use.level, use.user, use.user.getBoundingBox().inflate(inflate),
                    TargetSelector.getResolvedReach(use.user) + extraReach))
                if (target instanceof LivingEntity living)
                    living.addEffect(instance(effect, levels, duration, use));
        }, out -> out.add(effectLine(effect, levels, duration, inflate)));
    }

    private static MobEffectInstance instance(Holder<MobEffect> effect, Value level, Value ticks, Use use) {
        return new MobEffectInstance(effect, ticks.value(use), level.value(use) - 1);
    }

    private static Line effectLine(Holder<MobEffect> effect, Value level, Value ticks, double range) {
        Component label = text("effect", effectName(effect), roman(level.base()));
        List<Component> notes = new ArrayList<>();
        if (range > 0) {
            label = text("others", label);
            notes.add(text("range", number(range)));
        }
        level.describe(notes, SurvivalSkills::roman);
        ticks.describe(notes, SurvivalSkills::seconds);
        boolean instant = ticks.base() == 1 && effect.value().isInstantenous();
        return new Line(label, instant ? text("instant") : seconds(ticks.base()), List.copyOf(notes),
                range == 0 && (effect == MobEffects.MOVEMENT_SLOWDOWN || effect == MobEffects.HUNGER));
    }

    /** The part only if the check holds; its lines carry the check's text. */
    private static Part when(Check check, Part part) {
        return new Part(use -> {
            if (check.test().test(use))
                part.action().accept(use);
        }, out -> {
            int start = out.size();
            part.description().accept(out);
            for (int i = start; i < out.size(); i++)
                out.set(i, out.get(i).withNote(check.text()));
        });
    }

    /** The worn soul's mood one step better. */
    private static Part motivation() {
        return new Part(use -> UmaStatusUtils.addMotivation(UmapyoiAPI.getUmaSoul(use.user)),
                out -> out.add(new Line(text("motivation"), Component.empty(), List.of(), false)));
    }

    /** Removes the effect if the user has it. */
    private static Part cure(Holder<MobEffect> effect) {
        return new Part(use -> {
            if (use.user.hasEffect(effect))
                use.user.removeEffect(effect);
        }, out -> out.add(new Line(text("cure", effectName(effect)), Component.empty(), List.of(), false)));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("tooltip.umapyoi.skill_book.survival." + key, args);
    }

    private static Component effectName(Holder<MobEffect> effect) {
        return Component.translatable(effect.value().getDescriptionId());
    }

    private static Component roman(int level) {
        return Component.translatable("enchantment.level." + level);
    }

    private static Component seconds(int ticks) {
        return text("seconds", number(ticks / 20.0));
    }

    private static Component plusPercent(double bonus) {
        return text("plus_percent", number(bonus * 100));
    }

    private static String number(double n) {
        return BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();
    }
}
