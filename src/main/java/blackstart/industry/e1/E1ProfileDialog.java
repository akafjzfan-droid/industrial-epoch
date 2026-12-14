package blackstart.industry.e1;

import arc.Core;
import arc.scene.ui.layout.Table;
import arc.util.serialization.JsonValue;
import java.util.LinkedHashSet;
import java.util.Locale;
import arc.util.serialization.JsonReader;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

/** Player-facing scope of the current world, read from the same grouped recipe matrix as the handoff. */
final class E1ProfileDialog {
    private E1ProfileDialog() {}
    static void show(){
        var state=E1Context.current();
        if(!state.enabled() || !state.valid() || Vars.headless) return;
        var dialog=new BaseDialog(E1WorldState.text("profile."+state.preset()));
        dialog.name="e1-profile-dialog";
        var data=Vars.mods.getMod("blackstart").root.child("stage1").child("profile-matrix.json");
        var groups=new JsonReader().parse(data).require("groups");
        var specs=Vars.mods.getMod("blackstart").root.child("stage1").child("material-specs.json");
        var recipes=new JsonReader().parse(specs).require("stageRecipes");
        float width=Math.max(180f,Math.min(560f,arc.Core.scene.getWidth()-80f));
        dialog.cont.pane(body->{
            line(body,E1WorldState.text("profile.summary."+state.preset()),width);
            if(E1Profiles.bounded(state.preset())){
                for(var block:E1Profiles.modeledBlocks())
                    body.button(block.localizedName,()->Vars.ui.content.show(block)).growX().row();
            }
            for(var g=groups.child;g!=null;g=g.next){
                String heading=E1WorldState.text("profile.chain."+g.getString("key"));
                String note=E1WorldState.text("profile.scope."+(E1Profiles.bounded(state.preset())?g.getString("boundedReason"):"scaled"));
                line(body,heading,width);
                line(body,processNames(g,recipes),width);
                line(body,note,width);
            }
        }).grow().scrollX(false);
        dialog.addCloseButton();
        var owner=Vars.state.rules;
        dialog.update(()->{if(dialog.isShown() && (Vars.state.isMenu()||Vars.state.rules!=owner))dialog.hide();});
        dialog.show();
    }
    // Resolve display labels from the actual recipe or building. Saved recipe IDs stay internal.
    private static String processNames(JsonValue group, JsonValue recipes){
        var names=new LinkedHashSet<String>();
        for(String id:group.require("recipes").asStringArray()){
            String suffix="e1-"+id.toLowerCase(Locale.ROOT);
            String hot="e1.hot.mode."+suffix, mode="e1.mode."+suffix;
            if(Core.bundle.has(hot)){
                names.add(Core.bundle.get(hot));
            }else if(Core.bundle.has(mode)){
                names.add(Core.bundle.get(mode));
            }else{
                String equipment=recipes.require(id).getString("equipment");
                String blockId=switch(equipment){
                    case "winder_existing" -> "blackstart-motor-winding-bench";
                    case "motor_existing" -> "blackstart-electric-motor-bench";
                    default -> "blackstart-e1-"+equipment.replace('_','-');
                };
                var block=Vars.content.block(blockId);
                if(block!=null) names.add(block.localizedName);
            }
        }
        return String.join(" · ",names);
    }
    private static void line(Table t,String text,float width){ t.add(text).width(width).wrap().left().pad(3).row(); }
}
