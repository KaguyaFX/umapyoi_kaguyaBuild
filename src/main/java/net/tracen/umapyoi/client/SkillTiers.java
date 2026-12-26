package net.tracen.umapyoi.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.SkillRarity;
import net.tracen.umapyoi.registry.skills.SkillType;
import net.tracen.umapyoi.registry.skills.UmaSkill;

/**
 * A skill's frame by its rarity: the plate, the icon with its border, the fire while it runs, and the smaller
 * plate on the phone. A unique skill's plate has light flowing through it, in step with its fire.
 */
public final class SkillTiers {
    /** Plates above icons, with the unique plate's flowing light on the right. */
    public static final ResourceLocation SHEET = texture("skill_tiers");
    public static final int SHEET_SIZE = 512;
    /** The fire alone, 12 frames of 112 x 36; the plate sits at (8, 12) in each. Gold for plain and upper skills. */
    private static final ResourceLocation[] FIRE = { texture("skill_flame_gold"), texture("skill_flame_gold"), texture("skill_flame_pink"),
            texture("skill_flame_rainbow"), texture("skill_flame_purple") };
    private static final int FIRE_FRAMES = 12, FIRE_W = 112, FIRE_H = 36;
    private static final int FLOW_FRAMES = 12;
    /** 128 x 192: plates of 61 x 11 at (0, rarity * 11); the unique plate's light, 16 frames at (64, frame * 11). */
    private static final ResourceLocation PHONE = texture("phone_skill_tiers");
    private static final int PHONE_FLOW_FRAMES = 16;

    private SkillTiers() {
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/" + name + ".png");
    }

    /** Light and fire move on a frame every tenth of a second, together. */
    private static int frame(int frames) {
        return (int) (Util.getMillis() / 100 % frames);
    }

    public static int plateU(SkillRarity rarity, boolean dim) {
        return rarity == SkillRarity.UNIQUE && !dim ? 160 : 0;
    }

    public static int plateV(SkillRarity rarity, boolean dim) {
        if (rarity == SkillRarity.UNIQUE && !dim)
            return frame(FLOW_FRAMES) * 20;
        return (rarity.ordinal() + (dim ? 5 : 0)) * 20;
    }

    /** By what the skill does; its rarity's row has the frames (and for a unique skill, its own icons). */
    public static int iconU(UmaSkill skill, boolean dim) {
        return iconU(skill.getType(), dim);
    }

    public static int iconU(SkillType type, boolean dim) {
        int column = switch (type) {
            case BUFF -> 0;
            case HINDER -> 1;
            case HEAL -> 2;
            case PASSIVE -> 3;
            case WEAKEN -> 4;
        };
        return (column + (dim ? 5 : 0)) * 16;
    }

    public static int iconV(UmaSkill skill) {
        return 200 + skill.getRarity().ordinal() * 16;
    }

    /** Fit even twelve wide characters between the icon and the right edge of a standard plate. */
    public static void placeName(PoseStack pose, Font font, UmaSkill skill, Component name, int x, int y) {
        pose.translate(x, y, 0);
        if (skill == UmaSkillRegistry.CUSTOM_SKILL.get())
            pose.scale(70F / Math.max(70, font.width(name)), 1, 1);
    }

    /** The 96 x 20 plate. */
    public static void plate(GuiGraphics graphics, SkillRarity rarity, int x, int y, boolean dim) {
        graphics.blit(SHEET, x, y, plateU(rarity, dim), plateV(rarity, dim), 96, 20, SHEET_SIZE, SHEET_SIZE);
    }

    /** The plate stretched to {@code width}: its ends as they are, the middle drawn wider. */
    public static void plate(GuiGraphics g, SkillRarity rarity, int x, int y, int width) {
        plate(g, rarity, x, y, width, 20, false);
    }

    /** The plate at any size, its edges as they are. */
    public static void plate(GuiGraphics g, SkillRarity rarity, int x, int y, int width, int height, boolean dim) {
        stretch(g, SHEET, SHEET_SIZE, SHEET_SIZE, x, y, width, height, plateU(rarity, dim), plateV(rarity, dim), 96, 20, 6, 3);
    }

    /** Draws a piece of a sheet at another size: {@code side} pixels left and right and {@code cap} above and below stay as they are. */
    public static void stretch(GuiGraphics g, ResourceLocation sheet, int sheetW, int sheetH, int x, int y, int width, int height, int u, int v,
            int w, int h, int side, int cap) {
        int[] rows = { 0, cap, height - cap, height }, fromRows = { 0, cap, h - cap, h };
        for (int i = 0; i < 3; i++) {
            int top = y + rows[i], tall = rows[i + 1] - rows[i], from = v + fromRows[i], fromTall = fromRows[i + 1] - fromRows[i];
            g.blit(sheet, x, top, side, tall, u, from, side, fromTall, sheetW, sheetH);
            g.blit(sheet, x + side, top, width - 2 * side, tall, u + side, from, w - 2 * side, fromTall, sheetW, sheetH);
            g.blit(sheet, x + width - side, top, side, tall, u + w - side, from, side, fromTall, sheetW, sheetH);
        }
    }

    /** The icon, drawn {@code size} pixels square. */
    public static void icon(GuiGraphics graphics, UmaSkill skill, int x, int y, int size, boolean dim) {
        icon(graphics, skill, skill.getType(), x, y, size, dim);
    }

    public static void icon(GuiGraphics graphics, UmaSkill skill, SkillType type, int x, int y, int size, boolean dim) {
        graphics.blit(SHEET, x, y, size, size, iconU(type, dim), iconV(skill), 16, 16, SHEET_SIZE, SHEET_SIZE);
    }

    /** The fire round a plate at (x, y), dying down with {@code strength} (1 = full). */
    public static void fire(GuiGraphics graphics, SkillRarity rarity, int x, int y, float strength) {
        RenderSystem.enableBlend();
        graphics.setColor(1F, 1F, 1F, strength);
        graphics.blit(FIRE[rarity.ordinal()], x - 8, y - 12, 0, frame(FIRE_FRAMES) * FIRE_H, FIRE_W, FIRE_H, FIRE_W, FIRE_H * FIRE_FRAMES);
        graphics.setColor(1F, 1F, 1F, 1F);
    }

    /** The phone's 61 x 11 plate. */
    public static void phonePlate(GuiGraphics graphics, SkillRarity rarity, int x, int y) {
        phonePlate(graphics, rarity, x, y, 61, 11);
    }

    /** The phone's plate at any size, its edges as they are. */
    public static void phonePlate(GuiGraphics graphics, SkillRarity rarity, int x, int y, int width, int height) {
        boolean flowing = rarity == SkillRarity.UNIQUE;
        stretch(graphics, PHONE, 128, 192, x, y, width, height, flowing ? 64 : 0, flowing ? frame(PHONE_FLOW_FRAMES) * 11 : rarity.ordinal() * 11,
                61, 11, 4, 2);
    }
}
