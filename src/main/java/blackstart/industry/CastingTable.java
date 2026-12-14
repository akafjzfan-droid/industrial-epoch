package blackstart.industry;

import mindustry.content.Items;
import mindustry.type.ItemStack;
import mindustry.world.blocks.production.GenericCrafter;

/** No-power primary forming: pig iron is remelted and cast into simple parts. */
public class CastingTable extends GenericCrafter {
    public CastingTable(String name){
        super(name);
        drawer=new IndustrialOperationDraw(false);
        size=2;
        health=160;
        craftTime=120f;
        update=true;
        hasItems=true;
        buildType=CastingBuild::new;
        hasPower=false;
        hasLiquids=false;
        outputItem=new ItemStack(IndustrialContent.castings,2);
        consumeItem(IndustrialContent.pigIron,2);
        consumeItem(Items.coal,1);
    }
    public class CastingBuild extends GenericCrafterBuild {
        @Override public void display(arc.scene.ui.layout.Table table){
            super.display(table);table.row();table.label(()->GenericCrafterDiagnostics.describe(this)).width(340).wrap().left();
        }
        @Override public void offload(mindustry.type.Item item){
            super.offload(item);
            blackstart.campaign.FoundryChapter.produced(this,item,1);
        }
    }
}
