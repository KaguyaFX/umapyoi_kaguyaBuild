package net.tracen.umapyoi.client.tooltip;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.item.ItemRegistry;
import net.tracen.umapyoi.item.RaceTicketCard;
import net.tracen.umapyoi.item.UmaRaceTicketItem;
import net.tracen.umapyoi.item.data.DataComponentsTypeRegistry;
import net.tracen.umapyoi.race.CourseLibrary;
import net.tracen.umapyoi.race.CustomRace;
import net.tracen.umapyoi.race.RaceLoop;
import net.tracen.umapyoi.registry.races.Race;
import net.tracen.umapyoi.registry.races.field.RaceField;
import net.tracen.umapyoi.registry.races.field.RaceFieldRegistry;
import net.tracen.umapyoi.utils.ClientUtils;
import net.tracen.umapyoi.utils.Distance;

/**
 * The race ticket's card (feat/info-cards), drawn from the user's design pack B3-1
 * ({@code career_ui/race_ticket_card/design_pack/SPEC.md}, art in {@code textures/gui/race_ticket_card.png}).
 * <ul>
 * <li>Dark header: grade badge, year and time, flag, and a line in the grade's colour under it.</li>
 * <li>Middle: on the left stub the surface and the distance pill (its colour is the distance class), on the right
 * which way round, the racecourse and the distance class (sprint, mile...).</li>
 * <li>A torn-off lower part, only when there is something for it: a custom race's settings in one row, then the
 * tags as stamps.</li>
 * </ul>
 * No text is drawn into the art; everything written comes from the language files. Plus the small flag in the corner
 * of every race ticket icon.
 */
