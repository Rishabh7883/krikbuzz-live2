package live.krikbuzz.chat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;

/** Catches plain abuse without a network call, including "f.u.c.k", "sh1t" and "stuuupid idiot". */
final class WordFilter {
    /** Insults that are fine about a shot ("stupid shot") but not about a person ("you are stupid"). */
    private static final Pattern AT_A_PERSON = Pattern.compile(
            "\\b(you|u|ur|your|youre|he|she|they|tu|tum)\\b( \\w+){0,3} (idiot|stupid|moron|dumb|loser|trash|garbage|pathetic|ugly|disgusting|worthless|pagal|bewakoof|gadha|gadhe)\\b"
                    + "|\\b(idiot|stupid|moron|dumb|pathetic|worthless|ugly) (you|idiot|moron|fool|man|woman|boy|girl|people|loser)\\b"
                    + "|\\b(kill|hang|shoot|rape|stab|hurt) (you|u|yourself|urself|him|her|them|your family)\\b"
                    + "|\\b(go|please|just) die\\b|\\bkys\\b|\\bi hate you\\b");

    private final Set<String> blocked;

    WordFilter() {
        try (var in = new ClassPathResource("blocked-words.txt").getInputStream()) {
            blocked = new HashSet<>(new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#")).map(WordFilter::squeeze).toList());
        } catch (IOException e) {
            throw new IllegalStateException("blocked-words.txt is missing", e);
        }
    }

    boolean blocks(String text) {
        String plain = plain(text);
        if (AT_A_PERSON.matcher(plain).find()) return true;
        var words = List.of(plain.split(" "));
        if (words.stream().map(WordFilter::squeeze).anyMatch(blocked::contains)) return true;
        // "a f u c k" joins up as "afuck", so look inside; short words would match by accident.
        String spelled = squeeze(joinSpelledOut(words));
        return blocked.stream().anyMatch(b -> b.length() >= 4 && spelled.contains(b));
    }

    /** Lower case, look-alike characters mapped back to letters, everything else turned into single spaces. */
    private static String plain(String text) {
        String s = text.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "");
        // Only inside a word: "sh1t" is disguised, "151" is a score.
        s = Pattern.compile("(?<=\\p{L})[013457@$!](?=\\p{L})|(?<!\\S)[@$](?=\\p{L})|(?<=\\p{L})[@$]").matcher(s)
                .replaceAll(m -> switch (m.group().charAt(0)) {
                    case '0' -> "o";
                    case '1', '!' -> "i";
                    case '3' -> "e";
                    case '4', '@' -> "a";
                    case '5', '$' -> "s";
                    default -> "t";
                });
        return s.replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").strip();
    }

    /** "f u c k" becomes "fuck": only runs of single letters are joined. */
    private static String joinSpelledOut(List<String> words) {
        var joined = new StringBuilder();
        for (String w : words) if (w.length() == 1) joined.append(w);
        return joined.toString();
    }

    private static String squeeze(String word) {
        return word.replaceAll("(.)\\1+", "$1");
    }
}
