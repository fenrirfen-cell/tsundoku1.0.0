import eu.kanade.presentation.more.PlotIndex;
import java.util.*;
/**
 * Standalone retrieval check for the device-local plot index: 15 authored target synopses hidden among
 * 8,000 generated distractors built from the same plot vocabulary (hard negatives). Synthetic, not live accuracy.
 */
class IndexBenchmark {
    public static void main(String[] args) {
        String[][] targets = {
            {"solo","Manhwa","A weak hunter enters a dungeon and gains a system to level up alone","weakest hunter becomes stronger through stats after a gate"},
            {"reader","Manhwa","An office worker reads a web novel that becomes reality and knows the scenarios","a reader knows the fictional world when it turns real"},
            {"tower","Manhwa","A boy follows a girl into a mysterious tower where contestants pass tests","a boy pursues a girl up a tower through tests"},
            {"mount","Manhwa","A reincarnated swordsman restores his fallen martial arts sect and trains disciples","reborn sword master rebuilds a martial arts sect"},
            {"nano","Manhwa","A demonic cult prince receives advanced nanotechnology inside his body","prince of demonic cult gets technology in his body"},
            {"medicine","Manhua","A physician transmigrates to an imperial palace and treats a prince with medicine","doctor in imperial palace treats a prince"},
            {"zombie","Manhua","A survivor returns to the past before a zombie apocalypse and stockpiles supplies","goes back in time before zombies and stockpiles supplies"},
            {"lotm","Novel","A man wakes in a Victorian city and investigates occult mysteries using potions and tarot","occult detective in Victorian city uses tarot and potions"},
            {"serial","Novel","A girl gains insect control powers and confronts superheroes in a grim city","girl controls insects fights superheroes"},
            {"inn","Novel","A woman transported to another world opens an inn and serves goblins and adventurers","isekai woman runs an inn for adventurers"},
            {"villainess","Manhwa","A woman reincarnated as an evil noblewoman inside a romance game tries to escape death","reincarnated as the villainess of an otome game avoiding doom"},
            {"apothecary","Manga","An apothecary solves poisoning cases among imperial consorts in a palace","girl food taster in the rear palace tests poison"},
            {"spy","Manga","A spy forms a fake family with an assassin and a telepathic child","spy fake family with assassin wife and mind reading daughter"},
            {"striker","Manga","Young strikers are gathered in an isolated facility to compete and create the most egotistic forward for the national team","strikers compete in a prison-like facility to become the best egoist forward"},
            {"elf","Manga","After the hero's party defeats the demon king, the long-lived elf mage travels to understand humans as her companions age and die","elf mage outlives her hero party and travels to understand people"},
        };
        String[] vocab = ("hunter dungeon system level boy girl tower tests sword master sect martial arts prince demonic cult body " +
            "doctor palace medicine zombie apocalypse supplies city occult potion tarot detective insect powers superheroes woman inn " +
            "goblins adventurers villainess noblewoman romance game death spy family assassin child telepathic poison consort imperial " +
            "striker football team facility elf mage hero party demon king travel world school academy magic dragon knight princess " +
            "revenge regression reincarnated transported isekai cultivation immortal alchemy pills war empire guild monster beast love " +
            "high school friends club band idol cooking chef detective murder mystery ghost spirit shrine village farm slime vampire").split(" ");
        Random r = new Random(42);
        List<PlotIndex.Entry> entries = new ArrayList<>();
        String[] kinds = {"Manga","Manhwa","Manhua","Novel"};
        for (int i = 0; i < 8000; i++) {
            StringBuilder sb = new StringBuilder();
            int n = 25 + r.nextInt(60);
            for (int j = 0; j < n; j++) sb.append(vocab[r.nextInt(vocab.length)]).append(j % 7 == 6 ? ". " : " ");
            entries.add(new PlotIndex.Entry("d" + i, List.of("d" + i), kinds[r.nextInt(4)], 2000 + r.nextInt(25), r.nextInt(100000), sb.toString()));
        }
        for (String[] t : targets) entries.add(r.nextInt(entries.size()), new PlotIndex.Entry(t[0], List.of(t[0]), t[1], 2015, 5000, t[2]));
        long t0 = System.nanoTime();
        PlotIndex idx = new PlotIndex(entries);
        long build = (System.nanoTime() - t0) / 1_000_000;
        int top1 = 0, top10 = 0, top30 = 0, top30any = 0; List<Long> times = new ArrayList<>();
        for (String[] t : targets) {
            long s = System.nanoTime();
            List<PlotIndex.Hit> hits = idx.search(t[3], t[1], 30);
            times.add((System.nanoTime() - s) / 1000);
            int rank = -1; for (PlotIndex.Hit h : hits) if (h.entry.key.equals(t[0])) { rank = h.rank; break; }
            List<PlotIndex.Hit> any = idx.search(t[3], "", 30);
            boolean inAny = any.stream().anyMatch(h -> h.entry.key.equals(t[0]));
            if (rank == 1) top1++; if (rank > 0 && rank <= 10) top10++; if (rank > 0) top30++; if (inAny) top30any++;
            System.out.println(t[0] + ": rank=" + rank + (inAny ? "" : " (missing without format)"));
        }
        Collections.sort(times);
        System.out.printf("docs=%d build=%dms top1=%d top10=%d top30=%d/%d top30-no-format=%d median=%.2fms max=%.2fms%n",
            idx.size(), build, top1, top10, top30, targets.length, top30any, times.get(times.size()/2)/1000.0, times.get(times.size()-1)/1000.0);
    }
}
