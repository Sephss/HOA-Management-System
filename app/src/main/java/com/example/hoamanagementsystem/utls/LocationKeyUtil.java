package com.example.hoamanagementsystem.utls;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class LocationKeyUtil {

    private LocationKeyUtil() {}

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]+");

    private static final Set<String> BLOCK_NOISE = new HashSet<>(Arrays.asList("block", "blk", "blck"));
    private static final Set<String> LOT_NOISE = new HashSet<>(Arrays.asList("lot", "lt"));
    private static final Set<String> PHASE_NOISE = new HashSet<>(Arrays.asList("phase", "ph"));
    private static final Set<String> STREET_NOISE = new HashSet<>(Arrays.asList("street", "str", "st"));

    /**
     * Returns a 64-char SHA-256 hex key for the location, or null if any field is blank.
     * Hex is always a valid Firebase key and does not expose the raw address.
     */
    public static String buildKey(String block, String lot, String street, String phase) {
        String b = canonical(block, BLOCK_NOISE, "");
        String l = canonical(lot, LOT_NOISE, "");
        String s = canonical(street, STREET_NOISE, "-");
        String p = canonical(phase, PHASE_NOISE, "");

        if (b.isEmpty() || l.isEmpty() || s.isEmpty() || p.isEmpty()) return null;

        return sha256(b + "|" + l + "|" + s + "|" + p);
    }

    private static String canonical(String value, Set<String> noiseWords, String joiner) {
        if (value == null) return "";

        String text = Normalizer.normalize(value, Normalizer.Form.NFKD);
        text = MARKS.matcher(text).replaceAll("");
        text = text.toLowerCase(Locale.ROOT);
        text = NON_ALNUM.matcher(text).replaceAll(" ").trim();
        if (text.isEmpty()) return "";

        List<String> tokens = new ArrayList<>();
        for (String token : text.split(" ")) {
            if (token.isEmpty() || noiseWords.contains(token)) continue;
            tokens.add(token.replaceFirst("^0+(?=\\d)", "")); // "02" -> "2", "03a" -> "3a"
        }
        return String.join(joiner, tokens);
    }

    private static String sha256(String input) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}