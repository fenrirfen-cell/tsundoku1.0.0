import eu.kanade.presentation.more.BookMatchRules as Rules
import eu.kanade.presentation.more.BookMatchRules.Candidate
import eu.kanade.presentation.more.BookMatchRules.Local
import eu.kanade.presentation.more.BookMatchRules.Verdict
import java.io.File

private fun decode(s:String)=s.split('\t').map{String(java.util.Base64.getDecoder().decode(it),Charsets.UTF_8)}
fun main(args:Array<String>){
    val counts=linkedMapOf<String,IntArray>()
    var kind=""; var title=""; var gold=emptySet<String>()
    val pool=mutableListOf<Candidate>(); val web=mutableListOf<Candidate>(); val success=mutableSetOf<String>()
    fun flush(){
        if(kind.isEmpty())return
        val novel=kind.endsWith("novel")
        val local=Local(title,isNovel=novel,kind=if(novel)"NOVEL" else kind.uppercase(),kindSure=true)
        val match:(Candidate)->Boolean={ c->c.kind==local.kind && c.names.any{Rules.compact(it) in gold} }
        for(provider in listOf("MangaUpdates","MangaBaka","Combined","Combined+WebFallback")){
            val standard=Rules.cluster(pool.filter{provider.startsWith("Combined")||provider in it.providers})
            val candidates=if(provider=="Combined+WebFallback" && kind=="web novel" && Rules.needsWebSerialFallback(local,standard)) Rules.cluster(standard+web) else standard
            val best=Rules.best(local,candidates)
            val correct=best?.first?.let(match)==true
            val auto=best?.second?.verdict in setOf(Verdict.VERIFIED,Verdict.STRONG)
            val ok=if(provider.startsWith("Combined"))success.isNotEmpty() else provider in success
            for(k in listOf("$provider/$kind","$provider/TOTAL")){
                val n=counts.getOrPut(k){IntArray(6)};n[0]++;if(ok)n[1]++;if(candidates.any(match))n[2]++;if(correct)n[3]++;if(auto)n[4]++;if(auto&&!correct)n[5]++
            }
        }
        pool.clear();web.clear();success.clear()
    }
    for(line in File(args[0]).readLines()){
        val v=decode(line)
        when(v[0]){
            "Q"->{flush();kind=v[1];title=v[2];gold=v.drop(3).map(Rules::compact).filter{it.isNotEmpty()}.toSet()}
            "S"->if(v[2]=="ok")success.add(v[1])
            "W"->Rules.webSerialSuggestion(title,v[2],v[3],v[1])?.let{web.add(it)}
            "C"->{
                val k=Rules.kindOf(v[3])
                if(k==null||(k=="NOVEL")!=kind.endsWith("novel"))continue
                val ids=Regex(""""([^"]+)"\s*:\s*"([^"]+)"""").findAll(v[5]).associate{it.groupValues[1] to it.groupValues[2]}
                pool.add(Candidate(v[2].toIntOrNull()?:0,v[7].split('|').filter{it.isNotBlank()},null,year=v[4].take(4).toIntOrNull(),staff=v[6].split('|').filter{it.isNotBlank()},kind=k,ids=ids,providers=listOf(v[1])))
            }
        }
    }
    flush()
    println("provider/kind | trials | successful queries | retrieved | top1 | auto | false auto")
    counts.forEach{(k,v)->println("$k | ${v.joinToString(" | ")}")}
}
