package blackstart.industry.e1;

import arc.scene.ui.layout.Table;
import java.util.List;
import java.util.function.Predicate;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.type.Item;

/** The two configurations of a wireworks or recovery plant share one native building. */
final class E1RecipeModes {
    final List<String> ids;
    final List<Item> outputs;

    E1RecipeModes(String primary, String alternate) {
        ids = List.of(primary, alternate);
        outputs = ids.stream().map(key -> E1RecipeRegistry.find(key, 1))
            .flatMap(recipe -> recipe.outputs().stream())
            .map(E1RecipeRegistry.ItemAmount::item).distinct().toList();
    }

    static boolean outletsAvailable(Team team, String id) {
        return switch (id) {
            case "e1-r33" -> E1WorldState.canUse("recovery", team) && E1WorldState.canUse("residue_cell", team);
            case "e1-r29", "e1-r30" -> E1WorldState.canUse("residue_cell", team);
            default -> true;
        };
    }

    void show(Table table, Building build, Predicate<String> selectable) {
        for (String id : ids) {
            table.button(E1WorldState.text("mode." + id), () -> build.configure(id))
                .disabled(button -> id.equals(build.config()) || !selectable.test(id)).growX();
            table.row();
        }
        table.add(E1WorldState.text(E1Context.outsideCampaign()?"mode.outlets.free":"mode.outlets")).width(320).wrap().left();
    }
}
