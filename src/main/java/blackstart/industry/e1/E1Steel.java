package blackstart.industry.e1;

import arc.graphics.Color;
import blackstart.electric.ElectricContent;
import blackstart.industry.IndustrialContent;
import blackstart.steam.SteamContent;
import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static blackstart.industry.e1.E1RecipeRegistry.ItemAmount;

/** Standard-world coke, fuel recovery and steelmaking. Quantities are game units per paid batch. */
public final class E1Steel {
    private E1Steel() {}

    public static Item coke;
    public static Liquid fuelGas, tar;
    public static E1HotPlant cokery, gasBoiler, tarBurner, blastFurnace, openHearth;

    public record Fluid(Liquid liquid, double amount) {
        public Fluid {
            Objects.requireNonNull(liquid);
            if (!Double.isFinite(amount) || amount <= 0) throw new IllegalArgumentException("invalid LU");
        }
    }
    public record Recipe(String id, List<ItemAmount> inputs, List<ItemAmount> outputs,
                         List<Fluid> fluidInputs, List<Fluid> fluidOutputs, double seconds, double energyGE) {
        public Recipe {
            inputs=List.copyOf(inputs);
            outputs=List.copyOf(outputs);
            fluidInputs=List.copyOf(fluidInputs);
            fluidOutputs=List.copyOf(fluidOutputs);
            if (!Double.isFinite(seconds) || seconds<=0 || !Double.isFinite(energyGE) || energyGE<0)
                throw new IllegalArgumentException("invalid work or energy");
        }
    }

    private static Map<String,Recipe> recipes=Map.of();
    public static Recipe recipe(String id) { if(id==null)return null;
        Recipe steel=recipes.get(id);
        if (steel != null) return steel;
        Recipe oil = E1Oil.recipe(id);
        if (oil != null) return oil;
        Recipe alkali = E1Alkali.recipe(id);
        if (alkali != null) return alkali;
        Recipe alumina=E1Alumina.recipe(id);
        if (alumina != null) return alumina;
        return "e1-r28".equals(id) ? E1Motors.assembly : E1Aluminium.recipe(id); }

    // Frozen R0 energy budget. SteamDynamo in the inherited product can generate at most 20 GE per LU of process steam.
    public static final int COAL_GE=2400, COKE_GE=1800, GAS_GE_PER_LU=100, TAR_GE_PER_LU=120, STEAM_GE_PER_LU=20;

    /** Chemical fuel budget and recoverable work in steam. Ordinary solids and water carry zero fuel budget. */
    private static double recoverableGE(List<ItemAmount> solids, List<Fluid> fluids) {
        double ge=0;
        for (var stack:solids) {
            if (stack.item()==Items.coal) ge+=stack.amount()*COAL_GE;
            if (stack.item()==coke) ge+=stack.amount()*COKE_GE;
        }
        for (var stack:fluids) {
            ge += stack.amount() * E1Oil.recoverablePerLU(stack.liquid());
            if (stack.liquid()==E1Alkali.hydrogen) ge+=stack.amount()*100;
            if (stack.liquid()==fuelGas) ge+=stack.amount()*GAS_GE_PER_LU;
            if (stack.liquid()==tar) ge+=stack.amount()*TAR_GE_PER_LU;
            if (stack.liquid()==SteamContent.steam) ge+=stack.amount()*STEAM_GE_PER_LU;
        }
        return ge;
    }

