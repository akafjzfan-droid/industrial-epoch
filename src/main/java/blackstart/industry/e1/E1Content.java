package blackstart.industry.e1;

import arc.graphics.Color;
import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import blackstart.industry.IndustrialContent;
import blackstart.steam.SteamContent;
import blackstart.electric.ElectricContent;

/** Append-only content; existing block and item identities are untouched. */
public final class E1Content {
    private E1Content(){}
    public static Item wire,ceramic,plate,gear,steelScrap;
    public static Block wireworks,ceramicKiln,roller,gearworks,remelter,pump,drill;
    public static void load(){
        wire=new Item("e1-wire",Color.valueOf("d69a54"));wire.alwaysUnlocked=true;
        ceramic=new Item("e1-ceramic",Color.valueOf("ded6bf"));ceramic.alwaysUnlocked=true;
        plate=new Item("e1-plate",Color.valueOf("8896a9"));plate.alwaysUnlocked=true;
        gear=new Item("e1-gear",Color.valueOf("9a8b79"));gear.alwaysUnlocked=true;
        steelScrap=new Item("e1-steel-scrap",Color.valueOf("77818c"));steelScrap.alwaysUnlocked=true;
        E1Materials.loadItems();
        E1RecipeRegistry.load();
        wireworks=new E1Wireworks("e1-wireworks");
        wireworks.requirements(Category.crafting,ItemStack.with(IndustrialContent.brick,40,IndustrialContent.castings,30,SteamContent.mechanicalParts,12,Items.copper,20));
        ceramicKiln=new E1CeramicKiln("e1-ceramic-kiln");
        ceramicKiln.requirements(Category.crafting,ItemStack.with(IndustrialContent.brick,50,IndustrialContent.castings,20,Items.copper,10));
        roller=new E1MetalFactory("e1-roller","e1-r04","roller",30);
        roller.requirements(Category.crafting,ItemStack.with(IndustrialContent.steel,50,SteamContent.mechanicalParts,20,ElectricContent.motor,2,Items.copper,30));
        gearworks=new E1MetalFactory("e1-gearworks","e1-r05","gearworks",30);
        gearworks.requirements(Category.crafting,ItemStack.with(IndustrialContent.steel,45,SteamContent.mechanicalParts,20,ElectricContent.motor,2,Items.copper,25));
        remelter=new E1MetalFactory("e1-remelter","e1-r06","remelter",0);
        remelter.requirements(Category.crafting,ItemStack.with(IndustrialContent.brick,60,IndustrialContent.castings,30,IndustrialContent.steel,30,SteamContent.mechanicalParts,12));
        pump=new E1Extractor("e1-pump",true);
        pump.requirements(Category.liquid,ItemStack.with(plate,30,gear,8,ElectricContent.motor,2,SteamContent.mechanicalParts,20));
        drill=new E1Extractor("e1-drill",false);
        drill.requirements(Category.production,ItemStack.with(plate,50,gear,16,ElectricContent.motor,4,SteamContent.mechanicalParts,30));
        E1Materials.loadBlocks();
        E1Profiles.loadModels(E1MaterialPlant::registerContent);
        E1Profiles.loadModels(E1Thermal::load);
    }
}
