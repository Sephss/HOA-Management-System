package com.example.hoamanagementsystem.FirebaseServices;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

public final class TicketTextUtil {

    private TicketTextUtil() {}

    public static final int MIN_TOKENS = 3;

    private static final int MAX_INDEX_TOKENS = 12;
    private static final int MAX_QUERY_TOKENS = 5;
    private static final int MAX_STORED_TOKENS = 40;
    private static final int MAX_TOKEN_LENGTH = 30;

    // Tuning knobs
    private static final double SIMILAR_OVERALL = 0.55;      // title + description overlap
    private static final double SIMILAR_TITLE = 0.60;        // title-only overlap
    private static final double TITLE_CONTAINMENT = 0.80;    // short title fully inside a longer one
    private static final int TITLE_CONTAINMENT_MIN_SHARED = 3;

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern APOSTROPHES = Pattern.compile("['’`]");
    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]+");

    // Different ways of saying "it's broken"
    private static final String[] BROKEN_PHRASES = {
            "not working", "isnt working", "doesnt work", "does not work", "dont work",
            "do not work", "wont work", "cannot work", "not functioning", "not responding",
            "hindi gumagana", "hindi gumana", "di gumagana", "di gumana", "walang response"
    };

    private static final Map<String, String> SYNONYMS = new HashMap<>();
    static {
        for (String w : new String[]{"fail", "failed", "failing", "failure", "malfunction",
                "defective", "faulty", "bugged", "glitchy", "glitch"}) {
            SYNONYMS.put(w, "broken");
        }
    }

    private static final Set<String> STOPWORDS = new HashSet<>(Arrays.asList(
            "a", "an", "the", "is", "are", "was", "were", "be", "been", "am", "i", "me", "my",
            "we", "our", "you", "your", "it", "its", "this", "that", "these", "those", "to",
            "of", "in", "on", "at", "for", "with", "and", "or", "but", "so", "if", "then",
            "when", "while", "after", "before", "from", "by", "as", "can", "could", "would",
            "should", "will", "just", "also", "very", "really", "please", "pls", "plz", "app",
            "application", "bug", "issue", "problem", "fix", "add", "make", "want", "wish",
            "suggest", "suggestion", "feature", "request", "there", "here", "have", "has",
            "had", "do", "does", "did", "not", "no", "cant", "cannot", "dont", "doesnt",
            "isnt", "wont", "where", "which", "what", "how", "why", "get", "gets", "got",
            "some", "any", "all", "more", "less", "too", "able",
            // Tagalog filler
            "ang", "ng", "sa", "na", "po", "yung", "yong", "ung", "mga", "ay", "ko", "ako",
            "mo", "ka", "namin", "natin", "pa", "lang", "naman", "din", "rin", "kasi",
            "pero", "para", "may", "hindi", "di"
    ));

    public static final class Profile {
        public final Set<String> all;          // title + description tokens
        public final Set<String> title;        // title tokens only
        public final List<String> indexTokens; // saved in the keyword index
        public final List<String> queryTokens; // looked up when checking
        public final String exactHash;
        public final String titleJoined;
        public final String signature;

        Profile(Set<String> all, Set<String> title, List<String> indexTokens,
                List<String> queryTokens, String exactHash, String titleJoined, String signature) {
            this.all = all;
            this.title = title;
            this.indexTokens = indexTokens;
            this.queryTokens = queryTokens;
            this.exactHash = exactHash;
            this.titleJoined = titleJoined;
            this.signature = signature;
        }
    }

    public static String categoryKey(String category) {
        return category != null && category.toLowerCase(Locale.ROOT).startsWith("bug")
                ? "bug" : "suggestion";
    }

    public static Profile profile(String category, String title, String description) {
        Set<String> titleSet = new LinkedHashSet<>(tokenize(title));
        Set<String> allSet = new LinkedHashSet<>(titleSet);
        allSet.addAll(tokenize(description));

        // Most distinctive first: title words, then longer words (longer ~ rarer)
        List<String> ranked = new ArrayList<>(allSet);
        Collections.sort(ranked, (a, b) -> {
            boolean ta = titleSet.contains(a), tb = titleSet.contains(b);
            if (ta != tb) return ta ? -1 : 1;
            if (a.length() != b.length()) return b.length() - a.length();
            return a.compareTo(b);
        });

        List<String> indexTokens = new ArrayList<>(ranked.subList(0, Math.min(MAX_INDEX_TOKENS, ranked.size())));
        List<String> queryTokens = new ArrayList<>(ranked.subList(0, Math.min(MAX_QUERY_TOKENS, ranked.size())));
        List<String> stored = ranked.subList(0, Math.min(MAX_STORED_TOKENS, ranked.size()));

        String exactHash = sha256(categoryKey(category) + "|" + String.join(" ", new TreeSet<>(allSet)));

        return new Profile(allSet, titleSet, indexTokens, queryTokens, exactHash,
                String.join(" ", titleSet), String.join(" ", stored));
    }

    public static boolean isSimilar(Profile p, Set<String> otherAll, Set<String> otherTitle) {
        if (intersect(p.all, otherAll) < 2) return false;
        if (jaccard(p.all, otherAll) >= SIMILAR_OVERALL) return true;

        if (p.title.isEmpty() || otherTitle.isEmpty()) return false;
        if (jaccard(p.title, otherTitle) >= SIMILAR_TITLE) return true;

        int sharedTitle = intersect(p.title, otherTitle);
        double containment = (double) sharedTitle / Math.min(p.title.size(), otherTitle.size());
        return sharedTitle >= TITLE_CONTAINMENT_MIN_SHARED && containment >= TITLE_CONTAINMENT;
    }

    public static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int shared = intersect(a, b);
        return (double) shared / (a.size() + b.size() - shared);
    }

    public static Set<String> split(String joined) {
        Set<String> set = new HashSet<>();
        if (joined == null || joined.trim().isEmpty()) return set;
        set.addAll(Arrays.asList(joined.trim().split(" ")));
        return set;
    }

    private static int intersect(Set<String> a, Set<String> b) {
        int count = 0;
        for (String s : a) if (b.contains(s)) count++;
        return count;
    }

    private static List<String> tokenize(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;

        String t = Normalizer.normalize(text, Normalizer.Form.NFKD);
        t = MARKS.matcher(t).replaceAll("");
        t = t.toLowerCase(Locale.ROOT);
        t = APOSTROPHES.matcher(t).replaceAll("");
        t = NON_ALNUM.matcher(t).replaceAll(" ").trim();
        if (t.isEmpty()) return out;

        t = " " + t + " ";
        for (String phrase : BROKEN_PHRASES) {
            t = t.replace(" " + phrase + " ", " broken ");
        }

        for (String raw : t.trim().split(" ")) {
            if (raw.isEmpty() || STOPWORDS.contains(raw)) continue;
            String token = SYNONYMS.containsKey(raw) ? SYNONYMS.get(raw) : stem(raw);
            if (token.length() > MAX_TOKEN_LENGTH || STOPWORDS.contains(token)) continue;
            if (token.length() < 2 && !Character.isDigit(token.charAt(0))) continue;
            out.add(token);
        }
        return out;
    }

    // Light stemmer: buttons -> button, crashing/crashes -> crash, close/closed -> clos
    private static String stem(String t) {
        if (t.length() <= 4) return t;
        for (int i = 0; i < t.length(); i++) {
            if (Character.isDigit(t.charAt(i))) return t;
        }
        String s = t;
        if (s.endsWith("ing") && s.length() > 5) s = s.substring(0, s.length() - 3);
        else if (s.endsWith("ed")) s = s.substring(0, s.length() - 2);
        else if (s.endsWith("es")) s = s.substring(0, s.length() - 2);
        else if (s.endsWith("s") && !s.endsWith("ss")) s = s.substring(0, s.length() - 1);
        if (s.length() > 3 && s.endsWith("e")) s = s.substring(0, s.length() - 1);
        return s;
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