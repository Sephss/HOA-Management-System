package com.example.hoamanagementsystem.utls;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

public final class MaintenanceTextUtil {

    private MaintenanceTextUtil() {}

    public static final int MIN_ISSUE_TOKENS = 2;

    private static final int MAX_INDEX_TOKENS = 14;
    private static final int MAX_QUERY_TOKENS = 6;
    private static final int MAX_STORED_TOKENS = 40;
    private static final int MAX_TOKEN_LENGTH = 30;
    private static final int MAX_KEY_LENGTH = 60;

    // Tuning knobs
    private static final double ISSUE_OVERALL = 0.40;         // title + description overlap
    private static final double ISSUE_TITLE = 0.50;           // title-only overlap
    private static final double CONTAINMENT = 0.60;          // short title inside a longer one
    private static final double LOCATION_OVERALL = 0.50;
    private static final double LOCATION_CONTAINMENT = 0.75;

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern APOSTROPHES = Pattern.compile("['’`]");
    private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern KEYWORD_DIGIT = Pattern.compile(
            "\\b(block|blk|blck|lot|lt|phase|ph|street|str|gate|unit|house|building|bldg)(\\d)");
    private static final Pattern UNSAFE_KEY = Pattern.compile("[^a-z0-9_]+");

    private static final Set<String> KEYED_WORDS = new HashSet<>(Arrays.asList(
            "block", "lot", "street", "phase", "gate", "unit", "house", "building"));

    private static final Map<String, String> LOCATION_ALIASES = new HashMap<>();
    static {
        for (String w : new String[]{"blk", "blck"}) LOCATION_ALIASES.put(w, "block");
        for (String w : new String[]{"st", "str", "strt"}) LOCATION_ALIASES.put(w, "street");
        LOCATION_ALIASES.put("lt", "lot");
        LOCATION_ALIASES.put("ph", "phase");
        LOCATION_ALIASES.put("bldg", "building");
    }

    private static final Set<String> LOCATION_STOPWORDS = new HashSet<>(Arrays.asList(
            "a", "an", "the", "of", "in", "on", "at", "near", "nearby", "beside", "besides",
            "front", "infront", "along", "around", "corner", "area", "side", "by", "to", "and",
            "malapit", "sa", "ng", "tabi", "harap", "harapan", "po", "yung", "ung"
    ));

    private static final String[] BROKEN_PHRASES = {
            "not working", "isnt working", "doesnt work", "does not work", "dont work",
            "do not work", "wont work", "not functioning", "not responding", "out of order",
            "hindi gumagana", "hindi gumana", "di gumagana", "di gumana"
    };

    private static final Map<String, String> PHRASES = new LinkedHashMap<>();
    static {
        PHRASES.put("street light", "streetlight");
        PHRASES.put("street lights", "streetlight");
        PHRASES.put("street lamp", "streetlight");
        PHRASES.put("lamp post", "streetlight");
        PHRASES.put("lamppost", "streetlight");
        PHRASES.put("walang ilaw", "light broken");
        PHRASES.put("walang tubig", "water broken");
        PHRASES.put("pot hole", "hole");
    }

    private static final Map<String, String> SYNONYMS = new HashMap<>();
    static {
        for (String w : new String[]{"fail", "failed", "failing", "failure", "malfunction",
                "defective", "faulty", "damaged", "damage", "busted", "sira", "sirang", "nasira"}) {
            SYNONYMS.put(w, "broken");
        }
        for (String w : new String[]{"leakage", "tagas", "tumutulo"}) SYNONYMS.put(w, "leak");
        for (String w : new String[]{"baha", "flooded"}) SYNONYMS.put(w, "flood");
        for (String w : new String[]{"ilaw", "lamp", "bulb"}) SYNONYMS.put(w, "light");
        for (String w : new String[]{"pothole", "potholes", "butas"}) SYNONYMS.put(w, "hole");
        SYNONYMS.put("tubig", "water");
        for (String w : new String[]{"trash", "basura", "waste"}) SYNONYMS.put(w, "garbage");
    }

    private static final Set<String> STOPWORDS = new HashSet<>(Arrays.asList(
            "a", "an", "the", "is", "are", "was", "were", "be", "been", "am", "i", "me", "my",
            "we", "our", "you", "your", "it", "its", "this", "that", "these", "those", "to",
            "of", "in", "on", "at", "for", "with", "and", "or", "but", "so", "if", "then",
            "when", "while", "after", "before", "from", "by", "as", "can", "could", "would",
            "should", "will", "just", "also", "very", "really", "please", "pls", "plz",
            "there", "here", "have", "has", "had", "do", "does", "did", "not", "no", "cant",
            "cannot", "dont", "doesnt", "isnt", "wont", "some", "any", "all", "more", "too",
            "maintenance", "repair", "repairs", "request", "need", "needs", "needed", "kindly",
            "report", "reported", "issue", "problem", "concern", "urgent", "asap", "immediately",
            "near", "beside", "area", "around", "since", "again", "still",
            // Tagalog filler
            "ang", "ng", "sa", "na", "po", "yung", "yong", "ung", "mga", "ay", "ko", "ako",
            "mo", "ka", "namin", "natin", "pa", "lang", "naman", "din", "rin", "kasi",
            "pero", "para", "may", "hindi", "di"
    ));

