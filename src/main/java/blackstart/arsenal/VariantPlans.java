package blackstart.arsenal;

import mindustry.Vars;
import mindustry.type.UnitType;
import mindustry.world.blocks.units.Reconstructor;
import mindustry.world.blocks.units.UnitFactory;

/** Append alternatives to public factories. A chassis already on a line keeps its own upgrade path. */
public final class VariantPlans {
    private VariantPlans() {}

    public static void load() {
        append("armor-works", "escort");
        append("air-works", "wing");
        append("service-works", "convoy");
    }

    private static void append(String factoryId, String family) {
        var factory = (UnitFactory)Vars.content.block("blackstart-" + factoryId);
        var original = factory.plans.first();
        UnitType previous = Vars.content.unit("blackstart-" + family + "-1");
        factory.plans.add(new UnitFactory.UnitPlan(previous, original.time, original.requirements.clone()));
        for (int tier = 2; tier <= 5; tier++) {
            String id = tier == 2 ? "vehicle-refit" : "refit-" + tier;
            var station = (Reconstructor)Vars.content.block("blackstart-" + id);
            UnitType next = Vars.content.unit("blackstart-" + family + "-" + tier);
            station.addUpgrade(previous, next);
            previous = next;
        }
    }
}