    static void load() {
        coke=new Item("e1-coke",Color.valueOf("4f5359")); coke.alwaysUnlocked=true;
        fuelGas=new Liquid("e1-fuel-gas",Color.valueOf("d2b983")); fuelGas.gas=true; fuelGas.alwaysUnlocked=true;
        tar=new Liquid("e1-tar",Color.valueOf("665463")); tar.alwaysUnlocked=true;
        var pig=IndustrialContent.pigIron;
        var steel=IndustrialContent.steel;
        var slag=IndustrialContent.furnaceSlag;
        var lime=E1Materials.lime;
        var water=SteamContent.feedwater;
        var steam=SteamContent.steam;
        var none=List.<ItemAmount>of();
        var dry=List.<Fluid>of();
        var cokeBatch=new Recipe("e1-r13",List.of(item(Items.coal,10)),List.of(item(coke,6)),dry,
                List.of(fluid(fuelGas,24),fluid(tar,12)),12,120);
        var gasHeat=new Recipe("e1-r14",none,none,List.of(fluid(fuelGas,12),fluid(water,48)),List.of(fluid(steam,48)),6,0);
        var tarHeat=new Recipe("e1-r15",none,none,List.of(fluid(tar,12),fluid(water,48)),List.of(fluid(steam,48)),8,0);
        var blast=new Recipe("e1-r16",List.of(item(IndustrialContent.ironOre,18),item(coke,6),item(lime,3)),
                List.of(item(pig,12),item(slag,6)),dry,List.of(fluid(fuelGas,12)),6,240);
        var scrapHeat=new Recipe("e1-r17",List.of(item(pig,10),item(E1Content.steelScrap,2),item(lime,2)),
                List.of(item(steel,10),item(slag,2)),List.of(fluid(fuelGas,12)),dry,10,200);
        var pigHeat=new Recipe("e1-r18",List.of(item(pig,12),item(lime,2)),
                List.of(item(steel,10),item(slag,3)),List.of(fluid(fuelGas,16)),dry,12,240);
        recipes=Map.of(cokeBatch.id(),cokeBatch,gasHeat.id(),gasHeat,tarHeat.id(),tarHeat,blast.id(),blast,
                scrapHeat.id(),scrapHeat,pigHeat.id(),pigHeat);

        for (Recipe recipe : recipes.values()) checkFuelBudget(recipe);

        var plate=E1Content.plate;
        var motor=ElectricContent.motor;
        var parts=SteamContent.mechanicalParts;
        var lining=E1Materials.refractory;
        var glass=E1Materials.glass;
        var cement=E1Materials.cement;
        cokery=plant("cokery",5,1<<16,List.of("refractory_kiln","glassworks"),
                ItemStack.with(lining,80,plate,80,motor,4,glass,20),"e1-r13");
        gasBoiler=plant("gas_boiler",4,1<<17,List.of("cokery"),
                ItemStack.with(plate,60,parts,30,glass,12),"e1-r14");
        tarBurner=plant("tar_burner",4,1<<18,List.of("cokery"),
                ItemStack.with(lining,40,plate,40,parts,16),"e1-r15");
        blastFurnace=plant("blast_furnace",6,1<<19,List.of("cokery","limekiln"),
                ItemStack.with(lining,100,plate,120,cement,80,motor,4),"e1-r16");
        openHearth=plant("open_hearth",6,1<<20,List.of("blast_furnace"),
                ItemStack.with(lining,100,plate,100,cement,60,motor,4),"e1-r18","e1-r17");
    }
    static void checkFuelBudget(Recipe recipe) {
        double input = recoverableGE(recipe.inputs(),recipe.fluidInputs()) + recipe.energyGE();
        double output = recoverableGE(recipe.outputs(),recipe.fluidOutputs());
        if(output>input)throw new IllegalStateException("Positive net fuel budget in "+recipe.id());
    }

    private static ItemAmount item(Item item,int count) { return new ItemAmount(item,count); }
    private static Fluid fluid(Liquid liquid,double amount) { return new Fluid(liquid,amount); }

    private static E1HotPlant plant(String key,int size,int bit,List<String> parents,ItemStack[] cost,String... ids) {
        var block=new E1HotPlant("e1-"+key.replace('_','-'),key,size,ids);
        E1Materials.register(key,bit,block,Category.crafting,parents,cost);
        return block;
    }
}

