package blackstart.steam;

import arc.Core;
import arc.scene.ui.layout.Table;
import arc.util.io.*;
import blackstart.process.ProcessRecipes;
import blackstart.process.ProcessRecipes.Recipe;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.type.Item;

/** Specializes only the steam workshop. Baseline drawing and liquid transport remain inherited. */
public final class ProcessWorkshopBuild extends BatchMachine.BatchBuild {
 private final BatchMachine machine;
 private Recipe locked;
 private double recipeWork;
 public ProcessWorkshopBuild(BatchMachine machine){machine.super();this.machine=machine;}
 public Recipe activeRecipe(){return paid?locked:ProcessRecipes.workshop();}
 public double workedTicks(){return recipeWork;}
 @Override public String stateCode(){
  if(invalid||activeRecipe()==null)return "invalid";if(!enabled)return "disabled";if(!room())return "blocked";if(paid)return "working";
  if(liquids.get(machine.inputLiquid)<machine.inputAmount)return "steam";
  return items.has(activeRecipe().inputs())?"ready":"items";
 }
 @Override public boolean acceptItem(Building from,Item item){
  var recipe=ProcessRecipes.workshop();if(invalid||recipe==null||items.get(item)>=machine.itemCapacity)return false;
  for(var s:recipe.inputs())if(s.item==item)return true;return false;
 }
 @Override public void updateTile(){
  if(invalid||!enabled||Vars.net.client())return;
  for(var s:machine.outputs)dump(s.item);dumpLiquid(machine.outputLiquid,2f,0);
  if(!room())return;
  if(!paid){
   var recipe=ProcessRecipes.workshop();if(recipe==null||!items.has(recipe.inputs())||liquids.get(machine.inputLiquid)<machine.inputAmount)return;
   items.remove(recipe.inputs());liquids.remove(machine.inputLiquid,machine.inputAmount);locked=recipe;paid=true;recipeWork=0;elapsed=0;
  }
  if(locked==null){invalid=true;return;}
  recipeWork=Math.min(locked.ticks,recipeWork+delta());
  // Preserve the inherited v1 elapsed range and drawing/bar fraction for every duration.
  elapsed=(float)(recipeWork*machine.workTicks/locked.ticks);
  if(recipeWork>=locked.ticks&&room()){
   for(var s:machine.outputs)items.add(s.item,s.amount);liquids.add(machine.outputLiquid,machine.outputAmount);
   paid=false;elapsed=0;recipeWork=0;locked=null;batches++;SteamChapter.committed(this);
  }
 }
 @Override public void display(Table table){super.display(table);table.row();table.label(()->ProcessRecipes.describe(activeRecipe())).width(260).wrap().left();if(paid){table.row();table.add(Core.bundle.get("process.recipe.locked")).wrap().width(260).left();}}
 @Override public byte version(){return 2;}
 @Override public void write(Writes w){super.write(w);w.b(locked==null?0:locked.id);w.d(recipeWork);}
 @Override public void read(Reads r,byte revision){
  super.read(r,(byte)1);
  if(revision==1){locked=paid?Recipe.WORKSHOP_STANDARD:null;recipeWork=elapsed;}
  else if(revision==2){int id=r.ub();locked=ProcessRecipes.byId(id);recipeWork=r.d();invalid|=id!=0&&locked==null;}
  else{invalid=true;locked=null;recipeWork=0;return;}
  invalid|=!Double.isFinite(recipeWork)||recipeWork<0||paid&&(locked!=Recipe.WORKSHOP_STANDARD&&locked!=Recipe.WORKSHOP_EASY)||!paid&&(locked!=null||recipeWork!=0);
  if(paid&&locked!=null)invalid|=recipeWork>locked.ticks||Math.abs(elapsed-recipeWork*machine.workTicks/locked.ticks)>.0001;
 }
}
