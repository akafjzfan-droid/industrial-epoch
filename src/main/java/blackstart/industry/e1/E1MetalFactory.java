package blackstart.industry.e1;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.scene.ui.layout.Table;
import arc.util.io.Reads;
import arc.util.io.Writes;
import blackstart.industry.IndustrialPowerPort;
import java.io.*;
import java.util.*;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.ui.Bar;
import mindustry.world.Tile;
import mindustry.world.meta.Stat;

/** E1 metal batches: items are prepaid only on positive work; outputs commit together. */
public final class E1MetalFactory extends IndustrialPowerPort {
 public final String recipeKey,researchKey;
 public final double ratedPower;
 private final E1RecipeModes modes;
 private static final double EPS=1e-7;
 public E1MetalFactory(String name,String recipeKey,String researchKey,double power){
  this(name,recipeKey,researchKey,power,null);
 }
 public E1MetalFactory(String name,String recipeKey,String researchKey,double power,String alternate){
  super(name,power);this.recipeKey=recipeKey;this.researchKey=researchKey;ratedPower=power;
  modes=alternate==null?null:new E1RecipeModes(recipeKey,alternate);
  if(modes!=null){configurable=true;config(String.class,(MetalBuild build,String id)->build.select(id));}
  size=4;hasItems=true;itemCapacity=80;hasLiquids=false;hasPower=power>0;consumesPower=power>0;
  canOverdrive=false;alwaysUnlocked=true;showPowerObservation=false;buildType=MetalBuild::new;
 }
 public E1RecipeRegistry.Definition recipe(){return E1RecipeRegistry.find(recipeKey,1);}
 @Override public boolean canPlaceOn(Tile t,Team team,int rotation){return (Vars.state!=null&&Vars.state.isEditor()||E1WorldState.canUse(researchKey,team))&&super.canPlaceOn(t,team,rotation);}
 @Override public void setBars(){super.setBars();removeBar("power");addBar("e1-work",(MetalBuild b)->new Bar(()->E1WorldState.text("factory.state."+b.stateCode()),()->Color.valueOf("d7ad71"),b::progress));}
 @Override public void setStats(){super.setStats();stats.add(Stat.output,t->{
  for(String id:modes==null?List.of(recipeKey):modes.ids){t.add(recipeText(E1RecipeRegistry.find(id,1))).width(340).wrap().left();t.row();}
 });}
 private double recipePower(E1RecipeRegistry.Definition r){return modes==null?ratedPower:r.energyGE()/r.seconds();}
 private String recipeText(E1RecipeRegistry.Definition r){
  if(r==null)return E1WorldState.text("factory.state.invalid");var in=new ArrayList<String>();var out=new ArrayList<String>();
  for(var i:r.inputs())in.add(i.amount()+" "+i.item().localizedName);for(var i:r.outputs())out.add(i.amount()+" "+i.item().localizedName);
  return E1WorldState.text("factory.recipe",String.join(" + ",in),String.join(" + ",out),r.seconds())+"\n"+E1WorldState.text("metal.energy",r.energyGE(),recipePower(r));
 }
 public class MetalBuild extends PortBuild {
  public boolean paid,invalid;
  public double workSeconds,energySpent,totalEnergy;
  public long batches,fuelConsumed;
  public String recipeId="",invalidReason="";
  public int recipeRevision;
  private String paidInputs="";
  private String selected=recipeKey;
  private byte[] opaque;private byte opaqueVersion;
  public E1RecipeRegistry.Definition activeRecipe(){return E1RecipeRegistry.find(paid?recipeId:selected,paid?recipeRevision:1);}
  private boolean selectable(String id){return !paid&&!invalid&&modes!=null&&modes.ids.contains(id)&&allowed()&&E1RecipeModes.outletsAvailable(team,id);}
  private void select(String id){if((Vars.net==null||!Vars.net.client())&&selectable(id))selected=id;}
  @Override public Object config(){return modes==null?super.config():selected;}
  @Override public void buildConfiguration(Table table){if(modes!=null)modes.show(table,this,this::selectable);else super.buildConfiguration(table);}
  private boolean allowed(){var c=E1Context.industrial();return c.enabled()&&c.valid()&&E1WorldState.canUse(researchKey,team);}
  private String signature(E1RecipeRegistry.Definition r){StringBuilder s=new StringBuilder();for(var i:r.inputs())s.append(i.item().name).append(':').append(i.amount()).append(';');return s.toString();}
  public float progress(){var r=activeRecipe();return paid&&r!=null?(float)Math.min(1,workSeconds/r.seconds()):0;}
  private boolean quantitiesValid(){
   if(items==null||!Double.isFinite(workSeconds)||workSeconds<0||!Double.isFinite(energySpent)||energySpent<0||!Double.isFinite(totalEnergy)||totalEnergy<0||batches<0||fuelConsumed<0)return false;
   var r=activeRecipe();if(r==null)return false;for(var i:r.inputs())if(items.get(i.item())<0)return false;for(var i:r.outputs())if(items.get(i.item())<0)return false;return true;
  }
  public boolean room(){var r=activeRecipe();if(r==null)return false;for(var i:r.outputs())if(items.get(i.item())>itemCapacity-i.amount())return false;return true;}
  private boolean ready(){return !invalid&&enabled&&allowed()&&E1RecipeModes.outletsAvailable(team,selected)&&quantitiesValid()&&room()&&(paid||items.has(E1RecipeRegistry.items(activeRecipe().inputs())));}
  public String stateCode(){
   if(invalid||!quantitiesValid())return "invalid";var c=E1Context.industrial();if(!c.enabled())return "world";if(!c.valid())return "invalid";
   if(!allowed())return E1WorldState.unavailableState();if(!E1RecipeModes.outletsAvailable(team,selected))return "outlet";if(!enabled)return "disabled";if(Vars.state!=null&&Vars.state.isPaused())return "paused";if(!room())return "blocked";
   if(!paid&&!items.has(E1RecipeRegistry.items(activeRecipe().inputs())))return "items";
   if(ratedPower>0&&observation().receivedEnergy()<=0)return "power";return paid?"working":"ready";
  }
  @Override public int getMaximumAccepted(Item i){return itemCapacity;}
  @Override public boolean acceptItem(Building from,Item i){if(invalid||!allowed()||!E1RecipeModes.outletsAvailable(team,selected)||items.get(i)>=itemCapacity)return false;for(var s:activeRecipe().inputs())if(i==s.item())return true;return false;}
  @Override protected double demandPower(){
   if(!ready()||ratedPower<=0)return 0;double seconds=delta()/60d;if(!Double.isFinite(seconds)||seconds<=0)return 0;
   var r=activeRecipe();return Math.min(recipePower(r),Math.max(0,r.energyGE()-energySpent)/seconds);
  }
  @Override protected void settle(Observation receipt){
   if(invalid||!enabled||!allowed())return;
   if(!quantitiesValid()){invalid=true;invalidReason="quantity";return;}
   var r=activeRecipe();
   if(modes==null){for(var out:r.outputs())dump(out.item());}
   else for(Item output:modes.outputs)if(items.get(output)>0)dump(output);
   if(!E1RecipeModes.outletsAvailable(team,selected)||!room())return;
   if(paid&&r.seconds()-workSeconds<=EPS){complete(r);return;}
   double powerPerSecond=recipePower(r);
   double budget=powerPerSecond>0?receipt.receivedEnergy()/powerPerSecond:receipt.effectiveSeconds();
   if(!Double.isFinite(budget)||budget<=0)return;
   double work=Math.min(Math.max(0,r.seconds()-workSeconds),Math.min(budget,receipt.effectiveSeconds()));if(work<=EPS)return;
   if(!paid){
    if(!items.has(E1RecipeRegistry.items(r.inputs())))return;
    long coal=0;for(var i:r.inputs())if(i.item()==Items.coal)coal+=i.amount();
    if(fuelConsumed>Long.MAX_VALUE-coal){invalid=true;invalidReason="fuel-overflow";return;}
    paidInputs=signature(r);items.remove(E1RecipeRegistry.items(r.inputs()));recipeId=r.id();recipeRevision=r.revision();paid=true;fuelConsumed+=coal;
   }
   double energy=work*powerPerSecond;workSeconds+=work;energySpent+=energy;totalEnergy+=energy;
   if(!Double.isFinite(totalEnergy)){invalid=true;invalidReason="energy-overflow";return;}
   if(r.seconds()-workSeconds<=EPS)complete(r);
  }
  private void complete(E1RecipeRegistry.Definition r){
   if(!paid||!room())return;if(batches==Long.MAX_VALUE){invalid=true;invalidReason="batch-overflow";return;}
   for(var i:r.outputs())items.add(i.item(),i.amount());batches++;paid=false;workSeconds=0;energySpent=0;recipeId="";recipeRevision=0;paidInputs="";
  }
  @Override public void draw(){Draw.reset();Draw.rect(region,x,y,size*8f,size*8f);Draw.reset();}
  @Override public void display(Table t){super.display(t);t.row();t.label(this::description).width(360).wrap().left();}
  public String description(){
   var lines=new ArrayList<String>();lines.add(E1WorldState.text("factory.state."+stateCode()));var r=activeRecipe();if(r==null||invalid)return String.join("\n",lines);
   if(modes!=null)lines.add(E1WorldState.text("mode."+selected));
   lines.add(recipeText(r));if(paid)lines.add(E1WorldState.text("metal.paid",workSeconds,r.seconds(),energySpent));
   else for(var i:r.inputs())lines.add(E1WorldState.text("factory.input",i.item().localizedName,items.get(i.item()),i.amount()));
   for(var i:r.outputs())lines.add(E1WorldState.text("factory.output",i.item().localizedName,items.get(i.item()),itemCapacity,i.amount()));
   if(ratedPower>0)lines.add(observation().state()==SupplyState.UNAVAILABLE?E1WorldState.text("metal.unobserved"):E1WorldState.text("metal.actual-power",observation().deliveredPowerPerSecond()));
   if(ratedPower==0)lines.add(E1WorldState.text("metal.fuel",fuelConsumed));return String.join("\n",lines);
  }
  @Override public byte version(){return opaque!=null?opaqueVersion:(byte)(modes!=null?2:1);}
  @Override public void write(Writes w){super.write(w);writePayload(w);}
  private void writePayload(Writes w){
   if(opaque!=null){w.i(opaque.length);w.b(opaque);return;}
   try{var bytes=new ByteArrayOutputStream();var o=new DataOutputStream(bytes);o.writeBoolean(paid);o.writeBoolean(invalid);o.writeUTF(invalidReason);o.writeUTF(recipeId);o.writeInt(recipeRevision);o.writeUTF(paidInputs);o.writeDouble(workSeconds);o.writeDouble(energySpent);o.writeDouble(totalEnergy);o.writeLong(batches);o.writeLong(fuelConsumed);if(modes!=null)o.writeUTF(selected);o.flush();byte[] b=bytes.toByteArray();if(b.length>4096)throw new IllegalStateException("E1 metal payload too large");w.i(b.length);w.b(b);}catch(IOException bad){throw new IllegalStateException(bad);}
  }
  @Override public void read(Reads r,byte version){super.read(r,version);readPayload(r,version);}
  private void readPayload(Reads r,byte version){
   int size=r.i();if(size<0||size>4096)throw new IllegalArgumentException("E1 metal payload length");byte[] raw=r.b(size);opaque=null;opaqueVersion=version;
   if(version!=1&&(version!=2||modes==null)){opaque=raw;invalid=true;invalidReason="revision";return;}
   try{var in=new DataInputStream(new ByteArrayInputStream(raw));paid=in.readBoolean();invalid=in.readBoolean();invalidReason=in.readUTF();recipeId=in.readUTF();recipeRevision=in.readInt();paidInputs=in.readUTF();workSeconds=in.readDouble();energySpent=in.readDouble();totalEnergy=in.readDouble();batches=in.readLong();fuelConsumed=in.readLong();selected=version==2?in.readUTF():recipeKey;var def=activeRecipe();
    boolean ok=(modes==null?recipeKey.equals(selected):modes.ids.contains(selected))&&in.available()==0&&def!=null&&Double.isFinite(workSeconds)&&workSeconds>=0&&Double.isFinite(energySpent)&&energySpent>=0&&Double.isFinite(totalEnergy)&&totalEnergy>=energySpent&&batches>=0&&fuelConsumed>=0;
    if(paid&&def!=null)ok&=recipeId.equals(selected)&&recipeRevision==1&&paidInputs.equals(signature(def))&&workSeconds<=def.seconds()+EPS&&Math.abs(energySpent-workSeconds*recipePower(def))<1e-5;
    else if(!paid)ok&=recipeId.isEmpty()&&recipeRevision==0&&paidInputs.isEmpty()&&workSeconds==0&&energySpent==0;
    if(!ok||invalid){opaque=raw;invalid=true;if(invalidReason.isEmpty())invalidReason="snapshot";}
   }catch(IOException|RuntimeException bad){opaque=raw;invalid=true;invalidReason="payload";}
  }
 }
}
