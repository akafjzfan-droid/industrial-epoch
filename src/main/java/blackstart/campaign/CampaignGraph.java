package blackstart.campaign;

import java.util.*;

/** Deterministic DAG for campaign/tech progression. No Mindustry types, safe in headless tests. */
public final class CampaignGraph {
    private final LinkedHashMap<String,CampaignNode> nodes=new LinkedHashMap<>();

    public CampaignGraph add(CampaignNode node){
        if(nodes.putIfAbsent(node.id,node)!=null)throw new IllegalArgumentException("duplicate campaign node "+node.id);
        return this;
    }
    public CampaignNode node(String id){return nodes.get(id);}
    public Collection<CampaignNode> nodes(){return Collections.unmodifiableCollection(nodes.values());}

    /** Validates ids, prerequisites, costs and acyclicity in one deterministic pass. */
    public CampaignGraph validate(){
        for(CampaignNode n:nodes.values()){
            if(n.id.isBlank()||n.titleKey.isBlank()||n.era.isBlank()||n.sectorId.isBlank())
                throw new IllegalArgumentException("blank campaign field in "+n.id);
            for(String p:n.prerequisites)
                if(p.equals(n.id)||!nodes.containsKey(p))throw new IllegalArgumentException("bad prerequisite "+n.id+" -> "+p);
            for(var e:n.researchCosts.entrySet()){
                if(e.getKey()==null||e.getKey().isBlank()||e.getValue()==null||e.getValue()<0)
                    throw new IllegalArgumentException("bad research cost in "+n.id);
            }
        }
        topological();
        return this;
    }

    /** Kahn order; ties are insertion-order stable. */
    public List<CampaignNode> topological(){
        LinkedHashMap<String,Integer> indegree=new LinkedHashMap<>();
        for(String id:nodes.keySet())indegree.put(id,0);
        for(CampaignNode n:nodes.values())for(String ignored:n.prerequisites)indegree.merge(n.id,1,Integer::sum);
        ArrayDeque<String> ready=new ArrayDeque<>();
        for(var e:indegree.entrySet())if(e.getValue()==0)ready.add(e.getKey());
        ArrayList<CampaignNode> out=new ArrayList<>();
        while(!ready.isEmpty()){
            String id=ready.removeFirst();out.add(nodes.get(id));
            for(CampaignNode child:nodes.values()){
                if(!child.prerequisites.contains(id))continue;
                int next=indegree.merge(child.id,-1,Integer::sum);
                if(next==0)ready.addLast(child.id);
            }
        }
        if(out.size()!=nodes.size())throw new IllegalStateException("campaign graph contains a cycle");
        return out;
    }

    /** Nodes whose prerequisites are all completed and which are not themselves completed. */
    public List<CampaignNode> available(Set<String> completed){
        ArrayList<CampaignNode> out=new ArrayList<>();
        for(CampaignNode n:nodes.values())
            if(!completed.contains(n.id)&&completed.containsAll(n.prerequisites))out.add(n);
        return out;
    }

    /** Every prerequisite must be complete before this node can be marked complete. */
    public boolean canComplete(String id,Set<String> completed){
        CampaignNode n=nodes.get(id);
        return n!=null&&!completed.contains(id)&&completed.containsAll(n.prerequisites);
    }
}
