package net.tracen.umapyoi.registry.skills;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * The choices made once for a soul. The order of purchases breaks ties for the skill's type. They are saved on souls: the names of
 * the choices stay, and reading one only asks for its shape, so that a change of the rules never makes a soul unreadable.
 */
public record CustomSkill(String name, Moment moment, List<Limit> limits, List<Purchase> effects, Survival survival) {
    /** An unset soul uses Basic Pace's definitions. This value is never written to the soul. */
    public static final CustomSkill PLAIN = new CustomSkill("", Moment.MIDDLE, List.of(), List.of(), Survival.SPEED);

    public static final int NAME_LENGTH = 12;

    public enum Moment {
        ANY(0), OPENING(1), MIDDLE(1), FINAL(1), FINAL_STRAIGHT(2), FINAL_CORNER(2);

        public final int points;

        Moment(int points) {
            this.points = points;
        }

        public boolean finalLeg() {
            return this == FINAL || this == FINAL_STRAIGHT || this == FINAL_CORNER;
        }
    }

    public enum Kind {
        DISTANCE, PLACE, STAMINA, NEAR, PRICE
    }

    public enum Limit {
        SPRINT(Kind.DISTANCE), MILE(Kind.DISTANCE), MEDIUM(Kind.DISTANCE), LONG(Kind.DISTANCE),
        FRONT(Kind.PLACE), MIDDLE_PACK(Kind.PLACE), BACK(Kind.PLACE),
        STAMINA_HIGH(Kind.STAMINA), STAMINA_LOW(Kind.STAMINA), NEAR(Kind.NEAR),
        TIRING(Kind.PRICE), STUMBLE(Kind.PRICE);

        public final Kind kind;

        Limit(Kind kind) {
            this.kind = kind;
        }
    }

    public enum Effect {
        SPEED, RELEASE, REST, HINDER
    }

    public enum Survival {
        SPEED(MobEffects.MOVEMENT_SPEED, 400), HASTE(MobEffects.DIG_SPEED, 400),
        STRENGTH(MobEffects.DAMAGE_BOOST, 400), JUMP(MobEffects.JUMP, 400),
        RESISTANCE(MobEffects.DAMAGE_RESISTANCE, 400), REGENERATION(MobEffects.REGENERATION, 400),
        ABSORPTION(MobEffects.ABSORPTION, 400), INVISIBILITY(MobEffects.INVISIBILITY, 400),
        NIGHT_VISION(MobEffects.NIGHT_VISION, 1200), WATER_BREATHING(MobEffects.WATER_BREATHING, 1200),
        FIRE_RESISTANCE(MobEffects.FIRE_RESISTANCE, 1200), SLOW_FALLING(MobEffects.SLOW_FALLING, 1200);

        public final Holder<MobEffect> effect;
        public final int ticks;

        Survival(Holder<MobEffect> effect, int ticks) {
            this.effect = effect;
            this.ticks = ticks;
        }
    }

    public record Purchase(Effect effect, int points) {
    }

    private static final Codec<Purchase> PURCHASE = RecordCodecBuilder.create(instance -> instance.group(
            choices(Effect.values()).fieldOf("effect").forGetter(Purchase::effect),
            Codec.intRange(1, 4).fieldOf("points").forGetter(Purchase::points)
    ).apply(instance, Purchase::new));

    private static <T extends Enum<T>> Codec<T> choices(T[] values) {
        Map<String, T> names = new HashMap<>();
        for (T value : values)
            names.put(value.name(), value);
        return Codec.stringResolver(Enum::name, names::get);
    }

    public static final Codec<CustomSkill> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.string(1, 2 * NAME_LENGTH).fieldOf("name").forGetter(CustomSkill::name),
            choices(Moment.values()).fieldOf("moment").forGetter(CustomSkill::moment),
            choices(Limit.values()).listOf().fieldOf("limits").forGetter(CustomSkill::limits),
            PURCHASE.listOf(1, Effect.values().length).fieldOf("effects").forGetter(CustomSkill::effects),
            choices(Survival.values()).fieldOf("survival").forGetter(CustomSkill::survival)
    ).apply(instance, CustomSkill::new));

    public static final StreamCodec<ByteBuf, CustomSkill> STREAM = ByteBufCodecs.fromCodec(CODEC);

    public CustomSkill {
        name = ChatFormatting.stripFormatting(name).strip();
        limits = List.copyOf(limits);
        effects = List.copyOf(effects);
    }

    public int budget() {
        return 2 + Math.min(3, moment.points + limits.size());
    }

    public int spent() {
        return effects.stream().mapToInt(Purchase::points).sum();
    }

    /** Whether the rules allow it, asked when it is set. */
    public boolean valid() {
        if (name.isEmpty() || name.codePointCount(0, name.length()) > NAME_LENGTH || limits.size() > 2 || effects.isEmpty())
            return false;
        EnumSet<Kind> kinds = EnumSet.noneOf(Kind.class);
        for (Limit limit : limits)
            if (!kinds.add(limit.kind))
                return false;
        EnumSet<Effect> bought = EnumSet.noneOf(Effect.class);
        for (Purchase purchase : effects)
            if (purchase.points() < 1 || purchase.points() > 4 || !bought.add(purchase.effect()))
                return false;
        return spent() <= budget() && (!bought.contains(Effect.RELEASE) || moment.finalLeg());
    }

    public int actionPoints() {
        return this == PLAIN ? 400 : 100 + 100 * spent();
    }

    public SkillType type() {
        if (this == PLAIN)
            return SkillType.BUFF;
        Purchase best = effects.getFirst();
        for (Purchase purchase : effects)
            if (purchase.points() > best.points())
                best = purchase;
        return switch (best.effect()) {
            case SPEED, RELEASE -> SkillType.BUFF;
            case REST -> SkillType.HEAL;
            case HINDER -> SkillType.HINDER;
        };
    }

    public static CustomSkill of(ItemStack soul) {
        return soul.getOrDefault(DataComponentsTypeRegistry.CUSTOM_SKILL, PLAIN);
    }

    /** Only once; and only where she has no other skill of her own: hers as it came, or a Basic Pace, is what it is made from. */
    public static boolean canSet(ItemStack soul, Level level) {
        if (!UmaSoulUtils.hasSoulData(soul) || soul.has(DataComponentsTypeRegistry.CUSTOM_SKILL))
            return false;
        ResourceLocation own = UmaSoulUtils.ownSkill(soul, level);
        return own == null ? UmaSoulUtils.hasSkill(soul, UmaSkillRegistry.BASIC_PACE.getId()) : own.equals(UmaSkillRegistry.CUSTOM_SKILL.getId());
    }

    /** Once and for all. */
    public static boolean set(ItemStack soul, CustomSkill skill, Level level) {
        if (!canSet(soul, level) || !skill.valid())
            return false;
        ResourceLocation custom = UmaSkillRegistry.CUSTOM_SKILL.getId();
        if (!UmaSoulUtils.hasSkill(soul, custom))
            UmaSoulUtils.setSkill(soul, UmaSoulUtils.getSkills(soul).indexOf(UmaSkillRegistry.BASIC_PACE.getId()), custom);
        soul.set(DataComponentsTypeRegistry.CUSTOM_SKILL, skill);
        return true;
    }
}
