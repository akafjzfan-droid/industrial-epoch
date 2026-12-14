package blackstart.industry.e1;

import arc.graphics.Color;
import blackstart.electric.ElectricContent;
import blackstart.industry.e1.E1RecipeRegistry.ItemAmount;
import blackstart.industry.e1.E1Steel.Fluid;
import blackstart.industry.e1.E1Steel.Recipe;
import java.util.List;
import java.util.Map;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;

/** E1 standard yard. Recipes use game items, LU and grid energy per completed batch. */
final class E1Aluminium {
    private E1Aluminium() {}
    static Item cryolite, carbonAnode, aluminium;
    private static Map<String, Recipe> recipes=Map.of();
    static Recipe recipe(String id){return recipes.get(id);}

    static void loadRecipes(){
        cryolite=new Item("e1-cryolite", Color.valueOf("b5d9d8"));
        carbonAnode=new Item("e1-carbon-anode", Color.valueOf("66666b"));
        aluminium=new Item("e1-aluminium", Color.valueOf("bbcad4"));
        cryolite.alwaysUnlocked=carbonAnode.alwaysUnlocked=aluminium.alwaysUnlocked=true;
        var bake=new Recipe("e1-r26", List.of(new ItemAmount(E1Steel.coke,4)),List.of(new ItemAmount(carbonAnode,2)),
            List.of(new Fluid(E1Steel.tar,4)),List.of(),8,160);
        var smelt=new Recipe("e1-r27",List.of(new ItemAmount(E1Alumina.alumina,4),new ItemAmount(carbonAnode,1),new ItemAmount(cryolite,1)),
            List.of(new ItemAmount(aluminium,2)),List.of(),List.of(),10,1200);
        recipes=Map.of(bake.id(),bake,smelt.id(),smelt);
        for(var r:recipes.values()) E1Steel.checkFuelBudget(r);
    }
    static void loadBlocks(){
        E1Materials.register("anodeworks",1L<<31,new E1HotPlant("e1-anodeworks","anodeworks",4,"e1-r26"),Category.crafting,
            List.of("cokery"),ItemStack.with(E1Materials.refractory,40,E1Content.plate,40,ElectricContent.motor,2));
        E1Materials.register("aluminium_smelter",1L<<32,new E1HotPlant("e1-aluminium-smelter","aluminium_smelter",6,"e1-r27"),Category.crafting,
            List.of("alumina_refinery","anodeworks"),ItemStack.with(E1Materials.refractory,100,E1Content.plate,120,E1Content.wire,100,E1Content.ceramic,60));
        E1Materials.register("foundation_aluminium",1L<<33,new E1Materials.Foundation("foundation_aluminium"),Category.defense,
            List.of("aluminium_smelter","cement_mill"),ItemStack.with(E1Materials.cement,4,E1Materials.aggregate,8,aluminium,4));
        E1Deposits.loadCryolite();
    }
}
