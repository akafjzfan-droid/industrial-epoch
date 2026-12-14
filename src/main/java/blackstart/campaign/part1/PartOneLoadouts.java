package blackstart.campaign.part1;

import blackstart.industry.IndustrialContent;
import mindustry.content.Blocks;
import mindustry.type.ItemSeq;

/** Carry-only prices after content initialization; deployment is quoted separately by PartOneTravel. */
public final class PartOneLoadouts {
    private PartOneLoadouts(){}

    /** A new mutable copy of the unchanged minimum cargo. Non-travel destinations return empty. */
    public static ItemSeq minimum(int destination){
        ItemSeq carry=new ItemSeq();
        carry.add(PartOneTravel.minimum(destination));
        return carry;
    }

    /** Optional purchased cargo: minimum plus the defensive materials, never a free arrival grant. */
    public static ItemSeq recommended(int destination){
        ItemSeq carry=minimum(destination);
        if(destination==1||destination==2){carry.add(defenseExtra());carry.add(processExtra(destination));}
        return carry;
    }

    /** Four initial workshop batches need raw feedstock when Easy folds out the casting table. */
    public static ItemSeq processExtra(int destination){
        ItemSeq extra=new ItemSeq();var plan=blackstart.process.ProcessRecipes.current();
        if(destination==1&&plan!=null&&plan.workshop()==blackstart.process.ProcessRecipes.Recipe.WORKSHOP_EASY){
            for(var s:plan.workshop().inputs())if(s.item==IndustrialContent.pigIron||s.item==mindustry.content.Items.coal)extra.add(s.item,4*s.amount);
        }
        return extra;
    }

    /** One field gun, ten steel ammunition items and two large copper walls, at actual build costs. */
    public static ItemSeq defenseExtra(){
        ItemSeq extra=new ItemSeq();
        extra.add(IndustrialContent.fieldGun.requirements);
        extra.add(IndustrialContent.steel,10);
        extra.add(Blocks.copperWallLarge.requirements);
        extra.add(Blocks.copperWallLarge.requirements);
        return extra;
    }
}
