package blackstart.process;

import arc.graphics.Color;
import blackstart.electric.*;
import blackstart.steam.*;
import mindustry.content.Items;
import mindustry.type.*;

/** Append new content after the baseline's content registration, leaving every existing content ID intact. */
public final class ProcessContent {
 public static Item winding;
 public static WindingBench winder;
 private ProcessContent(){}
 public static void load(){
  winding=new Item("motor-winding",Color.valueOf("d7a267"));winding.alwaysUnlocked=true;
  winder=new WindingBench("motor-winding-bench");
  winder.requirements(Category.crafting,ItemStack.with(Items.copper,30,Items.lead,20));
  SteamContent.workshop.buildType=()->new ProcessWorkshopBuild(SteamContent.workshop);
  ElectricContent.bench.buildType=()->new ProcessMotorBuild(ElectricContent.bench);
  arc.Events.on(mindustry.game.EventType.ContentInitEvent.class,e->{
   ElectricContent.bench.addBar("work",(ProcessMotorBuild b)->new mindustry.ui.Bar(()->ElectricDiagnostics.stateText(b),()->Color.valueOf("d9ad71"),()->(float)b.progressFraction()));
  });
 }
 /** Called at the end of the two pinned baseline setStats methods, including every computeStats refresh. */
 public static void decorateStats(mindustry.world.Block block){
  if(block==SteamContent.workshop){block.stats.remove(mindustry.world.meta.Stat.input);block.stats.remove(mindustry.world.meta.Stat.productionTime);block.stats.add(mindustry.world.meta.Stat.input,new ProcessRecipeStat(block));}
  else if(block==ElectricContent.bench){block.stats.remove(mindustry.world.meta.Stat.output);block.stats.add(mindustry.world.meta.Stat.output,new ProcessRecipeStat(block));}
 }
}
