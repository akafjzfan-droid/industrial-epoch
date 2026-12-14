package blackstart.industry.e1;

/** Read-only view of the active world's native Rules metadata; never initializes progress. */
public final class E1Context {
    private E1Context(){}
    public static final String START_KEY="blackstart-e1-start";
    public record Snapshot(boolean enabled,boolean valid,String worldId,String preset,int contentRevision,String reason){}
    // Untagged custom saves keep their existing research data and legacy recipe snapshots.
    // This view is only for industrial operation; it is never serialized as a selected profile.
    private static final Snapshot CUSTOM_STANDARD = new Snapshot(true,true,"custom","standard",0,"freeplay");
    public static boolean outsideCampaign(){
        var state=mindustry.Vars.state;
        return state!=null && state.rules!=null && state.isGame() && !state.isCampaign()
            && state.rules.sector==null && !state.rules.tags.containsKey(blackstart.campaign.part1.PartOneState.DATA);
    }
    public static Snapshot industrial(){
        Snapshot s=current();
        return !s.enabled() && s.valid() && outsideCampaign() ? CUSTOM_STANDARD : s;
    }
    public static Snapshot current(){return E1WorldState.snapshot();}
}
