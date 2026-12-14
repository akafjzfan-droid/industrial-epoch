package blackstart.industry.e1;

import arc.graphics.Color;
import blackstart.electric.ElectricContent;
import blackstart.industry.IndustrialContent;
import blackstart.steam.SteamContent;
import java.util.List;
import java.util.Map;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import static blackstart.industry.e1.E1RecipeRegistry.ItemAmount;
import static blackstart.industry.e1.E1Steel.Fluid;
import static blackstart.industry.e1.E1Steel.Recipe;

/** E1-05 game quantities. Native oil and water are the input feedstocks. */
public final class E1Oil {
    private E1Oil() {}

    public static Liquid lightOil, heavyOil, lubricant, oilyWater;
    public static Item engine;
    public static E1HotPlant refinery, engineworks, gearworks, waterTreatment;
    public static E1FuelGenerator fuelgen;
    private static Map<String,Recipe> recipes=Map.of();

    static Recipe recipe(String id) { return recipes.get(id); }

    private static Liquid medium(String name, String color) {
        Liquid liquid = new Liquid("e1-" + name, Color.valueOf(color));
        liquid.alwaysUnlocked = true;
        return liquid;
    }

    /** Potential GE of fuel outputs. The share carried by effluent comes from spent lubricant.
     * 24 LU of effluent can yield only 4 LU of heavy fuel. The effluent itself is never a generator fuel. */
    static double recoverablePerLU(Liquid liquid) {
        if (liquid == Liquids.oil || liquid == lightOil) return 400;
        if (liquid == heavyOil || liquid == lubricant) return 320;
        if (liquid == oilyWater) return 4d * 320 / 24;
        return 0;
    }

    static void load() {
        lightOil = medium("light-oil", "d6b16d");
        heavyOil = medium("heavy-oil", "705448");
        lubricant = medium("lubricant", "a0ad70");
        oilyWater = medium("oily-water", "6b8078");
        engine = new Item("e1-engine", Color.valueOf("98a0aa"));
        engine.alwaysUnlocked = true;
        E1Alkali.loadRecipes();
        E1Alumina.loadRecipes();
        E1Aluminium.loadRecipes();

        var plate = E1Content.plate;
        var gear = E1Content.gear;
        var parts = SteamContent.mechanicalParts;
        var motor = ElectricContent.motor;
        var glass = E1Materials.glass;

        Recipe distillation = new Recipe("e1-r19",
            List.of(new ItemAmount(Items.coal,2)), List.of(),
            List.of(new Fluid(Liquids.oil,100)),
            List.of(new Fluid(lightOil,40),new Fluid(heavyOil,35),new Fluid(lubricant,15),new Fluid(E1Steel.tar,10)),
            10,300);
        Recipe assembly = new Recipe("e1-r20",
            List.of(new ItemAmount(plate,8),new ItemAmount(gear,4),new ItemAmount(parts,8)), List.of(new ItemAmount(engine,1)),
            List.of(new Fluid(lubricant,4),new Fluid(Liquids.water,12)), List.of(new Fluid(oilyWater,16)),
            12,360);
        Recipe machining = new Recipe("e1-r21",
            List.of(new ItemAmount(IndustrialContent.steel,6)), List.of(new ItemAmount(gear,5),new ItemAmount(E1Content.steelScrap,1)),
            List.of(new Fluid(lubricant,2),new Fluid(Liquids.water,6)), List.of(new Fluid(oilyWater,8)),
            6,240);
        Recipe separation = new Recipe("e1-r31a",
            List.of(), List.of(new ItemAmount(E1Materials.treatmentResidue,2)),
            List.of(new Fluid(oilyWater,24)), List.of(new Fluid(Liquids.water,18),new Fluid(heavyOil,4)),
            8,160);
        recipes = Map.of(distillation.id(),distillation, assembly.id(),assembly,
            machining.id(),machining, separation.id(),separation);
        for (var r : recipes.values()) E1Steel.checkFuelBudget(r);

        refinery = plant("refinery",6,1<<21,List.of("glassworks","roller"),
                ItemStack.with(plate,120,glass,40,E1Materials.cement,60,motor,6),distillation);
        engineworks = plant("engineworks",5,1<<22,List.of("refinery","gearworks"),
                ItemStack.with(plate,80,gear,24,motor,4),assembly);
        gearworks = plant("lubricated_gearworks",5,1<<23,List.of("refinery","gearworks"),
                ItemStack.with(plate,80,gear,20,motor,4),machining);
        waterTreatment = new E1HotPlant("e1-water-treatment","water_treatment",5,separation.id(),"e1-r31b","e1-r31c","e1-r31d");
        E1Materials.register("water_treatment",1<<24,waterTreatment,Category.crafting,List.of("refinery"),ItemStack.with(plate,60,glass,30,motor,3));
        fuelgen = new E1FuelGenerator("e1-fuelgen");
        E1Materials.register("fuelgen",1<<25,fuelgen,Category.power,List.of("engineworks","wireworks"),
                ItemStack.with(engine,2,plate,80,E1Content.wire,80,E1Content.ceramic,20));
    }

    private static E1HotPlant plant(String key,int size,int bit,List<String> parents,ItemStack[] bill,Recipe r) {
        E1HotPlant plant = new E1HotPlant("e1-"+key.replace('_','-'),key,size,r.id());
        E1Materials.register(key,bit,plant,Category.crafting,parents,bill);
        return plant;
    }
}

