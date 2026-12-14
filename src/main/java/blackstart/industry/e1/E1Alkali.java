package blackstart.industry.e1;

import arc.graphics.Color;
import blackstart.electric.ElectricContent;
import blackstart.steam.SteamContent;
import blackstart.industry.e1.E1RecipeRegistry.ItemAmount;
import blackstart.industry.e1.E1Steel.Fluid;
import blackstart.industry.e1.E1Steel.Recipe;
import java.util.List;
import java.util.Map;
import mindustry.content.Liquids;
import mindustry.type.*;

/** Industrial-yard game batches. All flow quantities refer to the native game tanks. */
public final class E1Alkali {
    private E1Alkali() {}
    public static Item salt, bleachingSalt;
    public static Liquid caustic, chlorine, hydrogen, chlorideWater;
    private static Map<String, Recipe> recipes = Map.of();
    static Recipe recipe(String id) { return recipes.get(id); }

    private static Item solid(String name, String color) {
        var item = new Item("e1-" + name, Color.valueOf(color));
        item.alwaysUnlocked = true;
        return item;
    }

    private static Liquid fluid(String name, String color, boolean gas) {
        var liquid = new Liquid("e1-" + name, Color.valueOf(color));
        liquid.gas = gas;
        liquid.alwaysUnlocked = true;
        return liquid;
    }

    static void loadRecipes() {
        salt = solid("salt", "ded9cf");
        bleachingSalt = solid("bleaching-salt", "c4cd9d");
        caustic = fluid("caustic", "a4bacb", false);
        chlorine = fluid("chlorine", "afba65", true);
        hydrogen = fluid("hydrogen", "b7ccdd", true);
        chlorideWater = fluid("chloride-water", "7c9588", false);
        var brine = new Recipe("e1-r22", List.of(new ItemAmount(salt,4)), List.of(),
            List.of(new Fluid(Liquids.water,12)),
            List.of(new Fluid(caustic,8), new Fluid(chlorine,4), new Fluid(hydrogen,2)), 8,640);
        var treatment = new Recipe("e1-r23", List.of(new ItemAmount(E1Materials.lime,2)),
            List.of(new ItemAmount(bleachingSalt,2)), List.of(new Fluid(chlorine,4), new Fluid(Liquids.water,4)),
            List.of(new Fluid(chlorideWater,4)), 4,80);
        var heat = new Recipe("e1-r24", List.of(),List.of(),
            List.of(new Fluid(hydrogen,2),new Fluid(SteamContent.feedwater,8)),List.of(new Fluid(SteamContent.steam,8)),4,0);
        var recover = new Recipe("e1-r31c", List.of(), List.of(new ItemAmount(salt,2),new ItemAmount(E1Materials.treatmentResidue,4)),
            List.of(new Fluid(chlorideWater,24)),List.of(new Fluid(Liquids.water,12)),8,240);
        var clean = new Recipe("e1-r31d", List.of(new ItemAmount(bleachingSalt,1)),List.of(new ItemAmount(E1Materials.treatmentResidue,1)),
            List.of(new Fluid(Liquids.water,24)),List.of(new Fluid(SteamContent.feedwater,22)),8,80);
        recipes = Map.of(brine.id(), brine,treatment.id(), treatment,heat.id(), heat,recover.id(), recover,clean.id(), clean);
        for (var recipe : recipes.values()) E1Steel.checkFuelBudget(recipe);
    }

    static void loadBlocks() {
        var plate = E1Content.plate;
        var glass = E1Materials.glass;
        var ceramic = E1Content.ceramic;
        var parts = SteamContent.mechanicalParts;
        E1Materials.register("chloralkali",1<<26,new E1HotPlant("e1-chloralkali","chloralkali",5,"e1-r22"),
            Category.crafting,List.of("glassworks","ceramic_kiln"),ItemStack.with(plate,100,glass,40,ceramic,40,ElectricContent.motor,4));
        E1Materials.register("gas_treatment",1<<27,new E1HotPlant("e1-gas-treatment","gas_treatment",4,"e1-r23"),
            Category.crafting,List.of("chloralkali","limekiln"),ItemStack.with(plate,40,glass,20,parts,20));
        E1Materials.register("hydrogen_burner",1<<28,new E1HotPlant("e1-hydrogen-burner","hydrogen_burner",3,"e1-r24"),
            Category.crafting,List.of("chloralkali"),ItemStack.with(plate,30,ceramic,20,parts,16));
        E1Deposits.loadSalt();
    }
}
