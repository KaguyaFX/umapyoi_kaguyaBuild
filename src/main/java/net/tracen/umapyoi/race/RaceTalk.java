package net.tracen.umapyoi.race;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jetbrains.annotations.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.annotations.SerializedName;

import net.minecraft.util.RandomSource;

/** The two voices before the race. Only the chosen words' indices and the values they need go out. */
final class RaceTalk {
    /** Time to allow for a sentence until its words are chosen, in ticks. */
    private static final int NEWS = 100, REMARK = 92;

    record Line(String cell, String kind, int index, int gate, Map<String, Object> slots, int ticks) {
    }

    private record Script(Map<String, Map<String, String>> terms, Map<String, Cell> cells) {
    }

    private record Cell(@SerializedName("for") Map<String, List<Object>> want, List<Phrase> say, List<Phrase> add, List<Phrase> back) {
        int cost() {
            return (say == null || say.isEmpty() ? 0 : NEWS) + (add == null || add.isEmpty() ? 0 : REMARK);
        }

        int priority() {
            return want.containsKey("race") ? 3 : want.containsKey("tag") ? 2 : want.containsKey("venue") || want.containsKey("country") ? 1 : 0;
        }
    }

    private record Phrase(String t, String after, String since) {
        String ending() {
            String plain = t.replaceAll("[！？…]", "");
            return plain.substring(Math.max(0, plain.length() - 1));
        }
    }

