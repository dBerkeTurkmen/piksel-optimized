package com.pikselblok.pikseloptimized;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Folds the decorative letters servers put in names and MOTDs (small caps, fullwidth, math bold, Cyrillic look-alikes)
 * into plain lowercase text, so keyword checks see "ᴛᴏɴʏ 2. ѕᴇᴢᴏɴ" as "tony 2. sezon". Turkish letters stay as they are.
 */
public final class TextNormalizer {
    // NFKC leaves these alone: they are letters of their own (IPA small capitals, Cyrillic), not compatibility forms.
    private static final String DECORATIVE = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱѕᴛᴜᴠᴡʏᴢаеорсухіјԁһӏոԛѵԝ";
    private static final String PLAIN = "abcdefghijklmnopqrsstuvwyzaeopcyxijdhlnqvw";

    private TextNormalizer() {}

    public static String fold(String text) {
        String compatible = Normalizer.normalize(text, Normalizer.Form.NFKC);
        StringBuilder folded = new StringBuilder(compatible.length());
        for (int index = 0; index < compatible.length(); index++) {
            char character = compatible.charAt(index);
            int decorative = DECORATIVE.indexOf(character);
            folded.append(decorative >= 0 ? PLAIN.charAt(decorative) : character);
        }
        // ROOT keeps English words matchable ("MINIGAMES" must not become "mınıgames"), but it would turn "İ" into
        // "i" plus a combining dot, so that one letter is mapped first.
        return folded.toString().replace('İ', 'i').toLowerCase(Locale.ROOT);
    }
}
