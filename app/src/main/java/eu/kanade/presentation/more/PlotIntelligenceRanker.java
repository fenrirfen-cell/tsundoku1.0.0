package eu.kanade.presentation.more;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Bounded, deterministic lexical + concept retrieval. No model, network, storage or user history. */
public final class PlotIntelligenceRanker {
    private PlotIntelligenceRanker() {}
    private static final Pattern WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern LATIN_WORD = Pattern.compile("[a-z]+");
    private static final Pattern MARK = Pattern.compile("\\p{M}+");
    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
        "the","a","an","and","or","of","to","in","on","is","was","with","who","that","his","her","their","it","i","remember","story","book","about","where","which","has","have","from","this","after","then","manga","manhwa","manhua","novel","webtoon","comic","web","light","chinese","korean","japanese","story","young","man","woman","boy","girl","person","becomes","gets","finds","one","can","but","into","for","about","by","as","at","are","were","been","through","during","whose"));
    // General concepts, not title-specific rules. Translation aliases are intentionally conservative.
    private static final String[][] CONCEPTS = {
        {"reincarnation","reincarnated","reborn","rebirth","转生","重生","환생","転生"},
        {"regression","regressor","returns to the past","back in time","second chance","回归","회귀","ย้อนเวลา"},
        {"cultivation","cultivator","martial arts","修仙","修炼","무협","武侠"},
        {"dungeon","dungeons","gate","gates","던전","地下城"},
        {"system","leveling","level up","stats","status window","시스템","系统"},
        {"villainess","evil noblewoman","악녀","悪役令嬢","恶女"},
        {"transmigration","transported to another world","isekai","other world","穿越","異世界","이세계"},
        {"apocalypse","end of the world","post apocalyptic","末世","종말"},
        {"revenge","vengeance","avenge","复仇","복수","復讐"},
        {"academy","school","student","students","学院","학교","学園"},
        {"sword","swordsman","swordswoman","blade","검","剑","剣"},
        {"detective","investigation","investigator","mystery","侦探","探偵"},
        {"necromancer","undead","summons skeletons","死灵","네크로맨서"},
        {"medicine","doctor","physician","healer","药","의사"},
        {"royalty","prince","princess","emperor","king","queen","皇帝","왕"},
        {"virtual reality","video game","game world","游戏","게임"},
        {"immortality","immortal","eternal life","不死","불사"},
        {"zombie","zombies","丧尸","좀비"},
        {"monster","monsters","creature","beast","괴물","怪物"},
        {"reader","reads a novel","novel becomes reality","fiction becomes reality","독자","读者"},
        {"sect","martial sect","sect leader","disciples","宗门","门派","문파"},
        {"alchemy","alchemist","pill refining","refining pills","炼丹","연금술"},
        {"contract marriage","marriage of convenience","fake marriage","契约婚姻","계약 결혼"},
        {"adoption","adopted child","adopts a child","양녀","收养"},
        {"body swap","switches bodies","swapped bodies","身体互换"},
        {"time loop","repeats the same day","relives the day","时间循环","타임 루프"},
        {"summoning","summoner","summons creatures","召唤","소환"},
        {"crafting","blacksmith","forges weapons","锻造","대장장이"},
        {"business","merchant","shopkeeper","runs a shop","商人","상인"},
        {"political intrigue","court intrigue","palace politics","宫斗","궁중 암투"},
        {"space travel","spaceship","starship","宇宙飞船","우주선"},
        {"monster taming","tames beasts","beast tamer","驭兽","테이밍"},
        {"insect control","controls insects","commands bugs","操控昆虫"},
        {"secret identity","hidden identity","disguised as","隐藏身份","정체를 숨긴"},
        {"survival","survive","stranded","生存","생존"},
        {"family","parents","siblings","家庭","가족"},
        {"mentor","teacher","trains disciples","师父","스승"},
        {"serial killer","serial murderer","multiple murders","连环杀手","연쇄 살인마"},
        {"esports","e sports","professional gamer","competitive gaming","电子竞技","이스포츠"},
        {"world war","military","battlefield","soldier","世界大战","세계 대전"}
    };

    // Small general lexical equivalence classes. These are NOT embeddings; no model download.
    // Keep these separate from plot concepts so labels/questions stay human-readable.
    private static final String[][] LEXICAL = {
        {"kill","murder","slay","assassinate","homicide"},
        {"poison","toxin","venom"}, {"cure","remedy","antidote","treatment"},
        {"physician","doctor","medic","healer"}, {"royal","royalty","monarch"},
        {"palace","court"}, {"kingdom","realm","nation"}, {"war","conflict","battle","fighting"},
        {"marry","wed","marriage","wedding"}, {"enemy","rival","opponent"},
        {"astronaut","space traveler","cosmonaut"}, {"farm","agriculture","crop"},
        {"trap","strand","imprison"}, {"magic","magical","enchanted","supernatural"},
        {"thief","burglar","robber"}, {"steal","rob","theft"}, {"artifact","relic"},
        {"noble","aristocrat"}, {"forge","craft","create"}, {"weapon","blade","sword"},
        {"village","settlement"}, {"protect","defend","guard"}, {"train","railway"},
        {"missing","disappearance"}, {"investigate","investigation","detective","investigator"},
        {"jail","prison"}, {"escape","break out"}, {"hide","conceal"},
        {"merchant","trader","businesswoman","businessman"}, {"trade","commerce","buy","sell"},
        {"scientist","researcher"}, {"clone","duplicate"}, {"orphan","parentless"},
        {"insect","bug"}, {"control","command"}, {"monster","beast","creature"},
        {"companion","ally"}, {"music","musician","composer","compose"},
        {"deaf","hearing loss"}, {"student","pupil"}, {"athlete","sports"},
        {"tournament","contest","competition"}, {"mentor","teacher"}, {"revenge","avenge"},
        {"team","squad","party","crew"}, {"former","previous","old","veteran"},
        {"rebuild","restore","reform","reconstruct"}, {"champion","expert","professional","master"}
    };
    private static final Map<String,String> LEXICAL_MAP = buildLexicalMap();

    private static Map<String,String> buildLexicalMap() {
        Map<String,String> map = new HashMap<>();
        for (int i=0;i<LEXICAL.length;i++) {
            for (String alias:LEXICAL[i]) map.put(stem(alias), "lex:"+i);
        }
        return Collections.unmodifiableMap(map);
    }

    private static String stem(String word) {
        if (!LATIN_WORD.matcher(word).matches() || word.length()<4) return word;
        if (word.endsWith("ies") && word.length()>4) return word.substring(0,word.length()-3)+"y";
        if (word.endsWith("ing") && word.length()>6) return word.substring(0,word.length()-3);
        if (word.endsWith("ed") && word.length()>5) return word.substring(0,word.length()-2);
        if (word.endsWith("s") && !word.endsWith("ss")) return word.substring(0,word.length()-1);
        return word;
    }

    /** Stems and paraphrase-class keys, also used as retrieval terms by {@link PlotIndex}. */
    public static Set<String> lexicalTerms(String text) { return lexicalFeatures(text); }

    private static Set<String> lexicalFeatures(String text) {
        Set<String> out = new HashSet<>();
        String normalized = " " + normalize(text) + " ";
        for (String token:tokens(text)) {
            String root=stem(token);
            out.add("stem:"+root);
            String key=LEXICAL_MAP.get(root);
            if(key!=null) out.add(key);
        }
        for (Map.Entry<String,String> alias:LEXICAL_MAP.entrySet()) {
            if(alias.getKey().contains(" ") && normalized.contains(" "+alias.getKey()+" ")) out.add(alias.getValue());
        }
        return out;
    }

    static boolean isStop(String word) { return STOP.contains(word); }

    public static String normalize(String s) {
        return WORD.matcher(Normalizer.normalize(MARK.matcher(Normalizer.normalize(s, Normalizer.Form.NFKD)).replaceAll(""), Normalizer.Form.NFC)
            .toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    public static Set<String> tokens(String text) {
        Set<String> out = new HashSet<>();
        for (String word : normalize(text).split(" ")) {
            if (word.length() < 2 || STOP.contains(word)) continue;
            if (word.codePoints().anyMatch(c -> Character.isIdeographic(c) || (c >= 0x3040 && c <= 0x30ff) || (c >= 0xac00 && c <= 0xd7af))) {
                int[] cp = word.codePoints().toArray();
                for (int i = 0; i + 1 < cp.length; i++) out.add(new String(cp, i, 2));
            } else out.add(word);
        }
        return out;
    }

    /** Concept aliases normalized once (with surrounding spaces for whole-word Latin matches). */
    private static volatile String[][] conceptNeedles;
    private static String[][] needles() {
        String[][] n = conceptNeedles;
        if (n != null) return n;
        n = new String[CONCEPTS.length][];
        for (int g = 0; g < CONCEPTS.length; g++) {
            n[g] = new String[CONCEPTS[g].length];
            for (int i = 0; i < CONCEPTS[g].length; i++) {
                String alias = CONCEPTS[g][i];
                String a = normalize(alias);
                boolean cjk = alias.codePoints().anyMatch(c -> c > 0x2fff);
                n[g][i] = cjk ? a : " " + a + " ";
            }
        }
        conceptNeedles = n;
        return n;
    }

    public static Set<String> concepts(String text) {
        return conceptsOfNormalized(" " + normalize(text) + " ");
    }

    /** [n] must be normalize(text) with one space on each side. */
    static Set<String> conceptsOfNormalized(String n) {
        String[][] needles = needles();
        Set<String> out = new HashSet<>();
        for (int g = 0; g < needles.length; g++) for (String a : needles[g]) {
            if (n.contains(a)) { out.add(CONCEPTS[g][0]); break; }
        }
        return out;
    }


    // Questions are generated only from candidate evidence, never from a guessed plot.
    private static final String[][] QUESTIONS = {
        {"regression","Did the protagonist return to an earlier point in their own life?"},
        {"reincarnation","Was the protagonist reborn into a new life?"},
        {"transmigration","Did the protagonist enter another world?"},
        {"system","Was there a game-like system or status window?"},
        {"cultivation","Did the story involve cultivation or martial arts?"},
        {"academy","Was a school or academy important?"},
        {"apocalypse","Was there an apocalypse?"},
        {"contract marriage","Was a marriage of convenience important?"},
        {"time loop","Did the same period of time repeat?"},
        {"necromancer","Could someone summon or control the dead?"},
        {"alchemy","Did someone practice alchemy or refine pills?"},
        {"monster taming","Did someone tame monsters?"},
        {"political intrigue","Was palace or court politics important?"}
    };

    /** Best balanced split over positive mentions vs unknown. Unknown is not a negative claim. */
    public static List<String> clarificationQuestions(String query, List<Set<String>> candidates) {
        if (candidates.size() < 2) return Collections.emptyList();
        Set<String> known = concepts(query);
        List<String> result = new ArrayList<>();
        Map<String,Integer> scores = new HashMap<>();
        for (String[] pair : QUESTIONS) {
            if (known.contains(pair[0])) continue;
            int count = 0;
            for (Set<String> features : candidates) if (features.contains(pair[0])) count++;
            int split = Math.min(count, candidates.size()-count);
            if (split > 0) { result.add(pair[1]); scores.put(pair[1], split); }
        }
        result.sort(Comparator.comparingInt((String q) -> scores.get(q)).reversed().thenComparing(q -> q));
        return new ArrayList<>(result.subList(0, Math.min(result.size(), 2)));
    }

    /** Only explicit leading format language is a format hint; an in-story novel is not. */
    public static String leadingFormat(String plot) {
        String n = normalize(plot).replaceFirst("^(a|an|the) ", "");
        if (n.matches("^(?:chinese |korean |japanese )?(?:web novel|light novel|novel)(?: |$).*")) return "Novel";
        if (n.matches("^(?:manhua|chinese comic)(?: |$).*")) return "Manhua";
        if (n.matches("^(?:manhwa|korean comic)(?: |$).*")) return "Manhwa";
        if (n.matches("^(?:manga|japanese comic)(?: |$).*")) return "Manga";
        return "";
    }

    /** Alternate text search keeps important words in original order, omitting generic framing. */
    private static String compactQuery(String query) {
        List<String> words = new ArrayList<>();
        for (String w : normalize(query).split(" ")) {
            if (w.length() >= 3 && !STOP.contains(w) && !words.contains(w)) words.add(w);
        }
        if (words.size() <= 6) return String.join(" ", words);
        List<String> ranked = new ArrayList<>(words);
        ranked.sort(Comparator.comparingInt(String::length).reversed());
        Set<String> selected = new HashSet<>(ranked.subList(0, 6));
        words.removeIf(w -> !selected.contains(w));
        return String.join(" ", words);
    }

    /** Provider order is supporting evidence, never proof or an edition override. */
    public static double titlePrior(int rank, boolean primaryAlias, boolean exactAlias) {
        if (rank <= 0) return 0;
        return (exactAlias ? 0.25 : 0.05) + (primaryAlias ? 0.30 : 0) + 0.60 / rank;
    }

    public static double popularityPrior(int popularity) {
        return 0.90 * Math.min(1.0, Math.log1p(Math.max(0, popularity)) / Math.log1p(100000));
    }

    /** Strip only recognized encyclopedia media disambiguators, not substantive title suffixes. */
    public static String wikiTitle(String title) {
        return title.replaceFirst("(?i)\\s*\\((?:(?:south korean|korean|chinese|japanese|american|western) )?(?:manga|manhwa|manhua|webtoon|comic|comics|graphic novel|novel|light novel|web novel|web serial|anime|donghua|tv series)(?: series)?\\)$", "").trim();
    }

    public static final class RetrievalQuery {
        public final String text, language;
        RetrievalQuery(String text, String language) { this.text = text; this.language = language; }
    }

    /** At most three searches, preserving the full clue. Local-language search only on script evidence. */
    public static List<RetrievalQuery> retrievalQueries(String plot, String format) {
        String q = plot.trim();
        if (q.isEmpty()) return Collections.emptyList();
        if (q.length() > 400) q = q.substring(0, 400);
        List<RetrievalQuery> out = new ArrayList<>();
        out.add(new RetrievalQuery(q, "en"));
        String lang = q.codePoints().anyMatch(c -> c >= 0xac00 && c <= 0xd7af) ? "ko" :
            q.codePoints().anyMatch(c -> c >= 0x3040 && c <= 0x30ff) ? "ja" :
            q.codePoints().anyMatch(Character::isIdeographic) ? "zh" : "en";
        if (!lang.equals("en")) {
            out.add(new RetrievalQuery(q, lang));
        } else {
            String hint = format.isEmpty() ? "(manga OR manhwa OR manhua OR novel)" : format;
            String words = compactQuery(q);
            String alternate = (words.isEmpty() ? q : words) + " " + hint;
            out.add(new RetrievalQuery(alternate, "en"));
            List<String> terms = new ArrayList<>();
            for (String w : words.split(" ")) if (!w.isEmpty()) terms.add(w);
            if (terms.size() > 3) {
                List<String> compact = new ArrayList<>();
                compact.add(terms.get(0));
                compact.add(terms.get(1));
                compact.add(terms.get(terms.size()-1));
                out.add(new RetrievalQuery(String.join(" ", compact), "en"));
            }
        }
        return out;
    }

    /** Early return is only a latency decision, never a confirmation of identity. */
    public static boolean decisive(double best, double second, int exactWords) {
        return exactWords >= 3 && best >= 0.52 && best-second >= 0.15;
    }

    public static final class Doc {
        public final String key, synopsis, format;
        public final List<String> titles;
        public final int year, retrievalRank;
        public Doc(String key, List<String> titles, String synopsis, String format, int year, int retrievalRank) {
            this.key = key; this.titles = titles; this.synopsis = synopsis; this.format = format;
            this.year = year; this.retrievalRank = retrievalRank;
        }
    }
    public static final class Match {
        public final Doc doc;
        public final double score;
        public final int matchedWords, matchedLexicalFeatures;
        public final Set<String> matchedConcepts;
        Match(Doc doc, double score, int matchedWords, Set<String> matchedConcepts, int matchedLexicalFeatures) {
            this.doc = doc; this.score = score; this.matchedWords = matchedWords; this.matchedConcepts = matchedConcepts; this.matchedLexicalFeatures = matchedLexicalFeatures;
        }
    }
    /** IDF-weighted query coverage, concept overlap and bounded rank prior; missing metadata is neutral. */
    public static List<Match> rank(String plot, String format, int year, List<Doc> input) {
        Set<String> q = tokens(plot);
        Set<String> concepts = concepts(plot);
        Set<String> semanticQuery = lexicalFeatures(plot);
        List<Doc> docs = input.subList(0, Math.min(input.size(), 120));
        Map<String,Integer> df = new HashMap<>();
        List<Set<String>> words = new ArrayList<>();
        for (Doc doc : docs) {
            Set<String> w = tokens(doc.synopsis); words.add(w);
            for (String term : w) if (q.contains(term)) df.merge(term, 1, Integer::sum);
        }
        double total = 0;
        for (String term : q) total += Math.log(1.0 + (docs.size()+1.0)/(df.getOrDefault(term,0)+1.0));
        List<Match> out = new ArrayList<>();
        for (int i=0; i<docs.size(); i++) {
            Doc doc = docs.get(i);
            Set<String> overlap = new HashSet<>(words.get(i)); overlap.retainAll(q);
            double weighted = 0;
            for (String term : overlap) weighted += Math.log(1.0 + (docs.size()+1.0)/(df.getOrDefault(term,0)+1.0));
            Set<String> matched = concepts(doc.synopsis); matched.retainAll(concepts);
            double relevance = total == 0 ? 0 : weighted/total;
            double semantic = concepts.isEmpty() ? 0 : (double)matched.size()/concepts.size();
            Set<String> related = lexicalFeatures(doc.synopsis);
            related.retainAll(semanticQuery);
            double lexical = semanticQuery.isEmpty() ? 0 : (double)related.size()/semanticQuery.size();
            double score = 0.42*relevance + 0.25*semantic + 0.28*lexical + (doc.retrievalRank > 0 ? 0.05/doc.retrievalRank : 0);
            if (!format.isEmpty() && !doc.format.isEmpty() && !format.equalsIgnoreCase(doc.format)) score *= 0.35;
            if (year > 0 && doc.year > 0 && Math.abs(year-doc.year)>5) score *= 0.75;
            if (!overlap.isEmpty() || !matched.isEmpty() || !related.isEmpty()) out.add(new Match(doc, score, overlap.size(), matched, related.size()));
        }
        out.sort(Comparator.comparingDouble((Match m)->m.score).reversed().thenComparing(m->m.doc.key));
        return out;
    }
}
