package net.tracen.umapyoi.client.tooltip;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.UmapyoiConfig;
import net.tracen.umapyoi.client.SkillTiers;
import net.tracen.umapyoi.client.race.RaceArt;
import net.tracen.umapyoi.item.SupportCardItem;
import net.tracen.umapyoi.item.SupportCardTooltip;
import net.tracen.umapyoi.registry.TrainingSupportRegistry;
import net.tracen.umapyoi.registry.UmaSkillRegistry;
import net.tracen.umapyoi.registry.skills.SkillRarity;
import net.tracen.umapyoi.registry.skills.UmaSkill;
import net.tracen.umapyoi.registry.training.SkillSupport;
import net.tracen.umapyoi.registry.training.StatusSupport;
import net.tracen.umapyoi.registry.training.SupportStack;
import net.tracen.umapyoi.registry.training.TrainingSupport;
import net.tracen.umapyoi.registry.training.card.SupportCard;
import net.tracen.umapyoi.registry.training.card.SupportEntry;
import net.tracen.umapyoi.utils.ClientUtils;
import net.tracen.umapyoi.utils.GachaRanking;
import net.tracen.umapyoi.utils.UmaSoulUtils;

/**
 * A support card shows its rarity, kind and durability, the five stats it trains, the skills it teaches, its other
 * effects and its supporters. Cards, effects and skills of an addon that isn't installed say so instead of failing.
 */