    public static final class Profile {
        public final String typeKey;
        public final Set<String> issue;
        public final Set<String> title;
        public final Set<String> location;
        public final Map<String, String> keyed;   // block -> 5, lot -> 3
        public final List<String> indexTokens;
        public final List<String> queryTokens;
        public final String exactHash;
        public final String issueJoined;
        public final String titleJoined;
        public final String locationJoined;
        public final String keyedJoined;

        Profile(String typeKey, Set<String> issue, Set<String> title, Set<String> location,
                Map<String, String> keyed, List<String> indexTokens, List<String> queryTokens,
                String exactHash, String issueJoined, String titleJoined,
                String locationJoined, String keyedJoined) {
            this.typeKey = typeKey;
            this.issue = issue;
            this.title = title;
            this.location = location;
            this.keyed = keyed;
            this.indexTokens = indexTokens;
            this.queryTokens = queryTokens;
            this.exactHash = exactHash;
            this.issueJoined = issueJoined;
            this.titleJoined = titleJoined;
            this.locationJoined = locationJoined;
            this.keyedJoined = keyedJoined;
        }
    }

    public static String typeKey(String type) {
        String k = type == null ? "" : type.toLowerCase(Locale.ROOT).trim();
        k = UNSAFE_KEY.matcher(k).replaceAll("_");
        k = k.replaceAll("^_+|_+$", "");
        return k.isEmpty() ? "other" : k;
    }

    public static Profile profile(String type, String title, String description, String location) {
        String typeKey = typeKey(type);

        List<String> locList = locationTokens(location);
        Map<String, String> keyed = extractKeyed(locList);
        Set<String> locSet = new LinkedHashSet<>(locList);

        Set<String> titleSet = new LinkedHashSet<>(issueTokens(title));
        Set<String> issueSet = new LinkedHashSet<>(titleSet);
        issueSet.addAll(issueTokens(description));

        // Rank: location pairs first (most selective), then words, longer = rarer
        List<String> pairs = new ArrayList<>();
        for (Map.Entry<String, String> e : new TreeMap<>(keyed).entrySet()) {
            pairs.add(e.getKey() + "-" + e.getValue());
        }
        LinkedHashSet<String> ranked = new LinkedHashSet<>();
        if (pairs.size() >= 2) ranked.add(cap(String.join("_", pairs)));
        for (String p : pairs) ranked.add(cap(p));
        ranked.addAll(byLength(locSet, false));
        ranked.addAll(byLength(titleSet, true));
        ranked.addAll(byLength(issueSet, true));
        ranked.addAll(byLength(locSet, true));

        List<String> all = new ArrayList<>(ranked);
        List<String> indexTokens = new ArrayList<>(all.subList(0, Math.min(MAX_INDEX_TOKENS, all.size())));
        List<String> queryTokens = new ArrayList<>(all.subList(0, Math.min(MAX_QUERY_TOKENS, all.size())));

        String keyedJoined = String.join(" ", pairs);
        String exactHash = sha256(typeKey + "|" + String.join(" ", new TreeSet<>(issueSet))
                + "|" + String.join(" ", new TreeSet<>(locSet)) + "|" + keyedJoined);

        return new Profile(typeKey, issueSet, titleSet, locSet, keyed, indexTokens, queryTokens,
                exactHash, joinCapped(issueSet), joinCapped(titleSet), joinCapped(locSet), keyedJoined);
    }

    // ------------------------------------------------------------- MATCHING

    public static boolean isSimilar(Profile p, Set<String> otherIssue, Set<String> otherTitle,
                                    Set<String> otherLoc, Map<String, String> otherKeyed) {
        // Different block/lot/street/phase/gate/unit number = different place
        for (Map.Entry<String, String> e : p.keyed.entrySet()) {
            String o = otherKeyed.get(e.getKey());
            if (o != null && !o.equals(e.getValue())) return false;
        }
        return locationMatches(p.location, otherLoc) && issueMatches(p, otherIssue, otherTitle);
    }

    private static boolean locationMatches(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return false;
        int shared = intersect(a, b);
        if (shared == 0) return false;
        if (jaccard(a, b) >= LOCATION_OVERALL) return true;
        int min = Math.min(a.size(), b.size());
        return (double) shared / min >= LOCATION_CONTAINMENT && shared >= Math.min(2, min);
    }

