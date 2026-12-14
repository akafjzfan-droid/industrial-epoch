package blackstart.process;

import arc.Core;
import arc.scene.ui.layout.Table;
import blackstart.electric.ElectricContent;
import blackstart.steam.SteamContent;
import mindustry.world.Block;
import mindustry.world.meta.StatValue;

/** Dynamic database model uses the same next-batch recipe decision as production. */
public final class ProcessRecipeStat implements StatValue {
 private final Block block;
 public ProcessRecipeStat(Block block){this.block=block;}
 public ProcessRecipes.Recipe recipe(){
  if(block==SteamContent.workshop)return ProcessRecipes.workshop();
  if(block==ElectricContent.bench)return ProcessRecipes.motor();
  return ProcessRecipes.winding();
 }
 @Override public void display(Table table){table.label(()->ProcessRecipes.describe(recipe())).width(420).wrap().left();}
}
