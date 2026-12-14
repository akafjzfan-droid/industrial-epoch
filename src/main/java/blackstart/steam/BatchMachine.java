package blackstart.steam;

import arc.*;
import arc.graphics.Color;
import arc.graphics.g2d.*;
import arc.math.Mathf;
import arc.scene.ui.layout.Table;
import arc.util.io.*;
import mindustry.*;
import mindustry.gen.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.ui.Bar;
import mindustry.world.meta.*;

/** Game-unit batch process. Paid WIP is independent of live input buffers. */
public class BatchMachine extends Block {
 public ItemStack[] inputs=ItemStack.empty, outputs=ItemStack.empty;
 public Liquid inputLiquid,outputLiquid;
 public float inputAmount,outputAmount,workTicks=120;
 public int appearance;
 public Block iconSource;
 public BatchMachine(String name){
  super(name);solid=true;update=true;hasItems=true;hasLiquids=true;hasPower=false;
  itemCapacity=32;liquidCapacity=48;rotate=true;sync=true;canOverdrive=false;
  alwaysUnlocked=true;buildType=BatchBuild::new;
 }
 @Override public void init(){outputsLiquid=outputLiquid!=null;super.init();}
 @Override public boolean rotatedOutput(int tileX,int tileY,Tile destination){
  if(destination==null||!(destination.build instanceof mindustry.world.blocks.liquid.Conduit.ConduitBuild conduit))return super.rotatedOutput(tileX,tileY,destination);
  Building source=Vars.world.build(tileX,tileY);
  if(source==null||source.relativeToEdge(destination)==source.rotation)return false;
  return !((mindustry.world.blocks.liquid.Conduit)conduit.block).lookingAt(destination,conduit.rotation,tileX,tileY,this);
 }
 @Override public void load(){super.load();SteamArt.bind(this);}
 @Override public void setStats(){
  super.setStats();for(var s:inputs)stats.add(Stat.input,s);
  for(var s:outputs)stats.add(Stat.output,s);
  stats.add(Stat.productionTime,workTicks/60f,StatUnit.seconds);
  if(inputLiquid!=null)stats.add(Stat.input,Core.bundle.format("steam.liquid-recipe",inputLiquid.localizedName,inputAmount));
  if(outputLiquid!=null)stats.add(Stat.output,Core.bundle.format("steam.liquid-recipe",outputLiquid.localizedName,outputAmount));
  blackstart.process.ProcessContent.decorateStats(this);
 }
 @Override public void setBars(){
  super.setBars();removeBar("liquid");
  addBar("phase",(BatchBuild b)->new Bar(()->Core.bundle.get("steam.state."+b.stateCode()),()->Color.valueOf("d6b983"),()->b.paid?b.elapsed/workTicks:0));
  if(inputLiquid!=null)addBar("feed",(BatchBuild b)->new Bar(()->Core.bundle.format("steam.input",inputLiquid.localizedName,Mathf.round(b.liquids.get(inputLiquid)*10)/10f,inputAmount),()->inputLiquid.color,()->b.liquids.get(inputLiquid)/liquidCapacity));
  if(outputLiquid!=null)addBar("product",(BatchBuild b)->new Bar(()->Core.bundle.format("steam.output",outputLiquid.localizedName,Mathf.round(b.liquids.get(outputLiquid)*10)/10f,liquidCapacity),()->outputLiquid.color,()->b.liquids.get(outputLiquid)/liquidCapacity));
 }
 public class BatchBuild extends Building {
  public boolean paid,invalid;
  public float elapsed;
  public long batches;
  @Override public void display(Table table){super.display(table);table.row();table.label(()->BatchDiagnostics.describe(this)).width(260).wrap().left();}
  public boolean room(){
   for(var s:outputs)if(items.get(s.item)>itemCapacity-s.amount)return false;
   return outputLiquid==null||liquids.get(outputLiquid)<=liquidCapacity-outputAmount;
  }
  public String stateCode(){
   if(invalid)return "invalid";if(!enabled)return "disabled";
   if(!room())return "blocked";if(paid)return "working";
   if(inputLiquid!=null&&liquids.get(inputLiquid)<inputAmount)return inputLiquid==SteamContent.steam?"steam":"water";
   if(!items.has(inputs))return "items";return "ready";
  }
  @Override public boolean acceptItem(Building source,Item item){
   if(invalid||items.get(item)>=itemCapacity)return false;
   for(var s:inputs)if(s.item==item)return true;return false;
  }
  @Override public boolean acceptLiquid(Building source,Liquid liquid){
   return !invalid&&liquid==inputLiquid&&liquids.get(liquid)<liquidCapacity&&(source==null||source==this||relativeToEdge(source.tile)!=rotation);
  }
  @Override public boolean canDumpLiquid(Building to,Liquid liquid){return liquid==outputLiquid&&relativeToEdge(to.tile)==rotation;}
  @Override public void updateTile(){
   if(invalid||!enabled||Vars.net.client())return;
   for(var s:outputs)dump(s.item);
   if(outputLiquid!=null)dumpLiquid(outputLiquid,2f,0);
   if(!enabled||!room())return;
   if(!paid){
    if(!items.has(inputs)||inputLiquid!=null&&liquids.get(inputLiquid)<inputAmount)return;
    items.remove(inputs);if(inputLiquid!=null)liquids.remove(inputLiquid,inputAmount);
    paid=true;elapsed=0;
   }
   elapsed=Math.min(workTicks,elapsed+delta());
   if(elapsed>=workTicks&&room()){
    for(var s:outputs)items.add(s.item,s.amount);
    if(outputLiquid!=null)liquids.add(outputLiquid,outputAmount);
    paid=false;elapsed=0;batches++;
    SteamChapter.committed(this);
   }
  }
  @Override public byte version(){return 1;}
  @Override public void write(Writes w){super.write(w);w.bool(paid);w.f(elapsed);w.l(batches);w.bool(invalid);}
  @Override public void read(Reads r,byte revision){
   super.read(r,revision);paid=r.bool();elapsed=r.f();batches=r.l();invalid=r.bool();
   invalid|=revision!=1||!Float.isFinite(elapsed)||elapsed<0||elapsed>workTicks||batches<0||!paid&&elapsed!=0;
  }
  @Override public void draw(){
   Draw.reset();SteamArt.drawLiquidConnections(this);Draw.rect(region,x,y,size*8f,size*8f);SteamArt.drawLiquidConnectionMounts(this);
   float phase=paid?elapsed/workTicks:0;
   if(appearance==1&&paid&&enabled&&room()){
    Draw.color(Color.valueOf("e6a05e"));Fill.rect(x,y-5.5f,3.2f,1.2f);Draw.reset();
   }
   if(appearance==2&&paid){
    Draw.color(Color.valueOf("b58c5e"));Lines.stroke(.45f);
    for(int i=0;i<3;i++)Lines.lineAngleCenter(x+6.2f,y-5.5f,phase*360+i*60,4.1f);
    Draw.reset();
   }
   if(outputLiquid!=null){
    Draw.color(outputLiquid.color);float edge=size*4f-.8f;
    Fill.square(x+arc.math.Angles.trnsx(rotdeg(),edge),y+arc.math.Angles.trnsy(rotdeg(),edge),.65f);Draw.reset();
   }
  }
 }
}
