package blackstart.arsenal;

import blackstart.industry.e1.E1Content;
import blackstart.industry.e1.E1Oil;
import blackstart.industry.e1.E1WorldState;
import mindustry.Vars;
import mindustry.game.Team;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.UnitType;
import mindustry.world.Tile;
import mindustry.world.blocks.units.Reconstructor;
import mindustry.world.blocks.units.UnitFactory;

/** Extend the two existing production blocks in place. Existing plan indices stay stable. */
public final class RosterFactories {
    private RosterFactories() {}

    public static void load() {
        Item plate = E1Content.plate, gear = E1Content.gear, wire = E1Content.wire;
        Item engine = E1Oil.engine;
        Item aluminium = Vars.content.item("blackstart-e1-aluminium");
        Item motor = Vars.content.item("blackstart-e1-power-motor");
        UnitFactory works = (UnitFactory)Vars.content.block("blackstart-vehicle-works");
        works.plans.add(new UnitFactory.UnitPlan(unit("air-1"), 18 * 60f,
            ItemStack.with(plate, 4, aluminium, 3, wire, 4, engine, 1)));
        works.plans.add(new UnitFactory.UnitPlan(unit("service-1"), 16 * 60f,
            ItemStack.with(plate, 4, gear, 2, wire, 4, blackstart.electric.ElectricContent.motor, 1)));

        Reconstructor basic = (Reconstructor)Vars.content.block("blackstart-vehicle-refit");
        basic.addUpgrade(unit("air-1"), unit("air-2"));
        basic.addUpgrade(unit("service-1"), unit("service-2"));

        Reconstructor medium = refit(3, 3, 45, 3.0f, "engineworks",
            ItemStack.with(plate, 80, gear, 32, wire, 40, engine, 2),
            ItemStack.with(plate, 36, gear, 16, wire, 22, engine, 2));
        medium.addUpgrade(unit("support-tank"), unit("armor-3"));

        Reconstructor heavy = refit(4, 5, 120, 6.0f, "motorworks",
            ItemStack.with(plate, 220, gear, 64, aluminium, 80, motor, 8),
            ItemStack.with(plate, 140, gear, 55, aluminium, 100, motor, 10));
        heavy.addUpgrade(unit("armor-3"), unit("armor-4"));

        Reconstructor finalWorks = refit(5, 7, 240, 12.0f, "motorworks",
            ItemStack.with(plate, 480, gear, 160, aluminium, 240, motor, 24),
            ItemStack.with(plate, 360, gear, 140, aluminium, 260, motor, 30, engine, 20));
        finalWorks.addUpgrade(unit("armor-4"), unit("armor-5"));
    }

    private static UnitType unit(String id) {
        return Vars.content.unit("blackstart-" + id);
    }

    private static Reconstructor refit(int tier, int footprint, int seconds, float power,
                                      String research, ItemStack[] construction, ItemStack[] costs) {
        Reconstructor block = new Reconstructor("refit-" + tier) {
            @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
                return (Vars.state.isEditor() || E1WorldState.canUse(research, team))
                    && super.canPlaceOn(tile, team, rotation);
            }
        };
        block.size = footprint;
        block.health = 100 * footprint * footprint;
        block.alwaysUnlocked = true;
        block.requirements(Category.units, construction);
        block.constructTime = seconds * 60f;
        block.consumePower(power);
        block.consumeItems(costs);
        block.addUpgrade(unit("air-" + (tier - 1)), unit("air-" + tier));
        block.addUpgrade(unit("service-" + (tier - 1)), unit("service-" + tier));
        return block;
    }
}

