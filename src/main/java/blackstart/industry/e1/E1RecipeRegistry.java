package blackstart.industry.e1;

import java.util.List;
import mindustry.content.Items;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import blackstart.steam.SteamContent;
import blackstart.process.ProcessContent;
import blackstart.electric.ElectricContent;
import blackstart.industry.IndustrialContent;

/** Fixed, versioned recipe values. Lists are immutable and native stacks are fresh copies. */
public final class E1RecipeRegistry {
    private E1RecipeRegistry(){}
    public record ItemAmount(Item item,int amount){
        public ItemAmount{if(item==null||amount<=0)throw new IllegalArgumentException("invalid recipe item");}
    }
    public record Definition(String id,int revision,List<ItemAmount> inputs,List<ItemAmount> outputs,
                             double seconds,double steamLU,double waterLU,double energyGE){
        public Definition{
            inputs=List.copyOf(inputs);outputs=List.copyOf(outputs);
            if(id==null||revision!=1||!Double.isFinite(seconds)||seconds<0||!Double.isFinite(steamLU)||steamLU<0
                ||!Double.isFinite(waterLU)||waterLU<0||!Double.isFinite(energyGE)||energyGE<0)throw new IllegalArgumentException("invalid recipe");
        }
    }
    private static List<Definition> definitions=List.of();
    public static void load(){
        definitions=List.of(
            new Definition("e1-r01",1,List.of(new ItemAmount(Items.copper,4)),List.of(new ItemAmount(E1Content.wire,8)),4,24,6,0),
            new Definition("e1-r02",1,List.of(new ItemAmount(blackstart.industry.IndustrialContent.clay,4),new ItemAmount(Items.sand,2),new ItemAmount(Items.coal,1)),List.of(new ItemAmount(E1Content.ceramic,4)),6,0,0,0),
            new Definition("e1-r03",1,List.of(new ItemAmount(E1Content.wire,8),new ItemAmount(E1Content.ceramic,2)),List.of(new ItemAmount(ProcessContent.winding,1)),0,0,0,40),
            new Definition("e1-r34",1,List.of(new ItemAmount(SteamContent.mechanicalParts,2),new ItemAmount(ProcessContent.winding,1)),List.of(new ItemAmount(ElectricContent.motor,1)),0,0,0,80),
            new Definition("e1-r04",1,List.of(new ItemAmount(IndustrialContent.steel,4)),List.of(new ItemAmount(E1Content.plate,4)),4,0,0,120),
            new Definition("e1-r05",1,List.of(new ItemAmount(IndustrialContent.steel,3)),List.of(new ItemAmount(E1Content.gear,2),new ItemAmount(E1Content.steelScrap,1)),4,0,0,120),
            new Definition("e1-r06",1,List.of(new ItemAmount(E1Content.steelScrap,8),new ItemAmount(Items.coal,2)),List.of(new ItemAmount(IndustrialContent.steel,7),new ItemAmount(IndustrialContent.furnaceSlag,1)),8,0,0,0),
            new Definition("e1-r07",1,List.of(new ItemAmount(E1Materials.limestone,4)),List.of(new ItemAmount(E1Materials.aggregate,4)),4,0,0,80),
            new Definition("e1-r08",1,List.of(new ItemAmount(E1Materials.limestone,4),new ItemAmount(Items.coal,2)),List.of(new ItemAmount(E1Materials.lime,3)),6,0,0,0),
            new Definition("e1-r09",1,List.of(new ItemAmount(IndustrialContent.clay,4),new ItemAmount(E1Materials.bauxite,2),new ItemAmount(Items.coal,2)),List.of(new ItemAmount(E1Materials.refractory,4)),8,0,0,0),
            new Definition("e1-r10",1,List.of(new ItemAmount(E1Materials.limestone,6),new ItemAmount(IndustrialContent.clay,2),new ItemAmount(Items.coal,2)),List.of(new ItemAmount(E1Materials.clinker,6)),8,0,0,160),
            new Definition("e1-r11",1,List.of(new ItemAmount(E1Materials.clinker,6),new ItemAmount(E1Materials.gypsum,1)),List.of(new ItemAmount(E1Materials.cement,6)),4,0,0,120),
            new Definition("e1-r12",1,List.of(new ItemAmount(Items.sand,6),new ItemAmount(E1Materials.sodaAsh,2),new ItemAmount(E1Materials.lime,1),new ItemAmount(Items.coal,2)),List.of(new ItemAmount(E1Materials.glass,6)),8,0,0,0),
            new Definition("e1-r29",1,List.of(new ItemAmount(E1Materials.copperScrap,8)),List.of(new ItemAmount(Items.copper,7),new ItemAmount(E1Materials.treatmentResidue,1)),6,0,0,180),
            new Definition("e1-r30",1,List.of(new ItemAmount(IndustrialContent.furnaceSlag,8)),List.of(new ItemAmount(E1Materials.aggregate,6),new ItemAmount(E1Materials.treatmentResidue,2)),6,0,0,120),
            new Definition("e1-r33",1,List.of(new ItemAmount(Items.copper,5)),List.of(new ItemAmount(E1Content.wire,8),new ItemAmount(E1Materials.copperScrap,1)),3,24,6,0));
    }
    public static Definition find(String id,int revision){
        for(var definition:definitions)if(definition.revision()==revision&&definition.id().equals(id))return definition;
        return null;
    }
    public static List<Definition> definitions(){return definitions;}
    public static ItemStack[] items(List<ItemAmount> amounts){
        ItemStack[] result=new ItemStack[amounts.size()];
        for(int i=0;i<result.length;i++)result[i]=new ItemStack(amounts.get(i).item(),amounts.get(i).amount());
        return result;
    }
}
