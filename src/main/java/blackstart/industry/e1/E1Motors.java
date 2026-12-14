package blackstart.industry.e1;

import arc.graphics.Color;
import blackstart.electric.ElectricContent;
import blackstart.industry.e1.E1RecipeRegistry.ItemAmount;
import blackstart.industry.e1.E1Steel.Recipe;
import blackstart.steam.SteamContent;
import java.util.List;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;

final class E1Motors {
    private E1Motors() {}
    static Recipe assembly;

    static void load(){
        var motor = new Item("e1-power-motor", Color.valueOf("99b7c4"));
        motor.alwaysUnlocked = true;
        assembly = new Recipe("e1-r28",
            List.of(new ItemAmount(SteamContent.mechanicalParts,8),new ItemAmount(E1Content.gear,4),
                new ItemAmount(E1Content.wire,16),new ItemAmount(E1Content.ceramic,4),new ItemAmount(E1Aluminium.aluminium,4)),
            List.of(new ItemAmount(motor,1)),List.of(),List.of(),12,640);
        E1Materials.register("motorworks",1L<<34,new E1HotPlant("e1-motorworks","motorworks",5,assembly.id()),
            Category.crafting,List.of("aluminium_smelter","gearworks","wireworks"),
            ItemStack.with(E1Content.plate,100,E1Content.wire,60,E1Content.ceramic,30,ElectricContent.motor,4));
        var drill = new E1Extractor("e1-industrial-drill","industrial_drill",5,360,
            2 * E1Extractor.DRILL_FACTOR,"extractor.heavy-drill-rated");
        E1Materials.register("industrial_drill",1L<<35,drill,Category.production,List.of("motorworks"),
            ItemStack.with(E1Content.plate,100,E1Content.gear,32,motor,4,E1Aluminium.aluminium,40));
    }
}
