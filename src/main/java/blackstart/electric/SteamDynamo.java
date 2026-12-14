package blackstart.electric;
import arc.*;
import arc.graphics.g2d.Draw;
import arc.util.io.*;
import mindustry.*;
import mindustry.gen.*;
import mindustry.game.*;
import mindustry.world.*;
import mindustry.world.blocks.power.PowerGenerator;
import mindustry.type.Liquid;
import blackstart.steam.*;
import java.util.*;
/** Pays steam before the native power graph; getter never pays or generates twice. */
public class SteamDynamo extends PowerGenerator {
 private static final Set<DynamoBuild> machines=Collections.newSetFromMap(new IdentityHashMap<>());
 public SteamDynamo(String name){
  super(name);size=3;hasLiquids=true;outputsLiquid=true;liquidCapacity=48;rotate=true;canOverdrive=false;sync=true;
  powerProduction=2f;buildType=DynamoBuild::new;alwaysUnlocked=true;
 }
 public static void install(){
  FirstSteamPower.install();
  FirstPowerAccess.install();
  FirstPowerGateUi.install();
  Events.on(EventType.ResetEvent.class,e->machines.clear());
  Events.on(EventType.WorldLoadEvent.class,e->{machines.clear();for(var t:Vars.world.tiles)if(t.isCenter()&&t.build instanceof DynamoBuild b){b.published=0;machines.add(b);}});
  Events.run(EventType.Trigger.beforeGameUpdate,()->{
   if(Vars.state==null||!Vars.state.isPlaying()||Vars.state.isPaused()||Vars.net.client())return;
   machines.removeIf(b->b.dead||b.tile==null||Vars.world.build(b.pos())!=b);
   for(var b:machines)b.preparePower();
  });
 }
 @Override public boolean rotatedOutput(int tileX,int tileY,Tile destination){
  if(destination==null||!(destination.build instanceof mindustry.world.blocks.liquid.Conduit.ConduitBuild conduit))return super.rotatedOutput(tileX,tileY,destination);
  Building source=Vars.world.build(tileX,tileY);
  if(source==null||source.relativeToEdge(destination)==source.rotation)return false;
  return !((mindustry.world.blocks.liquid.Conduit)conduit.block).lookingAt(destination,conduit.rotation,tileX,tileY,this);
 }
 @Override public void load(){super.load();SteamArt.bind(this);}
 @Override public void setBars(){super.setBars();removeBar("power");addBar("actual-power",(DynamoBuild b)->new mindustry.ui.Bar(()->Core.bundle.format("electric.power.actual",arc.util.Strings.fixed(b.getPowerProduction()*60f,1),120),()->arc.graphics.Color.valueOf("d9ad71"),()->b.getPowerProduction()/powerProduction));}
 @Override public void setStats(){super.setStats();stats.add(mindustry.world.meta.Stat.input,table->table.add(Core.bundle.get("electric.generator.detail")).width(420).wrap().left());}
 @Override public boolean canReplace(Block other){return other==SteamContent.generatorFrame;}
 @Override public boolean canPlaceOn(Tile tile,Team team,int rotation){return tile!=null&&tile.block()==SteamContent.generatorFrame&&tile.team()==team;}
 public class DynamoBuild extends GeneratorBuild {
  public double steamPaid,energyGenerated;private float published;public boolean invalid;
  @Override public void created(){super.created();machines.add(this);}
  @Override public void afterRead(){super.afterRead();published=0;machines.add(this);}
  void preparePower(){
   published=0;productionEfficiency=0;
   if(!enabled||invalid||delta()<=0)return;
   float amount=Math.max(0,Math.min(.1f*delta(),Math.min(liquids.get(SteamContent.steam),liquidCapacity-liquids.get(SteamContent.feedwater))));
   if(amount<=0)return;
   liquids.remove(SteamContent.steam,amount);liquids.add(SteamContent.feedwater,amount);
   steamPaid+=amount;energyGenerated+=amount*20d;published=amount*20f/delta();productionEfficiency=published/powerProduction;
   FirstSteamPower.steamPaid(this,amount,amount*20d);
  }
  @Override public float getPowerProduction(){float result=enabled&&!invalid&&Vars.state!=null&&Vars.state.isPlaying()&&!Vars.state.isPaused()?published:0;FirstSteamPower.sampled(this,result);return result;}
  @Override public void updateTile(){if(enabled&&!invalid&&!Vars.net.client())dumpLiquid(SteamContent.feedwater,2f,0);}
  @Override public boolean acceptLiquid(Building from,Liquid liquid){return !invalid&&liquid==SteamContent.steam&&liquids.get(liquid)<liquidCapacity&&(from==null||from==this||relativeToEdge(from.tile)!=rotation);}
  @Override public boolean canDumpLiquid(Building to,Liquid liquid){return liquid==SteamContent.feedwater&&relativeToEdge(to.tile)==rotation;}
  @Override public void draw(){Draw.reset();SteamArt.drawLiquidConnections(this);Draw.rect(region,x,y,size*8,size*8);SteamArt.drawLiquidConnectionMounts(this);ElectricContent.port(this,SteamContent.feedwater);}
  @Override public byte version(){return 1;}
  @Override public void write(Writes w){super.write(w);w.d(steamPaid);w.d(energyGenerated);w.bool(invalid);}
  @Override public void read(Reads r,byte rev){super.read(r,rev);steamPaid=r.d();energyGenerated=r.d();invalid=r.bool();invalid|=rev!=1||!Double.isFinite(steamPaid)||!Double.isFinite(energyGenerated)||steamPaid<0||energyGenerated<0;published=0;productionEfficiency=0;}
 }
}
