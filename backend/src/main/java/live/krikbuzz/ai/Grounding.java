package live.krikbuzz.ai;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import live.krikbuzz.match.FactSheet.Fact;

/**
 * The check between the LLM and the fan. A sentence passes only if it cites real facts, and every number and
 * every player in it appears in the facts it cites. Citing matters: "43" being somewhere in the match is not
 * enough, it has to be in the fact about this batter.
 */
final class Grounding {
    private static final Pattern NUMBER = Pattern.compile("(?<![A-Za-z\\d.])\\d+(?:\\.\\d+)?");
    private static final Map<String, String> WORDS = Map.ofEntries(
            Map.entry("zero", "0"), Map.entry("two", "2"), Map.entry("three", "3"), Map.entry("four", "4"),
            Map.entry("five", "5"), Map.entry("six", "6"), Map.entry("seven", "7"), Map.entry("eight", "8"),
            Map.entry("nine", "9"), Map.entry("ten", "10"), Map.entry("eleven", "11"), Map.entry("twelve", "12"),
            Map.entry("thirteen", "13"), Map.entry("fourteen", "14"), Map.entry("fifteen", "15"), Map.entry("sixteen", "16"),
            Map.entry("seventeen", "17"), Map.entry("eighteen", "18"), Map.entry("nineteen", "19"), Map.entry("twenty", "20"),
            Map.entry("thirty", "30"), Map.entry("forty", "40"), Map.entry("fifty", "50"), Map.entry("hundred", "100"),
            Map.entry("century", "100"), Map.entry("twice", "2"), Map.entry("double", "2"), Map.entry("half", "50"));

    private Grounding() {}

    static List<Fact> cited(Collection<String> ids, List<Fact> facts) {
        return facts.stream().filter(f -> ids.contains(f.id())).toList();
    }

    static boolean holds(String sentence, Collection<String> citedIds, List<Fact> facts, Collection<String> playerNames) {
        var cited = cited(new HashSet<>(citedIds), facts);
        if (cited.isEmpty() || sentence.isBlank()) return false;
        String evidence = String.join(" ", cited.stream().map(Fact::text).toList());

        if (!numbers(evidence).containsAll(numbers(sentence))) return false;

        var said = words(sentence);
        var shown = words(evidence);
        for (String player : playerNames) {
            for (String part : words(player)) {
                if (said.contains(part) && !shown.contains(part)) return false;
            }
        }
        return true;
    }

    private static Set<String> numbers(String text) {
        var found = new HashSet<String>();
        NUMBER.matcher(text).results().forEach(m -> found.add(m.group()));
        for (String word : words(text)) {
            if (WORDS.containsKey(word)) found.add(WORDS.get(word));
        }
        return found;
    }

    private static Set<String> words(String text) {
        return new HashSet<>(List.of(text.toLowerCase(Locale.ROOT).split("[^\\p{L}]+")));
    }
}
