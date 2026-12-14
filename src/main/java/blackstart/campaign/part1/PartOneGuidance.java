package blackstart.campaign.part1;

import mindustry.Vars;
import mindustry.type.ItemStack;
import java.util.StringJoiner;

/** Player wording derived from the same read-only facts used by mission and payment gates. */
public final class PartOneGuidance {
    private PartOneGuidance(){}
    public static String items(ItemStack[] stacks){StringJoiner out=new StringJoiner(" · ");for(var s:stacks)out.add(s.item.localizedName+" "+s.amount);return out.toString();}
    public static String technology(int node){return node==5?PartOneUi.tr("weapons-name"):PartOnePolicy.researchBlocks()[node][0].localizedName;}
    public static String researchReason(int node){
        var check=PartOneResearch.check(node);
        if(check.reason().equals("parents")){
            StringJoiner names=new StringJoiner(" · ");for(int i=0;i<6;i++)if((check.missingParents()&(1<<i))!=0)names.add(technology(i));
            return PartOneUi.tr("research-parents",names.toString());
        }
        if(check.reason().equals("materials"))return PartOneUi.tr("missing-items",items(check.missing().toArray()));
        return PartOneUi.tr("research-state."+check.reason());
    }
    public static String goalTitle(PartOneProgress.Goal goal){
        if(goal.key().startsWith("research-"))return PartOneUi.tr("goal-research",technology(Integer.parseInt(goal.key().substring(9))));
        return PartOneUi.tr("goal."+goal.key());
    }
    /** Progress toward this stage's threshold; the underlying cumulative observation is unchanged. */
    public static String goalProgress(PartOneProgress.Goal goal){return stageCurrent(goal)+"/"+goal.target();}
    private static int stageCurrent(PartOneProgress.Goal goal){return Math.min(goal.current(),goal.target());}
    public static PartOneProgress.Goal nextGoal(){for(var goal:PartOneProgress.goals())if(!goal.complete())return goal;return null;}
    private static String mode(){
        if(!PartOneState.valid()||!PartOnePolicy.valid())return "record";
        if(Vars.state.gameOver||Vars.state.rules.defaultTeam.core()==null)return "lost";
        if(PartOneSupplies.pending())return "saving";
        if(!PartOneTravel.transactionsReady())return "transfer";
        var m=PartOneState.readMission();var c=PartOneState.readCampaign();
        if((c.completed()&(1<<m.index()))!=0)return m.index()==2?"complete":"travel";
        if(PartOneProgress.amount("defenseStarted")==1)return "defense";
        return nextGoal()==null?"ready":"goal";
    }
    public static String headline(){
        String mode=mode();if(!mode.equals("goal"))return PartOneUi.tr("next."+mode);
        var goal=nextGoal();return PartOneUi.tr("next-goal",goalTitle(goal),stageCurrent(goal),goal.target());
    }
    public static String detail(){
        String mode=mode();if(!mode.equals("goal"))return PartOneUi.tr("help."+mode);
        var goal=nextGoal();
        if(goal.key().startsWith("research-")){int node=Integer.parseInt(goal.key().substring(9));return PartOneUi.tr("help.research",technology(node))+"\n"+researchReason(node);}
        if(goal.key().equals("supplies"))return PartOneUi.tr("help.supplies")+"\n"+PartOneUi.tr("missing-items",items(PartOneResearch.shortfall(PartOneTravel.required(1).toArray()).toArray()));
        return PartOneUi.tr("help."+goal.key());
    }
    public static String departureReason(mindustry.type.Sector from,int to,mindustry.type.ItemSeq cargo){
        var check=PartOneTravel.departureCheck(from,to,cargo);
        return check.reason().equals("materials")?PartOneUi.tr("missing-items",items(check.missing().toArray())):PartOneUi.tr("departure-state."+check.reason());
    }
}
