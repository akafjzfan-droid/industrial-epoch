package blackstart.campaign.part1;

import mindustry.Vars;
import mindustry.content.Items;
import mindustry.core.GameState;

/** Finite legacy-base top-up. The native world persists inventory and its receipt together. */
public final class PartOneSupplies {
    public static final String DATA="blackstart.part1.silicon-supply";
    private static Object pendingRules;
    private PartOneSupplies(){}
    private static int quota(){var m=PartOneState.readMission();return m==null?0:switch(m.index()){case 0->140;case 1->40;default->0;};}
    private static String receipt(){var m=PartOneState.readMission();return "1|"+m.campaign()+"|"+m.index()+"|"+m.attempt()+"|"+quota();}
    static void initialize(int index){
        // New first bases have 200 seed silicon. New second bases bring 40 in their paid cargo.
        // A pending 0.65 departure can still arrive with its old cargo and claim the missing supply.
        if(index==0||index==1&&Vars.state.rules.defaultTeam.core().items.get(Items.silicon)>=40)Vars.state.rules.tags.put(DATA,receipt());
    }
    public static boolean ready(){return Vars.state==null||pendingRules!=Vars.state.rules;}
    public static boolean pending(){return !ready();}
    public static int allowance(){
        if(!PartOneResearch.paymentContext()||Vars.state.rules.tags.containsKey(DATA))return 0;
        return quota();
    }
    public static boolean canClaim(){
        if(!PartOneResearch.paymentContext())return false;
        if(pending())return receipt().equals(Vars.state.rules.tags.get(DATA));
        int amount=allowance();var core=Vars.state.rules.defaultTeam.core();
        return amount>0&&core.getMaximumAccepted(Items.silicon)-core.items.get(Items.silicon)>=amount;
    }
    public static synchronized boolean claim(){
        if(!canClaim())return false;
        if(!pending()){
            int amount=allowance();Vars.state.rules.defaultTeam.core().items.add(Items.silicon,amount);
            Vars.state.rules.tags.put(DATA,receipt());pendingRules=Vars.state.rules;
        }
        try{PartOneState.saveWorld();pendingRules=null;return true;}
        catch(Exception e){Vars.state.set(GameState.State.paused);return false;}
    }
}
