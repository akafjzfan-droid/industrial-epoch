package blackstart;

import arc.Core;
import arc.Events;
import arc.scene.ui.*;
import arc.scene.ui.layout.Table;
import mindustry.Vars;
import mindustry.content.Planets;
import mindustry.game.EventType;
import mindustry.type.Planet;
import mindustry.type.Sector;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.ui.dialogs.PlanetDialog;
import java.util.*;
import java.util.function.BooleanSupplier;
import static blackstart.IndustrialDifficultyPolicy.*;

/** Planet authority edits the entire campaign without loading inactive sectors. */
public final class IndustrialDifficultyPlanetUi {
    private static final Set<PlanetDialog> attached=Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean installed;
    private IndustrialDifficultyPlanetUi(){}
    public static void install(){
        if(installed)return;installed=true;
        Events.on(EventType.ClientLoadEvent.class,e->discover());
        Events.on(EventType.WorldLoadEvent.class,e->discover());
        discover();
    }
    private static void discover(){if(!Vars.headless&&Vars.ui!=null&&Vars.ui.planet!=null)attach(Vars.ui.planet);}
    public static Planet viewedPlanet(PlanetDialog dialog){return dialog==null||dialog.state==null?null:dialog.state.planet;}
    public static void attach(PlanetDialog dialog){
        if(dialog==null||!attached.add(dialog))return;
        ensureEntry(dialog);dialog.shown(()->ensureEntry(dialog));
        dialog.update(()->{if(dialog.isShown())ensureEntry(dialog);});
    }
    private static void ensureEntry(PlanetDialog dialog){
        if(dialog.buttons.find("industrial-planet-entry")!=null)return;
        dialog.buttons.row();
        TextButton button=dialog.buttons.button(text("planet-entry","Industrial difficulty"),()->show(dialog)).minHeight(44).width(ResponsiveUi.units(Math.min(230,Core.scene==null?230:Core.scene.getWidth()-32))).wrapLabel(true).get();
        button.name="industrial-planet-entry";button.visible(()->PlanetIndustrialPolicy.supportedPlanet(viewedPlanet(dialog)));
    }
    private static String text(String key,String fallback){return IndustrialDifficultyUi.text(key,fallback);}
    private static boolean current(PlanetDialog parent,Planet planet,Sector selected){
        return parent.isShown()&&viewedPlanet(parent)==planet&&parent.selected==selected;
    }
    public static Parsed savedProfile(Sector sector){
        if(sector==null||sector.save==null||sector.save.meta==null||sector.save.meta.rules==null)return null;
        return parse(sector.save.meta.rules.tags.get(KEY));
    }
    public static void show(PlanetDialog parent){
        Planet planet=viewedPlanet(parent);if(Vars.headless||!PlanetIndustrialPolicy.supportedPlanet(planet)||Core.scene==null)return;
        Sector selected=parent.selected;
        showEditor(planet,selected,()->current(parent,planet,selected));
    }
    /** The campaign selector is another entrance to the same planet authority, not a sector override. */
    public static void showForCampaign(Planet planet,BaseDialog parent){
        if(Vars.headless||!PlanetIndustrialPolicy.supportedPlanet(planet)||Core.scene==null||parent==null)return;
        Object rules=Vars.state==null?null:Vars.state.rules;
        Sector selected=Vars.state!=null&&Vars.state.rules.sector!=null&&Vars.state.rules.sector.planet==planet?Vars.state.rules.sector:null;
        showEditor(planet,selected,()->parent.isShown()&&PlanetIndustrialPolicy.supportedPlanet(planet)&&(Vars.state==null?null:Vars.state.rules)==rules);
    }
    private static String savedState(Parsed state){
        if(state.state()==ConfigState.LEGACY)return text("authority-unset","No planet setting yet; existing worlds keep their previous rules until a valid template or an explicit choice is applied.");
        if(state.state()==ConfigState.INVALID)return text("authority-invalid","Planet setting is invalid and has not been applied. The original record is retained; existing world snapshots are unchanged until repair.");
        return text("authority-current","Saved planet setting: ")+IndustrialDifficultyUi.preset(state.config().preset());
    }
    private static String currentWorld(Planet planet){
        if(Vars.state==null||!Vars.state.isGame()||Vars.state.rules.sector==null||Vars.state.rules.sector.planet!=planet)return text("world-unloaded","No base on this planet is loaded. Synchronization is checked on entry.");
        var actual=snapshot();
        if(actual.state()==ConfigState.INVALID)return text("world-invalid","The loaded base has an invalid profile; the selected planet setting cannot be reported as applied.");
        if(actual.state()==ConfigState.LEGACY)return text("world-legacy","The loaded base still uses its previous compatibility rules.");
        var saved=PlanetIndustrialPolicy.read(planet);boolean adopted=saved.state()==ConfigState.VALID&&saved.config().preset()==actual.config().preset()&&saved.config().startupScale()==actual.config().startupScale()&&PlanetIndustrialPolicy.enforced();
        return text(adopted?"world-adopted":"world-unsynced",adopted?"Loaded base profile: ":"Loaded base snapshot (not synchronized): ")+IndustrialDifficultyUi.preset(actual.config().preset())+" ×"+String.format(Locale.ROOT,"%.2f",actual.config().startupScale());
    }
    private static void showEditor(Planet planet,Sector selected,BooleanSupplier current){
        String templateRaw=PlanetIndustrialPolicy.raw(planet);
        var initial=PlanetIndustrialPolicy.read(planet);
        Preset[] chosen={initial.config().preset()};double[] scale={initial.config().startupScale()};
        BaseDialog dialog=new BaseDialog(planet.localizedName+" · "+text("planet-title-generic","Industrial simulation"));dialog.name="industrial-planet-editor";
        Table body=new Table();body.defaults().growX().minWidth(0).pad(4).left();
        body.add(planet.localizedName).wrap().row();
        body.add(text("planet-unified-scope","Existing and new sectors use the same planet policy. Unloaded sectors adopt it when entered.")).wrap().row();
        body.label(()->savedState(PlanetIndustrialPolicy.read(planet))).wrap().name("industrial-current-profile").row();
        body.label(()->currentWorld(planet)).wrap().name("industrial-world-profile").row();
        body.add(blackstart.campaign.part1.PartOneBriefings.difficultyScope(planet)).wrap().name("industrial-scope-label").row();
        if(selected!=null){
            Parsed saved=savedProfile(selected);
            body.add(selected.name()+" · "+(saved==null?text("planet-save-unavailable","Saved profile unavailable"):
                IndustrialDifficultyUi.preset(saved.config().preset())+" ×"+String.format(Locale.ROOT,"%.2f",saved.config().startupScale())+" · "+text("state."+saved.state().name().toLowerCase(Locale.ROOT),saved.state().name()))).wrap().row();
            body.add(text("planet-saved-snapshot","This is the previous save snapshot, not a sector override. Planet policy applies on entry.")).wrap().row();
        }
        Label result=new Label("");Slider[] control={null};boolean[] selecting={false};
        for(Preset preset:Preset.values()){
            TextButton b=body.button(IndustrialDifficultyUi.preset(preset)+(available(preset)?"":" · "+text("planned","Planned")),()->{
                chosen[0]=preset;if(preset==Preset.EASY)scale[0]=.5;else if(preset==Preset.STANDARD||preset==Preset.ENGINEERING||preset==Preset.REALISTIC)scale[0]=1;
                if(control[0]!=null&&available(preset)){selecting[0]=true;control[0].setValue((float)scale[0]);selecting[0]=false;}
                result.setText(available(preset)?text("preview","Preview only. Click Apply to save."):text("plan."+preset.name().toLowerCase(Locale.ROOT),"Planned mechanism."));
            }).minHeight(44).wrapLabel(true).get();b.name="planet-industrial-"+preset.name().toLowerCase(Locale.ROOT);body.row();
        }
        Slider slider=new Slider(.5f,1,.01f,false,mindustry.ui.Styles.defaultSlider);control[0]=slider;slider.setValue((float)scale[0]);
        slider.changed(()->{if(!selecting[0]){chosen[0]=Preset.CUSTOM;scale[0]=Math.rint(slider.getValue()*100d)/100d;result.setText(text("preview","Preview only. Click Apply to save."));}});
        body.add(slider).row();body.label(()->text("selection-only","Selected, not yet applied: ")+IndustrialDifficultyUi.preset(chosen[0])+" · "+text("startup-only","supported generator startup time")+" ×"+String.format(Locale.ROOT,"%.2f",scale[0])).wrap().name("industrial-selected-profile").row();
        body.label(()->text("implemented."+chosen[0].name().toLowerCase(Locale.ROOT),"Electrical capability")+blackstart.campaign.part1.PartOneBriefings.processPreview(planet,chosen[0])).wrap().name("industrial-capability").row();
        String[] expectedRaw={templateRaw};
        TextButton save=body.button(text("apply-planet","Apply to the whole planet"),()->{
            boolean client=Vars.net!=null&&Vars.net.client();
            String raw=PlanetIndustrialPolicy.raw(planet);
            if(!current.getAsBoolean()||client||!Objects.equals(expectedRaw[0],raw)){
                result.setText(text("stale","Selection or template changed; reopen this window."));return;
            }
            var saved=PlanetIndustrialPolicy.save(planet,new Config(1,chosen[0],scale[0],0),expectedRaw[0],false);
            result.setText(text("planet-result."+saved.name().toLowerCase(Locale.ROOT),saved.name()));
            if(saved==PlanetIndustrialPolicy.Result.SAVED||saved==PlanetIndustrialPolicy.Result.NO_CHANGE)expectedRaw[0]=PlanetIndustrialPolicy.raw(planet);
        }).minHeight(44).wrapLabel(true).get();save.name="planet-industrial-save";
        save.update(()->save.setDisabled(!current.getAsBoolean()||(Vars.net!=null&&Vars.net.client())||!available(chosen[0])||PlanetIndustrialPolicy.read(planet).state()==ConfigState.INVALID));
        body.row();
        TextButton repair=body.button(text("repair-planet","Repair invalid planet policy explicitly"),()->{
            if(!current.getAsBoolean())return;
            var saved=PlanetIndustrialPolicy.save(planet,new Config(1,chosen[0],scale[0],0),expectedRaw[0],true);
            result.setText(text("planet-result."+saved.name().toLowerCase(Locale.ROOT),saved.name()));
            if(saved==PlanetIndustrialPolicy.Result.SAVED)expectedRaw[0]=PlanetIndustrialPolicy.raw(planet);
        }).minHeight(44).wrapLabel(true).get();repair.name="planet-industrial-repair";
        repair.update(()->repair.setDisabled(!current.getAsBoolean()||(Vars.net!=null&&Vars.net.client())||!available(chosen[0])||PlanetIndustrialPolicy.read(planet).state()!=ConfigState.INVALID));
        body.row();body.add(result).wrap().row();
        body.label(()->current.getAsBoolean()?"":text("stale","Selection changed; reopen this window.")).wrap().row();
        var pane=dialog.cont.pane(body).growX();dialog.cont.row();dialog.addCloseButton();ResponsiveUi.bindDialog(dialog,pane,760,.75f);dialog.show();
    }
}


