package eu.kanade.presentation.more;

import java.util.*;

/**
 * In-memory BM25 retrieval over a device-local cache of public catalog synopses (Plot Intelligence V2).
 * Pure Java, no Android dependency, so it can be benchmarked standalone. Retrieval only: the final
 * order is still decided by {@link PlotIntelligenceRanker}; a hit here is never an identity proof.
 */
public final class PlotIndex {
    public static final class Entry {
        public final String key, format, text;
        public final List<String> titles;
        public final int year, popularity;
        /** Precomputed term bag from {@link #encodeTerms}; null computes it from [text]. */
        public final String encodedTerms;
        public Entry(String key, List<String> titles, String format, int year, int popularity, String text) {
            this(key, titles, format, year, popularity, text, null);
        }
        public Entry(String key, List<String> titles, String format, int year, int popularity, String text, String encodedTerms) {
            this.key = key; this.titles = titles; this.format = format == null ? "" : format;
            this.year = year; this.popularity = popularity; this.text = text == null ? "" : text;
            this.encodedTerms = encodedTerms;
        }
    }

    public static final class Hit {
        public final Entry entry; public final double score; public final int rank;
        Hit(Entry entry, double score, int rank) { this.entry = entry; this.score = score; this.rank = rank; }
    }

    private static final double K1 = 1.2, B = 0.75;
    private final List<Entry> entries;
    private final Map<String, int[]> postings = new HashMap<>();
    private final Map<String, short[]> freqs = new HashMap<>();
    private final int[] lengths;
    private final double avgLength;

    public PlotIndex(List<Entry> entries) {
        this.entries = new ArrayList<>(entries);
        lengths = new int[this.entries.size()];
        Map<String, List<int[]>> build = new HashMap<>();
        long total = 0;
        for (int i = 0; i < this.entries.size(); i++) {
            Entry entry = this.entries.get(i);
            Map<String, Integer> tf = entry.encodedTerms != null ? decodeTerms(entry.encodedTerms) : terms(entry.text);
            int len = 0;
            for (Map.Entry<String, Integer> t : tf.entrySet()) {
                build.computeIfAbsent(t.getKey(), k -> new ArrayList<>()).add(new int[]{i, t.getValue()});
                len += t.getValue();
            }
            lengths[i] = len; total += len;
        }
        avgLength = this.entries.isEmpty() ? 1 : Math.max(1.0, (double) total / this.entries.size());
        for (Map.Entry<String, List<int[]>> e : build.entrySet()) {
            List<int[]> list = e.getValue();
            int[] docs = new int[list.size()]; short[] f = new short[list.size()];
            for (int j = 0; j < list.size(); j++) { docs[j] = list.get(j)[0]; f[j] = (short) Math.min(Short.MAX_VALUE, list.get(j)[1]); }
            postings.put(e.getKey(), docs); freqs.put(e.getKey(), f);
        }
    }

    public int size() { return entries.size(); }

    /**
     * Term bag: plain tokens, conservative stems, multilingual plot concepts and lexical-equivalence
     * classes (the same vocabulary the ranker uses), so paraphrases can still retrieve a synopsis.
     */
    static Map<String, Integer> terms(String text) {
        Map<String, Integer> tf = new HashMap<>();
        String n = PlotIntelligenceRanker.normalize(text);
        for (String word : n.split(" ")) {
            if (word.length() < 2 || PlotIntelligenceRanker.isStop(word)) continue;
            if (word.codePoints().anyMatch(c -> Character.isIdeographic(c) || (c >= 0x3040 && c <= 0x30ff) || (c >= 0xac00 && c <= 0xd7af))) {
                int[] cp = word.codePoints().toArray();
                for (int i = 0; i + 1 < cp.length; i++) tf.merge(new String(cp, i, 2), 1, Integer::sum);
            } else tf.merge(word, 1, Integer::sum);
        }
        for (String c : PlotIntelligenceRanker.conceptsOfNormalized(" " + n + " ")) tf.merge("c:" + c, 1, Integer::sum);
        for (String l : PlotIntelligenceRanker.lexicalTerms(text)) tf.merge(l, 1, Integer::sum);
        return tf;
    }


    /** Term bag as "term count term count ..." (terms never contain spaces), computed once at download time. */
    public static String encodeTerms(String text) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : terms(text).entrySet()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(e.getKey()).append(' ').append(e.getValue());
        }
        return sb.toString();
    }

    static Map<String, Integer> decodeTerms(String encoded) {
        Map<String, Integer> tf = new HashMap<>();
        String[] parts = encoded.split(" ");
        for (int i = 0; i + 1 < parts.length; i += 2) {
            try { tf.put(parts[i], Integer.parseInt(parts[i + 1])); } catch (NumberFormatException ignored) { }
        }
        return tf;
    }

    /** Top [limit] entries by BM25; [format] ("Manga", "Manhwa", "Manhua", "Novel") filters when known. */
    public List<Hit> search(String plot, String format, int limit) {
        if (entries.isEmpty() || plot == null || plot.trim().isEmpty()) return Collections.emptyList();
        Set<String> query = terms(plot).keySet();
        double[] score = new double[entries.size()];
        int n = entries.size();
        for (String term : query) {
            int[] docs = postings.get(term);
            if (docs == null) continue;
            short[] f = freqs.get(term);
            double idf = Math.log(1.0 + (n - docs.length + 0.5) / (docs.length + 0.5));
            // Concept and paraphrase classes are coarser than literal words: weight them lower.
            double w = term.startsWith("c:") ? 0.8 : term.contains(":") ? 0.6 : 1.0;
            for (int j = 0; j < docs.length; j++) {
                int d = docs[j];
                double tf = f[j];
                score[d] += w * idf * tf * (K1 + 1) / (tf + K1 * (1 - B + B * lengths[d] / avgLength));
            }
        }
        PriorityQueue<Integer> top = new PriorityQueue<>(Comparator.comparingDouble((Integer i) -> score[i]));
        boolean filter = format != null && !format.isEmpty();
        for (int i = 0; i < n; i++) {
            if (score[i] <= 0) continue;
            Entry e = entries.get(i);
            if (filter && !e.format.isEmpty() && !e.format.equalsIgnoreCase(format)) continue;
            // Tiny popularity tie-break: among equal text evidence, the widely read work is likelier.
            score[i] += Math.log1p(Math.max(0, e.popularity)) * 0.01;
            top.add(i);
            if (top.size() > limit) top.poll();
        }
        List<Integer> order = new ArrayList<>(top);
        order.sort((a, b) -> Double.compare(score[b], score[a]));
        List<Hit> out = new ArrayList<>();
        for (int r = 0; r < order.size(); r++) out.add(new Hit(entries.get(order.get(r)), score[order.get(r)], r + 1));
        return out;
    }
}
