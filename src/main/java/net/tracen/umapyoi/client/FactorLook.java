package net.tracen.umapyoi.client;

import javax.annotation.Nullable;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.factors.UmaFactorStack;
import net.tracen.umapyoi.registry.skills.UmaSkill;

/** How a factor is shown on screens and cards. */
public final class FactorLook {
    private FactorLook() {}

    public static String level(int level) {
        return Component.translatable("enchantment.level." + level).getString();
    }

    /** Some factors put the level behind their name, some don't. */
    public static String name(UmaFactorStack stack) {
        String name = stack.getDescription().getString(), level = " " + level(stack.getLevel());
        return name.endsWith(level) ? name.substring(0, name.length() - level.length()) : name;
    }

    /** Its place in the textures: blue, red, green, gray. */
    public static int color(UmaFactorStack stack) {
        return switch (stack.getFactor().getFactorType()) {
            case STATUS -> 0;
            case EXTRASTATUS, APTITUDE -> 1;
            case UNIQUE -> 2;
            case OTHER -> 3;
        };
    }

    /** The skill a factor stands for, if it does. */
    @Nullable
    public static UmaSkill skill(UmaFactorStack stack) {
        ResourceLocation skill = ResourceLocation.tryParse(stack.getOrCreateTag().getString("skill"));
        return skill != null && UmaSkillRegistry.REGISTRY.containsKey(skill) ? UmaSkillRegistry.REGISTRY.get(skill) : null;
    }

    public static String cut(Font font, String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - font.width("...")) + "...";
    }
}