@EventBusSubscriber(modid = Umapyoi.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public class RaceTicketCardClient implements ClientTooltipComponent {
    public static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, "textures/gui/race_ticket_card.png");
    /** Flags in the art's flag rows, by index. */
    public static final int JP = 0, TRACEN = 1, FR = 2, GB = 3, US = 4, HK = 5, AE = 6, AU = 7;
    private static final Map<String, Integer> FLAGS = Map.of(
            "jp", JP, "tracen", TRACEN, "fr", FR, "gb", GB, "us", US, "hk", HK, "ae", AE, "au", AU);
    private static final Set<String> WARNED_FLAGS = new HashSet<>();

    private static final int MIN_WIDTH = 154, CUSTOM_WIDTH = 158, ONE_ROW_TAGS = 178;
    /** The distance class written after the racecourse, a dark shade of its pill: sprint, mile, medium, long. */
    private static final int[] CLASS_TEXT = { 0xFF0F578A, 0xFF317425, 0xFF886711, 0xFF894710 };
    private static final int HEADER_TEXT = 0xFFEEF2F8, DISTANCE_TEXT = 0xFF2E200A, ADAPTIVE_TEXT = 0xFF2C1644,
            FIELD_TEXT = 0xFF264C12, RUNNERS_TEXT = 0xFF2A302A, AI_TEXT = 0xFF606A5E, LEVEL_TEXT = 0xFFB25C0C,
            TAG_TEXT = 0xFF2A5C1A;
    /** Where the card was last drawn, in GUI pixels, for the screenshot check. */
    public static int lastX, lastY, lastW, lastH;

    private record Tag(Component text, int w) {}

    private final UmaRaceTicketItem.Pieces p;
    private final Component distance;
    /** "Long" and so on after the racecourse; null for an adaptive race, whose pill already says so. */
    private final Component distanceClass;
    private final Boolean leftHanded;
    /** Which of its venue's loops the race runs on (or any, at random); null where there's one. */
    @javax.annotation.Nullable
    private final RaceLoop.Shown loop;
    /** Whether the venue has three of them (Longchamp's turf), which have marks of their own. */
    private final boolean threeLoops;
    private final int grade, flag, pillW, stubW, turnW, loopW, width, height, lower;
    private final List<List<Tag>> tagRows = new ArrayList<>();

    public RaceTicketCardClient(ItemStack stack) {
        this.p = UmaRaceTicketItem.pieces(stack);
        Font font = Minecraft.getInstance().font;
        this.grade = p.race().ranking.ordinal();
        this.flag = flag(p.race(), p.fieldId());
        this.distance = p.distanceKind() == Distance.ADAPTIVE ? Component.translatable("tooltip.umapyoi.race.distance.adaptive")
                : Component.literal(p.meters() + "m");
        // As wide as the ink plus an even margin, so the text sits in the middle to the pixel.
        int ink = ink(font, distance), pill = Math.max(35, ink + 8);
        this.pillW = (pill - ink) % 2 == 0 ? pill : pill + 1;
        this.stubW = 22 + pillW;
        this.leftHanded = leftHanded(p.fieldId());
        this.turnW = leftHanded != null ? 11 : 0;
        this.loop = loop(p);
        this.threeLoops = loop != null && CourseLibrary.venue(p.fieldId(), CourseLibrary.METERS_PER_BLOCK).loops(p.surfaceKind()).size() > 2;
        // the loop's mark (D3, 9 x 9) 2 after the turn arrow, 4 before the racecourse
        this.loopW = loop == null ? 0 : leftHanded != null ? 11 : 13;
        this.distanceClass = p.distanceKind() == Distance.ADAPTIVE ? null
                : Component.translatable("gui.umapyoi.custom_race.category." + p.distanceKind().name().toLowerCase(Locale.ROOT));

        int w = Math.max(MIN_WIDTH, font.width(p.period()) + 61);
        w = Math.max(w, stubW + 7 + turnW + loopW + font.width(p.field()) + 8
                + (distanceClass == null ? 0 : ink(font, distanceClass) + 7));
        if (p.settings() != null)
            w = Math.max(w, CUSTOM_WIDTH);
        if (!p.tags().isEmpty()) {
            int oneRow = 10 + 3 * (p.tags().size() - 1);
            for (Component tag : p.tags())
                oneRow += ink(font, tag) + 10;
            if (oneRow <= ONE_ROW_TAGS)
                w = Math.max(w, oneRow);
        }
        this.width = w;

        List<Tag> row = new ArrayList<>();
        int used = 0;
        for (Component tag : p.tags()) {
            int chip = Math.min(width - 10, ink(font, tag) + 10);
            if (!row.isEmpty() && used + 3 + chip > width - 10) {
                tagRows.add(row);
                row = new ArrayList<>();
                used = 0;
            }
            used += (row.isEmpty() ? 0 : 3) + chip;
            row.add(new Tag(tag, chip));
        }
        if (!row.isEmpty())
            tagRows.add(row);
        int n = tagRows.size();
        this.lower = p.settings() != null ? 20 + 13 * n : n > 0 ? 13 * n + 5 : 0;
        this.height = 37 + lower;
    }

    /**
     * Which loop a race on a venue with two of its surface runs on, as the race will decide it: the ticket's choice or
     * the race's tag, else the only loop with an official start that far, either where both have one, else the outer.
     */
    @javax.annotation.Nullable
    private static RaceLoop.Shown loop(UmaRaceTicketItem.Pieces p) {
        if (p.distanceKind() == Distance.ADAPTIVE || p.surfaceKind() == net.tracen.umapyoi.utils.Surface.ADAPTIVE)
            return null;
        CourseLibrary.Venue venue = CourseLibrary.venue(p.fieldId(), CourseLibrary.METERS_PER_BLOCK);
        if (venue == null)
            return null;
        RaceLoop wanted = null;
        if (p.settings() != null)
            wanted = RaceLoop.of(p.settings().loop());
        else if (Minecraft.getInstance().level != null)
            wanted = RaceLoop.of(Minecraft.getInstance().level, p.race());
        return venue.shown(p.surfaceKind(), p.meters(), wanted);
    }

    /** How wide the text's ink is: {@link Font#width} counts the gap after the last letter too. */
    private static int ink(Font font, Component text) {
        return Math.max(0, font.width(text) - 1);
    }

    /** The flag shared by the ticket card and its icon. */
    public static int flag(Race race, ResourceLocation field) {
        String country = field.equals(RaceFieldRegistry.CONST_ADAPTIVE) ? "tracen"
                : ClientUtils.getRaceFieldRegistry().getOptional(field).map(RaceField::country).orElse(RaceField.DEFAULT_COUNTRY);
        String code = race.custom() ? country : race.rules().flag().orElse(country);
        if (!FLAGS.containsKey(code) && WARNED_FLAGS.add(code))
            Umapyoi.getLogger().warn("Unknown ticket flag '{}' for race {}, using the racecourse flag", code, race.id());
        return FLAGS.getOrDefault(code, FLAGS.getOrDefault(country, JP));
    }

    /** @return null where the racecourse isn't known here or has no fixed way round */
    private static Boolean leftHanded(ResourceLocation field) {
        var level = Minecraft.getInstance().level;
        if (level == null)
            return null;
        return level.registryAccess().lookup(RaceField.REGISTRY_KEY)
                .flatMap(lookup -> lookup.get(ResourceKey.create(RaceField.REGISTRY_KEY, field)))
                .map(holder -> holder.value().leftHanded()).orElse(null);
    }

    @Override
    public int getHeight() {
        return height + 2;
    }

    @Override
    public int getWidth(Font font) {
        return width;
    }

    /** A {@code tw}-wide piece of the art repeated across {@code w}, the last copy cut short. */
    private static void tile(GuiGraphics g, int x, int y, int u, int v, int tw, int th, int w) {
        for (int dx = 0; dx < w; dx += tw)
            g.blit(TEX, x + dx, y, u, v, Math.min(tw, w - dx), th);
    }

    /** A piece {@code tw} wide stretched to {@code w}: both ends as they are, the middle repeated. */
    private static void slice3(GuiGraphics g, int x, int y, int w, int u, int v, int tw, int th, int cap) {
        g.blit(TEX, x, y, u, v, cap, th);
        tile(g, x + cap, y, u + cap, v, tw - 2 * cap, th, w - 2 * cap);
        g.blit(TEX, x + w - cap, y, u + tw - cap, v, cap, th);
    }

    /** A square piece stretched to {@code w} by {@code h}: corners as they are, edges and middle repeated. */
    private static void slice9(GuiGraphics g, int x, int y, int w, int h, int u, int v, int size, int corner) {
        slice3(g, x, y, w, u, v, size, corner, corner);
        int middle = size - 2 * corner;
        for (int dy = corner; dy < h - corner; dy += middle)
            slice3(g, x, y + dy, w, u, v + corner, size, Math.min(middle, h - corner - dy), corner);
        slice3(g, x, y + h - corner, w, u, v + size - corner, size, corner, corner);
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics g) {
        lastX = x;
        lastY = y;
        lastW = width;
        lastH = height;

        // header: dark band, grade line under it, badge, year and time, flag
        g.blit(TEX, x, y, 0, 0, 4, 19);
        tile(g, x + 4, y, 6, 0, 16, 19, width - 8);
        g.blit(TEX, x + width - 4, y, 24, 0, 4, 19);
        tile(g, x + 1, y + 18, 36 + grade * 18, 0, 16, 1, width - 2);
        g.blit(TEX, x + 5, y + 4, grade * 24, 72, 23, 11);
        // Text sits by its capital height (7 rows), lined up with the middle of the 11-high pictures next to it;
        // Chinese and Japanese glyphs, a row taller, hang one row lower.
        g.drawString(font, p.period(), x + 33, y + 6, HEADER_TEXT, false);
        g.blit(TEX, x + width - 22, y + 4, flag * 20, 152, 17, 11);

        // middle: closed at the bottom, or with the perforation to the lower part
        int v = lower == 0 ? 24 : 48, stub = lower == 0 ? 16 : 18, tear = lower == 0 ? 24 : 26;
        int main = lower == 0 ? 31 : 33, end = lower == 0 ? 49 : 53;
        g.blit(TEX, x, y + 19, 0, v, 4, 18);
        tile(g, x + 4, y + 19, 6, v, stub, 18, stubW - 6);
        g.blit(TEX, x + stubW - 2, y + 19, tear, v, 5, 18);
        tile(g, x + stubW + 3, y + 19, main, v, stub, 18, width - stubW - 7);
        g.blit(TEX, x + width - 4, y + 19, end, v, 4, 18);
        if (lower > 0)
            slice9(g, x, y + 37, width, lower, 68, 24, 24, 4);

        g.blit(TEX, x + 4, y + 22, p.surfaceKind().ordinal() * 16, 108, 13, 11);
        slice3(g, x + 19, y + 22, pillW, p.distanceKind().ordinal() * 26, 88, 24, 11, 3);
        g.drawString(font, distance, x + 19 + (pillW - ink(font, distance)) / 2, y + 24,
                p.distanceKind() == Distance.ADAPTIVE ? ADAPTIVE_TEXT : DISTANCE_TEXT, false);
        int rx = x + stubW + 7;
        if (leftHanded != null)
            g.blit(TEX, rx, y + 24, leftHanded ? 72 : 82, 108, 7, 7);
        int mark = rx + (leftHanded != null ? 9 : 0);
        if (loop != null) { // a line for each loop, the arrow on the one the race takes: inner, outer, either; small, large, any, middle; straight
            int picture = loop.ordinal() + (threeLoops || loop == RaceLoop.Shown.STRAIGHT ? 3 : 0);
            g.blit(TEX, mark, y + 23, 104 + picture * 12, 108, 9, 9);
        }
        g.drawString(font, p.field(), rx + turnW + loopW, y + 24, FIELD_TEXT, false);
        if (distanceClass != null)
            g.drawString(font, distanceClass, x + width - 7 - ink(font, distanceClass), y + 24,
                    CLASS_TEXT[p.distanceKind().ordinal()], false);

        // lower part: a custom race's settings, then the tags
        int cy = y + 40;
        CustomRace c = p.settings();
        if (c != null) {
            slice3(g, x + 5, cy, width - 10, 166, 88, 24, 13, 3);
            g.blit(TEX, x + 9, cy + 1, c.trial() ? 14 : 0, 128, 11, 11);
            g.blit(TEX, x + 36, cy + 2, 28, 128, 9, 9);
            g.drawString(font, Integer.toString(c.runners()), x + 48, cy + 3, RUNNERS_TEXT, false);
            g.drawString(font, "AI", x + 75, cy + 3, AI_TEXT, false);
            String level = ChatFormatting.stripFormatting(Component.translatable("umastatus.level." + c.level()).getString());
            g.drawString(font, level, x + 90, cy + 3, LEVEL_TEXT, false);
            g.blit(TEX, x + width - 38, cy + 2, 44 + Math.max(0, Math.min(5, c.mood())) * 10, 128, 9, 9);
            g.blit(TEX, x + width - 21, cy + 1, 112 + Math.max(0, Math.min(3, c.weather())) * 12, 128, 11, 11);
            cy += 15;
        }
        for (List<Tag> row : tagRows) {
            int tx = x + 5;
            for (Tag tag : row) {
                slice3(g, tx, cy, tag.w(), 136, 88, 24, 11, 3);
                g.drawString(font, tag.text(), tx + (tag.w() - ink(font, tag.text())) / 2, cy + 2, TAG_TEXT, false);
                tx += tag.w() + 3;
            }
            cy += 13;
        }
    }

    @SubscribeEvent
    public static void factories(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(RaceTicketCard.class, card -> new RaceTicketCardClient(card.stack()));
    }

    @SubscribeEvent
    public static void decorations(RegisterItemDecorationsEvent event) {
        event.register(ItemRegistry.UMA_RACE_TICKET.get(), (g, font, stack, x, y) -> {
            Race race = RaceTicketCard.enabled ? UmaRaceTicketItem.getRace(stack) : null;
            if (race == null)
                return false;
            CustomRace custom = race.custom() ? stack.get(DataComponentsTypeRegistry.CUSTOM_RACE) : null;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.blit(TEX, x, y, flag(race, custom != null ? custom.field() : race.field) * 20, 172, 7, 5);
            g.pose().popPose();
            return false;
        });
    }
}
