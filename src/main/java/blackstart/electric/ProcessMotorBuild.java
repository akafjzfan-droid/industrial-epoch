package blackstart.electric;

import arc.Core;
import arc.scene.ui.layout.Table;
import arc.util.io.*;
import blackstart.process.ProcessRecipes;
import blackstart.process.ProcessRecipes.Recipe;
import mindustry.gen.Building;
import mindustry.type.Item;

/** Paid recipe snapshots survive profile changes; existing v1 WIP is explicitly direct assembly. */
public final class ProcessMotorBuild extends MotorBench.MotorBuild {
 private final MotorBench machine;
 private Recipe locked;
 public ProcessMotorBuild(MotorBench machine){machine.super();this.machine=machine;}
 private boolean e1Allowed(){return !blackstart.industry.e1.E1Context.current().enabled()||blackstart.industry.e1.E1WorldState.canUse("motor_existing",team);}
 public Recipe activeRecipe(){var c=blackstart.industry.e1.E1Context.current();return c.enabled()&&!c.valid()?null:(paid?locked:ProcessRecipes.motor());}
 public double progressFraction(){var r=activeRecipe();return paid&&r!=null?work/r.energy:0;}
 @Override public String stateCode(){if(invalid||activeRecipe()==null)return "invalid";if(!enabled)return "disabled";if(!e1Allowed())return "research";if(!room())return "blocked";if(!paid&&!items.has(activeRecipe().inputs()))return "items";return observation().receivedEnergy()>0?"working":"power";}
 @Override protected double demandPower(){
  var recipe=activeRecipe();if(invalid||!e1Allowed()||recipe==null||!room()||!paid&&!items.has(recipe.inputs()))return 0;
  double seconds=Math.max(0,delta()/60d);return seconds>0?Math.min(MotorBench.POWER,(recipe.energy-(paid?work:0))/seconds):0;
 }
 @Override protected void settle(blackstart.industry.IndustrialPowerPort.Observation receipt){
  if(invalid||!enabled||!e1Allowed())return;dump(ElectricContent.motor);if(!room()||receipt.receivedEnergy()<=0)return;
  if(!paid){var recipe=ProcessRecipes.motor();if(recipe==null||!items.has(recipe.inputs()))return;items.remove(recipe.inputs());locked=recipe;paid=true;work=0;}
  if(locked==null){invalid=true;return;}
  double previous=work;paidEnergy+=receipt.receivedEnergy();work=Math.min(locked.energy,work+receipt.receivedEnergy());
  FirstSteamPower.worked(this,receipt,work-previous);
  if(work>=locked.energy-1e-8){items.add(ElectricContent.motor,1);batches++;work=0;paid=false;locked=null;ElectricChapter.motorCommitted(this);}
 }
 @Override public boolean acceptItem(Building from,Item item){var recipe=ProcessRecipes.motor();if(invalid||!e1Allowed()||recipe==null||items.get(item)>=machine.itemCapacity)return false;for(var s:recipe.inputs())if(s.item==item)return true;return false;}
 @Override public void display(Table table){super.display(table);table.row();table.label(()->ProcessRecipes.describe(activeRecipe())).width(260).wrap().left();table.row();table.label(()->blackstart.process.ElectricDiagnostics.describe(this)).width(340).wrap().left();}
 @Override public byte version(){return 2;}
 @Override public void write(Writes w){super.write(w);w.b(locked==null?0:locked.id);}
 @Override public void read(Reads r,byte revision){
  super.read(r,(byte)1);
  if(revision==1)locked=paid?Recipe.MOTOR_DIRECT:null;else if(revision==2){int id=r.ub();locked=ProcessRecipes.byId(id);invalid|=id!=0&&locked==null;}else{invalid=true;locked=null;return;}
  invalid|=paid&&(locked!=Recipe.MOTOR_DIRECT&&locked!=Recipe.MOTOR_WOUND)||!paid&&locked!=null;
  if(paid&&locked!=null)invalid|=work>=locked.energy;
 }
}
