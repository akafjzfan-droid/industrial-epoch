package blackstart.electric;

import arc.*;
import arc.graphics.Color;
import arc.scene.event.Touchable;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.Table;
import arc.scene.ui.layout.Scl;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.*;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;
import blackstart.steam.SteamChapter;

/** Read-only chapter HUD; native placement sorting follows effective admission. */
public final class FirstPowerGateUi {
 private static final String KEY="firstpower.ui.";
 private static final Color copper=Color.valueOf("d0a472"), paper=Color.valueOf("ece8df"), muted=Color.valueOf("a7b2b5"), ok=Color.valueOf("a6c5a2"), warning=Color.valueOf("e2b96d");
 private static boolean installed,expanded=true,queuedRefresh,lastBanned;
 private static Table panel;
 private static Rules lastRules;
 private static String layoutKey="";
 private FirstPowerGateUi(){}
 public static void install(){
  if(installed)return;installed=true;if(Vars.headless)return;
  Events.on(EventType.ClientLoadEvent.class,e->attach());
  Events.run(EventType.Trigger.update,FirstPowerGateUi::update);
 }
 /** The old chapter display remains the fallback when this client HUD is absent. */
 static boolean managesChapterHud(){return panel!=null&&(ElectricChapter.marked()||ElectricChapter.predecessor());}
 public static boolean managesSteamHud(){return panel!=null&&!ElectricChapter.marked()&&ElectricChapter.predecessor();}
 private static boolean hasGate(FirstPowerAccess.View v){return !v.factState().equals("out_of_scope");}
 private static boolean relevant(FirstPowerAccess.View v){return ElectricChapter.marked()||ElectricChapter.predecessor()||hasGate(v)&&!"1".equals(Vars.state.rules.tags.get(SteamChapter.MARK))&&!"1".equals(Vars.state.rules.tags.get("blackstart.initial.chapter"));}
 private static String tr(String key){return Core.bundle.get(KEY+key);}
 private static Drawable fill(String hex){return new TextureRegionDrawable(Core.atlas.white()).tint(Color.valueOf(hex));}
 private static String badge(FirstPowerAccess.View v){
  if(v.policyState().equals("unsupported")||v.policyState().equals("awaiting_release"))return tr("check");
  if(v.policyState().equals("map_ban"))return tr("mapban");
  if(v.factState().equals("completed"))return tr("confirmed");
  if(v.factState().equals("pending"))return tr("pending");
  return tr(chapterBadge());
 }
 private static String chapterBadge(){
  if(!ElectricChapter.marked())return "ready";
  int[] p=ElectricChapter.progress();
  return !ElectricChapter.supported()||p==null?"check":p[6]==1?"chapterComplete":"chapter";
 }
 private static Color statusColor(FirstPowerAccess.View v){
  if(!hasGate(v))return chapterBadge().equals("check")?warning:chapterBadge().equals("chapterComplete")?ok:copper;
  return v.policyState().equals("released")?ok:v.phaseRestrictionActive()&&!v.factState().equals("pending")?warning:copper;
 }
 private static String message(FirstPowerAccess.View v){
  if(managesSteamHud())return tr("beginHint");
  if(!hasGate(v))return tr(ElectricChapter.marked()?"legacy":"beginHint");
  return v.reasonKey().isEmpty()?Core.bundle.get(v.promptKey()):Core.bundle.format(v.promptKey(),Core.bundle.get(v.reasonKey()));
 }
 private static void attach(){
  if(panel!=null||Vars.ui==null||Vars.ui.hudGroup==null)return;
  panel=new Table();panel.name="mainline-first-power-access";panel.setFillParent(true);panel.touchable=Touchable.childrenOnly;
  panel.visible(()->Vars.state!=null&&Vars.state.isGame()&&Vars.ui.hudfrag.shown&&relevant(FirstPowerAccess.view()));
  Vars.ui.hudGroup.addChild(panel);update();
 }
 private static void update(){
  if(panel==null||Vars.state==null||Vars.ui==null)return;
  FirstPowerAccess.View v=FirstPowerAccess.view();
  if(hasGate(v)&&Vars.state.isGame()){
   boolean banned=Vars.state.rules.isBanned(Blocks.combustionGenerator);
   if(lastRules!=Vars.state.rules||lastBanned!=banned){
    lastRules=Vars.state.rules;lastBanned=banned;
    if(!queuedRefresh){queuedRefresh=true;Core.app.post(()->{
     queuedRefresh=false;
     if(Vars.ui!=null&&Vars.ui.hudfrag!=null&&Vars.state.isGame()&&hasGate(FirstPowerAccess.view()))Vars.ui.hudfrag.blockfrag.rebuild();
    });}
   }
  }else lastRules=null;
  String key=Core.scene.getWidth()+":"+Core.scene.getHeight()+":"+Scl.scl()+":"+Core.bundle.getLocale()+":"+v.factState()+":"+v.policyState()+":"+v.reasonKey()+":"+ElectricChapter.marked()+":"+ElectricChapter.predecessor()+":"+chapterBadge()+":"+expanded;
  if(!key.equals(layoutKey)){layoutKey=key;rebuild(v);}
 }
 private static void rebuild(FirstPowerAccess.View v){
  panel.clearChildren();
  float scale=Scl.scl(), viewWidth=Core.scene.getWidth()/scale, viewHeight=Core.scene.getHeight()/scale;
  float width=Math.min(360f,Math.max(240f,viewWidth*0.4f));
  width=Math.min(width,viewWidth-24f);
  float top=Math.min(136f,Math.max(12f,viewHeight-180f));
  float inner=width-28f;
  panel.top().left().marginTop(top).marginLeft(12);
  Table card=new Table(fill("222a2ef5"));card.name="first-power-card";card.touchable=Touchable.enabled;
  card.image().color(copper).height(3).growX().row();
  Table header=new Table();header.margin(12,14,8,14);
  header.add(tr("title")).color(paper).fontScale(1.05f).width(inner-96).wrap().left();
  header.button(tr(expanded?"collapse":"expand"),Styles.cleart,()->{expanded=!expanded;layoutKey="";}).name("first-power-toggle").width(96).height(30).fontScale(.8f);
  header.row();header.add(badge(v)).color(statusColor(v)).fontScale(.85f).colspan(2).left().padTop(5);
  header.pack();
  card.add(header).width(width).row();
  Table footer=new Table();footer.margin(8,14,12,14);
  boolean canBegin=!ElectricChapter.marked()&&ElectricChapter.predecessor();
  footer.button(tr(canBegin?"begin":"guide"),()->{if(!ElectricChapter.marked()&&ElectricChapter.predecessor()&&!ElectricChapter.begin())return;ElectricChapter.guide();}).name("first-power-guide").width(inner).height(36).fontScale(.85f);
  if(managesSteamHud()){footer.row();footer.button(Core.bundle.get("steam.guide.open"),Styles.cleart,()->showGuide("steam.guide.title","steam.guide.body")).name("first-power-steam-guide").width(inner).height(34).fontScale(.8f).padTop(4);}
  footer.pack();
  if(expanded){
   Table body=new Table();body.margin(4,14,12,14);body.defaults().left();
   body.add(tr("action")).color(muted).fontScale(.78f).width(inner).row();
   body.label(()->message(FirstPowerAccess.view())).color(paper).fontScale(.9f).width(inner).wrap().left().padTop(5).row();
   if(v.factState().equals("pending")&&!v.policyState().equals("unsupported")&&!managesSteamHud())body.add(Core.bundle.get("mainline.powergate.wiring")).color(muted).fontScale(.8f).width(inner).wrap().left().padTop(7).row();
   if(managesSteamHud())body.label(SteamChapter::status).color(paper).fontScale(.85f).width(inner).wrap().left().padTop(9).row();
   if(ElectricChapter.marked()){
    body.image().color(Color.valueOf("495354")).width(inner).height(1).padTop(12).padBottom(10).row();
    body.add(tr("progress")).color(copper).fontScale(.78f).width(inner).row();
    body.label(ElectricChapter::status).color(paper).fontScale(.9f).width(inner).wrap().left().padTop(5).row();
    body.add(tr("history")).color(muted).fontScale(.72f).width(inner).wrap().left().padTop(5).row();
   }
   body.pack();
   ScrollPane scroll=new ScrollPane(body,Styles.smallPane);scroll.name="first-power-details";scroll.setScrollingDisabled(true,false);scroll.setOverscroll(false,false);scroll.setFadeScrollBars(false);
   float available=Math.max(24,viewHeight-top-15-header.getPrefHeight()/scale-footer.getPrefHeight()/scale);
   card.add(scroll).width(width).height(Math.min(body.getPrefHeight()/scale,available)).row();
  }
  card.add(footer).width(width).row();
  panel.add(card).width(width).left();
 }
 static void showGuide(String titleKey,String bodyKey){
  var dialog=new BaseDialog(Core.bundle.get(titleKey));float scale=Scl.scl();
  float width=Math.max(160,Math.min(660,Core.scene.getWidth()/scale-80));
  dialog.cont.pane(t->t.add(Core.bundle.get(bodyKey)).width(width).wrap().left()).width(width+20).height(Math.max(100,Math.min(560,Core.scene.getHeight()/scale-180)));
  dialog.addCloseButton();dialog.show();
 }
}
