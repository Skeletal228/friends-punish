import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Небольшой smoke-тест шаблонов системной смерти и формата индивидуальных триггеров. */
public final class Round2FeaturesSmoke {
    private static final String NICK_CHARS = "A-Za-z0-9_А-Яа-яЁёІіЇїЄєҐґ";
    private static final String TDC = "~∼～˜⁓〜﹏";
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern SELF_DEATH = Pattern.compile(
            "^\\s*(?:Игрок\\s+)?([" + TDC + "]{0,8}\\s*[" + NICK_CHARS + "]{3,16})\\s+покончил(?:а)?\\s+жизнь\\s+самоубийством(?:\\b|[.!])?",
            FLAGS);

    public static void main(String[] args) {
        testSelfDeath("Singur покончил жизнь самоубийством", "Singur");
        testSelfDeath("[15:20:05] Singur покончил жизнь самоубийством.", "Singur");
        testSelfDeath("Игрок Singur покончил жизнь самоубийством", "Singur");
        testSelfDeath("~~Singur покончил жизнь самоубийством", "Singur");
        testSelfDeath("~Singur покончил жизнь самоубийством", "Singur");
        testSelfDeath("˜˜SaShA30032013 покончил жизнь самоубийством", "SaShA30032013");

        List<String> words = List.of("warning", "bad phrase", "warn");
        StringBuilder regex = new StringBuilder("(?<![\\p{L}\\p{N}_])(?:");
        for (int i = 0; i < words.size(); i++) {
            if (i > 0) regex.append('|');
            regex.append('(').append(Pattern.quote(words.get(i))).append(')');
        }
        regex.append(")(?![\\p{L}\\p{N}_])");
        Matcher matcher = Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                .matcher("Please WARNING this bad phrase and warn!");
        int found = 0;
        while (matcher.find()) {
            int entry = -1;
            for (int group = 1; group <= words.size(); group++) {
                if (matcher.group(group) != null) { entry = group - 1; break; }
            }
            if (entry < 0) throw new AssertionError("Trigger group was not mapped");
            System.out.println("PASS trigger " + matcher.group() + " -> entry " + entry);
            found++;
        }
        if (found != 3) throw new AssertionError("Expected 3 trigger matches; got " + found);

        String value = "помощь + warn?";
        String encoded = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
        String decoded = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
        if (!value.equals(decoded)) throw new AssertionError("Trigger serialization round-trip failed");
        System.out.println("PASS trigger serialization round-trip");
        System.out.println("ALL ROUND-2 TESTS PASSED");
    }

    private static void testSelfDeath(String raw, String expected) {
        String line = raw.replaceFirst("^\\s*\\[\\d{1,2}:\\d{2}(?::\\d{2})?]\\s*", "");
        Matcher matcher = SELF_DEATH.matcher(line);
        if (!matcher.find()) throw new AssertionError("SELF_DEATH did not match: " + raw);
        String display = matcher.group(1).replaceFirst("^[" + TDC + "]{1,8}\\s*", "").trim();
        if (!expected.equals(display)) throw new AssertionError("Expected " + expected + ", got " + display);
        System.out.println("PASS self-death nick extraction -> " + display);
    }
}