    private static final Pattern MARK = Pattern.compile("\\{(\\w+)}");
    private static final Set<String> OPTIONAL_REMARK = Set.of("open", "ground", "straight", "slope", "corners", "field");
    private static final Script SCRIPT;
    static {
        Gson gson = new Gson();
        JsonDeserializer<Phrase> phrase = (json, type, context) -> json.isJsonObject() ? gson.fromJson(json, Phrase.class)
                : new Phrase(json.getAsString(), null, null);
        try (var reader = new InputStreamReader(RaceTalk.class.getResourceAsStream("/assets/umapyoi/race_talk/zh_cn.json"), StandardCharsets.UTF_8)) {
            SCRIPT = new GsonBuilder().registerTypeAdapter(Phrase.class, phrase).create().fromJson(reader, Script.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private final Map<String, Object> race;
    private final Supplier<List<Map<String, Object>>> runners;
    private final RandomSource random;
    private final Set<String> told = new HashSet<>(), said = new HashSet<>();
    private final List<String> topics = new ArrayList<>();
    private final List<Integer> gates = new ArrayList<>();
    private final Deque<Line> lines = new ArrayDeque<>();
    private String before = "", heard = "";
    private boolean started, closed, introduced;
    private int delay, end, slack;

    RaceTalk(Map<String, Object> race, Supplier<List<Map<String, Object>>> runners, RandomSource random) {
        this.race = race;
        this.runners = runners;
        this.random = random;
    }

    @Nullable
    Line tick(int left, int callAt, boolean betsClosed, boolean called, boolean loaded) {
        if (left < 5 * 20)
            return null;
        if (!started) {
            started = true;
            closed = betsClosed;
            delay = 5 * 20;
            int budget = Math.min(88 * 20, left - callAt - delay - 20);
            end = left - delay - budget;
            if (!called && budget > 0)
                plan(budget, runners.get());
        } else if (delay > 0) {
            delay--;
        }

        if (loaded && !told.contains("loaded")) {
            lines.clear();
            closed = betsClosed;
            tell("loaded", Map.of(), before);
            tell("last", Map.of(), "loaded");
        } else if (called && !told.contains("call") && !loaded) {
            boolean brief = !topics.isEmpty() || !gates.isEmpty() || !lines.isEmpty();
            topics.clear();
            gates.clear();
            lines.clear();
            closed = betsClosed;
            tell("call", Map.of(), before);
            focus(runners.get(), brief, left - lines.getFirst().ticks());
        } else if (delay > 0) {
            return null;
        } else if (betsClosed && !closed) {
            // After what is still to be said of the runner just named.
            closed = true;
            tell("bets", Map.of(), before);
        } else if (!called) {
            if (left <= end) {
                topics.clear();
                gates.clear();
                lines.clear();
                return null;
            }
            while (lines.isEmpty() && !topics.isEmpty()) {
                String key = topics.removeFirst();
                Map<String, Object> who = switch (part(key)) {
                    case "cup" -> star(runners.get());
                    case "field" -> favourite(runners.get());
                    default -> Map.of();
                };
                tell(key, who, before);
            }
            while (lines.isEmpty() && !gates.isEmpty())
                introduce(runners.get(), left - end);
        }
        Line line = lines.poll();
        if (line != null) {
            // A call can cut off a whole exchange. Only what was heard can be referred to later.
            before = line.cell;
            told.add(before);
            delay = line.ticks();
        }
        return line;
    }

    private static String part(String key) {
        int dot = key.indexOf('.');
        return dot < 0 ? key : key.substring(0, dot);
    }

    private static boolean holds(List<Object> want, Object value) {
        if (want.getFirst() instanceof Number low)
            return value instanceof Number n && n.doubleValue() >= low.doubleValue() && n.doubleValue() <= ((Number) want.get(1)).doubleValue();
        return value instanceof List<?> words ? !Collections.disjoint(words, want) : want.contains(value);
    }

    private List<String> cells(String part, Map<String, Object> facts) {
        List<String> matches = new ArrayList<>();
        SCRIPT.cells.forEach((key, cell) -> {
            if (!part(key).equals(part) || told.contains(key) && !key.equals("her.plain") && !part.equals("name"))
                return;
            for (var entry : cell.want.entrySet())
                if (!holds(entry.getValue(), facts.getOrDefault(entry.getKey(), race.get(entry.getKey()))))
                    return;
            matches.add(key);
        });
        return matches;
    }

    /** One of the most particular cells that fit, any of them if there are several. */
    @Nullable
    private String best(String part) {
        List<String> best = new ArrayList<>();
        int highest = 0;
        for (String key : cells(part, race)) {
            int priority = SCRIPT.cells.get(key).priority();
            if (priority > highest) {
                best.clear();
                highest = priority;
            }
            if (priority == highest)
                best.add(key);
        }
        return best.isEmpty() ? null : pick(best);
    }

    private <T> T pick(List<T> choices) {
        return choices.get(random.nextInt(choices.size()));
    }

    private static int number(Map<String, Object> runner, String key) {
        return ((Number) runner.getOrDefault(key, 0)).intValue();
    }

    private static Map<String, Object> favourite(List<Map<String, Object>> field) {
        return field.stream().filter(r -> number(r, "pop") == 1).findFirst().orElse(Map.of());
    }

    private static Map<String, Object> star(List<Map<String, Object>> field) {
        return field.stream().filter(r -> r.containsKey("crown")).findFirst()
                .orElseGet(() -> field.stream().filter(r -> number(r, "leader") == 1).findFirst().orElse(Map.of()));
    }

    private int need(Map<String, Object> runner) {
        List<String> hers = cells("her", runner);
        return NEWS + (hers.isEmpty() ? 0 : SCRIPT.cells.get(hers.getFirst()).cost());
    }

    /** Save only the gates. The order on the betting board may change before each introduction. */
    private void plan(int budget, List<Map<String, Object>> field) {
        var players = field.stream().filter(r -> number(r, "player") == 1)
                .sorted(Comparator.comparing((Map<String, Object> r) -> r.containsKey("crown")).thenComparingInt(r -> -number(r, "pop"))).toList();
        var others = field.stream().filter(r -> number(r, "player") == 0).sorted(Comparator.comparingInt(r -> number(r, "pop"))).toList();
        List<Map<String, Object>> line = new ArrayList<>();
        if (!players.isEmpty())
            others.stream().filter(r -> number(r, "pop") == 1).forEach(line::add);
        if (players.size() < 3)
            others.stream().filter(r -> number(r, "pop") > 3 && Math.abs(number(r, "gap")) >= 4)
                    .max(Comparator.comparingInt(r -> number(r, "gap"))).ifPresent(line::add);
        if (players.isEmpty())
            line.addAll(others.subList(0, Math.min(3, others.size())).reversed());
        else
            line.addAll(players.subList(Math.max(0, players.size() - 4), players.size()));

        boolean shortTalk = budget < 40 * 20;
        if (!shortTalk)
            topics.add(best("hello"));
        topics.add(best("open"));
        if (!shortTalk) {
            topics.add(best("cup"));
            topics.add("spec");
            topics.add(best("ground"));
        }
        topics.removeIf(Objects::isNull);
        slack = budget - (closed ? 0 : NEWS);
        for (String key : topics)
            slack -= SCRIPT.cells.get(key).cost();
        for (var runner : line)
            slack -= need(runner);
        while (slack < 0 && line.size() > (shortTalk ? 0 : 1)) {
            var drop = line.stream().filter(r -> number(r, "player") == 0 && number(r, "pop") > 1).findFirst().orElse(line.getFirst());
            slack += need(drop);
            line.remove(drop);
        }

        if (!shortTalk) {
            List<String> slopes = cells("slope", race);
            String lay;
            if (!slopes.isEmpty() && !slopes.getFirst().equals("slope.flat"))
                lay = slopes.getFirst();
            else {
                slopes.addAll(cells("corners", race));
                lay = slopes.isEmpty() ? null : pick(slopes);
            }
            List<String> fields = cells("field", race);
            String dist = best("dist"), straight = best("straight");
            String fieldNews = fields.isEmpty() ? null : pick(fields);
            // Spend spare time on the course first, but give the distance with the race details.
            Set<String> extra = new HashSet<>();
            for (String key : new String[] { lay, dist, straight, fieldNews })
                if (key != null && slack >= SCRIPT.cells.get(key).cost()) {
                    extra.add(key);
                    slack -= SCRIPT.cells.get(key).cost();
                }
            if (extra.contains(dist))
                topics.add(topics.indexOf("spec") + 1, dist);
            for (String key : new String[] { straight, lay, fieldNews })
                if (extra.contains(key))
                    topics.add(key);
        }
        int rivals = (int) line.stream().filter(r -> number(r, "player") == 0).count();
        for (var runner : others) {
            if (line.contains(runner))
                continue;
            int cost = need(runner);
            if (slack >= cost) {
                line.add(rivals++, runner);
                slack -= cost;
            }
        }
        for (var runner : line)
            gates.add(number(runner, "gate"));
    }

    private void introduce(List<Map<String, Object>> field, int time) {
        int gate = gates.removeFirst();
        var runner = field.stream().filter(r -> number(r, "gate") == gate).findFirst().orElse(null);
        if (runner == null)
            return;
        int rest = 0;
        for (var other : field)
            if (gates.contains(number(other, "gate")))
                rest += need(other);
        var facts = new HashMap<>(runner);
        facts.put("last", introduced && rest == 0 ? 1 : 0);
        if (!closed)
            rest += NEWS;
        String name = cells("name", facts).stream().max(Comparator.comparing(k -> SCRIPT.cells.get(k).want.containsKey("last"))).orElseThrow();
        tell(name, runner, before);
        introduced = true;

        // The first remark can answer the previous runner's, across the introduction.
        int count = 0;
        String previous = before;
        for (String key : cells("her", facts)) {
            if (count == 2 || count > 0 && (key.equals("her.hoped") || key.equals("her.plain")))
                break;
            int spare = time - lines.stream().mapToInt(Line::ticks).sum() - SCRIPT.cells.get(key).cost() - rest;
            if (count > 0 && spare < 0)
                continue;
            slack = spare;
            tell(key, runner, previous);
            previous = key;
            count++;
        }
    }

    private void focus(List<Map<String, Object>> field, boolean brief, int left) {
        var players = field.stream().filter(r -> number(r, "player") == 1).toList();
        var star = star(field);
        var facts = new HashMap<>(star);
        facts.put("players", players.size());
        List<String> choices = cells("focus", facts);
        List<String> must = choices.stream().filter(k -> k.contains("crown") || k.contains("cup")).toList();
        if (!must.isEmpty())
            choices = must;
        else if (brief && !players.isEmpty() && random.nextBoolean())
            choices = List.of("focus.player");
        if (choices.isEmpty())
            return;
        String key = pick(choices);
        var who = key.equals("focus.favourite") ? favourite(field) : star;
        if (who.isEmpty())
            who = key.equals("focus.player") ? pick(players) : favourite(field);
        slack = left - SCRIPT.cells.get(key).cost() - 14 * 20;
        tell(key, who, "call");
    }

    private void tell(String key, Map<String, Object> runner, String previous) {
        Cell cell = SCRIPT.cells.get(key);
        boolean spoke = say(key, "say", cell.say, runner, previous);
        if (spoke && OPTIONAL_REMARK.contains(part(key)) && random.nextInt(5) < 3)
            slack += 88;
        else if (say(key, "add", cell.add, runner, previous) && slack >= 90 && cell.back != null && random.nextInt(3) == 0
                && say(key, "back", cell.back, runner, previous))
            slack -= 84;
    }

    private boolean say(String key, String kind, List<Phrase> options, Map<String, Object> runner, String previous) {
        if (options == null)
            return false;
        List<Phrase> all = new ArrayList<>();
        for (Phrase p : options) {
            if (runner.isEmpty() && p.t.contains("{star}"))
                continue;
            if (said.contains(p.t) || p.after != null && !previous.startsWith(p.after)
                    || p.since != null && told.stream().noneMatch(k -> k.startsWith(p.since)))
                continue;
            all.add(p);
        }
        if (all.isEmpty())
            return false;
        List<Phrase> linked = all.stream().filter(p -> p.after != null || p.since != null).toList();
        if (!linked.isEmpty() && random.nextInt(3) != 0)
            all = linked;
        if (kind.equals("add")) {
            List<Phrase> other = all.stream().filter(p -> !p.ending().equals(heard)).toList();
            if (!other.isEmpty())
                all = other;
        }
        Phrase chosen = pick(all);
        if (kind.equals("add"))
            heard = chosen.ending();
        said.add(chosen.t);
        lines.add(line(key, kind, options.indexOf(chosen), chosen.t, runner));
        return true;
    }

    private Line line(String key, String kind, int index, String text, Map<String, Object> runner) {
        Map<String, Object> slots = new HashMap<>();
        Matcher marks = MARK.matcher(text);
        int gate = 0, length = text.length();
        while (marks.find()) {
            String mark = marks.group(1);
            if (mark.equals("name") || mark.equals("star")) {
                // The name is local to each listener. Count its placeholder for the speaking time.
                gate = number(runner, "gate");
                continue;
            }
            Object value = switch (mark) {
                case "now" -> closed ? "after" : "before";
                case "straight" -> Math.round(((Number) race.get(mark)).doubleValue() / 10) * 10;
                default -> runner.getOrDefault(mark, race.get(mark));
            };
            slots.put(mark, value);
            String raw = value.toString();
            length += SCRIPT.terms.getOrDefault(mark, Map.of()).getOrDefault(raw, raw).length() - marks.group().length();
        }
        int ticks = (int) Math.round(20 * Math.clamp(2.4 + length / 8.5, 3.4, 5.4));
        return new Line(key, kind, index, gate, slots, ticks);
    }
}
