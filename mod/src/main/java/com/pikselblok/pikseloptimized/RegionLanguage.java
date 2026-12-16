package com.pikselblok.pikseloptimized;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Guesses a server's region from the language of its MOTD, for servers whose name and address say nothing. Turkish has
 * its own rules in CategoryDetector and is checked before this.
 */
final class RegionLanguage {
    // Cyrillic letters with no Latin look-alike: decorative MOTDs borrow the others ("ѕᴇᴢᴏɴ") for Latin text.
    private static final String RUSSIAN_LETTERS = "бгдёжзийлпфцчшщъыьэюяїєґБГДЁЖЗИЙЛПФЦЧШЩЪЫЬЭЮЯЇЄҐ";
    private static final int RUSSIAN_LETTERS_NEEDED = 3;

    // One letter that only this language uses among the big server languages is enough.
    private record Letters(ServerCategory region, String letters) {}

    private static final List<Letters> UNIQUE_LETTERS = List.of(
            new Letters(ServerCategory.POLAND, "łąęśźżŁĄĘŚŹŻ"),
            new Letters(ServerCategory.CZECHIA, "ěřůľĺŕĚŘŮĽĹŔ"),
            new Letters(ServerCategory.GERMANY, "ß"),
            new Letters(ServerCategory.BRAZIL, "ãõÃÕ"),
            new Letters(ServerCategory.SPAIN, "ñÑ¿¡"));

    private record Words(ServerCategory region, Pattern strong, Pattern common) {}

    // Strong words count 2 and common words 1; a region needs 2. Words are matched whole on folded text.
    private static final List<Words> WORDS = List.of(
            words(ServerCategory.GERMANY,
                    "willkommen|deutsch|deutsche|deutscher|deutschland|spieler|netzwerk|größte|grösste|jetzt|kostenlos|österreich|schweiz|citybuild|freunde",
                    "und|der|das|mit|für|ist|neu|neue|wir|euch|unser|auf|nicht|spielen"),
            words(ServerCategory.FRANCE,
                    "bienvenue|serveur|rejoins|rejoignez|joueurs|français|francais|française|francaise|communauté|gratuit|découvre|nouveauté",
                    "et|le|les|des|avec|nous|sur|pour|une|est|nouvelle|ouvert"),
            words(ServerCategory.POLAND,
                    "serwer|serwera|zapraszamy|graczy|gracze|polski|polska|wejdz|edycja|darmowy|nowa edycja",
                    "na|nie|jest|sie|nowy|nowa|tylko|juz"),
            words(ServerCategory.CZECHIA,
                    "hráči|hraci|český|cesky|česká|ceska|slovenský|slovensky|připoj|pripoj|hrajte|nová edice",
                    "je|se|pro|nový|novy|nová|jsme"),
            words(ServerCategory.SPAIN,
                    "bienvenido|bienvenidos|jugadores|únete|unete|español|espanol|españa|latino|latam|ahora|nuevo|nueva|comunidad",
                    "servidor|temporada|el|los|las|con|para|gratis"),
            words(ServerCategory.BRAZIL,
                    "jogadores|bem-vindo|bem vindo|brasil|brasileiro|venha|jogue|agora|você|voce|portugal|novidades",
                    "servidor|temporada|os|com|para|nao|não|grátis"),
            words(ServerCategory.ITALY,
                    "benvenuto|benvenuti|giocatori|italiano|italiana|italia|gioca|stagione|nuova|vieni|aperto|gratuito",
                    "il|di|che|della|con|per|nuovo"),
            words(ServerCategory.NETHERLANDS,
                    "welkom|spelers|nederlands|nederlandse|nieuwe|speel|gezellig|vlaams",
                    "het|een|en|van|met|voor|wij|onze"));

    private RegionLanguage() {}

    private static Words words(ServerCategory region, String strong, String common) {
        return new Words(region, wholeWords(strong), wholeWords(common));
    }

    private static Pattern wholeWords(String alternatives) {
        return Pattern.compile("(?<![\\p{L}\\p{N}])(" + alternatives + ")(?![\\p{L}\\p{N}])");
    }

    static @Nullable ServerCategory guess(String motd) {
        int russianLetters = 0;
        for (int index = 0; index < motd.length(); index++) {
            if (RUSSIAN_LETTERS.indexOf(motd.charAt(index)) >= 0) {
                russianLetters++;
            }
        }
        if (russianLetters >= RUSSIAN_LETTERS_NEEDED) {
            return ServerCategory.RUSSIA;
        }
        for (Letters letters : UNIQUE_LETTERS) {
            for (int index = 0; index < motd.length(); index++) {
                if (letters.letters().indexOf(motd.charAt(index)) >= 0) {
                    return letters.region();
                }
            }
        }
        String folded = TextNormalizer.fold(motd);
        @Nullable ServerCategory best = null;
        int bestScore = 1;
        for (Words words : WORDS) {
            int score = 2 * distinctMatches(words.strong(), folded) + distinctMatches(words.common(), folded);
            if (score > bestScore) {
                best = words.region();
                bestScore = score;
            }
        }
        return best;
    }

    private static int distinctMatches(Pattern pattern, String text) {
        Set<String> seen = new HashSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            seen.add(matcher.group(1));
        }
        return seen.size();
    }
}
