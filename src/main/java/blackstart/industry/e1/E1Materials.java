package blackstart.industry.e1;

import arc.graphics.Color;
import blackstart.electric.ElectricContent;
import blackstart.industry.IndustrialContent;
import blackstart.steam.SteamContent;
import java.util.*;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.game.Team;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.Wall;

import static blackstart.industry.e1.E1RecipeRegistry.ItemAmount;

/** E1-03 content and research declarations. Build and research share the same bill of materials. */
public final class E1Materials {
    private E1Materials() {}

    public static Item limestone, gypsum, bauxite, sodaAsh, aggregate, lime, refractory,
            clinker, cement, glass, copperScrap, treatmentResidue;
    public static Block crusher, limekiln, refractoryKiln, cementKiln, cementMill, glassworks,
            foundation, recovery, residueCell;

    record Node(String key, long bit, List<String> parents, Block block, List<ItemAmount> researchCost) {}
    private static final Map<String,Node> nodes = new LinkedHashMap<>();

    public static void loadItems() {
        limestone = item("limestone", "d8d3b6", 2);
        gypsum = item("gypsum", "e7dbd4", 2);
        bauxite = item("bauxite", "ac6750", 2);
        sodaAsh = item("soda-ash", "b0c5c5", 2);
        aggregate = item("aggregate", "9d988e", 0);
        lime = item("lime", "d8d8c9", 0);
        refractory = item("refractory", "b58973", 0);
        clinker = item("clinker", "807d77", 0);
        cement = item("cement", "aba69a", 0);
        glass = item("glass", "95c9c7", 0);
        copperScrap = item("copper-scrap", "ae7850", 0);
        treatmentResidue = item("treatment-residue", "8d7464", 0);
    }

    private static Item item(String key, String color, int hardness) {
        Item result = new Item("e1-" + key, Color.valueOf(color));
        result.alwaysUnlocked = true;
        result.hardness = hardness;
        return result;
    }

    private static Block factory(String key, String recipe, int size) {
        var value = Objects.requireNonNull(E1RecipeRegistry.find(recipe, 1));
        var result = new E1MetalFactory("e1-" + key.replace('_','-'), recipe, key, value.energyGE() / value.seconds());
        result.size = size;
        return result;
    }

    static Block register(String key, long bit, Block block, Category category, List<String> parents, ItemStack[] cost) {
        block.requirements(category, cost);
        // Each new research node in R0 costs two complete construction bills.
        var research = Arrays.stream(cost).map(s -> new ItemAmount(s.item, Math.multiplyExact(s.amount, 2))).toList();
        nodes.put(key, new Node(key, bit, parents, block, research));
        return block;
    }

    public static void loadBlocks() {
        Item plate = E1Content.plate, gear = E1Content.gear, motor = ElectricContent.motor;
        Item parts = SteamContent.mechanicalParts, brick = IndustrialContent.brick, steel = IndustrialContent.steel;
        crusher = register("crusher", 128, factory("crusher", "e1-r07", 4), Category.crafting,
                List.of("gearworks"), ItemStack.with(plate,40, gear,12, motor,2));
        limekiln = register("limekiln", 256, factory("limekiln", "e1-r08", 4), Category.crafting,
                List.of("crusher"), ItemStack.with(brick,80, IndustrialContent.castings,30, parts,15));
        refractoryKiln = register("refractory_kiln", 512, factory("refractory_kiln", "e1-r09", 4), Category.crafting,
                List.of("legacy-brick-kiln"), ItemStack.with(brick,80, steel,40, parts,20));
        cementKiln = register("cement_kiln", 1024, factory("cement_kiln", "e1-r10", 5), Category.crafting,
                List.of("limekiln", "refractory_kiln"), ItemStack.with(refractory,60, plate,60, gear,20, motor,3));
        cementMill = register("cement_mill", 2048, factory("cement_mill", "e1-r11", 4), Category.crafting,
                List.of("cement_kiln"), ItemStack.with(plate,40, gear,16, motor,2));
        glassworks = register("glassworks", 4096, factory("glassworks", "e1-r12", 4), Category.crafting,
                List.of("limekiln"), ItemStack.with(refractory,50, plate,30, parts,20));
        foundation = register("foundation", 8192, new Foundation("foundation"), Category.defense,
                List.of("cement_mill"), ItemStack.with(cement,4, aggregate,8, plate,1));
        recovery = register("recovery", 16384, new E1MetalFactory("e1-recovery", "e1-r29", "recovery", 30, "e1-r30"), Category.crafting,
                List.of("wireworks", "crusher"), ItemStack.with(plate,60, motor,2, gear,12));
        residueCell = register("residue_cell", 32768, new E1ResidueCell("e1-residue-cell"), Category.effect,
                List.of("cement_mill"), ItemStack.with(cement,80, plate,40, Items.lead,40));
        E1Deposits.load();
        E1Steel.load();
        E1Oil.load();
        E1Alkali.loadBlocks();
        E1Alumina.loadBlocks();
        E1Aluminium.loadBlocks();
        E1Motors.load();
    }

    static Node node(String key) { return nodes.get(key); }
    static Collection<Node> allNodes() { return Collections.unmodifiableCollection(nodes.values()); }

    /** Old brick-kiln witness applies at payment time. Removing the already-used kiln does not revoke research. */
    static boolean validMask(long mask) {
        for (var node : nodes.values()) {
            if ((mask & node.bit()) == 0) continue;
            for (String parent : node.parents()) {
                if (parent.equals("legacy-brick-kiln")) continue;
                long parentBit = E1WorldState.keyBit(parent);
                if (parentBit == 0 || (mask & parentBit) == 0) return false;
            }
        }
        return true;
    }

    static final class Foundation extends Wall {
        private final String research;
        Foundation(String key) {
            super("e1-"+key.replace('_','-'));
            research=key;
            size = 2;
            health = 1200;
            alwaysUnlocked = true;
        }
        @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
            return (Vars.state.isEditor() || E1WorldState.canUse(research,team))
                    && super.canPlaceOn(tile,team,rotation);
        }
    }
}

