import eu.kanade.presentation.more.PlotIntelligenceRanker;
import java.util.*;
/** Standalone conditional reranking benchmark; no Android or network. Synthetic synopsis fixtures, not live accuracy. */
class RankerBenchmark {
    static PlotIntelligenceRanker.Doc doc(String id, String kind, String synopsis, int rank) {
        return new PlotIntelligenceRanker.Doc(id, List.of(id), synopsis, kind, 0, rank);
    }
    public static void main(String[] args) {
        var docs = List.of(
            doc("solo", "Manhwa", "A weak hunter enters a dungeon and gains a system to level up alone", 8),
            doc("reader", "Manhwa", "An office worker reads a web novel that becomes reality and knows the scenarios", 7),
            doc("tower", "Manhwa", "A boy follows a girl into a mysterious tower where contestants pass tests", 2),
            doc("mount", "Manhwa", "A reincarnated swordsman restores his fallen martial arts sect and trains disciples", 5),
            doc("nano", "Manhwa", "A demonic cult prince receives advanced nanotechnology inside his body", 3),
            doc("cultivation", "Manhua", "An immortal cultivator seeks ascension by cultivating spiritual energy and defeating rivals", 1),
            doc("medicine", "Manhua", "A physician transmigrates to an imperial palace and treats a prince with medicine", 4),
            doc("zombie", "Manhua", "A survivor returns to the past before a zombie apocalypse and stockpiles supplies", 6),
            doc("lotm", "Novel", "A man wakes in a Victorian city and investigates occult mysteries using potions and tarot", 8),
            doc("serial", "Novel", "A girl gains insect control powers and confronts superheroes in a grim city", 4),
            doc("inn", "Novel", "A woman transported to another world opens an inn and serves goblins and adventurers", 2),
            doc("alchemy", "Novel", "A cultivator uses alchemy and pills to improve his talent while pursuing immortality", 1),
            doc("villainess", "Manhwa", "A woman reincarnated as an evil noblewoman inside a romance game tries to escape death", 3),
            doc("apothecary", "Manga", "An apothecary solves poisoning cases among imperial consorts in a palace", 4),
            doc("spy", "Manga", "A spy forms a fake family with an assassin and a telepathic child", 2)
        );
        // Paraphrases authored apart from provider data, hard distractors deliberately present.
        String[][] queries = {
            {"solo","Manhwa","weakest hunter becomes stronger through stats after a gate"},
            {"reader","Manhwa","a reader knows the fictional world when it turns real"},
            {"tower","Manhwa","a boy pursues a girl up a tower through tests"},
            {"mount","Manhwa","reborn sword master rebuilds a martial arts sect"},
            {"nano","Manhwa","prince of demonic cult gets technology in his body"},
            {"cultivation","Manhua","修仙 spiritual energy ascension"},
            {"medicine","Manhua","doctor in imperial palace treats a prince"},
            {"zombie","Manhua","回归 丧尸 stockpiles supplies before disaster"},
            {"lotm","Novel","occult detective in Victorian city uses tarot and potions"},
            {"serial","Novel","girl controls insects fights superheroes"},
            {"inn","Novel","isekai woman runs an inn for adventurers"},
            {"alchemy","Novel","immortal cultivator uses pills and alchemy"},
            {"villainess","Manhwa","악녀 reincarnated into romance game"},
            {"apothecary","Manga","poisons and imperial consorts"},
            {"spy","Manga","fake family telepathic child and assassin"}
        };
        int first=0, five=0, covered=0, baseline=0;
        var times=new ArrayList<Long>();
        for (var q:queries) {
            long start=System.nanoTime();
            var ranked=PlotIntelligenceRanker.rank(q[2],q[1],0,docs);
            times.add(System.nanoTime()-start);
            int pos=-1;
            for(int i=0;i<ranked.size();i++) if(ranked.get(i).doc.key.equals(q[0])) {pos=i;break;}
            if(pos==0)first++; if(pos>=0&&pos<5)five++; if(pos>=0)covered++;
            var prior=docs.stream().filter(d->d.format.equals(q[1])).min(Comparator.comparingInt(d->d.retrievalRank)).orElseThrow();
            if(prior.key.equals(q[0]))baseline++;
            System.out.println(q[0]+" rank="+(pos+1));
        }
        Collections.sort(times);
        System.out.printf(Locale.ROOT,"fixture top1=%d/%d top5=%d/%d coverage=%d/%d rank-only-prior=%d/%d median=%.3fms p95=%.3fms%n",first,queries.length,five,queries.length,covered,queries.length,baseline,queries.length,times.get(times.size()/2)/1e6,times.get((int)Math.ceil(times.size()*.95)-1)/1e6);
        if(PlotIntelligenceRanker.rank("unrelated", "", 0, docs).size()!=0) throw new AssertionError("no overlap");
        if(!PlotIntelligenceRanker.concepts("환생 修仙").containsAll(Set.of("reincarnation","cultivation"))) throw new AssertionError("multilingual");
        var questions = PlotIntelligenceRanker.clarificationQuestions("a hunter", List.of(Set.of("system"), Set.of("cultivation")));
        if(questions.size()!=2) throw new AssertionError("clarification split");
        if(PlotIntelligenceRanker.clarificationQuestions("a game-like system", List.of(Set.of("system"), Set.of("cultivation"))).size()!=1) throw new AssertionError("repeated clue");
        if(!PlotIntelligenceRanker.clarificationQuestions("a hunter", List.of(Set.of("system"), Set.of("system"))).isEmpty()) throw new AssertionError("no split");
        if(first<10)throw new AssertionError("reranker regression");
    }
}
