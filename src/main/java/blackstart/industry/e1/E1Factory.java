package blackstart.industry.e1;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import blackstart.steam.SteamArt;
import blackstart.steam.SteamContent;
import java.io.*;
import java.util.*;
import mindustry.Vars;
import mindustry.content.Liquids;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.ui.Bar;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.meta.Stat;

/** World-tick batch settlement with prepaid items and continuous, actually withdrawn steam. */
public abstract class E1Factory extends Block {
 public final String recipeKey, researchKey;
 private final boolean steamProcess;
 private final E1RecipeModes modes;
 private static final int MAX_STATE_BYTES=4096;
 private static final double TIME_EPS=1e-7, LIQUID_EPS=1e-4;

 protected E1Factory(String name,String recipeKey,String researchKey,boolean steamProcess){
  this(name,recipeKey,researchKey,steamProcess,null);
 }
 protected E1Factory(String name,String recipeKey,String researchKey,boolean steamProcess,String alternate){
  super(name);this.recipeKey=recipeKey;this.researchKey=researchKey;this.steamProcess=steamProcess;
  modes=alternate==null?null:new E1RecipeModes(recipeKey,alternate);
  if(modes!=null){configurable=true;config(String.class,(FactoryBuild build,String id)->build.select(id));}
  size=4;solid=true;update=true;hasItems=true;hasLiquids=steamProcess;hasPower=false;
  outputsLiquid=steamProcess;itemCapacity=80;liquidCapacity=240;rotate=steamProcess;sync=true;
  canOverdrive=false;alwaysUnlocked=true;buildType=FactoryBuild::new;
 }
 public E1RecipeRegistry.Definition recipe(){return E1RecipeRegistry.find(recipeKey,1);}
 @Override public boolean canPlaceOn(Tile tile,Team team,int rotation){
  return (Vars.state!=null&&Vars.state.isEditor()||E1WorldState.canUse(researchKey,team))&&super.canPlaceOn(tile,team,rotation);
 }
 @Override public boolean rotatedOutput(int tileX,int tileY,Tile destination){
  if(!steamProcess||destination==null||!(destination.build instanceof mindustry.world.blocks.liquid.Conduit.ConduitBuild conduit))return super.rotatedOutput(tileX,tileY,destination);
  Building source=Vars.world.build(tileX,tileY);
  if(source==null||source.relativeToEdge(destination)==source.rotation)return false;
  return !((mindustry.world.blocks.liquid.Conduit)conduit.block).lookingAt(destination,conduit.rotation,tileX,tileY,this);
 }
 @Override public void setStats(){super.setStats();stats.add(Stat.output,table->{
  for(String id:modes==null?List.of(recipeKey):modes.ids){table.add(recipeDescription(E1RecipeRegistry.find(id,1))).width(320).wrap().left();table.row();}
 });}
 private String recipeDescription(E1RecipeRegistry.Definition r){
  if(r==null)return E1WorldState.text("factory.state.invalid");
  var in=new ArrayList<String>();var out=new ArrayList<String>();
  for(var s:r.inputs())in.add(s.amount()+" "+s.item().localizedName);
  for(var s:r.outputs())out.add(s.amount()+" "+s.item().localizedName);
  if(r.steamLU()>0)in.add(r.steamLU()+" LU "+SteamContent.steam.localizedName);
  if(r.waterLU()>0)out.add(r.waterLU()+" LU "+Liquids.water.localizedName);
  return E1WorldState.text("factory.recipe",String.join(" + ",in),String.join(" + ",out),r.seconds());
 }
 @Override public void setBars(){
  super.setBars();removeBar("liquid");
  addBar("e1-progress",(FactoryBuild b)->new Bar(()->E1WorldState.text("factory.state."+b.stateCode()),()->Color.valueOf("d7ad71"),b::progressFraction));
  if(steamProcess){addLiquidBar(SteamContent.steam);addLiquidBar(Liquids.water);}
 }

