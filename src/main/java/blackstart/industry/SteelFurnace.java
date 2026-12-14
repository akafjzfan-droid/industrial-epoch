package blackstart.industry;

import mindustry.content.Items;
import mindustry.type.ItemStack;
import mindustry.world.blocks.production.GenericCrafter;

/** No-power fuel steel furnace (B02 first steel, PR04 direction). */
public class SteelFurnace extends GenericCrafter {
    public SteelFurnace(String name){
        super(name);
        drawer=new IndustrialVisuals.ProcessDrawer();
        size=3;
        health=320;
        itemCapacity=40;
        craftTime=120f;
        update=true;
        hasItems=true;
        hasPower=false;
        hasLiquids=false;
        outputItems=new ItemStack[]{
            new ItemStack(IndustrialContent.steel,1),
            new ItemStack(IndustrialContent.furnaceSlag,1)
        };
        consumeItem(IndustrialContent.pigIron,2);
        consumeItem(Items.coal,2);
    }
    public class SteelBuild extends GenericCrafterBuild {
        @Override public void display(arc.scene.ui.layout.Table table){
            super.display(table);table.row();table.label(()->GenericCrafterDiagnostics.describe(this)).width(340).wrap().left();
        }
        @Override public void offload(mindustry.type.Item item){
            super.offload(item);
            blackstart.campaign.InitialChapter.produced(this,item,1);
        }
    }
}

