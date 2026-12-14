package blackstart.campaign;

import mindustry.content.Items;
import mindustry.content.TechTree;
import mindustry.type.ItemStack;
import mindustry.type.Planet;
import blackstart.industry.IndustrialContent;

/** Engine TechTree bridge for the placeholder 铁垣 campaign; no art or block behavior changes. */
public final class BlackstartTechTree {
    public static TechTree.TechNode root;

    public static void install(Planet planet){
        if(root!=null||planet==null)return;
        try{
            root=TechTree.nodeRoot("iron-wall",planet,()->{
                TechTree.node(IndustrialContent.reductionFurnace,cost(Items.copper,50,Items.lead,30),()->{
                    TechTree.node(IndustrialContent.brickKiln,cost(Items.copper,40,Items.lead,20),()->{
                        TechTree.node(IndustrialContent.industrialDepot,cost(Items.copper,60,Items.lead,30),()->{
                            TechTree.node(IndustrialContent.steelFurnace,cost(Items.copper,120,Items.lead,80,Items.graphite,60),()->{});
                        });
                    });
                    TechTree.node(IndustrialContent.castingTable,cost(Items.copper,40,Items.lead,20,Items.graphite,10),()->{});
                });
            });
            planet.techTree=root;
        }catch(Throwable ignored){
            // Headless/content-init ordering can reject a late engine tree; the data DAG remains authoritative.
            root=null;
        }
    }
    private static ItemStack[] cost(Object... pairs){
        ItemStack[] out=new ItemStack[pairs.length/2];
        for(int i=0;i<out.length;i++)out[i]=new ItemStack((mindustry.type.Item)pairs[i*2],(Integer)pairs[i*2+1]);
        return out;
    }
    private BlackstartTechTree(){}
}
