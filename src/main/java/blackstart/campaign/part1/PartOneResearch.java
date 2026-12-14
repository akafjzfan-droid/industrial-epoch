package blackstart.campaign.part1;

import mindustry.Vars;
import mindustry.content.Items;
import mindustry.type.ItemStack;
import blackstart.industry.IndustrialContent;

/** The campaign research interface and native construction policy consume this same knowledge. */
public final class PartOneResearch {
    private static final int[] PARENTS={0,1,1,6,6,16};
    private PartOneResearch(){}
    public static int prerequisites(int node){if(node<0||node>=6)throw new IllegalArgumentException("research node");return PARENTS[node];}
    static boolean validMask(int mask){
        if(mask<0||mask>63)return false;
        for(int i=0;i<6;i++)if((mask&(1<<i))!=0&&(mask&PARENTS[i])!=PARENTS[i])return false;
        return true;
    }
    public static ItemStack[] cost(int node){return switch(node){
        case 0->ItemStack.with(Items.copper,30,Items.lead,20);
        case 1,2->ItemStack.with(Items.copper,20,Items.lead,10);
        case 3->ItemStack.with(Items.copper,30,Items.lead,20,IndustrialContent.brick,5);
        case 4->ItemStack.with(Items.copper,30,Items.lead,20,IndustrialContent.castings,5);
        case 5->ItemStack.with(Items.copper,40,Items.lead,20,IndustrialContent.steel,5);
        default->throw new IllegalArgumentException("research node");
    };}
    public static boolean known(int node){var c=PartOneState.readCampaign();return node>=0&&node<6&&c!=null&&(c.research()&(1<<node))!=0;}
    static boolean paymentContext(){
        return Vars.state!=null&&Vars.state.isGame()&&!Vars.state.gameOver&&PartOneState.valid()&&PartOnePolicy.valid()&&Vars.state.rules.defaultTeam.core()!=null&&PartOneTravel.transactionsReady();
    }
    public static boolean hasPaymentBase(){return paymentContext()&&PartOneSupplies.ready();}
    public record Check(String reason,int missingParents,mindustry.type.ItemSeq missing){public boolean ready(){return reason.equals("ready");}}
    public static mindustry.type.ItemSeq shortfall(ItemStack[] costs){
        var result=new mindustry.type.ItemSeq();var core=Vars.state.rules.defaultTeam.core();
        if(core==null)return result;
        for(var s:costs){int missing=s.amount-core.items.get(s.item);if(missing>0)result.add(s.item,missing);}return result;
    }
    public static Check check(int node){
        var empty=new mindustry.type.ItemSeq();
        if(node<0||node>=6)return new Check("invalid",0,empty);
        if(known(node))return new Check("known",0,empty);
        if(PartOneSupplies.pending())return new Check("saving",0,empty);
        if(!PartOneTravel.transactionsReady())return new Check("transfer",0,empty);
        if(!hasPaymentBase())return new Check("base",0,empty);
        int parents=PARENTS[node]&~PartOneState.readCampaign().research();
        if(parents!=0)return new Check("parents",parents,empty);
        var missing=shortfall(cost(node));return new Check(missing.total>0?"materials":"ready",0,missing);
    }
    public static boolean canResearch(int node){
        return check(node).ready();
    }
    public static synchronized boolean research(int node){
        if(!canResearch(node))return false;
        Vars.state.rules.defaultTeam.core().items.remove(cost(node));
        // A persistence failure leaves an explicit pending receipt; it never blindly refunds or repays.
        boolean committed=PartOneState.commitResearch(node);PartOnePolicy.apply();return committed;
    }
}
