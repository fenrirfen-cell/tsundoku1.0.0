import eu.kanade.presentation.more.PlotIntelligenceRanker;
import java.util.*;
/** Authored adversarial fixtures; no real-world recall claim. */
class ParaphraseBenchmark {
    static PlotIntelligenceRanker.Doc d(String id, String text) {
        return new PlotIntelligenceRanker.Doc(id,List.of(id),text,"",0,1);
    }
    public static void main(String[] args) {
        var docs=List.of(
            d("a","A physician solves murders committed using poison in the imperial court."),
            d("b","A prince is poisoned and a healer seeks a remedy in a fantasy kingdom."),
            d("c","An astronaut is stranded on Mars and grows crops to survive."),
            d("d","A farmer is transported to a foreign realm and grows magical crops."),
            d("e","A thief steals magical artifacts from wealthy nobles."),
            d("f","A blacksmith forges enchanted swords to defend a village."),
            d("g","A detective investigates a disappearance on a moving train."),
            d("h","A murderer escapes from prison and hides on a ship."),
            d("i","A girl becomes a merchant and negotiates trades across kingdoms."),
            d("j","A princess marries a rival ruler to prevent a war."),
            d("k","A scientist experiments with cloning humans on a space station."),
            d("l","A swordsman enters a tournament to avenge his mentor."),
            d("m","A young orphan discovers she can command insects."),
            d("n","A hunter summons monsters and trains them as companions."),
            d("o","A musician loses his hearing and learns to compose again."),
            d("p","A student trains to become a professional athlete.")
        );
        String[][] queries={
            {"a","doctor investigates killings involving toxins at the royal palace"},
            {"b","royal heir needs an antidote from a medic"},
            {"c","space traveler trapped on red planet must cultivate food"},
            {"d","agriculture in another world with supernatural plants"},
            {"e","burglar takes enchanted relics from aristocrats"},
            {"f","weapon maker creates magic blades to protect a settlement"},
            {"g","investigator looks for a missing person aboard a railway carriage"},
            {"h","killer breaks out of jail and conceals himself at sea"},
            {"i","businesswoman buys and sells goods between nations"},
            {"j","royal woman weds an enemy monarch to stop fighting"},
            {"k","researcher makes human duplicates in orbit"},
            {"l","blade master competes in a contest for revenge for his teacher"},
            {"m","parentless child controls bugs"},
            {"n","beast tamer raises creatures as allies"},
            {"o","composer goes deaf but returns to music"},
            {"p","pupil practices to become a sports professional"}
        };
        int one=0,five=0;
        for(var q:queries){
            var hits=PlotIntelligenceRanker.rank(q[1],"",0,docs);
            int pos=0;
            for(int i=0;i<hits.size();i++)if(hits.get(i).doc.key.equals(q[0])){pos=i+1;break;}
            if(pos==1)one++;if(pos>0&&pos<=5)five++;
            System.out.println(q[0]+" rank="+pos);
        }
        System.out.printf("Adversarial fixture top1=%d/%d top5=%d/%d%n",one,queries.length,five,queries.length);
    }
}
