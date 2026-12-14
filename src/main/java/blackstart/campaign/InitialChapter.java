package blackstart.campaign;

import arc.*;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import blackstart.industry.*;
import mindustry.Vars;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.game.MapObjectives.*;
import mindustry.gen.*;
import mindustry.type.*;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.world.Block;
import mindustry.world.blocks.production.Drill.DrillBuild;
import mindustry.world.blocks.defense.turrets.ItemTurret.ItemTurretBuild;
import java.util.*;

/** Independent single-player C01/C02 chapter; state and payments belong to this world. */
public final class InitialChapter {
 public static final String MARK="blackstart.initial.chapter",DATA="blackstart.initial.progress";
 private static final String PREFIX="blackstart.initial.step.";
 private static final int[] LIMIT={40,20,20,10,40},PARENTS={0,1,1,6,6,16};
 private static boolean installed;
 private static float elapsed;
 private static Rules displayed;
 private static FlagObjective[] goals;
 private static String displayedIssue;
 private static BaseDialog researchDialog;

 public static boolean marked(){return Vars.state!=null&&Vars.state.rules!=null&&"1".equals(Vars.state.rules.tags.get(MARK));}
 private static boolean supported(){return marked()&&!Vars.state.rules.editor&&!Vars.state.rules.infiniteResources&&(Vars.net==null||!Vars.net.active());}
 // v1, capped pig/slag/brick/cast/steel, research bitset, completed sequential stages.
 private static int[] read(){
  String raw=Vars.state.rules.tags.get(DATA);
  if(raw==null)return new int[]{1,0,0,0,0,0,0,0};
  try{
   String[] ss=raw.split(",",-1);if(ss.length!=8)return null;
   int[] p=new int[8];for(int i=0;i<8;i++)p[i]=Integer.parseInt(ss[i]);
   if(p[0]!=1||p[6]<0||p[6]>63||p[7]<0||p[7]>8)return null;
   for(int i=1;i<6;i++)if(p[i]<0||p[i]>LIMIT[i-1])return null;
   for(int i=0;i<6;i++)if((p[6]&(1<<i))!=0&&(p[6]&PARENTS[i])!=PARENTS[i])return null;
   if(p[7]>=1&&(p[6]&1)==0||p[7]>=3&&(p[1]<40||p[2]<20)||p[7]>=4&&(p[3]<20||p[4]<10||(p[6]&6)!=6)||p[7]>=5&&(p[6]&8)==0||p[7]>=6&&(p[5]<40||(p[6]&16)==0)||p[7]>=7&&(p[6]&32)==0)return null;
   return p;
  }catch(NumberFormatException ex){return null;}
 }
 private static void write(int[] p){StringJoiner j=new StringJoiner(",");for(int v:p)j.add(Integer.toString(v));Vars.state.rules.tags.put(DATA,j.toString());}
 public static ItemStack[] researchCost(int i){return switch(i){
  case 0->ItemStack.with(Items.copper,30,Items.lead,20);
  case 1,2->ItemStack.with(Items.copper,20,Items.lead,10);
  case 3->ItemStack.with(Items.copper,30,Items.lead,20,IndustrialContent.brick,5);
  case 4->ItemStack.with(Items.copper,30,Items.lead,20,IndustrialContent.castings,5);
  case 5->ItemStack.with(Items.copper,40,Items.lead,20,IndustrialContent.steel,5);
  default->throw new IllegalArgumentException("research node");
 };}
 public static ItemStack[] reserve(){return ItemStack.with(IndustrialContent.steel,30,IndustrialContent.castings,12,IndustrialContent.brick,30,Items.metaglass,20,Items.copper,30,Items.lead,20,IndustrialContent.furnaceSlag,5);}
 private static Block[][] blocks(){return new Block[][]{
  {IndustrialContent.reductionFurnace},{IndustrialContent.brickKiln},{IndustrialContent.castingTable},{IndustrialContent.industrialDepot},{IndustrialContent.steelFurnace},
  {IndustrialContent.waterCooledGatling,IndustrialContent.fieldGun,IndustrialContent.mortar,IndustrialContent.aaMachineGun}};}
 private static void gates(int[] p){
  Block[][] nodes=blocks();for(int i=0;i<nodes.length;i++)for(Block b:nodes[i]){
   if(p!=null&&(p[6]&(1<<i))!=0)Vars.state.rules.bannedBlocks.remove(b);else Vars.state.rules.bannedBlocks.add(b);
  }
 }
 public static boolean canResearch(int i){
  if(!supported()||i<0||i>=6||!Vars.state.isPlaying())return false;
  int[] p=read();var core=Vars.state.rules.defaultTeam.core();
  return p!=null&&core!=null&&(p[6]&(1<<i))==0&&(p[6]&PARENTS[i])==PARENTS[i]&&core.items.has(researchCost(i));
 }
 public static boolean research(int i){
  // Called on the game/UI thread. Check entire transaction before making either change.
  if(!canResearch(i))return false;
  int[] p=read();Vars.state.rules.defaultTeam.core().items.remove(researchCost(i));
  p[6]|=1<<i;write(p);refresh();return true;
 }
 public static void produced(Building from,Item item,int amount){
  blackstart.campaign.part1.PartOneProgress.produced(from,item,amount);
  if(!supported()||amount<=0||from==null||from.team!=Vars.state.rules.defaultTeam)return;
  int index=from.block==IndustrialContent.reductionFurnace?(item==IndustrialContent.pigIron?1:item==IndustrialContent.furnaceSlag?2:0):
   from.block==IndustrialContent.brickKiln&&item==IndustrialContent.brick?3:
   from.block==IndustrialContent.castingTable&&item==IndustrialContent.castings?4:
   from.block==IndustrialContent.steelFurnace&&item==IndustrialContent.steel?5:0;
  if(index==0)return;int[] p=read();if(p==null)return;
  p[index]=(int)Math.min(LIMIT[index-1],(long)p[index]+amount);write(p);
 }
 public static void install(){
  if(installed)return;installed=true;
  Events.on(EventType.WorldLoadEvent.class,e->{displayed=null;elapsed=0;refresh();});
  Events.on(EventType.ResetEvent.class,e->{displayed=null;goals=null;elapsed=0;if(researchDialog!=null)researchDialog.hide();});
  Events.run(EventType.Trigger.update,()->{if(Vars.state==null||!Vars.state.isPlaying())return;elapsed+=Time.delta;if(elapsed>=15){elapsed=0;refresh();}});
  Events.on(EventType.ClientLoadEvent.class,e->Core.app.post(()->{
   if(Vars.headless||Vars.ui==null)return;
   Table panel=new Table();panel.setFillParent(true);panel.bottom().left().marginLeft(12).marginBottom(200);
   panel.visible(()->marked()&&Vars.state.isGame()&&Vars.ui.hudfrag.shown);
   panel.button(tr("open"),()->showResearch()).width(150).height(42);
   Vars.ui.hudGroup.addChild(panel);
  }));
 }
 private static String tr(String key,Object... args){return Core.bundle.format("initial."+key,args);}
 private static String costText(int i){
  var c=Vars.state.rules.defaultTeam.core();StringJoiner j=new StringJoiner(" / ");
  for(var s:researchCost(i))j.add(s.item.localizedName+" "+(c==null?"?":c.items.get(s.item))+"/"+s.amount);
  return j.toString();
 }
 public static void showResearch(){
  if(!marked()||Vars.headless||Vars.ui==null)return;
  if(researchDialog!=null)researchDialog.hide();researchDialog=new BaseDialog(tr("title"));
  researchDialog.cont.add(tr("research-note")).width(620).wrap().padBottom(12).row();
  researchDialog.cont.pane(t->{
   for(int i=0;i<6;i++){
    final int node=i;
    t.table(row->{
     row.labelWrap(()->tr("node."+node)+"\n"+costText(node)).width(430).left();
     row.button(tr("pay"),()->research(node)).width(125).height(55).update(b->{int[] p=read();b.setText(tr(p!=null&&(p[6]&(1<<node))!=0?"paid":"pay"));b.setDisabled(!canResearch(node));});
    }).pad(8).row();
    t.add(tr("requires."+node)).width(560).wrap().left().padLeft(8).row();
   }
  }).maxHeight(490).width(620).row();
  researchDialog.cont.add(tr("steam-note")).width(620).wrap().padTop(8);
  researchDialog.addCloseButton();researchDialog.show();
 }
 private static final class View {
  boolean iron,clay,water,depot,armed;
  int[] stock=new int[reserve().length];
  final List<Building> machines=new ArrayList<>();
  View(){for(var tile:Vars.world.tiles){
   Building b=tile.build;if(b==null||b.tile!=tile||b.team!=Vars.state.rules.defaultTeam)continue;
   if(b instanceof DrillBuild d){iron|=d.dominantItem==IndustrialContent.ironOre;clay|=d.dominantItem==IndustrialContent.clay;}
   if(b instanceof ReductionFurnace.FurnaceBuild f){water|=f.liquids.get(Liquids.water)>0.01f||f.batch.batchActive()||f.batch.batchesCompleted()>0;machines.add(b);}
   if(b.block==IndustrialContent.steelFurnace)machines.add(b);
   // Native ammo units are shots, not copper items (this bullet has ammoMultiplier=2).
   if(b.block==IndustrialContent.waterCooledGatling&&b instanceof ItemTurretBuild g)
    armed|=g.totalAmmo>=20f*IndustrialContent.waterCooledGatling.ammoTypes.get(Items.copper).ammoMultiplier;
   if(b.block==IndustrialContent.industrialDepot){depot=true;var required=reserve();for(int i=0;i<stock.length;i++)stock[i]+=b.items.get(required[i].item);}
  }}
  boolean stocked(){var req=reserve();for(int i=0;i<req.length;i++)if(stock[i]<req[i].amount)return false;return true;}
 }
 private static boolean reached(int stage,int[] p,View v){return switch(stage){
  case 0->(p[6]&1)!=0;case 1->v.iron&&v.clay&&v.water;
  case 2->p[1]>=40&&p[2]>=20;case 3->p[3]>=20&&p[4]>=10&&(p[6]&6)==6;
  case 4->v.depot&&(p[6]&8)!=0;case 5->p[5]>=40&&(p[6]&16)!=0;
  case 6->v.armed&&(p[6]&32)!=0;case 7->v.stocked();default->false;};}
 private static void createDisplay(){
  for(int i=0;i<9;i++)Vars.state.rules.objectiveFlags.remove(PREFIX+i);
  Vars.state.rules.objectives=new MapObjectives();goals=new FlagObjective[9];
  for(int i=0;i<9;i++){var o=new FlagObjective(PREFIX+i,"");if(i>0)o.parent(goals[i-1]);goals[i]=o;Vars.state.rules.objectives.add(o);}
  goals[1].markers(new PointMarker(48,18),new PointMarker(48,48),new PointMarker(27,34));
  displayed=Vars.state.rules;displayedIssue=null;
 }
 private static String machineHint(View v,int stage){
  for(Building b:v.machines){
   boolean steel=b.block==IndustrialContent.steelFurnace;
   if(stage==5&&!steel||stage!=5&&steel)continue;
   String key=null;
   if(!b.enabled)key="disabled";
   else if(!steel&&((ReductionFurnace.FurnaceBuild)b).reason()==IndustrialBatchModel.Reason.OUTPUT_BLOCKED)
    key=b.items.get(IndustrialContent.furnaceSlag)>=b.getMaximumAccepted(IndustrialContent.furnaceSlag)?"slag":"product";
   else if(steel&&b.items.get(IndustrialContent.furnaceSlag)>=b.block.itemCapacity)key="slag";
   else if(steel&&b.items.get(IndustrialContent.steel)>=b.block.itemCapacity)key="product";
   else if(steel||!((ReductionFurnace.FurnaceBuild)b).batch.batchActive()){
    if(b.items.get(steel?IndustrialContent.pigIron:IndustrialContent.ironOre)<(steel?2:3))key=steel?"pig":"ore";
    else if(b.items.get(Items.coal)<2)key="coal";
    else if(!steel&&b.liquids.get(Liquids.water)<6)key="water";
   }
   if(key!=null)return tr("problem."+key,b.tileX(),b.tileY());
  }return "";
 }
 private static void refresh(){
  if(!marked())return;
  if(displayed!=Vars.state.rules||goals==null)createDisplay();
  int[] p=read();gates(p);
  if(p==null||!supported()){
   String issue=p==null?"invalid":"unsupported";
   if(!issue.equals(displayedIssue)){createDisplay();displayedIssue=issue;}
   for(var g:goals)g.hidden=true;goals[0].hidden=false;goals[0].text="\n\n\n"+tr(issue);return;
  }
  if(displayedIssue!=null)createDisplay();View v=new View();
  while(p[7]<8&&reached(p[7],p,v))p[7]++;write(p);
  for(int i=0;i<9;i++){goals[i].hidden=false;goals[i].text=tr("step."+i);goals[i].details=tr("detail."+i);if(i<p[7]){Vars.state.rules.objectiveFlags.add(PREFIX+i);goals[i].done();}}
  goals[2].text+="\n"+tr("iron-count",p[1],p[2]);goals[3].text+="\n"+tr("form-count",p[3],p[4]);goals[5].text+="\n"+tr("steel-count",p[5]);
  if(p[7]==7){StringJoiner j=new StringJoiner(" / ");var req=reserve();for(int i=0;i<req.length;i++)j.add(req[i].item.localizedName+" "+v.stock[i]+"/"+req[i].amount);goals[7].text+="\n"+j;}
  if(p[7]<8)goals[p[7]].text+="\n"+tr("hint."+p[7]);
  if(p[7]==2||p[7]==5)goals[p[7]].text+="\n"+machineHint(v,p[7]);
  goals[p[7]].text="\n\n\n"+goals[p[7]].text;
 }
 private InitialChapter(){}
}
