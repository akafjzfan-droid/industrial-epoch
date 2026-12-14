package blackstart.process;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.*;
import arc.scene.ui.layout.Table;
import arc.util.io.*;
import blackstart.industry.IndustrialPowerPort;
import blackstart.industry.e1.E1Context;
import blackstart.industry.e1.E1WorldState;
import blackstart.process.ProcessRecipes.Recipe;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.ui.Bar;

/** Actual settled energy advances a versioned, paid recipe; legacy ID5 is never reinterpreted. */
public final class WindingBench extends IndustrialPowerPort {
 public static final double POWER=30;
 public WindingBench(String name){super(name,POWER);showPowerObservation=false;size=2;hasItems=true;hasLiquids=false;itemCapacity=24;alwaysUnlocked=false;buildType=WindingBuild::new;}
 @Override public boolean isVisible(){return super.isVisible()&&ProcessRecipes.windingAvailable();}
 @Override public boolean canPlaceOn(mindustry.world.Tile tile,mindustry.game.Team team,int rotation){return E1WorldState.canPlace(this,team)&&super.canPlaceOn(tile,team,rotation);}
 @Override public void setStats(){super.setStats();stats.add(mindustry.world.meta.Stat.output,new ProcessRecipeStat(this));}
 @Override public void setBars(){super.setBars();removeBar("power");addBar("work",(WindingBuild b)->new Bar(()->ElectricDiagnostics.stateText(b),()->Color.valueOf("d9ad71"),()->(float)(b.work/Recipe.WINDING.energy)));}
 public class WindingBuild extends PortBuild {
  public boolean paid,invalid;public double work,paidEnergy;public long batches;
  private Recipe locked;private int snapshotId,snapshotRevision;private String paidInputSnapshot="";
  boolean room(){return items.get(ProcessContent.winding)<itemCapacity;}
  private boolean authorized(){var c=E1Context.industrial();return c.enabled()?c.valid()&&E1WorldState.canUse("winder_existing",team):locked!=Recipe.E1_WINDING;}
  boolean canStart(){return ProcessRecipes.windingAvailable()&&authorized();}
  public Recipe activeRecipe(){
   var c=E1Context.industrial();if(c.enabled()&&!c.valid()||!c.enabled()&&paid&&locked==Recipe.E1_WINDING)return null;
   return paid?locked:ProcessRecipes.winding();
  }
  public String stateCode(){
   if(invalid||activeRecipe()==null)return "invalid";if(!enabled)return "disabled";
   if(E1Context.industrial().enabled()&&!authorized())return "research";
   if(!paid&&!canStart())return "not-required";if(!room())return "blocked";
   if(!paid&&!items.has(activeRecipe().inputs()))return "items";
   return observation().receivedEnergy()>0?"working":"power";
  }
  @Override protected double demandPower(){
   var r=activeRecipe();if(invalid||r==null||!authorized()||!room()||!paid&&(!canStart()||!items.has(r.inputs())))return 0;
   double seconds=Math.max(0,delta()/60d);return seconds>0?Math.min(POWER,(r.energy-(paid?work:0))/seconds):0;
  }
  private String inputs(Recipe r){StringBuilder out=new StringBuilder();for(var s:r.inputs())out.append(s.item.name).append(':').append(s.amount).append(';');return out.toString();}
  @Override protected void settle(Observation receipt){
   if(invalid||!enabled||!authorized())return;dump(ProcessContent.winding);if(!room()||receipt.receivedEnergy()<=0)return;
   if(!paid){var r=ProcessRecipes.winding();if(!canStart()||r==null||!items.has(r.inputs()))return;
    String snapshot=inputs(r);items.remove(r.inputs());locked=r;snapshotId=r.id;snapshotRevision=1;paidInputSnapshot=snapshot;paid=true;work=0;
   }
   if(locked==null){invalid=true;return;}
   paidEnergy+=receipt.receivedEnergy();work=Math.min(locked.energy,work+receipt.receivedEnergy());
   if(work>=locked.energy-1e-8){items.add(ProcessContent.winding,1);batches++;work=0;paid=false;locked=null;snapshotId=0;snapshotRevision=0;paidInputSnapshot="";}
  }
  @Override public boolean acceptItem(Building from,Item i){var r=ProcessRecipes.winding();if(invalid||!canStart()||r==null||items.get(i)>=itemCapacity)return false;for(var s:r.inputs())if(s.item==i)return true;return false;}
  @Override public void display(Table table){super.display(table);table.row();table.label(()->ProcessRecipes.describe(activeRecipe())).width(260).wrap().left();table.row();table.label(()->ElectricDiagnostics.describe(this)).width(340).wrap().left();}
  @Override public void draw(){Draw.reset();Draw.rect(region,x,y,size*8,size*8);}
  @Override public byte version(){return 2;}
  @Override public void write(Writes w){super.write(w);w.bool(paid);w.d(work);w.d(paidEnergy);w.l(batches);w.bool(invalid);w.b(snapshotId);w.i(snapshotRevision);w.str(paidInputSnapshot);}
  @Override public void read(Reads r,byte rev){
   super.read(r,(byte)1);paid=r.bool();work=r.d();paidEnergy=r.d();batches=r.l();invalid=r.bool();snapshotId=r.ub();locked=ProcessRecipes.byId(snapshotId);
   if(rev==1){snapshotRevision=paid?1:0;paidInputSnapshot=paid&&locked!=null?inputs(locked):"";invalid|=snapshotId!=(paid?5:0);}
   else if(rev==2){snapshotRevision=r.i();paidInputSnapshot=r.str();}
   else{invalid=true;snapshotRevision=0;paidInputSnapshot="";}
   invalid|=!Double.isFinite(work)||work<0||!Double.isFinite(paidEnergy)||paidEnergy<0||batches<0||!paid&&work!=0;
   invalid|=paid&&(locked!=Recipe.WINDING&&locked!=Recipe.E1_WINDING)||!paid&&(snapshotId!=0||snapshotRevision!=0||!paidInputSnapshot.isEmpty());
   if(paid&&locked!=null)invalid|=work>=locked.energy||snapshotRevision!=1||paidInputSnapshot.length()>1024||!paidInputSnapshot.equals(inputs(locked));
  }
 }
}
