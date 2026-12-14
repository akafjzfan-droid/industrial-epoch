package blackstart.industry.e1;

import arc.graphics.Color;
import blackstart.electric.ElectricContent;
import blackstart.industry.e1.E1RecipeRegistry.ItemAmount;
import blackstart.industry.e1.E1Steel.Fluid;
import blackstart.industry.e1.E1Steel.Recipe;
import blackstart.steam.SteamContent;
import java.util.List;
import java.util.Map;
import mindustry.content.Liquids;
import mindustry.type.*;

/** Game quantities per metered batch on the standard industrial yard. */
final class E1Alumina {
    private E1Alumina() {}
    static Item alumina, redMud;
    static Liquid spentLiquor;
    private static Map<String, Recipe> recipes = Map.of();
    static Recipe recipe(String id) { return recipes.get(id); }

    static void loadRecipes() {
        alumina = new Item("e1-alumina", Color.valueOf("e0ddd3"));
        redMud = new Item("e1-red-mud", Color.valueOf("ad6151"));
        spentLiquor = new Liquid("e1-alkaline-liquor", Color.valueOf("979d82"));
        alumina.alwaysUnlocked = redMud.alwaysUnlocked = spentLiquor.alwaysUnlocked = true;
        var refine = new Recipe("e1-r25",List.of(new ItemAmount(E1Materials.bauxite,8)),
            List.of(new ItemAmount(alumina,4),new ItemAmount(redMud,4)),
            List.of(new Fluid(E1Alkali.caustic,2),new Fluid(Liquids.water,12),new Fluid(SteamContent.steam,24)),
            List.of(new Fluid(spentLiquor,12),new Fluid(Liquids.water,6)),12,240);
        var recover = new Recipe("e1-r31b",List.of(new ItemAmount(E1Materials.lime,2)),
            List.of(new ItemAmount(E1Materials.treatmentResidue,4)),List.of(new Fluid(spentLiquor,24)),
            List.of(new Fluid(E1Alkali.caustic,2),new Fluid(Liquids.water,16)),8,240);
        var stabilize = new Recipe("e1-r32",List.of(new ItemAmount(redMud,8),new ItemAmount(E1Materials.cement,2)),
            List.of(new ItemAmount(E1Materials.treatmentResidue,10)),List.of(),List.of(),8,120);
        recipes = Map.of(refine.id(),refine,recover.id(),recover,stabilize.id(),stabilize);
        for (var recipe : recipes.values()) E1Steel.checkFuelBudget(recipe);
    }

    static void loadBlocks() {
        E1Materials.register("alumina_refinery",1<<29,
            new E1HotPlant("e1-alumina-refinery","alumina_refinery",6,"e1-r25"),Category.crafting,
            List.of("chloralkali"),ItemStack.with(E1Content.plate,100,E1Materials.cement,80,ElectricContent.motor,4));
        E1Materials.register("waste_stabilizer",1<<30,
            new E1HotPlant("e1-waste-stabilizer","waste_stabilizer",4,"e1-r32"),Category.crafting,
            List.of("alumina_refinery"),ItemStack.with(E1Content.plate,40,E1Materials.cement,40,ElectricContent.motor,2));
    }
}
