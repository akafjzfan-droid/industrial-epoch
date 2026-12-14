package blackstart.campaign.part1;
import arc.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.Table;
import blackstart.electric.FirstSteamPower;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.EventType;
import mindustry.type.*;
import mindustry.ui.dialogs.BaseDialog;
import java.util.*;

/** Player actions and progress use the same state, research and travel services as native admission. */
public final class PartOneUi {
    private static boolean installed,menuRefreshQueued;
    private PartOneUi(){}
    /** The cargo editor's actual mutable selection. Reading or editing it never issues a ticket or spends stock. */
    public static final class CargoSelection {
        private final int destination;
        private final ItemSeq minimum,selected;
        public CargoSelection(int destination){
            this.destination=destination;minimum=PartOneLoadouts.minimum(destination);selected=PartOneLoadouts.recommended(destination);
        }
        public ItemSeq cargo(){return selected.copy();}
        public int minimum(Item item){return minimum.get(item);}
        public int amount(Item item){return selected.get(item);}
        public void select(boolean recommended){selected.clear();selected.add(recommended?PartOneLoadouts.recommended(destination):PartOneLoadouts.minimum(destination));}
        public void edit(Item item,String text){try{selected.set(item,Integer.parseInt(text));}catch(NumberFormatException ex){selected.set(item,-1);}}
    }
    static void refreshBuildMenu(){
        if(menuRefreshQueued||Vars.headless||Core.app==null||Vars.ui==null)return;
        menuRefreshQueued=true;Core.app.post(()->{
            menuRefreshQueued=false;
            if(PartOneState.mode()&&Vars.state.isGame()&&Vars.ui!=null&&Vars.ui.hudfrag!=null&&Vars.ui.hudfrag.blockfrag!=null)Vars.ui.hudfrag.blockfrag.rebuild();
        });
    }
    public static String tr(String key,Object... values){return Core.bundle.format("part1."+key,values);}
    public static String title(int index){return tr("map."+index);}
    private static arc.scene.ui.layout.Cell<TextButton> button(Table table,arc.func.Prov<String> text,Runnable action){return table.button(text.get(),action).update(b->b.setText(text.get()));}
    private static String numbers(String key,String... fields){Object[] args=new Object[fields.length];for(int i=0;i<fields.length;i++)args[i]=PartOneProgress.amount(fields[i]);return tr(key,args);}
    public static String status(){
        if(!PartOneState.valid()||!PartOnePolicy.valid())return tr("record-problem");
        var c=PartOneState.readCampaign();var m=PartOneState.readMission();
        if((c.completed()&(1<<m.index()))!=0)return tr(m.index()==2?"all-complete":"mission-complete");
        String production=switch(m.index()){
            case 0->numbers("progress.0","pig","slag","brick","cast","steel");
            case 1->numbers("progress.1","workshop","assembly","frame","dynamo","motors")+"\n"+tr(FirstSteamPower.status().state().equals("completed")?"local-power-complete":"local-power-pending");
            default->numbers("progress.2","graphite","glass","silicon","motors","minedCopper","kiln","furnace")+"\n"+tr("drills",PartOneProgress.survivingDrills());
        };
        if(m.index()==1&&c.firstPower())production+="\n"+tr("power-known");
        if(PartOneProgress.amount("defenseStarted")==1)production+="\n"+tr("defense-progress",PartOneProgress.amount("finalWaves"),PartOneDefense.enemies());
        else production+="\n"+tr(PartOneProgress.industrialReady()?"defense-ready":"industry-pending");
        return production;
    }
    public static void install(){
        if(installed)return;installed=true;ProductionOverview.install();
        Events.on(EventType.ClientLoadEvent.class,e->Core.app.post(()->{
            PartOneCampaign.planet.localizedName=tr("campaign");
            var archived=blackstart.campaign.BlackstartPlanet.planet;
            if(archived!=null){archived.localizedName=tr("archived-campaign");archived.description=tr("archived-campaign-description");}
            Vars.ui.research=new IronWallResearchDialog();
            for(int i=0;i<3;i++){PartOneCampaign.missions[i].localizedName=title(i);PartOneCampaign.missions[i].description=tr("summary."+i);}
            // Campaign entry belongs to the native Play -> Campaign screen, not a second main-menu overlay.
            Events.run(EventType.Trigger.update,()->{
                if(Vars.ui==null||!Vars.ui.planet.isShown()||Vars.ui.planet.selected!=PartOneCampaign.missions[0].sector)return;
                Table top=Vars.ui.planet.sectorTop;
                if(top==null||top.find("part1-native-entry-warning")!=null)return;
                top.row();
                top.label(()->{
                    if(Vars.ui.planet.selected!=PartOneCampaign.missions[0].sector)return "";
                    String reason=PartOneCampaign.entryProblem(0);return reason==null?"":tr(reason);
                }).name("part1-native-entry-warning").width(330).wrap().pad(6).row();
            });
            Table hud=new Table();hud.setFillParent(true);hud.bottom().left().margin(12);
            hud.visible(()->PartOneState.mode()&&Vars.state.isGame()&&Vars.ui.hudfrag.shown);
            Table hint=new Table(mindustry.gen.Tex.pane);hint.name="part1-guide";
            Runnable[] rebuild=new Runnable[1];rebuild[0]=()->{
                hint.clearChildren();boolean expanded=Core.settings.getBool("blackstart-guide-expanded",true);
                hint.table(top->{
                    top.add(tr("next-step")).left().growX();
                    top.button(tr(expanded?"hide-guide":"show-guide"),()->{Core.settings.put("blackstart-guide-expanded",!expanded);rebuild[0].run();}).width(110).height(32).name("part1-guide-toggle");
                }).width(470).pad(6).row();
                if(expanded){
                    hint.label(PartOneGuidance::headline).width(470).wrap().left().pad(8).row();
                    hint.button(tr("show-instructions"),PartOneUi::showTasks).width(470).height(36).pad(6).name("part1-guide-open");
                }
            };rebuild[0].run();
            hud.add(hint).colspan(3).left().padBottom(8).row();
            button(hud,()->tr("tasks"),PartOneUi::showTasks).width(160).height(44).padRight(6);
            button(hud,()->tr("research"),PartOneUi::showResearch).width(160).height(44).padRight(6);
            button(hud,()->tr("bases"),PartOneUi::showCampaign).width(160).height(44);Vars.ui.hudGroup.addChild(hud);
            // Keep the normal native planet entry. This route supplies its own checked cargo dialog before native payment.
            Vars.ui.planet.loadouts.shown(()->{
                var selected=Vars.ui.planet.selected;
                if(selected!=null&&selected.planet==PartOneCampaign.planet&&selected.preset!=null){
                    int index=-1;for(int i=0;i<3;i++)if(selected.preset==PartOneCampaign.missions[i])index=i;
                    if(index>=0){Vars.ui.planet.loadouts.hide();openMission(index);}
                }
            });
        }));
    }
    public static void showTasks(){
        if(Vars.headless||Vars.ui==null)return;
        var m=PartOneState.readMission();BaseDialog d=new BaseDialog(m==null?tr("tasks"):title(m.index()));d.name="part1-tasks";
        d.cont.pane(t->{
            t.label(PartOneGuidance::headline).width(720).wrap().left().pad(10).row();
            t.label(PartOneGuidance::detail).width(720).wrap().left().pad(10).row();
            t.label(PartOneBriefings::current).width(720).wrap().left().pad(10).row();
            t.add(tr("checklist")).width(720).wrap().left().pad(10).row();
            var goals=new ArrayList<>(PartOneProgress.goals());
            t.update(()->{goals.clear();goals.addAll(PartOneProgress.goals());});
            for(int i=0;i<goals.size();i++){final int index=i;
                t.label(()->{
                    if(index>=goals.size())return tr("record-problem");
                    var goal=goals.get(index);return (goal.complete()?"[green]✓[] ":"[lightgray]○[] ")+PartOneGuidance.goalTitle(goal)+"  "+PartOneGuidance.goalProgress(goal);
                }).width(720).wrap().left().pad(5).row();
            }
            t.label(PartOneUi::status).width(720).wrap().left().pad(10).row();
            if(m!=null){
                supplies(t);
                t.button(tr("full-guide"),()->Vars.ui.showInfo(PartOneBriefings.guide(m.index(),Vars.state.rules.tags.get(PartOneBriefings.LAYOUT_KEY))+"\n\n"+PartOneBriefings.current())).width(280).height(42).pad(8).row();
                if(m.index()<2)t.label(()->tr("supply-needed",costText(PartOneTravel.required(m.index()+1).toArray()))).width(720).wrap().left().pad(10).row();
            }
        }).width(760).maxHeight(530).row();
        d.cont.button(tr("research"),()->{d.hide();showResearch();}).width(240).height(46).row();
        d.cont.label(PartOneEnemyHints::airWarning).name("part1-air-warning").width(720).wrap().pad(6).row();
        d.cont.button(tr("start-defense"),()->{if(PartOneDefense.startFinal())d.hide();else error();}).width(300).height(48).disabled(b->!PartOneDefense.canStart()).row();
        d.cont.label(()->tr("defense-state."+PartOneDefense.startReason())).width(720).wrap().pad(6).row();
        d.buttons.button(ProductionOverviewUi.title(),ProductionOverviewUi::show).width(240).height(54).disabled(ProductionOverviewUi::unavailable).name("part1-production-overview");
        d.addCloseButton();d.show();
    }
    private static String costText(ItemStack[] stacks){StringJoiner out=new StringJoiner(" · ");for(ItemStack s:stacks)out.add(s.item.localizedName+" "+s.amount);return out.toString();}
    public static void showResearch(){
        if(Vars.headless||Vars.ui==null)return;
        Vars.ui.research.show();Vars.ui.research.switchTree(PartOneCampaign.planet.techTree);
    }
    private static void technologyCard(Table row,int node){
        row.table(t->{
            t.label(()->PartOneGuidance.technology(node)+"\n"+(PartOneResearch.known(node)?tr("known"):costText(PartOneResearch.cost(node)))).width(326).wrap().left().pad(10).row();
            StringJoiner devices=new StringJoiner(" · ");for(var b:PartOnePolicy.researchBlocks()[node])devices.add(b.localizedName);
            if(node==5)t.add(devices.toString()).width(326).wrap().left().pad(8).row();
            t.label(()->PartOneGuidance.researchReason(node)).width(326).wrap().left().pad(8).row();
            button(t,()->tr(PartOneResearch.known(node)?"known":"pay-research"),()->{if(!PartOneResearch.research(node))error();Vars.ui.research.rebuildItems();}).width(300).height(46).disabled(b->!PartOneResearch.canResearch(node)).get().name="ironwall-research-"+node;
        }).width(360).pad(5);
    }
    private static void equipmentGroup(Table t,String title,mindustry.world.Block[] blocks){
        t.add(tr(title)).width(730).wrap().left().padTop(18).row();
        for(var b:blocks)t.label(()->b.localizedName+" · "+tr(PartOnePolicy.permitted(b)?"technology-available":"technology-locked")).width(730).wrap().left().pad(3).row();
    }
    public static void showTechnologyRoute(){
        showResearch();
    }
    static void fillResearch(Table target){
        target.add(tr("research-note")).width(760).wrap().left().pad(10).row();
        supplies(target);
        target.label(()->tr(PartOneResearch.hasPaymentBase()?"payment-current-base":"payment-no-base")).width(760).wrap().left().pad(6).row();
        target.label(()->PartOneResearch.hasPaymentBase()?costText(Vars.ui.research.items.toArray()):"").width(760).wrap().left().pad(6).row();
        target.pane(t->{
            int[] depth=new int[6];for(int n=0;n<6;n++)for(int p=0;p<n;p++)if((PartOneResearch.prerequisites(n)&(1<<p))!=0)depth[n]=Math.max(depth[n],depth[p]+1);
            for(int layer=0;layer<=3;layer++){
                final int current=layer;if(layer>0)t.image(mindustry.gen.Icon.downOpen).size(24).pad(6).row();
                t.table(row->{for(int n=0;n<6;n++)if(depth[n]==current)technologyCard(row,n);}).row();
            }
            equipmentGroup(t,"starter-equipment",PartOnePolicy.startingBlocks());
            equipmentGroup(t,"steam-equipment",blackstart.steam.SteamContent.blocks());
            equipmentGroup(t,"electric-equipment",blackstart.electric.ElectricContent.blocks());
            if(blackstart.process.ProcessContent.winder!=null)equipmentGroup(t,"process-equipment",new mindustry.world.Block[]{blackstart.process.ProcessContent.winder});
            equipmentGroup(t,"power-equipment",PartOnePolicy.powerBlocks());
        }).name("ironwall-research-scroll").width(780).growY().row();
    }
    private static void supplies(Table target){
        var section=target.collapser(t->{
            t.label(()->PartOneSupplies.pending()?tr("supply-save-pending"):tr("silicon-supply",PartOneSupplies.allowance())).width(730).wrap().left().pad(6).row();
            button(t,()->tr(PartOneSupplies.pending()?"supply-retry":"supply-claim"),()->{if(!PartOneSupplies.claim())error();Vars.ui.research.rebuildItems();}).width(300).height(46).disabled(b->!PartOneSupplies.canClaim()).name("ironwall-supplies");
        },false,()->PartOneSupplies.pending()||PartOneSupplies.allowance()>0);
        section.get().setEnforceMinSize(true);section.row();
    }
    public static void showCampaign(){
        if(Vars.headless||Vars.ui==null)return;BaseDialog d=new BaseDialog(tr("campaign"));
        d.cont.add(tr("campaign-note")).width(760).wrap().pad(12).row();
        d.cont.pane(t->{
            for(int i=0;i<3;i++){final int index=i;
                var c=PartOneState.readCampaign();boolean complete=c!=null&&(c.completed()&(1<<i))!=0;
                t.table(row->{
                    row.add(title(index)+"\n"+tr("summary."+index)+"\n"+PartOneBriefings.preview(index)+"\n"+tr(complete?"mission-complete":PartOneCampaign.canEnter(index)?"available":"locked")).width(530).wrap().left().pad(14);
                    row.button(tr(PartOneTravel.hasBase(index)?"return":"enter"),()->{d.hide();openMission(index);}).width(170).height(64).disabled(b->!PartOneCampaign.canEnter(index));
                }).growX().row();
            }
            t.add(tr("future-closed")).width(740).wrap().left().pad(14).row();
            t.button(tr("industrial-difficulty"),()->blackstart.IndustrialDifficultyPlanetUi.showForCampaign(PartOneCampaign.planet,d)).width(300).height(48).name("part1-industrial-difficulty").row();
            var ticket=PartOneTravel.pending();if(ticket!=null&&!ticket.phase().equals("arrived")){
                t.add(tr("departure-pending")).width(720).wrap().pad(12).row();
                t.button(tr("resume-departure"),()->{if(!PartOneTravel.launchPrepared())error();else d.hide();}).width(300).height(48).row();
            }
        }).width(780).maxHeight(570).row();d.addCloseButton();d.show();
    }
    public static void openMission(int index){
        if(!PartOneCampaign.canEnter(index)){error();return;}
        if(PartOneTravel.hasBase(index)){if(!PartOneTravel.returnTo(index))error();return;}
        if(index==0){if(PartOneTravel.canBeginFirst())Vars.control.playSector(PartOneCampaign.missions[0].sector);else error();return;}
        if(!PartOneState.valid()||Vars.state.gameOver||(PartOneState.readCampaign().completed()&(1<<PartOneState.readMission().index()))==0){
            BaseDialog d=new BaseDialog(tr("choose-source"));d.cont.add(tr("load-source-first")).width(640).wrap().pad(12).row();
            for(int i=0;i<index;i++){final int from=i;d.cont.button(title(i),()->{d.hide();if(!PartOneTravel.returnTo(from))error();}).width(300).height(50).row();}d.addCloseButton();d.show();return;
        }
        showCargo(index);
    }
    private static void showCargo(int destination){
        CargoSelection selection=new CargoSelection(destination);var from=Vars.state.rules.sector;
        Map<Item,TextField> fields=new LinkedHashMap<>();
        Runnable refreshFields=()->fields.forEach((item,field)->field.setText(Integer.toString(selection.amount(item))));
        BaseDialog d=new BaseDialog(tr("cargo",title(destination)));
        d.cont.add(tr("cargo-note",costText(PartOneTravel.deployment().toArray()))).width(760).wrap().left().pad(12).row();
        d.cont.add(tr("cargo-defense-extra",costText(PartOneLoadouts.defenseExtra().toArray()))).width(760).wrap().left().pad(10).row();
        if(PartOneLoadouts.processExtra(destination).total>0)d.cont.add(tr("cargo-process-extra",costText(PartOneLoadouts.processExtra(destination).toArray()))).width(760).wrap().left().pad(10).row();
        d.cont.table(presets->{
            presets.button(tr("cargo-recommended"),()->{selection.select(true);refreshFields.run();}).width(350).height(44).pad(5).name("part1-cargo-recommended");
            presets.button(tr("cargo-minimum"),()->{selection.select(false);refreshFields.run();}).width(350).height(44).pad(5).name("part1-cargo-minimum");
        }).row();
        d.cont.add(tr("cargo-minimum-warning")).width(760).wrap().left().pad(10).row();
        d.cont.label(()->PartOneGuidance.departureReason(from,destination,selection.cargo())).width(760).wrap().left().pad(10).row();
        d.cont.pane(t->{
            var core=Vars.state.rules.defaultTeam.core();
            for(Item item:Vars.content.items())if(core.items.get(item)>0||selection.amount(item)>0||PartOneTravel.deployment().get(item)>0){
                int minimum=selection.minimum(item);t.add(item.localizedName).width(150).left();
                t.label(()->{
                    var check=PartOneTravel.departureCheck(from,destination,selection.cargo());
                    if(check.reason().equals("base")||check.reason().equals("cargo")||check.reason().equals("transfer")||check.reason().equals("saving")||check.reason().equals("locked"))return tr("quote-unavailable");
                    return tr("stock-total",Vars.state.rules.defaultTeam.core().items.get(item),minimum,selection.amount(item),PartOneTravel.deployment().get(item),check.total().get(item),check.missing().get(item));
                }).width(460).wrap().left();
                TextField field=new TextField(Integer.toString(selection.amount(item)));fields.put(item,field);t.add(field).width(120);
                // Elem.newField suppresses callbacks for invalid text. Every edit must invalidate the old quote.
                field.changed(()->selection.edit(item,field.getText()));
                field.name="part1-cargo-"+item.name;
                field.setValidator(s->{try{int n=Integer.parseInt(s);return n>=minimum&&n<=Blocks.coreShard.itemCapacity;}catch(NumberFormatException ex){return false;}});t.row();
            }
        }).width(760).maxHeight(320).row();
        d.cont.add(tr("cargo-cancel")).width(760).wrap().left().pad(10).row();
        d.buttons.button(tr("confirm-departure"),()->{if(PartOneTravel.depart(from,destination,selection.cargo())){d.hide();Vars.ui.planet.hide();}else Vars.ui.showInfo(PartOneGuidance.departureReason(from,destination,selection.cargo()));}).width(250).height(54).disabled(b->!PartOneTravel.canDepart(from,destination,selection.cargo())).name("part1-depart");
        d.addCloseButton();d.show();
    }
    private static void error(){if(Vars.ui!=null)Vars.ui.showInfo(tr("action-unavailable"));}
}
