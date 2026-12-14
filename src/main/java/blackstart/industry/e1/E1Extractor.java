package blackstart.industry.e1;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.scene.ui.layout.Table;
import arc.util.io.Reads;
import arc.util.io.Writes;
import blackstart.electric.ElectricContent;
import blackstart.industry.IndustrialPowerPort;
import java.io.*;
import mindustry.Vars;
import mindustry.content.Liquids;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.ui.Bar;
import mindustry.world.Tile;
import mindustry.world.meta.Stat;

/** Native sources, bounded output and linear work from this device's settled electrical receipt. */
public final class E1Extractor extends IndustrialPowerPort {
 public final boolean pump;
 public final String researchKey;
 public final double ratedPower;
 // Pinned StarterDrill full-supply factor: optionalEfficiency=1, boost1.6 and warmup1.6.
 // Twice that steady per-tile rate; native discrete comparison retained in test evidence.
 private static final double STARTER_FACTOR=2.56;
 public static final double DRILL_FACTOR=2*STARTER_FACTOR;
 private final double drillFactor;
 private final String ratingKey;
 private record Source(Item ore,int tiles,double rate,boolean mixed){}
 public E1Extractor(String name,boolean pump){
  this(name,pump?"pump":"drill",4,pump?120:180,DRILL_FACTOR,pump?"extractor.pump-rated":"extractor.drill-rated");
 }
 E1Extractor(String name,String researchKey,int footprint,double ratedPower,double drillFactor,String ratingKey){
  super(name,ratedPower);
  this.researchKey=researchKey;
  this.pump=researchKey.equals("pump");
  this.ratedPower=ratedPower;
  this.drillFactor=drillFactor;
  this.ratingKey=ratingKey;
  size=footprint;hasItems=!pump;hasLiquids=pump;outputsLiquid=pump;itemCapacity=80;liquidCapacity=240;
  floating=pump;placeableLiquid=pump;canOverdrive=false;alwaysUnlocked=true;showPowerObservation=false;buildType=ExtractorBuild::new;
 }
 private String ratingText(){
  return E1WorldState.text(ratingKey,arc.util.Strings.autoFixed((float)ratedPower,2),
      arc.util.Strings.autoFixed((float)(drillFactor/STARTER_FACTOR),2));
 }
 private Source source(Tile center){
  if(center==null)return new Source(null,0,0,false);int[] count={0};Item[] ore={null};boolean[] mixed={false};
  center.getLinkedTilesAs(this,t->{
   if(pump){Liquid l=t.floor().liquidDrop;if(l==Liquids.water)count[0]++;else if(l!=null)mixed[0]=true;}
   else{Item i=E1Deposits.ore(t);if(i!=null){if(i.hardness>2||i.hardness<0||ore[0]!=null&&ore[0]!=i)mixed[0]=true;else{ore[0]=i;count[0]++;}}}
  });
  double rate=pump?48d*count[0]/16:ore[0]==null?0:60d*drillFactor*count[0]/ElectricContent.drill.getDrillTime(ore[0]);
  return new Source(ore[0],count[0],mixed[0]?0:rate,mixed[0]);
 }
 @Override public boolean canPlaceOn(Tile t,Team team,int rot){return (Vars.state!=null&&Vars.state.isEditor()||E1WorldState.canUse(researchKey,team))&&source(t).rate()>0&&super.canPlaceOn(t,team,rot);}
 @Override public void setBars(){super.setBars();removeBar("power");addBar("e1-source",(ExtractorBuild b)->new Bar(b::stateText,()->Color.valueOf("86b4cc"),()->pump?b.liquids.get(Liquids.water)/liquidCapacity:(float)b.miningProgress));}
 @Override public void setStats(){super.setStats();stats.add(Stat.output,t->t.add(ratingText()).width(360).wrap().left());}
 public class ExtractorBuild extends PortBuild {
  public boolean invalid;
  public String invalidReason="",miningItem="";
  public double miningProgress,totalEnergy,totalWater;
  public long mined;
  private byte[] opaque;private byte opaqueVersion;
  private boolean allowed(){var c=E1Context.industrial();return c.enabled()&&c.valid()&&E1WorldState.canUse(researchKey,team);}
  private boolean quantitiesValid(){
   if(!Double.isFinite(miningProgress)||miningProgress<0||miningProgress>=1||!Double.isFinite(totalEnergy)||totalEnergy<0||!Double.isFinite(totalWater)||totalWater<0||mined<0)return false;
   if(pump)return Float.isFinite(liquids.get(Liquids.water))&&liquids.get(Liquids.water)>=0;
   for(Item i:Vars.content.items())if(items.get(i)<0)return false;return true;
  }
  private double space(){if(pump)return Math.max(0,liquidCapacity-liquids.get(Liquids.water));Item ore=source(tile).ore();return ore==null?0:Math.max(0,itemCapacity-items.get(ore));}
  public double ratedOutput(){return source(tile).rate();}
  public String stateCode(){
   if(invalid||!quantitiesValid())return "invalid";var c=E1Context.industrial();if(!c.enabled())return "world";if(!c.valid())return "invalid";if(!allowed())return E1WorldState.unavailableState();
   if(!enabled)return "disabled";if(Vars.state!=null&&Vars.state.isPaused())return "paused";if(source(tile).rate()<=0)return pump?"water-source":"ore-source";if(space()<=1e-6)return "blocked";
   return observation().receivedEnergy()>0?"working":"power";
  }
  public String stateText(){String state=stateCode();return E1WorldState.text(state.equals("working")?(pump?"extractor.state.pumping":"extractor.state.mining"):"factory.state."+state);}
  @Override public boolean acceptItem(Building from,Item i){return false;}
  @Override public boolean acceptLiquid(Building from,Liquid l){return false;}
  @Override public boolean canDumpLiquid(Building to,Liquid l){return pump&&l==Liquids.water;}
  @Override protected double demandPower(){
   if(invalid||!enabled||!allowed()||!quantitiesValid()||space()<=1e-6)return 0;
   Source s=source(tile);double dt=delta()/60d;if(s.rate()<=0||!Double.isFinite(dt)||dt<=0)return 0;
   double progress=!pump&&s.ore().name.equals(miningItem)?miningProgress:0;
   double limit=space();
   if(!pump) limit=Math.min(limit,E1Deposits.available(tile,block,s.ore()));
   double seconds=Math.min(dt,Math.max(0,limit-progress)/s.rate());
   double power=pump?120d*s.tiles()/16:ratedPower;return power*seconds/dt;
  }
  @Override protected void settle(Observation receipt){
   if(invalid||!enabled||!allowed())return;if(!quantitiesValid()){invalid=true;invalidReason="quantity";return;}
   if(pump)dumpLiquid(Liquids.water);else dump();Source s=source(tile);
   double energy=receipt.receivedEnergy();if(!Double.isFinite(energy)||energy<=0||s.rate()<=0||space()<=1e-6)return;
   totalEnergy+=energy;if(!Double.isFinite(totalEnergy)){invalid=true;invalidReason="energy-overflow";return;}
   if(pump){
    double quantity=Math.min(space(),Math.min(energy*.4,s.rate()*receipt.effectiveSeconds()));
    float before=liquids.get(Liquids.water);liquids.add(Liquids.water,(float)quantity);totalWater+=liquids.get(Liquids.water)-before;
   }else{
    if(!s.ore().name.equals(miningItem)){miningProgress=0;miningItem=s.ore().name;}
    double gained=Math.min(energy/ratedPower,receipt.effectiveSeconds())*s.rate();double total=miningProgress+gained;
    int amount=(int)Math.min(space(),Math.floor(total+1e-8));if(mined>Long.MAX_VALUE-amount){invalid=true;invalidReason="mined-overflow";return;}
    if (amount>0) {
     int extracted=E1Deposits.take(tile,block,s.ore(),amount);
     if(extracted>0){items.add(s.ore(),extracted);mined+=extracted;}
    }
    miningProgress=Math.max(0,total-amount);
    if(miningProgress>=1){invalid=true;invalidReason="work-overflow";}
   }
  }
  @Override public void draw(){Draw.reset();Draw.rect(region,x,y,size*8f,size*8f);Draw.reset();}
  @Override public void display(Table t){super.display(t);t.row();t.label(this::description).width(360).wrap().left();}
  public String description(){
   String s=stateText()+"\n"+ratingText();
   if(invalid)return s;Source src=source(tile);s+="\n"+E1WorldState.text("extractor.source",src.tiles(),src.rate());
   s+="\n"+(observation().state()==SupplyState.UNAVAILABLE?E1WorldState.text("metal.unobserved"):E1WorldState.text("metal.actual-power",observation().deliveredPowerPerSecond()));
   if(pump)s+="\n"+E1WorldState.text("factory.liquid",Liquids.water.localizedName,liquids.get(Liquids.water),liquidCapacity);
   else s+="\n"+E1WorldState.text("extractor.ore-stock",src.ore()==null?"—":src.ore().localizedName,src.ore()==null?0:items.get(src.ore()),itemCapacity,items.total());
   if (!pump) {
    String seam=E1Deposits.stockText(tile,block);
    if (!seam.isEmpty()) s+="\n"+seam;
   }
   return s;
  }
  @Override public byte version(){return opaque==null?1:opaqueVersion;}
  @Override public void write(Writes w){
   super.write(w);if(opaque!=null){w.i(opaque.length);w.b(opaque);return;}
   try{var bytes=new ByteArrayOutputStream();var o=new DataOutputStream(bytes);o.writeBoolean(invalid);o.writeUTF(invalidReason);o.writeUTF(miningItem);o.writeDouble(miningProgress);o.writeDouble(totalEnergy);o.writeDouble(totalWater);o.writeLong(mined);o.flush();byte[] data=bytes.toByteArray();if(data.length>2048)throw new IllegalStateException("E1 extractor payload");w.i(data.length);w.b(data);}catch(IOException bad){throw new IllegalStateException(bad);}
  }
  @Override public void read(Reads r,byte version){
   super.read(r,version);int size=r.i();if(size<0||size>2048)throw new IllegalArgumentException("E1 extractor payload length");byte[] raw=r.b(size);opaque=null;opaqueVersion=version;
   if(version!=1){opaque=raw;invalid=true;invalidReason="revision";return;}
   try{var in=new DataInputStream(new ByteArrayInputStream(raw));invalid=in.readBoolean();invalidReason=in.readUTF();miningItem=in.readUTF();miningProgress=in.readDouble();totalEnergy=in.readDouble();totalWater=in.readDouble();mined=in.readLong();
    boolean ok=in.available()==0&&quantitiesValid()&&(miningItem.isEmpty()?miningProgress==0:Vars.content.item(miningItem)!=null)&&(!pump||miningItem.isEmpty()&&miningProgress==0&&mined==0);
    if(!ok||invalid){opaque=raw;invalid=true;if(invalidReason.isEmpty())invalidReason="snapshot";}
   }catch(IOException|RuntimeException bad){opaque=raw;invalid=true;invalidReason="payload";}
  }
 }
}
