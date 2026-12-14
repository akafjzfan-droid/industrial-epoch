package blackstart.electric;
import arc.*;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import mindustry.*;
import mindustry.game.*;
import mindustry.game.MapObjectives.FlagObjective;
import mindustry.type.Item;
import mindustry.content.Items;
import mindustry.ui.dialogs.BaseDialog;
import blackstart.steam.SteamChapter;
/** World-local observed production/build events; no grants or duplicate payments. */
public final class ElectricChapter{
 public static final String MARK="blackstart.electric.chapter",DATA="blackstart.electric.progress";
 static Rules shown;static FlagObjective goal;static float timer;
 static boolean marked(){return Vars.state!=null&&"1".equals(Vars.state.rules.tags.get(MARK));}
 static boolean supported(){return marked()&&!Vars.state.rules.infiniteResources&&!Vars.state.rules.editor&&!Vars.net.active();}
 static boolean predecessor(){return Vars.state!=null&&"1".equals(Vars.state.rules.tags.get(SteamChapter.MARK))&&"1,3,2,1".equals(Vars.state.rules.tags.get(SteamChapter.DATA));}
 // version, paid generator, motors, mined copper, first paid drill position, second, historical completion
 public static int[] progress(){try{
  String[] a=Vars.state.rules.tags.get(DATA,"1,0,0,0,-1,-1,0").split(",",-1);if(a.length!=7)return null;
  int[] p=new int[7];for(int i=0;i<7;i++)p[i]=Integer.parseInt(a[i]);
  if(p[0]!=1||p[1]<0||p[1]>1||p[2]<0||p[2]>4||p[3]<0||p[3]>8||p[4]<-1||p[5]<-1||p[6]<0||p[6]>1)return null;
  if(p[4]>=0&&Vars.world.tile(p[4])==null||p[5]>=0&&(Vars.world.tile(p[5])==null||p[4]<0||p[4]==p[5]||p[3]<8))return null;
  if(p[6]==1&&(p[1]!=1||p[2]!=4||p[3]!=8||p[5]<0))return null;return p;
 }catch(RuntimeException e){return null;}}
 static void write(int[] p){Vars.state.rules.tags.put(DATA,java.util.Arrays.stream(p).mapToObj(Integer::toString).collect(java.util.stream.Collectors.joining(",")));}
 public static boolean begin(){
  if(!predecessor()||Vars.net.active()||Vars.state.rules.infiniteResources||Vars.state.rules.editor)return false;
  Vars.state.rules.tags.put(MARK,"1");Vars.state.rules.tags.remove(SteamChapter.MARK);if(!Vars.state.rules.tags.containsKey(DATA))write(new int[]{1,0,0,0,-1,-1,0});
  shown=null;refresh();return true;
 }
 public static void motorCommitted(MotorBench.MotorBuild b){blackstart.campaign.part1.PartOneProgress.motorCommitted(b);if(!supported()||b.team!=Vars.state.rules.defaultTeam)return;int[] p=progress();if(p==null)return;p[2]=Math.min(4,p[2]+1);write(p);}
 public static void mined(StarterDrill.StarterDrillBuild b,Item item){blackstart.campaign.part1.PartOneProgress.mined(b,item);if(!supported()||b.team!=Vars.state.rules.defaultTeam||item!=Items.copper)return;int[] p=progress();if(p==null)return;p[3]=Math.min(8,p[3]+1);write(p);}
 static boolean drillExists(int pos){var b=Vars.world.build(pos);return b!=null&&b.block==ElectricContent.drill&&b.team==Vars.state.rules.defaultTeam;}
 public static String status(){int[] p=progress();if(!supported()||p==null)return Core.bundle.get("electric.chapter.unsupported");return Core.bundle.format(p[6]==1?"electric.chapter.complete":"electric.chapter.progress",p[2],p[3],(p[4]>=0?1:0)+(p[5]>=0?1:0));}
 static void refresh(){
  if(Vars.state==null)return;
  if("1".equals(Vars.state.rules.tags.get(SteamChapter.MARK))||"1".equals(Vars.state.rules.tags.get("blackstart.initial.chapter")))for(var b:ElectricContent.blocks())Vars.state.rules.bannedBlocks.add(b);
  if(!marked())return;int[] p=progress();boolean valid=supported()&&p!=null;
  for(var b:ElectricContent.blocks())if(valid)Vars.state.rules.bannedBlocks.remove(b);else Vars.state.rules.bannedBlocks.add(b);
  if(valid&&p[6]==0&&p[1]==1&&p[2]==4&&p[3]==8&&p[4]>=0&&p[5]>=0&&drillExists(p[4])&&drillExists(p[5])){p[6]=1;write(p);}
  if(shown!=Vars.state.rules){shown=Vars.state.rules;Vars.state.rules.objectives.clear();goal=new FlagObjective("blackstart.electric.display","");Vars.state.rules.objectives.add(goal);}
  goal.text=FirstPowerGateUi.managesChapterHud()?"":"\n\n\n"+status();goal.details=Core.bundle.get("electric.chapter.detail");if(valid&&p[6]==1)Vars.state.rules.objectiveFlags.add("blackstart.electric.completed");
 }
 public static void guide(){FirstPowerGateUi.showGuide("electric.guide.title","electric.guide.body");}
 public static void install(){
  Events.on(EventType.WorldLoadEvent.class,e->{shown=null;timer=0;refresh();});
  Events.run(EventType.Trigger.update,()->{if(Vars.state==null||!Vars.state.isPlaying())return;timer+=Time.delta;if(timer>=15){timer=0;refresh();}});
  Events.on(EventType.BlockBuildEndEvent.class,e->{
   if(e.breaking||!supported()||e.team!=Vars.state.rules.defaultTeam)return;int[] p=progress();if(p==null)return;
   if(e.tile.block()==ElectricContent.dynamo)p[1]=1;
   if(e.tile.block()==ElectricContent.drill){int pos=e.tile.pos();
    if(pos!=p[4]&&pos!=p[5]){if(p[4]<0||!drillExists(p[4]))p[4]=pos;else if(p[3]>=8&&(p[5]<0||!drillExists(p[5])))p[5]=pos;}
   }
   write(p);refresh();
  });
  Events.on(EventType.ClientLoadEvent.class,e->Core.app.post(()->{
   Table t=new Table();t.setFillParent(true);t.bottom().left().marginLeft(12).marginBottom(250);
   t.visible(()->Vars.state.isGame()&&Vars.ui.hudfrag.shown&&!FirstPowerGateUi.managesChapterHud()&&(marked()||predecessor()));
   var b=t.button(Core.bundle.get("electric.guide.open"),()->{if(!marked()&&!begin())return;guide();}).width(150).height(42).get();b.update(()->b.setText(Core.bundle.get(marked()?"electric.guide.open":"electric.guide.begin")));Vars.ui.hudGroup.addChild(t);
  }));
 }
}
