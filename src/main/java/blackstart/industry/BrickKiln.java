package blackstart.industry;

import mindustry.content.Items;
import mindustry.type.ItemStack;
import mindustry.world.blocks.production.GenericCrafter;

/** No-power clay kiln: the first fired building material in the C01/C02 bootstrap. */
public class BrickKiln extends GenericCrafter {
    public BrickKiln(String name){
        super(name);
        drawer=new IndustrialOperationDraw(true);
        size=2;
        health=180;
        craftTime=120f;
        update=true;
        hasItems=true;
        buildType=KilnBuild::new;
        hasPower=false;
        hasLiquids=false;
        outputItem=new ItemStack(IndustrialContent.brick,2);
        consumeItem(IndustrialContent.clay,2);
        consumeItem(Items.coal,1);
    }
    public class KilnBuild extends GenericCrafterBuild {
        @Override public void display(arc.scene.ui.layout.Table table){
            super.display(table);table.row();table.label(()->GenericCrafterDiagnostics.describe(this)).width(340).wrap().left();
        }
        @Override public void offload(mindustry.type.Item item){
            super.offload(item);
            blackstart.campaign.FoundryChapter.produced(this,item,1);
        }
    }
}
