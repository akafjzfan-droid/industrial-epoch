package blackstart;

import arc.Core;
import arc.scene.ui.layout.Table;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.ui.dialogs.BaseDialog;
import java.util.Locale;

/** Readouts use snapshots; opening or drawing a window never advances thermal or energy state. */
public final class EngineeringUi {
    private EngineeringUi(){}
    private static String text(String key,String fallback){return BlackstartText.get("blackstart.engineering."+key,fallback);}
    private static String value(double v){return Double.isFinite(v)?String.format(Locale.ROOT,"%.1f",v):"-";}
    private static java.util.List<EngineeringProtection.Observation> lineRows(){
        var rows=new java.util.LinkedHashMap<String,EngineeringProtection.Observation>();
        for(var r:EngineeringProtection.observations())rows.put(r.managed()+":"+r.from()+":"+r.to(),r);
        for(var r:RealisticLineDamage.observations())if(r.snapshot().damage()>0){
            Building a=Vars.world.build(r.from()),b=Vars.world.build(r.to());if(a==null||b==null)continue;
            rows.putIfAbsent(r.managed()+":"+r.from()+":"+r.to(),new EngineeringProtection.Observation(r.from(),r.to(),r.blockFrom(),r.blockTo(),r.team(),r.managed(),EngineeringProtection.snapshot(a,b,r.managed())));
        }
        return java.util.List.copyOf(rows.values());
    }
    static boolean supported(Building b){
        if(b==null)return false;var p=NativeGeneratorRetrofit.profile(b);
        return p!=null&&java.util.Set.of("combustion","steam","differential","rtg","solar","largeSolar","thermal","thorium","impact").contains(p.device())
            ||b.block==mindustry.content.Blocks.battery||b.block==mindustry.content.Blocks.batteryLarge||Double.isFinite(EngineeringGrid.rating(b))||b.block==mindustry.content.Blocks.diode||b instanceof GatewayNode.GatewayNodeBuild;
    }
    public static void addEntry(Table table,Building building){
        if(!supported(building))return;table.row();var button=table.button(text("entry","Engineering grid"),()->show(building)).minHeight(44).width(ResponsiveUi.units(Math.min(320,Core.scene==null?320:Core.scene.getWidth()-32))).wrapLabel(true).get();button.name="engineering-device-entry";
    }
    public static void show(Building building){
        if(Vars.headless||Vars.ui==null||building==null||Vars.world==null||Vars.world.build(building.pos())!=building)return;
        Object world=Vars.world,tiles=Vars.world.tiles,state=Vars.state;int team=building.team.id;
        BaseDialog dialog=new BaseDialog(text("title","Engineering grid")+" · "+building.block.localizedName+" ("+building.tileX()+","+building.tileY()+")");
        Table body=new Table();body.defaults().growX().minWidth(0).left().pad(4);
        body.add(text("scope","Engineering mode: finite converter power, 20% native battery reserve, line heat and selective protection. Existing standard behavior remains available.")).wrap().row();
        java.util.function.BooleanSupplier current=()->Vars.world==world&&Vars.state==state&&Vars.world.tiles==tiles&&Vars.world.build(building.pos())==building&&building.team.id==team;
        if(building.block==mindustry.content.Blocks.diode){
            body.add(text("diode-role","Diode transfers stored energy from back to front when back state of charge is higher. Both sides keep their converter limits and 20% reserve; it is not a generator or frequency reference.")).wrap().row();
            body.label(()->{if(!current.getAsBoolean())return "";var back=EngineeringReserve.snapshot(building.back());var front=EngineeringReserve.snapshot(building.front());return String.format(Locale.ROOT,text("diode-sides","Back stored %s, discharge %s power/s; front stored %s, charge %s power/s"),value(back.storedEnergy()),value(back.dischargePower()),value(front.storedEnergy()),value(front.chargePower()));}).wrap().row();
        }
        EngineeringReserve.Snapshot[] cached={EngineeringReserve.snapshot(building)};long[] refresh={0};
        body.label(()->current.getAsBoolean()?LineReadout.summary(building):"").wrap().row();
        body.update(()->{long now=System.nanoTime()/1_000_000L;if(now-refresh[0]>=250){refresh[0]=now;cached[0]=EngineeringReserve.snapshot(building);}});
        body.label(()->{
            var s=cached[0];return s.known()?String.format(Locale.ROOT,text("power","Current available output %s power/s; demand %s; actually served %s; reachable spare at this position %s"),value(s.generation()),value(s.demand()),value(s.served()),value(s.sparePower()))
                :text("unavailable","Authoritative reserve observation unavailable here, or Engineering mode is inactive.");
        }).wrap().row();
        body.label(()->{var s=cached[0];return String.format(Locale.ROOT,text("energy","Stored energy %s; usable above reserve %s; charge %s / discharge %s power/s; converter limit %s"),value(s.storedEnergy()),value(s.usableEnergy()),value(s.chargePower()),value(s.dischargePower()),value(s.dischargeLimit()));}).wrap().row();
        body.label(()->{var s=cached[0];return String.format(Locale.ROOT,text("support","At current measured discharge: %s seconds remaining. Full current load covered: %s"),value(s.supportSeconds()),s.known()?(s.coversLoad()?text("yes","yes"):text("no","no")):"-");}).wrap().row();
        if(building.block.consPower!=null&&building.block.consPower.buffered)body.add(text("battery-role","Ordinary native batteries follow supply and demand; stored energy is not a forming frequency reference. Capacity controls duration; converter power controls the loads it can support.")).wrap().row();
        body.label(()->{
            if(!current.getAsBoolean())return "";StringBuilder lines=new StringBuilder();for(var row:lineRows())if(row.from()==building.pos()||row.to()==building.pos()){
                Building a=Vars.world.build(row.from()),b=Vars.world.build(row.to());if(a==null||b==null)continue;var s=EngineeringProtection.snapshot(a,b,row.managed());
                float signed=row.managed()?LineReadout.managedFlow(a,b):0;
                if(s.tripped())signed=0;
                lines.append(String.format(Locale.ROOT,text("line","Line %s: %s / %s power/s; heat %s%%; %s; reclose used %d/1"),LineReadout.route(a,b,signed),value(s.flow()),value(s.limit()),value(s.heat()*100),text("state."+s.reason(),s.reason()),s.attempts())).append('\n');
                lines.append(LineReadout.capacityText(a,b,row.managed())).append('\n');
                var damage=RealisticLineDamage.snapshot(a,b,row.managed());
                lines.append(text("damage","Permanent damage")).append(' ').append(damage.known()?value(damage.damage()*100)+"%":text("damage-unknown","Unavailable"));
                if(damage.damaged())lines.append(" · ").append(text("damaged","Damaged: offline until repaired"));
                if(damage.trialRemaining()>0)lines.append(" · ").append(text("trial-window","Trial observation remaining")).append(' ').append(value(damage.trialRemaining())).append("s");
                lines.append('\n');
            }return lines.length()==0?text("no-lines","No current line observations."):lines.toString();
        }).wrap().row();
        Table actions=new Table();body.add(actions).row();String[] shown={""};
        actions.update(()->{
            if(!current.getAsBoolean()){actions.clearChildren();return;}
            var rows=lineRows().stream().filter(r->r.from()==building.pos()||r.to()==building.pos()).toList();
            String identity=rows.stream().map(r->r.managed()+":"+r.from()+":"+r.to()).reduce("",(a,b)->a+"|"+b);
            if(identity.equals(shown[0]))return;shown[0]=identity;for(var actor:actions.getChildren())if(actor instanceof arc.scene.ui.TextButton button)button.setDisabled(true);actions.clearChildren();
            for(var row:rows){Building a=Vars.world.build(row.from()),b=Vars.world.build(row.to());if(a==null||b==null)continue;Building peer=a==building?b:a;
                var button=actions.button(String.format(Locale.ROOT,text("reset","Reset cooled line (%d,%d)"),peer.tileX(),peer.tileY()),()->{if(current.getAsBoolean()&&Vars.world.build(a.pos())==a&&Vars.world.build(b.pos())==b)EngineeringProtection.reset(a,b,row.managed());}).minHeight(44).growX().wrapLabel(true).get();
                button.name="engineering-reset-"+peer.pos();button.update(()->{var s=EngineeringProtection.snapshot(a,b,row.managed());button.setDisabled(!current.getAsBoolean()||Vars.net!=null&&Vars.net.client()||Vars.player!=null&&Vars.player.team()!=a.team||RealisticLineDamage.snapshot(a,b,row.managed()).damaged()||!s.tripped()||s.heat()>.50||!EngineeringGrid.active());});actions.row();
                var trial=actions.button(text("trial","Fault trial: risk of permanent damage"),()->{
                    if(!current.getAsBoolean())return;long expected=RealisticLineDamage.snapshot(a,b,row.managed()).revision();
                    BaseDialog warning=new BaseDialog(text("trial-title","Fault trial"));
                    warning.cont.add(text("trial-warning","If this line trips thermally again within 30 simulation seconds, permanent damage increases by 25%. At 100% it becomes unusable until repaired. Remove the fault first.")).wrap().width(ResponsiveUi.units(Math.min(520,Core.scene.getWidth()-48))).row();
                    var accept=warning.cont.button(text("trial-confirm","Trial this line"),()->{
                        if(current.getAsBoolean()&&RealisticLineDamage.valid(a,b))RealisticLineDamage.trial(a,b,row.managed(),expected);warning.hide();
                    }).minHeight(44).growX().get();accept.name="realistic-trial-confirm";warning.addCloseButton();warning.show();
                }).minHeight(44).growX().wrapLabel(true).get();trial.name="realistic-trial-"+peer.pos();
                trial.update(()->{var thermal=EngineeringProtection.snapshot(a,b,row.managed());var damage=RealisticLineDamage.snapshot(a,b,row.managed());
                    trial.setDisabled(!current.getAsBoolean()||!RealisticLineDamage.active()||!RealisticLineDamage.authority(a,b)||!thermal.locked()||!damage.known()||damage.damaged()||damage.trialRemaining()>0);
                });actions.row();
                long[] quoteRevision={RealisticLineDamage.snapshot(a,b,row.managed()).revision()};
                var repair=actions.button("",()->{
                    if(!current.getAsBoolean())return;
                    LineRepairService.Result result=LineRepairService.repair(a,b,row.managed(),quoteRevision[0]);
                    BlackstartView.showNotice(BlackstartText.get("blackstart.engineering.repair-result."+result.name().toLowerCase(Locale.ROOT),result.name()));
                }).minHeight(44).growX().wrapLabel(true).get();repair.name="realistic-repair-"+peer.pos();
                repair.update(()->{
                    var quote=LineRepairService.quote(a,b,row.managed());quoteRevision[0]=quote.revision();
                    repair.setText(text("repair","Repair")+" · "+LineRepairService.describe(quote)+" · "+text("repair-result."+quote.condition().name().toLowerCase(Locale.ROOT),quote.condition().name()));
                    repair.setDisabled(!current.getAsBoolean()||quote.condition()!=LineRepairService.Result.REPAIRED);
                });actions.row();
            }
        });
        body.add(text("thermal-rules","Continuous rating can run indefinitely; up to 125% is short-time overload. Excess load accumulates heat until 90% trips the line. Cool to 50% and wait at least 10s for one auto reclose. Manual limits use the short-time ceiling.")).wrap().row();
        body.add(text("damage-rules","Realistic adds permanent damage only after failed manual fault trials. Normal protective trips do not damage a line. Repair requires an open, cooled line and materials; it does not close the line.")).wrap().row();
        body.label(()->current.getAsBoolean()?"":text("stale","This world or building changed. Reopen the readout.")).wrap().row();
        var pane=dialog.cont.pane(body).growX();dialog.cont.row();dialog.addCloseButton();ResponsiveUi.bindDialog(dialog,pane,760,.75f);dialog.show();
    }
}
