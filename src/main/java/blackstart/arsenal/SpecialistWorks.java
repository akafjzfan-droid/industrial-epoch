package blackstart.arsenal;

import blackstart.industry.e1.E1WorldState;
import mindustry.Vars;
import mindustry.game.Team;
import mindustry.type.Category;
import mindustry.world.Tile;
import mindustry.world.blocks.units.UnitFactory;
import mindustry.world.meta.BuildVisibility;

public final class SpecialistWorks {
    private SpecialistWorks() {}

    public static void load() {
        UnitFactory original = (UnitFactory)Vars.content.block("blackstart-vehicle-works");
        // Keep all three original plan IDs in the same order for installed factories and their saves.
        original.buildVisibility = BuildVisibility.hidden;
        register("armor-works", original, "scout-car");
        register("air-works", original, "air-1");
        register("service-works", original, "service-1");
    }

    private static void register(String id, UnitFactory original, String unitName) {
        UnitFactory factory = new UnitFactory(id) {
            @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
                return (Vars.state.isEditor() || E1WorldState.canUse("engineworks", team))
                    && super.canPlaceOn(tile, team, rotation);
            }
        };
        factory.size = original.size;
        factory.health = original.health;
        factory.alwaysUnlocked = true;
        factory.requirements(Category.units, original.requirements.clone());
        factory.consumePower(original.consPower.usage);
        var unit = Vars.content.unit("blackstart-" + unitName);
        var plan = original.plans.find(option -> option.unit == unit);
        if (plan == null) throw new IllegalStateException("Missing assembly plan for " + unitName);
        factory.plans.add(plan);
    }
}