@EventBusSubscriber(modid = Umapyoi.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public class SupportCardTooltipClient implements ClientTooltipComponent {
    private static final int MIN_WIDTH = 170, MAX_TEXT_WIDTH = 210;
    private static final int BAR = 18, BAR_STEP = 19, TEXT_ROW = 13, LINE = 10;
    /** More supporters than this are cut short until Ctrl is held. */
    private static final int SHORT_LIST = 3;
    private static final int SECTION_RULE = 0xB04C3676, RULE = 0xA5362654;
    private static final int TEXT = 0xFFECF0F8, MUTED = 0xFF8E94AA, WARNING = 0xFFD89A9A;
    private static final int[] SSR_LINE = { 0xEB7EF4E8, 0xEB92C6FF, 0xEBCE98FF, 0xEBFF9EDE, 0xEBFFE08A };

    /** A skill the card teaches, null for one that isn't registered. */
    private record SkillRow(@Nullable UmaSkill skill, String label) {
    }

    private record TextRow(String text, int color) {
    }

    private final GachaRanking ranking;
    private final String rank;
    @Nullable
    private final SupportCard card;
    private final Component type;
    @Nullable
    private final Component durability;
    private final boolean unused;
    private final int[] stats = new int[5];
    private final List<SkillRow> skills = new ArrayList<>();
    private final List<TextRow> effects = new ArrayList<>();
    private final List<String> supporters;
    private final boolean showStats;
    private final int rankW, width, height;

    private static Component text(String key, Object... args) {
        return Component.translatable("tooltip.umapyoi.support_card." + key, args);
    }

    public SupportCardTooltipClient(ItemStack stack) {
        Font font = Minecraft.getInstance().font;
        ResourceLocation id = ((SupportCardItem) stack.getItem()).getSupportCardID(stack);
        card = ClientUtils.getClientSupportCardRegistry().get(id);
        ranking = card == null ? GachaRanking.getGachaRanking(stack) : card.getGachaRanking();
        rank = ranking == GachaRanking.EASTER_EGG ? "EX" : ranking.name();
        rankW = Math.max(22, font.width(rank) + 8);
        type = card == null ? Component.empty() : text("type." + card.getSupportType().name().toLowerCase(Locale.ROOT));
        unused = !stack.isDamaged();
        durability = stack.isDamageableItem() ? text("durability", stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage()) : null;

        if (card == null)
            effects.add(new TextRow(text("unregistered_card", id.toString()).getString(), WARNING));
        else
            card.getSupports().forEach(this::add);
        showStats = Arrays.stream(stats).anyMatch(stat -> stat > 0);

        int w = Math.max(MIN_WIDTH, Math.min(MAX_TEXT_WIDTH, font.width(stack.getHoverName())));
        w = Math.max(w, rankW + 20 + font.width(type) + 10 + (durability == null ? 0 : font.width(durability) + 4));
        for (SkillRow row : skills)
            w = Math.max(w, row.skill() != null ? 27 + font.width(row.label()) : Math.min(MAX_TEXT_WIDTH, 12 + font.width(row.label())));
        for (TextRow row : effects)
            w = Math.max(w, font.width(row.text()) + 4);

        List<ResourceLocation> names = card == null ? List.of() : card.getSupporters();
        boolean all = names.size() <= SHORT_LIST || Screen.hasControlDown() || !UmapyoiConfig.TOOLTIP_SWITCH.get();
        String listed = names.isEmpty() ? "" : supporters(names, all);
        if (names.size() <= SHORT_LIST || !all)
            w = Math.max(w, Math.min(MAX_TEXT_WIDTH, font.width(listed) + 2));
        width = w;
        supporters = wrap(font, listed, width - 2);

        height = 20 + (showStats ? 19 : 0) + (skills.isEmpty() ? 0 : skills.size() * BAR_STEP + 3)
                + (effects.isEmpty() ? 0 : effects.size() * TEXT_ROW + 1) + (supporters.isEmpty() ? 0 : supporters.size() * LINE + 1);
    }

    private void add(SupportEntry entry) {
        if (!TrainingSupportRegistry.REGISTRY.containsKey(entry.getFactor())) {
            effects.add(new TextRow(translated("support", entry.getFactor(), text("unknown_entry", entry.getFactor().toString())).getString(), WARNING));
            return;
        }
        TrainingSupport support = TrainingSupportRegistry.REGISTRY.get(entry.getFactor());
        if (support instanceof StatusSupport status)
            stats[status.getStatusType().getId()] += entry.getLevel();
        else if (support instanceof SkillSupport)
            addSkill(entry.getTag() == null ? "" : entry.getTag().getString("skill"));
        else
            effects.add(new TextRow(new SupportStack(support, entry.getLevel(), entry.getTag()).getDescription().getString(), TEXT));
    }

    private void addSkill(String name) {
        if (name.isBlank())
            return;
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id != null && UmaSkillRegistry.REGISTRY.containsKey(id)) {
            UmaSkill skill = UmaSkillRegistry.REGISTRY.get(id);
            skills.add(new SkillRow(skill, skill.getDescription().getString()));
        } else
            skills.add(new SkillRow(null, id == null ? name : translated("uma_skill", id, Component.literal(name)).getString()));
    }

    /** A removed addon's resource pack may still have the name. */
    private static Component translated(String kind, ResourceLocation id, Component otherwise) {
        String key = Util.makeDescriptionId(kind, id);
        return Language.getInstance().has(key) ? Component.translatable(key) : otherwise;
    }

    private static String supporters(List<ResourceLocation> names, boolean all) {
        List<String> shown = names.stream().limit(all ? names.size() : 2).map(name -> UmaSoulUtils.getTranslatedUmaName(name).getString()).toList();
        String joined = String.join(" · ", shown);
        return (all ? text("supporters", joined) : text("supporters_more", joined, names.size())).getString();
    }

    /** Breaks the list after a dot, so that no line begins with one and no name is cut. */
    private static List<String> wrap(Font font, String text, int width) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String part : text.split("(?<= · )")) {
            if (!line.isEmpty() && font.width(line + part.stripTrailing()) > width) {
                lines.add(line);
                line = "";
            }
            line += part;
        }
        if (!line.isEmpty())
            lines.add(line);
        return lines;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public int getWidth(Font font) {
        return width;
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics g) {
        header(font, x, y, g);
        int cy = y + 20;
        if (showStats) {
            stats(font, x, cy, g);
            cy += 19;
        }
        for (SkillRow row : skills) {
            skillBar(font, x, cy, g, row);
            cy += BAR_STEP;
        }
        if (!skills.isEmpty()) {
            g.fill(x, cy + 1, x + width, cy + 2, SECTION_RULE);
            cy += 3;
        }
        for (TextRow row : effects) {
            g.drawString(font, row.text(), x + 1, cy + 1, row.color(), false);
            g.fill(x, cy + 11, x + width, cy + 12, RULE);
            cy += TEXT_ROW;
        }
        if (!effects.isEmpty())
            cy++;
        for (String line : supporters) {
            g.drawString(font, line, x + 1, cy + 1, MUTED, false);
            cy += LINE;
        }
    }

    private void header(Font font, int x, int y, GuiGraphics g) {
        g.fill(x, y, x + width, y + 15, 0xEB221C34);
        rarityLine(g, x, y + 15);
        SkillTiers.phonePlate(g, plate(), x + 2, y + 1, rankW, 13);
        g.drawString(font, rank, x + 2 + (rankW - font.width(rank)) / 2, y + 4, 0xFF30262E, false);
        if (card != null) {
            g.blit(RaceArt.SNAP, x + rankW + 6, y + 1, 3 + card.getSupportType().ordinal() * 23, 219, 12, 12, 256, 256);
            g.drawString(font, type, x + rankW + 20, y + 4, 0xFFE8EEFA);
        }
        if (durability != null)
            g.drawString(font, durability, x + width - 3 - font.width(durability), y + 4, unused ? 0xFF9EF2A8 : 0xFFFFDA7A);
    }

    /** The skill plates' silver, gold, flowing and purple stand for R, SR, SSR and special cards. */
    private SkillRarity plate() {
        return switch (ranking) {
            case R -> SkillRarity.NORMAL;
            case SR -> SkillRarity.RARE;
            case SSR -> SkillRarity.UNIQUE;
            case EASTER_EGG -> SkillRarity.WEAKEN;
        };
    }

    private void rarityLine(GuiGraphics g, int x, int y) {
        if (ranking != GachaRanking.SSR) {
            g.fill(x, y, x + width, y + 1, ranking == GachaRanking.SR ? 0xE6F6C444 : ranking == GachaRanking.R ? 0xD2A8B4CA : 0xE0B68CFF);
            return;
        }
        for (int i = 0; i < width; i++) {
            float at = i * (SSR_LINE.length - 1F) / width;
            int from = (int) at;
            g.fill(x + i, y, x + i + 1, y + 1, FastColor.ARGB32.lerp(at - from, SSR_LINE[from], SSR_LINE[from + 1]));
        }
    }

    private void stats(Font font, int x, int cy, GuiGraphics g) {
        for (int i = 0; i < 5; i++) {
            int cx = x + i * (width / 5);
            if (i > 0)
                g.fill(cx - 1, cy + 2, cx, cy + 12, 0x88403458);
            g.blit(RaceArt.SNAP, cx + 2, cy + 1, 3 + i * 23, stats[i] > 0 ? 219 : 205, 12, 12, 256, 256);
            if (stats[i] > 0)
                g.drawString(font, "+" + stats[i], cx + 16, cy + 3, stats[i] >= 3 ? 0xFFFFE070 : 0xFFF0F6FF);
            else
                g.drawString(font, "-", cx + 18, cy + 3, 0xFF585C70, false);
        }
        g.fill(x, cy + 15, x + width, cy + 16, SECTION_RULE);
    }

    /** The skill on its rarity's plate; one that isn't registered has just its name, on a grey plate. */
    private void skillBar(Font font, int x, int cy, GuiGraphics g, SkillRow row) {
        if (row.skill() != null) {
            SkillTiers.plate(g, row.skill().getRarity(), x, cy, width, BAR, false);
            SkillTiers.icon(g, row.skill(), x + 2, cy + 1, 16, false);
            g.drawString(font, row.label(), x + 21, cy + 5, 0xFF342A32, false);
            return;
        }
        SkillTiers.plate(g, SkillRarity.NORMAL, x, cy, width, BAR, true);
        String label = row.label();
        if (font.width(label) > width - 12)
            label = font.plainSubstrByWidth(label, width - 12 - font.width("...")) + "...";
        g.drawString(font, label, x + 6, cy + 5, 0xFF28222C, false);
    }

    @SubscribeEvent
    public static void factories(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(SupportCardTooltip.class, card -> new SupportCardTooltipClient(card.stack()));
    }

    /** Hides the card's search text when the tooltip is drawn. */
    @EventBusSubscriber(modid = Umapyoi.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
    public static class TooltipEvents {
        @SubscribeEvent
        public static void gather(RenderTooltipEvent.GatherComponents event) {
            if (!(event.getItemStack().getItem() instanceof SupportCardItem item) || Minecraft.getInstance().level == null)
                return;
            List<Component> lines = item.searchLines(Minecraft.getInstance().level.registryAccess(), event.getItemStack());
            event.getTooltipElements().removeIf(element -> element.left().filter(lines::contains).isPresent());
        }
    }
}
