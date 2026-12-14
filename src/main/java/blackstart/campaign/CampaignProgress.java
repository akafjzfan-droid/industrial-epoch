package blackstart.campaign;

import java.util.*;

/** Small, serializable progression state. Engine save wiring intentionally comes later. */
public final class CampaignProgress {
    private final CampaignGraph graph;
    private final LinkedHashSet<String> completed=new LinkedHashSet<>();

    public CampaignProgress(CampaignGraph graph){this.graph=Objects.requireNonNull(graph);}

    public boolean complete(String id){
        if(!graph.canComplete(id,completed))return false;
        completed.add(id);return true;
    }
    public boolean isComplete(String id){return completed.contains(id);}
    public Set<String> completed(){return Collections.unmodifiableSet(completed);}
    public List<CampaignNode> available(){return graph.available(completed);}

    public String serialize(){
        return String.join(",",completed);
    }
    public static CampaignProgress parse(CampaignGraph graph,String raw){
        CampaignProgress p=new CampaignProgress(graph);
        if(raw==null||raw.isBlank())return p;
        for(String id:raw.split(",")){
            if(!p.complete(id))throw new IllegalArgumentException("invalid progress token "+id);
        }
        return p;
    }
}
