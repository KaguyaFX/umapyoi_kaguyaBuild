package net.tracen.umapyoi.client.race;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.tracen.umapyoi.Umapyoi;
import net.tracen.umapyoi.race.RaceMeetingPayload;
import net.tracen.umapyoi.race.RaceSayPayload;
import net.tracen.umapyoi.race.RaceTalkPayload;

/**
 * The words before and during the race, from race_talk and race_commentary. A language without the file gets silence.
 */
@EventBusSubscriber(modid = Umapyoi.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class RaceWords {
    private static final Pattern MARK = Pattern.compile("\\{([^{}]+)}");
    private static String language;
    private static Map<String, Kind> kinds;
    private static Talk talk;
    private static CustomPacketPayload last;
    private static List<Piece> pieces = List.of();

    private record Kind(List<String> numbers, Map<String, Situation> say) {
    }

    private record Situation(List<String> lines) {
    }

    private record Talk(Map<String, Map<String, String>> terms, Map<String, JsonObject> cells) {
    }

    /** @param gate whose stall's chip goes before the text, or 0 */
    record Piece(int gate, Component text) {
        Piece(String text) {
            this(0, Component.literal(text));
        }
    }

    private RaceWords() {
    }

    @SubscribeEvent
    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> language = null);
    }

    private static <T> T read(String folder, TypeToken<T> type) {
        ResourceLocation file = ResourceLocation.fromNamespaceAndPath(Umapyoi.MODID, folder + "/" + language + ".json");
        try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(file)) {
            return new Gson().fromJson(reader, type);
        } catch (IOException | JsonParseException e) {
            return null;
        }
    }

    static List<Piece> words(CustomPacketPayload line, RaceMeetingPayload held) {
        String selected = Minecraft.getInstance().getLanguageManager().getSelected();
        if (!selected.equals(language)) {
            language = selected;
            last = null;
            kinds = read("race_commentary", new TypeToken<>() {});
            talk = read("race_talk", TypeToken.get(Talk.class));
        }
        if (line != last) {
            last = line;
            pieces = line instanceof RaceTalkPayload part ? sentence(part, held) : sentence((RaceSayPayload) line, held);
        }
        return pieces;
    }

    private static List<Piece> sentence(RaceTalkPayload line, RaceMeetingPayload held) {
        JsonObject cell = talk == null ? null : talk.cells().get(line.cell());
        JsonArray lines = cell == null ? null : cell.getAsJsonArray(line.kind());
        if (lines == null || line.index() >= lines.size())
            return List.of();
        JsonElement picked = lines.get(line.index());
        String sentence = picked.isJsonObject() ? picked.getAsJsonObject().get("t").getAsString() : picked.getAsString();
        List<Piece> result = new ArrayList<>();
        String speaker = line.kind().equals("add") ? "add" : "say";
        result.add(new Piece(talk.terms().get("speaker").get(speaker) + "  "));
        Matcher marks = MARK.matcher(sentence);
        int at = 0;
        while (marks.find()) {
            if (marks.start() > at)
                result.add(new Piece(sentence.substring(at, marks.start())));
            String mark = marks.group(1);
            if (mark.equals("name") || mark.equals("star")) {
                RaceMeetingPayload.Row row = held.row(line.gate());
                if (row == null)
                    return List.of();
                // The chip goes where the sentence itself gives the stall's number.
                result.add(new Piece(sentence.contains("{gate}") ? 0 : line.gate(), RaceArt.name(row)));
            } else if (mark.equals("gate")) {
                result.add(new Piece(line.gate(), Component.empty()));
            } else {
                Component value = line.slots().get(mark);
                if (value == null)
                    return List.of();
                Map<String, String> terms = talk.terms().get(mark);
                String word = terms == null ? null : terms.get(value.getString());
                result.add(word == null ? new Piece(0, value) : new Piece(word));
            }
            at = marks.end();
        }
        if (at < sentence.length())
            result.add(new Piece(sentence.substring(at)));
        return result;
    }

    private static List<Piece> sentence(RaceSayPayload line, RaceMeetingPayload held) {
        Kind kind = kinds == null ? null : kinds.get(line.kind());
        Situation situation = kind == null || kind.say() == null ? null : kind.say().get(line.how());
        if (situation == null || situation.lines() == null || situation.lines().isEmpty())
            return List.of();
        List<String> lines = situation.lines();
        String sentence = lines.get(line.pick() % lines.size());
        List<Piece> result = new ArrayList<>();
        List<Integer> gates = line.gates();
        Matcher marks = MARK.matcher(sentence);
        int at = 0;
        while (marks.find()) {
            if (marks.start() > at)
                result.add(new Piece(sentence.substring(at, marks.start())));
            String mark = marks.group(1);
            switch (mark) {
                case "a", "b", "c", "all" -> {
                    boolean all = mark.equals("all");
                    int first = all ? 0 : mark.charAt(0) - 'a';
                    int end = all ? gates.size() : first + 1;
                    if (end > gates.size())
                        return List.of();
                    for (int i = first; i < end; i++) {
                        if (i > first)
                            result.add(new Piece("、"));
                        int gate = gates.get(i);
                        RaceMeetingPayload.Row row = held.row(gate);
                        if (row == null)
                            return List.of();
                        result.add(new Piece(gate, RaceArt.name(row)));
                    }
                }
                case "n" -> result.add(new Piece(String.valueOf(gates.size())));
                default -> {
                    int index = kind.numbers() == null ? -1 : kind.numbers().indexOf(mark);
                    if (index < 0 || index >= line.numbers().size())
                        return List.of();
                    int number = line.numbers().get(index);
                    result.add(new Piece(switch (mark) {
                        case "margin" -> margin(number);
                        case "seconds" -> String.format(Locale.ROOT, "%.2f", number / 100.0);
                        case "speed" -> String.format(Locale.ROOT, "%.1f", number / 10.0);
                        default -> String.valueOf(number);
                    }));
                }
            }
            at = marks.end();
        }
        if (at < sentence.length())
            result.add(new Piece(sentence.substring(at)));
        return result;
    }

    /** In lengths, as on the result card. */
    private static String margin(int thousandths) {
        double lengths = RaceArt.lengths(thousandths / 1000.0);
        return RaceArt.counted(lengths) ? RaceArt.margin(lengths).getString() : String.valueOf(Math.round(lengths));
    }
}