    private static boolean issueMatches(Profile p, Set<String> otherIssue, Set<String> otherTitle) {
        if (intersect(p.issue, otherIssue) == 0) return false;
        if (jaccard(p.issue, otherIssue) >= ISSUE_OVERALL) return true;

        if (p.title.isEmpty() || otherTitle.isEmpty()) return false;
        if (jaccard(p.title, otherTitle) >= ISSUE_TITLE) return true;

        int sharedTitle = intersect(p.title, otherTitle);
        int min = Math.min(p.title.size(), otherTitle.size());
        return sharedTitle >= Math.min(2, min) && (double) sharedTitle / min >= CONTAINMENT;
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

    public static Map<String, String> parseKeyed(String joined) {
        Map<String, String> map = new HashMap<>();
        if (joined == null || joined.trim().isEmpty()) return map;
        for (String pair : joined.trim().split(" ")) {
            int i = pair.indexOf('-');
            if (i > 0 && i < pair.length() - 1) map.put(pair.substring(0, i), pair.substring(i + 1));
        }
        return map;
    }

    private static int intersect(Set<String> a, Set<String> b) {
        int count = 0;
        for (String s : a) if (b.contains(s)) count++;
        return count;
    }

    // ---------------------------------------------------------- TOKENIZING

    private static String baseNormalize(String text) {
        String t = Normalizer.normalize(text, Normalizer.Form.NFKD);
        t = MARKS.matcher(t).replaceAll("");
        t = t.toLowerCase(Locale.ROOT);
        t = APOSTROPHES.matcher(t).replaceAll("");
        return NON_ALNUM.matcher(t).replaceAll(" ").trim();
    }

    private static List<String> locationTokens(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String t = baseNormalize(text);
        if (t.isEmpty()) return out;

        t = KEYWORD_DIGIT.matcher(t).replaceAll("$1 $2"); // "block5" -> "block 5"

        for (String raw : t.split(" ")) {
            if (raw.isEmpty()) continue;
            String token = LOCATION_ALIASES.containsKey(raw) ? LOCATION_ALIASES.get(raw) : raw;
            if (LOCATION_STOPWORDS.contains(token)) continue;
            token = token.replaceFirst("^0+(?=\\d)", ""); // "05" -> "5"
            if (token.length() > MAX_TOKEN_LENGTH) continue;
            out.add(token);
        }
        return out;
    }

    private static Map<String, String> extractKeyed(List<String> tokens) {
        Map<String, String> keyed = new LinkedHashMap<>();
        for (int i = 0; i < tokens.size() - 1; i++) {
            String key = tokens.get(i);
            String next = tokens.get(i + 1);
            if (!KEYED_WORDS.contains(key) || KEYED_WORDS.contains(next)) continue;
            boolean hasDigit = false;
            for (int j = 0; j < next.length(); j++) {
                if (Character.isDigit(next.charAt(j))) { hasDigit = true; break; }
            }
            if (hasDigit && !keyed.containsKey(key)) keyed.put(key, next);
        }
        return keyed;
    }

    private static List<String> issueTokens(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String t = baseNormalize(text);
        if (t.isEmpty()) return out;

        t = " " + t + " ";
        for (String phrase : BROKEN_PHRASES) t = t.replace(" " + phrase + " ", " broken ");
        for (Map.Entry<String, String> e : PHRASES.entrySet()) {
            t = t.replace(" " + e.getKey() + " ", " " + e.getValue() + " ");
        }

        for (String raw : t.trim().split(" ")) {
            if (raw.isEmpty() || STOPWORDS.contains(raw)) continue;
            String mapped = SYNONYMS.containsKey(raw) ? SYNONYMS.get(raw) : raw;
            String token = stem(mapped);
            if (token.length() > MAX_TOKEN_LENGTH || STOPWORDS.contains(token)) continue;
            if (token.length() < 2 && !Character.isDigit(token.charAt(0))) continue;
            out.add(token);
        }
        return out;
    }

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

    // -------------------------------------------------------------- HELPERS

    private static List<String> byLength(Set<String> set, boolean includeNumeric) {
        List<String> list = new ArrayList<>();
        for (String s : set) {
            boolean numeric = Character.isDigit(s.charAt(0));
            if (includeNumeric || !numeric) list.add(s);
        }
        Collections.sort(list, (a, b) -> a.length() != b.length()
                ? b.length() - a.length() : a.compareTo(b));
        return list;
    }

    private static String joinCapped(Set<String> set) {
        List<String> list = new ArrayList<>(set);
        return String.join(" ", list.subList(0, Math.min(MAX_STORED_TOKENS, list.size())));
    }

    private static String cap(String s) {
        return s.length() > MAX_KEY_LENGTH ? s.substring(0, MAX_KEY_LENGTH) : s;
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