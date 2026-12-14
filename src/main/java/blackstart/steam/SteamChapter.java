package blackstart.steam;
import arc.*;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import mindustry.*;
import mindustry.game.*;
import mindustry.game.MapObjectives.FlagObjective;
import mindustry.gen.*;
import mindustry.ui.dialogs.BaseDialog;

/** Per-world continuation; observes actual batch commits, never grants products. */
public final class SteamChapter {
 public static final String MARK="blackstart.steam.chapter",DATA="blackstart.steam.progress";
 static Rules shown;static float timer;static FlagObjective goal;
 static boolean marked(){return Vars.state!=null&&"1".equals(Vars.state.rules.tags.get(MARK));}
 static boolean supported(){return marked()&&!Vars.state.rules.infiniteResources&&!Vars.state.rules.editor&&!Vars.net.active();}
 static boolean initialComplete(){return "1".equals(Vars.state.rules.tags.get("blackstart.initial.chapter"))&&"1,40,20,20,10,40,63,8".equals(Vars.state.rules.tags.get("blackstart.initial.progress"));}
 public static int[] progress(){
  String s=Vars.state.rules.tags.get(DATA,"1,0,0,0");try{
   String[] a=s.split(",",-1);if(a.length!=4)return null;int[] p=new int[4];for(int i=0;i<4;i++)p[i]=Integer.parseInt(a[i]);
   // Last field: 0=no paid frame, 2=paid frame awaiting machining, 1=chapter complete.
   if(p[0]!=1||p[1]<0||p[1]>3||p[2]<0||p[2]>2||p[3]<0||p[3]>2||p[3]==1&&(p[1]<3||p[2]<2)||p[3]==2&&p[2]<2)return null;return p;
  }catch(RuntimeException e){return null;}
 }
 static void write(int[] p){Vars.state.rules.tags.put(DATA,p[0]+","+p[1]+","+p[2]+","+p[3]);}
 public static boolean begin(){
  if(!initialComplete()||Vars.net.active()||Vars.state.rules.infiniteResources||Vars.state.rules.editor)return false;
  Vars.state.rules.tags.put(MARK,"1");Vars.state.rules.tags.remove("blackstart.initial.chapter");
  if(!Vars.state.rules.tags.containsKey(DATA))write(new int[]{1,0,0,0});
  Vars.state.rules.objectives.clear();shown=null;refresh();return true;
 }
 public static void committed(BatchMachine.BatchBuild b){
  blackstart.campaign.part1.PartOneProgress.steamCommitted(b);
  if(!supported()||b.team!=Vars.state.rules.defaultTeam)return;int[] p=progress();if(p==null)return;
  if(b.block==SteamContent.workshop)p[1]=Math.min(3,p[1]+1);
  if(b.block==SteamContent.assembly)p[2]=Math.min(2,p[2]+1);write(p);
 }
 public static String status(){int[] p=progress();if(!supported()||p==null)return Core.bundle.get("steam.chapter.unsupported");return Core.bundle.format(p[3]==1?"steam.chapter.complete":p[3]==2?"steam.chapter.frame-paid":"steam.chapter.progress",p[1],p[2]);}
 static void refresh(){
  if(Vars.state==null)return;
  if("1".equals(Vars.state.rules.tags.get("blackstart.initial.chapter"))){
   // Start accounting before allowing any paid C03 construction or production.
   for(var b:SteamContent.blocks())Vars.state.rules.bannedBlocks.add(b);
  }
  if(!marked())return;
  int[] p=progress();boolean valid=supported()&&p!=null;
  if(valid&&p[3]==2&&p[1]>=3&&p[2]>=2){
   for(var t:Vars.world.tiles)if(t.isCenter()&&t.build!=null&&t.build.team==Vars.state.rules.defaultTeam&&t.block()==SteamContent.generatorFrame){p[3]=1;write(p);break;}
  }
  for(var b:SteamContent.blocks())if(valid)Vars.state.rules.bannedBlocks.remove(b);else Vars.state.rules.bannedBlocks.add(b);
  if(shown!=Vars.state.rules){shown=Vars.state.rules;Vars.state.rules.objectives.clear();goal=new FlagObjective("blackstart.steam.display", "");Vars.state.rules.objectives.add(goal);}
  goal.text=blackstart.electric.FirstPowerGateUi.managesSteamHud()?"":"\n\n\n"+status();goal.details=Core.bundle.get("steam.chapter.detail");
  if(valid&&p[3]==1){Vars.state.rules.objectiveFlags.add("blackstart.steam.completed");}
 }
 public static void showGuide(){var d=new BaseDialog(Core.bundle.get("steam.guide.title"));d.cont.add(Core.bundle.get("steam.guide.body")).width(680).wrap().left();d.addCloseButton();d.show();}
 public static void install(){
  Events.on(EventType.WorldLoadEvent.class,e->{shown=null;timer=0;refresh();});
  Events.run(EventType.Trigger.update,()->{if(Vars.state==null||!Vars.state.isPlaying())return;timer+=Time.delta;if(timer>=15){timer=0;refresh();}});
  Events.on(EventType.BlockBuildEndEvent.class,e->{
   if(e.breaking||!supported()||e.team!=Vars.state.rules.defaultTeam||e.tile.block()!=SteamContent.generatorFrame)return;
   int[] p=progress();if(p!=null&&p[2]>=2){p[3]=p[1]>=3?1:2;write(p);refresh();}
  });
  Events.on(EventType.ClientLoadEvent.class,e->Core.app.post(()->{
   Table t=new Table();t.setFillParent(true);t.bottom().left().marginLeft(12).marginBottom(250);
   t.visible(()->Vars.state.isGame()&&Vars.ui.hudfrag.shown&&!blackstart.electric.FirstPowerGateUi.managesSteamHud()&&(marked()||initialComplete()));
   var button=t.button(Core.bundle.get("steam.guide.open"),()->{if(!marked()&&!begin())return;showGuide();}).width(150).height(42).get();
   button.update(()->button.setText(Core.bundle.get(marked()?"steam.guide.open":"steam.guide.begin")));Vars.ui.hudGroup.addChild(t);
  }));
 }
}
