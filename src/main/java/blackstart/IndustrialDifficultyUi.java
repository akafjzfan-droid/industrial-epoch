package blackstart;

import arc.Core;
import arc.scene.ui.*;
import arc.scene.ui.layout.Table;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;
import java.util.Locale;
import static blackstart.IndustrialDifficultyPolicy.*;

/** One industrial entry; electricity is the first implemented consumer. */
public final class IndustrialDifficultyUi {
    private IndustrialDifficultyUi(){}
    static String text(String key,String fallback){return BlackstartText.get("blackstart.industrial."+key,fallback);}
    static String preset(Preset p){return text("preset."+p.name().toLowerCase(Locale.ROOT),p.name());}
    public static void show(){
        if(Vars.headless||Vars.ui==null||Vars.state==null)return;
        show(IndustrialDifficultyMapUi.liveSession());
    }
    static void show(IndustrialDifficultyMapUi.Session session){
        if(Vars.headless||session==null)return;
        if(session.live()&&PlanetIndustrialPolicy.anyCampaign()){showCampaign();return;}
        IndustrialDifficultyMapUi.Session[] context={session};
        BaseDialog dialog=new BaseDialog(text("title","Industrial Epoch · Industrial realism"));
        Table body=new Table();body.defaults().growX().minWidth(0).pad(4).left();
        var chosen=new Preset[]{context[0].configuration().preset()};double[] scale={context[0].configuration().startupScale()};
        Label result=new Label("",mindustry.ui.Styles.outlineLabel);result.setWrap(true);
        body.add(text(context[0].live()?"scope":"draft-scope",context[0].live()?"Apply to this running world. Existing rules and resources remain in place.":"Apply to this page's draft only. Save/export through the native map editor separately.")).wrap().row();
        body.label(()->String.format(Locale.ROOT,text("current","Current: %s · adaptation scale %.2f · %s"),
            preset(context[0].live()?snapshot().config().preset():context[0].configuration().preset()),context[0].live()?snapshot().config().startupScale():context[0].configuration().startupScale(),
            text("state."+(context[0].live()?snapshot().state():context[0].configurationState()).name().toLowerCase(Locale.ROOT),(context[0].live()?snapshot().state():context[0].configurationState()).name()))).wrap().row();
        body.add(text("effect","Easy/custom adjust generator startup; Engineering adds Serpulo line heat, finite battery power, startup auxiliary demand, selective protection and reachable reserve. Fuel, coolant and original hazards remain active.")).wrap().row();
        body.label(()->text(context[0].fusionActive()?"fusion.standard":"fusion.compat",context[0].fusionActive()?"Fusion: standard":"Fusion: native compatibility; startup scale is inactive")).wrap().row();
        body.add(text("existing","Existing device exceptions, losses, zone priorities and per-line quotas keep their own world rules.")).wrap().row();
        Slider[] controls=new Slider[1];boolean[] selecting={false};
        for(Preset p:Preset.values()){
            var button=body.button(preset(p)+(available(p)?"":" · "+text("planned","Planned")),()->{
                chosen[0]=p;if(p==Preset.EASY)scale[0]=.5;if(p==Preset.STANDARD||p==Preset.ENGINEERING||p==Preset.REALISTIC)scale[0]=1;
                if(controls[0]!=null&&available(p)){selecting[0]=true;controls[0].setValue((float)scale[0]);selecting[0]=false;}
                result.setText(available(p)?text("preview","Preview only. Click Apply to save."):text("plan."+p.name().toLowerCase(Locale.ROOT),"Planned mechanism; cannot be applied in this build."));
            }).minWidth(0).minHeight(42).wrapLabel(true).get();button.name="industrial-"+p.name().toLowerCase(Locale.ROOT);body.row();
        }
        Slider slider=new Slider(.5f,1f,.01f,false,mindustry.ui.Styles.defaultSlider);controls[0]=slider;slider.setValue((float)scale[0]);slider.changed(()->{if(!selecting[0]){chosen[0]=Preset.CUSTOM;scale[0]=Math.rint(slider.getValue()*100d)/100d;}});
        slider.name="industrial-startup-scale";slider.update(()->slider.setDisabled(!context[0].canEdit()));body.add(slider).minWidth(0).row();
        body.label(()->String.format(Locale.ROOT,text("preview-value","Preview: %s · startup ×%.2f"),preset(chosen[0]),scale[0])).wrap().row();
        TextButton apply=body.button(text(context[0].live()?"apply":"apply-draft",context[0].live()?"Apply to current map":"Apply to this rules page"),()->{
            ApplyResult r=context[0].commit(new Config(1,chosen[0],scale[0],context[0].configuration().revision()),false);
            result.setText(text("result."+r.name().toLowerCase(Locale.ROOT),r.name()));
            if(r==ApplyResult.APPLIED||r==ApplyResult.NO_CHANGE){var fresh=context[0].refreshed();if(fresh!=null)context[0]=fresh;}
        }).minHeight(44).wrapLabel(true).get();apply.name="industrial-apply";apply.update(()->apply.setDisabled(!context[0].canEdit()||!available(chosen[0])||context[0].configurationState()==ConfigState.INVALID));body.row();
        TextButton repair=body.button(text("repair","Repair invalid profile explicitly"),()->{
            ApplyResult r=context[0].commit(new Config(1,chosen[0],scale[0],context[0].configuration().revision()),true);
            result.setText(text("result."+r.name().toLowerCase(Locale.ROOT),r.name()));
            if(r==ApplyResult.APPLIED||r==ApplyResult.NO_CHANGE){var fresh=context[0].refreshed();if(fresh!=null)context[0]=fresh;}
        }).minHeight(44).wrapLabel(true).get();repair.name="industrial-repair";repair.update(()->repair.setDisabled(!context[0].canEdit()||context[0].configurationState()!=ConfigState.INVALID||!available(chosen[0])));body.row();
        body.label(()->context[0].versionCurrent()?context[0].canEdit()?text("host","Host-owned · saved with this world"):text("readonly","Read-only: client, editor or compatibility mode"):text("stale","This window belongs to a previous world or rules page. Reopen it.")).wrap().row();
        body.add(result).row();
        if(context[0].live()&&Vars.state.rules.sector!=null){
            var planet=Vars.state.rules.sector.planet;
            body.label(()->{var t=IndustrialDifficultyDefaults.template(planet);return String.format(Locale.ROOT,text("template","%s new-sector default: %s ×%.2f · %s"),planet.localizedName,preset(t.config().preset()),t.config().startupScale(),text("template-state."+t.reason(),t.reason()));}).wrap().row();
            TextButton save=body.button(text("save-template","Set as this planet's new-sector default"),()->{
                var saved=IndustrialDifficultyDefaults.saveTemplate(planet,new Config(1,chosen[0],scale[0],0));result.setText(text("template-result."+saved.name().toLowerCase(Locale.ROOT),saved.name()));
            }).minHeight(44).wrapLabel(true).get();save.name="industrial-template";
            save.update(()->save.setDisabled(!context[0].current()||Vars.net!=null&&Vars.net.client()||!available(chosen[0])));body.row();
            body.add(text("template-scope","Only newly generated sectors inherit this template. Existing sectors keep their saved choices.")).wrap().row();
        }
        body.add(String.format(Locale.ROOT,text("legacy-lines","On-open snapshot: legacy long lines awaiting relay/grade upgrade: %d. New managed ranges: 24 / 60 / 120 tiles."),LinkRangePolicy.legacyCount())).wrap().row();
        body.add(text("plan.engineering","Engineering preview: thermal overload, starting inrush, selective protection and reserve capacity require later modules.")).wrap().row();
        body.add(text("plan.realistic","Realistic preview: voltage levels, substations, reactive power and deeper synchronism require later modules.")).wrap().row();
        var pane=dialog.cont.pane(body).growX();dialog.cont.row();dialog.addCloseButton();ResponsiveUi.bindDialog(dialog,pane,760,.75f);dialog.show();
    }
    private static void showCampaign(){
        BaseDialog d=new BaseDialog(text("title","Industrial Epoch · Industrial realism"));
        Table body=new Table();body.defaults().growX().minWidth(0).pad(6).left();
        body.add(PlanetIndustrialPolicy.campaign()?text("campaign-readonly","Campaign difficulty is shared by the whole planet. Change it on the planet screen; this sector is read-only."):
            text("campaign-unsupported","Industrial deepening for this planet is not available. Campaign sectors do not have independent industrial settings.")).wrap().row();
        body.label(()->preset(snapshot().config().preset())+" · "+text("planet-current","Current effective difficulty")).wrap().row();
        body.add(text("planet-unified-scope","Existing and new sectors use the same planet policy. Unloaded sectors adopt it when entered.")).wrap().row();
        var pane=d.cont.pane(body).growX();d.cont.row();d.addCloseButton();ResponsiveUi.bindDialog(d,pane,760,.75f);d.show();
    }
}

