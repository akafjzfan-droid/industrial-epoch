package blackstart.campaign.part1;

import arc.Events;
import blackstart.electric.ElectricContent;
import blackstart.electric.ProcessMotorBuild;
import blackstart.industry.GenericCrafterDiagnostics;
import blackstart.industry.IndustrialContent;
import blackstart.process.ElectricDiagnostics;
import blackstart.process.ProcessContent;
import blackstart.process.WindingBench;
import blackstart.steam.BatchDiagnostics;
import blackstart.steam.BatchMachine;
import blackstart.steam.SteamContent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.world.blocks.production.GenericCrafter.GenericCrafterBuild;

/** Explicit-read pages. All quantities come from existing device diagnostic snapshots. */
public final class ProductionOverview {
 public static final int PAGE_SIZE=30;
 private static boolean installed;
 private static long epoch;
 private static final Map<Building,Long> ownershipChanges=new WeakHashMap<>();
 private ProductionOverview(){}
 public record Target(long epoch,int position,int buildingId,int teamId,String blockName){}
 public record Row(Target target,String localizedName,int x,int y,String stateCode,boolean paid,boolean paused,
                   boolean valid,boolean applicable,int inputShortages,int outputShortages,boolean completionConsumption){
  public Row(Target target,String name,int x,int y,String state,boolean paid,boolean paused,boolean valid,boolean applicable,int inputs,int outputs){
   this(target,name,x,y,state,paid,paused,valid,applicable,inputs,outputs,false);
  }
 }
 public static final class Page {
  private final long epoch;
  private final int teamId,index,pageCount,total,diagnosticsComputed;
  private final double simulationTick;
  private final Object tiles,rules;
  private final List<Row> rows;
  private final Map<Target,Building> originals;
  private final Map<Target,Long> ownership;
  private boolean invalidated;
  private Page(long e,int team,int index,int pages,int total,double tick,Object tiles,Object rules,List<Row> rows,Map<Target,Building> originals,int computed,boolean valid){
   epoch=e;teamId=team;this.index=index;pageCount=pages;this.total=total;simulationTick=tick;this.tiles=tiles;this.rules=rules;
   this.rows=List.copyOf(rows);this.originals=Map.copyOf(originals);var generations=new HashMap<Target,Long>();
   originals.forEach((target,building)->generations.put(target,ownershipChanges.getOrDefault(building,0L)));ownership=Map.copyOf(generations);
   diagnosticsComputed=computed;invalidated=!valid;
  }
  public boolean valid(){return !invalidated;}
  public long epoch(){return epoch;}
  public int teamId(){return teamId;}
  public int index(){return index;}
  public int pageCount(){return pageCount;}
  public int total(){return total;}
  public double simulationTick(){return simulationTick;}
  public int diagnosticsComputed(){return diagnosticsComputed;}
  public List<Row> rows(){return rows;}
 }
 public static void install(){
  if(installed)return;installed=true;
  Events.on(EventType.ResetEvent.class,e->{epoch++;ownershipChanges.clear();});
  Events.on(EventType.WorldLoadBeginEvent.class,e->{epoch++;ownershipChanges.clear();});
  Events.on(EventType.WorldLoadEvent.class,e->epoch++);
  Events.on(EventType.BuildTeamChangeEvent.class,e->{if(e.build!=null)ownershipChanges.put(e.build,ownershipChanges.getOrDefault(e.build,0L)+1);});
 }
 private static boolean inWorld(){return Vars.state!=null&&Vars.state.isGame()&&Vars.world!=null&&Vars.world.tiles!=null&&Vars.state.rules!=null;}
 private static boolean supported(Building b){
  return b instanceof BatchMachine.BatchBuild&&(b.block==SteamContent.conditioner||b.block==SteamContent.boiler||b.block==SteamContent.workshop||b.block==SteamContent.assembly)
   ||b instanceof ProcessMotorBuild&&b.block==ElectricContent.bench
   ||b instanceof WindingBench.WindingBuild&&b.block==ProcessContent.winder
   ||b instanceof GenericCrafterBuild&&(b.block==IndustrialContent.brickKiln||b.block==IndustrialContent.castingTable||b.block==IndustrialContent.steelFurnace);
 }
 private static Page unavailable(Team viewer){return new Page(epoch,viewer==null?-1:viewer.id,0,1,0,Double.NaN,null,null,List.of(),Map.of(),0,false);}
 public static Page capture(Team viewer,int requestedPage){
  install();if(!inWorld()||viewer==null||!Double.isFinite(Vars.state.tick))return unavailable(viewer);
  long capturedEpoch=epoch;Object capturedTiles=Vars.world.tiles,capturedRules=Vars.state.rules;double tick=Vars.state.tick;
  var identities=new ArrayList<Building>();
  // Identity-only scan: no inventory, recipe or diagnostic calls outside the selected page.
  for(Building b:Groups.build)if(b!=null&&!b.dead&&b.tile!=null&&b.team==viewer&&Vars.world.build(b.pos())==b&&supported(b))identities.add(b);
  identities.sort(Comparator.comparing((Building b)->b.block.name).thenComparingInt(Building::tileX).thenComparingInt(Building::tileY).thenComparingInt(Building::id));
  int count=identities.size(),pages=count==0?1:(count-1)/PAGE_SIZE+1,index=Math.max(0,Math.min(requestedPage,pages-1));
  var rows=new ArrayList<Row>();var originals=new HashMap<Target,Building>();int computed=0;
  for(int i=index*PAGE_SIZE;i<Math.min(count,(index+1)*PAGE_SIZE);i++){
   Building b=identities.get(i);Target target=new Target(capturedEpoch,b.pos(),b.id,viewer.id,b.block.name);
   Row row;
   if(b instanceof BatchMachine.BatchBuild batch){
    var s=BatchDiagnostics.inspect(batch);computed++;
    row=new Row(target,b.block.localizedName,b.tileX(),b.tileY(),s.stateCode(),s.paid(),s.paused(),s.observationValid(),true,s.observationValid()?s.inputs().size():-1,s.observationValid()?s.outputs().size():-1);
   }else if(b instanceof GenericCrafterBuild crafter){
    var s=GenericCrafterDiagnostics.inspect(crafter);computed++;
    String state=!s.observationValid()?"invalid":!s.enabled()?"disabled":!s.outputs().isEmpty()?"blocked":!s.inputs().isEmpty()?"items":"ready";
    row=new Row(target,b.block.localizedName,b.tileX(),b.tileY(),state,false,s.paused(),s.observationValid(),s.supported(),s.observationValid()?s.inputs().size():-1,s.observationValid()?s.outputs().size():-1,true);
   }else{
    var s=b instanceof ProcessMotorBuild motor?ElectricDiagnostics.inspect(motor):ElectricDiagnostics.inspect((WindingBench.WindingBuild)b);computed++;
    row=new Row(target,b.block.localizedName,b.tileX(),b.tileY(),s.stateCode(),s.paid(),s.paused(),s.processValid(),s.applicable(),s.processValid()?s.inputs().size():-1,s.processValid()?s.outputs().size():-1);
   }
   rows.add(row);originals.put(target,b);
  }
  var page=new Page(capturedEpoch,viewer.id,index,pages,count,tick,capturedTiles,capturedRules,rows,originals,computed,true);
  current(page,viewer);return page;
 }
 public static boolean current(Page page,Team viewer){
  if(page==null)return false;
  if(page.invalidated||viewer==null||viewer.id!=page.teamId||!inWorld()||page.epoch!=epoch||page.tiles!=Vars.world.tiles||page.rules!=Vars.state.rules){page.invalidated=true;return false;}
  return true;
 }
 public static Building resolve(Page page,Target target,Team viewer){
  if(!current(page,viewer)||target==null||target.epoch()!=page.epoch||target.teamId()!=page.teamId)return null;
  Building original=page.originals.get(target),live=Vars.world.build(target.position());
  if(original==null||live!=original||live.dead||live.tile==null||live.id!=target.buildingId()||live.team!=viewer||live.pos()!=target.position()
   ||live.block==null||!target.blockName().equals(live.block.name)||!supported(live)
   ||page.ownership.get(target).longValue()!=ownershipChanges.getOrDefault(live,0L))return null;
  return live;
 }
}