 public class FactoryBuild extends Building {
  public boolean paid,invalid;
  public double elapsedTicks,steamSpent;
  public long batches;
  public String recipeId="",invalidReason="";
  public int recipeRevision;
  private List<PaidItem> paidItems=List.of();
  private byte[] opaqueState;
  private byte opaqueRevision;
  private record PaidItem(String name,int amount){}
  private String selected=recipeKey;

  public E1RecipeRegistry.Definition activeRecipe(){return E1RecipeRegistry.find(paid?recipeId:selected,paid?recipeRevision:1);}
  private boolean selectable(String id){return !paid&&!invalid&&modes!=null&&modes.ids.contains(id)&&worldAllows()&&E1RecipeModes.outletsAvailable(team,id);}
  private void select(String id){if((Vars.net==null||!Vars.net.client())&&selectable(id))selected=id;}
  @Override public Object config(){return modes==null?super.config():selected;}
  @Override public void buildConfiguration(Table table){if(modes!=null)modes.show(table,this,this::selectable);else super.buildConfiguration(table);}
  public float progressFraction(){var r=activeRecipe();return r!=null&&paid?(float)Math.min(1,elapsedTicks/(r.seconds()*60)):0;}
  private boolean worldAllows(){var c=E1Context.industrial();return c.enabled()&&c.valid()&&E1WorldState.canUse(researchKey,team);}
  public boolean room(){var r=activeRecipe();return r!=null&&room(r);}
  private boolean room(E1RecipeRegistry.Definition r){
   for(var s:r.outputs())if(items.get(s.item())>itemCapacity-s.amount())return false;
   return r.waterLU()<=0||liquids.get(Liquids.water)<=liquidCapacity-r.waterLU();
  }
  public String stateCode(){
   if(invalid||activeRecipe()==null)return "invalid";
   var context=E1Context.industrial();if(!context.enabled())return "world";if(!context.valid())return "invalid";
   if(!E1WorldState.canUse(researchKey,team))return E1WorldState.unavailableState();
   if(!E1RecipeModes.outletsAvailable(team,selected))return "outlet";
   if(!enabled)return "disabled";if(Vars.state!=null&&Vars.state.isPaused())return "paused";
   if(!room())return "blocked";
   var r=activeRecipe();if(!paid&&!items.has(E1RecipeRegistry.items(r.inputs())))return "items";
   if(r.steamLU()>0&&liquids.get(SteamContent.steam)<=0)return "steam";
   return paid?"working":"ready";
  }
  @Override public int getMaximumAccepted(Item item){return itemCapacity;}
  @Override public boolean acceptItem(Building source,Item item){
   if(invalid||!worldAllows()||items.get(item)>=itemCapacity)return false;
   var r=activeRecipe();if(r==null||!E1RecipeModes.outletsAvailable(team,selected))return false;for(var s:r.inputs())if(s.item()==item)return true;return false;
  }
  @Override public boolean acceptLiquid(Building source,Liquid liquid){
   return steamProcess&&!invalid&&worldAllows()&&liquid==SteamContent.steam&&liquids.get(liquid)<liquidCapacity
    &&(source==null||source==this||relativeToEdge(source.tile)!=rotation);
  }
  @Override public boolean canDumpLiquid(Building target,Liquid liquid){return steamProcess&&liquid==Liquids.water&&target!=null&&relativeToEdge(target.tile)==rotation;}
  private boolean quantitiesValid(E1RecipeRegistry.Definition r){
   if(r==null||!Double.isFinite(r.seconds())||r.seconds()<=0||!Double.isFinite(elapsedTicks)||elapsedTicks<0
    ||!Double.isFinite(steamSpent)||steamSpent<0||batches<0)return false;
   for(var s:r.inputs())if(s.item()==null||s.amount()<=0||items.get(s.item())<0)return false;
   for(var s:r.outputs())if(s.item()==null||s.amount()<=0||s.amount()>itemCapacity||items.get(s.item())<0)return false;
   if(steamProcess){float a=liquids.get(SteamContent.steam),b=liquids.get(Liquids.water);if(!Float.isFinite(a)||!Float.isFinite(b)||a<0||b<0)return false;}
   return true;
  }
  @Override public void updateTile(){
   if(invalid||!enabled||Vars.net!=null&&Vars.net.client()||Vars.state==null||Vars.state.isPaused()||!worldAllows())return;
   var r=activeRecipe();if(!quantitiesValid(r)){invalid=true;invalidReason="quantity";return;}
   if(modes==null){for(var s:r.outputs())dump(s.item());}
   else for(Item output:modes.outputs)if(items.get(output)>0)dump(output);
   if(r.waterLU()>0)dumpLiquid(Liquids.water,2f,0);
   if(!E1RecipeModes.outletsAvailable(team,selected)||!room(r))return;
   double total=r.seconds()*60,remaining=total-elapsedTicks;
   if(paid&&remaining<=TIME_EPS){complete(r);return;}
   double ticks=Math.min(Math.max(0,Time.delta),remaining);
   if(!Double.isFinite(ticks)||ticks<=0)return;
   double steamRate=r.steamLU()/total,available=steamProcess?liquids.get(SteamContent.steam):0;
   if(steamRate>0){
    double funded=(steamSpent+available)/steamRate-elapsedTicks;
    if(funded<ticks&&ticks-funded>TIME_EPS)ticks=Math.max(0,funded);
   }
   if(ticks<=TIME_EPS)return;
   if(!paid){
    if(!items.has(E1RecipeRegistry.items(r.inputs())))return;
    var snapshot=new ArrayList<PaidItem>();for(var s:r.inputs())snapshot.add(new PaidItem(s.item().name,s.amount()));
    items.remove(E1RecipeRegistry.items(r.inputs()));paidItems=List.copyOf(snapshot);recipeId=r.id();recipeRevision=r.revision();paid=true;
   }
   double next=Math.min(total,elapsedTicks+ticks);
   if(steamRate>0){
    // Cumulative target corrects float module rounding using only already withdrawn steam.
    // It never reserves a full batch or consumes again after a save/load.
    double wanted=Math.max(0,next*steamRate-steamSpent);
    float before=liquids.get(SteamContent.steam);
    liquids.remove(SteamContent.steam,(float)Math.min(before,wanted));
    steamSpent+=(double)before-liquids.get(SteamContent.steam);
   }
   elapsedTicks=next;
   if(total-elapsedTicks<=TIME_EPS)complete(r);
  }
  private void complete(E1RecipeRegistry.Definition r){
   if(!paid||!room(r))return;
   if(batches==Long.MAX_VALUE){invalid=true;invalidReason="batch-overflow";return;}
   for(var s:r.outputs())items.add(s.item(),s.amount());
   if(r.waterLU()>0)liquids.add(Liquids.water,(float)r.waterLU());
   batches++;paid=false;elapsedTicks=0;steamSpent=0;recipeId="";recipeRevision=0;paidItems=List.of();
  }
  @Override public void draw(){
   Draw.reset();if(steamProcess)SteamArt.drawLiquidConnections(this);
   Draw.rect(region,x,y,size*8f,size*8f);
   if(steamProcess)SteamArt.drawLiquidConnectionMounts(this);Draw.reset();
  }
  @Override public void display(Table table){
   super.display(table);table.row();table.label(this::description).width(340).wrap().left();
  }
  private String description(){
   var lines=new ArrayList<String>();lines.add(E1WorldState.text("factory.state."+stateCode()));
   var r=activeRecipe();if(r==null||invalid)return String.join("\n",lines);
   if(modes!=null)lines.add(E1WorldState.text("mode."+selected));
   lines.add(recipeDescription(r));
   if(paid)lines.add(E1WorldState.text("factory.paid",elapsedTicks/60,r.seconds(),steamSpent));
   else for(var s:r.inputs())lines.add(E1WorldState.text("factory.input",s.item().localizedName,items.get(s.item()),s.amount()));
   for(var s:r.outputs())lines.add(E1WorldState.text("factory.output",s.item().localizedName,items.get(s.item()),itemCapacity,s.amount()));
   if(steamProcess){lines.add(E1WorldState.text("factory.liquid",SteamContent.steam.localizedName,liquids.get(SteamContent.steam),liquidCapacity));lines.add(E1WorldState.text("factory.liquid",Liquids.water.localizedName,liquids.get(Liquids.water),liquidCapacity));lines.add(E1WorldState.text("factory.ports"));}
   return String.join("\n",lines);
  }
  @Override public byte version(){return opaqueState!=null?opaqueRevision:(byte)(modes!=null?2:1);}
  @Override public void write(Writes w){
   super.write(w);
   if(opaqueState!=null){w.i(opaqueState.length);w.b(opaqueState);return;}
   try{
    var bytes=new ByteArrayOutputStream();var out=new DataOutputStream(bytes);
    out.writeBoolean(paid);out.writeBoolean(invalid);out.writeUTF(invalidReason);out.writeUTF(recipeId);out.writeInt(recipeRevision);
    out.writeDouble(elapsedTicks);out.writeDouble(steamSpent);out.writeLong(batches);out.writeInt(paidItems.size());
    for(var s:paidItems){out.writeUTF(s.name());out.writeInt(s.amount());}
    if(modes!=null)out.writeUTF(selected);
    out.flush();byte[] data=bytes.toByteArray();if(data.length>MAX_STATE_BYTES)throw new IllegalStateException("E1 factory state too large");w.i(data.length);w.b(data);
   }catch(IOException impossible){throw new IllegalStateException(impossible);}
  }
  @Override public void read(Reads r,byte revision){
   super.read(r,revision);int length=r.i();
   if(length<0||length>MAX_STATE_BYTES)throw new IllegalArgumentException("Invalid E1 factory state length: "+length);
   byte[] raw=r.b(length);opaqueState=null;opaqueRevision=revision;
   if(revision!=1&&(revision!=2||modes==null)){opaqueState=raw;invalid=true;invalidReason="revision";return;}
   try{
    var in=new DataInputStream(new ByteArrayInputStream(raw));
    paid=in.readBoolean();invalid=in.readBoolean();invalidReason=in.readUTF();recipeId=in.readUTF();recipeRevision=in.readInt();
    elapsedTicks=in.readDouble();steamSpent=in.readDouble();batches=in.readLong();int count=in.readInt();
    if(count<0||count>16)throw new IOException("Invalid paid item count");
    var snapshot=new ArrayList<PaidItem>();for(int i=0;i<count;i++)snapshot.add(new PaidItem(in.readUTF(),in.readInt()));paidItems=List.copyOf(snapshot);
    selected=revision==2?in.readUTF():recipeKey;
    var def=activeRecipe();
    boolean valid=(modes==null?recipeKey.equals(selected):modes.ids.contains(selected))&&in.available()==0&&def!=null&&Double.isFinite(elapsedTicks)&&elapsedTicks>=0&&Double.isFinite(steamSpent)&&steamSpent>=0&&batches>=0;
    if(paid){
     valid&=selected.equals(recipeId)&&recipeRevision==1&&def!=null;
     if(def!=null){
      valid&=elapsedTicks<=def.seconds()*60+TIME_EPS&&Math.abs(steamSpent-elapsedTicks*def.steamLU()/(def.seconds()*60))<=LIQUID_EPS&&count==def.inputs().size();
      if(count==def.inputs().size())for(int i=0;i<count;i++){var expected=def.inputs().get(i);var actual=paidItems.get(i);valid&=actual.name().equals(expected.item().name)&&actual.amount()==expected.amount();}
     }
    }else valid&=recipeId.isEmpty()&&recipeRevision==0&&elapsedTicks==0&&steamSpent==0&&count==0;
    if(invalid||!valid){opaqueState=raw;invalid=true;if(invalidReason.isEmpty())invalidReason="snapshot";}
   }catch(IOException|RuntimeException bad){opaqueState=raw;invalid=true;invalidReason="payload";}
  }
 }
}
