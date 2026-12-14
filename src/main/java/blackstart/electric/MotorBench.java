package blackstart.electric;
import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.util.io.*;
import blackstart.industry.IndustrialPowerPort;
import blackstart.steam.*;
import mindustry.content.Items;
import mindustry.gen.Building;
import mindustry.type.*;
import mindustry.ui.Bar;
public class MotorBench extends IndustrialPowerPort {
 public static final double WORK=120,POWER=60;
 public ItemStack[] inputs;
 public MotorBench(String name){super(name,POWER);showPowerObservation=false;size=2;hasLiquids=false;hasItems=true;itemCapacity=24;alwaysUnlocked=true;buildType=MotorBuild::new;inputs=ItemStack.with(SteamContent.mechanicalParts,2,Items.copper,4,Items.metaglass,2);}
 @Override public boolean canPlaceOn(mindustry.world.Tile tile,mindustry.game.Team team,int rotation){return blackstart.industry.e1.E1WorldState.canPlace(this,team)&&super.canPlaceOn(tile,team,rotation);}
 @Override public void load(){super.load();SteamArt.bind(this);}
 @Override public void setStats(){super.setStats();stats.add(mindustry.world.meta.Stat.output,table->table.add(Core.bundle.get("electric.recipe.detail")).width(420).wrap().left());blackstart.process.ProcessContent.decorateStats(this);}
 @Override public void setBars(){super.setBars();removeBar("power");addBar("work",(MotorBuild b)->new Bar(()->Core.bundle.get("electric.state."+b.stateCode()),()->Color.valueOf("d9ad71"),()->(float)(b.work/WORK)));}
 public class MotorBuild extends PortBuild {
  public boolean paid,invalid;public double work,paidEnergy;public long batches;
  boolean room(){return items.get(ElectricContent.motor)<itemCapacity;}
  public String stateCode(){if(invalid)return "invalid";if(!enabled)return "disabled";if(!room())return "blocked";if(!paid&&!items.has(inputs))return "items";return observation().receivedEnergy()>0?"working":"power";}
  @Override protected double demandPower(){return !invalid&&room()&&(paid||items.has(inputs))?POWER:0;}
  @Override protected void settle(Observation receipt){
   if(invalid||!enabled)return;dump(ElectricContent.motor);
   if(!room()||receipt.receivedEnergy()<=0)return;
   if(!paid){if(!items.has(inputs))return;items.remove(inputs);paid=true;work=0;}
   double workBefore=work;
   paidEnergy+=receipt.receivedEnergy();work=Math.min(WORK,work+receipt.receivedEnergy());
   FirstSteamPower.worked(this,receipt,work-workBefore);
   if(work>=WORK-1e-8){items.add(ElectricContent.motor,1);batches++;work=0;paid=false;ElectricChapter.motorCommitted(this);}
  }
  @Override public boolean acceptItem(Building from,Item i){if(invalid||items.get(i)>=itemCapacity)return false;for(var s:inputs)if(s.item==i)return true;return false;}
  @Override public void draw(){Draw.reset();Draw.rect(region,x,y,size*8,size*8);}
  @Override public byte version(){return 1;}
  @Override public void write(Writes w){super.write(w);w.bool(paid);w.d(work);w.d(paidEnergy);w.l(batches);w.bool(invalid);}
  @Override public void read(Reads r,byte rev){super.read(r,rev);paid=r.bool();work=r.d();paidEnergy=r.d();batches=r.l();invalid=r.bool();invalid|=rev!=1||!Double.isFinite(work)||work<0||work>=WORK||!Double.isFinite(paidEnergy)||paidEnergy<0||batches<0||!paid&&work!=0;}
 }
}
