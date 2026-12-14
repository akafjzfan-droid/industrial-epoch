package blackstart.electric;
import arc.*;
import arc.graphics.Color;
import arc.graphics.g2d.*;
import arc.math.Angles;
import mindustry.content.Items;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.type.*;
import mindustry.world.Block;
import blackstart.steam.*;
import static blackstart.industry.IndustrialContent.*;
public final class ElectricContent {
 public static SteamDynamo dynamo;public static MotorBench bench;public static StarterDrill drill;public static Item motor;
 public static void load(){
  motor=new Item("basic-electric-motor",Color.valueOf("b79872"));
  dynamo=new SteamDynamo("steam-dynamo");dynamo.requirements(Category.power,ItemStack.with(SteamContent.mechanicalParts,2,steel,2,Items.copper,6,Items.lead,2));
  bench=new MotorBench("electric-motor-bench");bench.requirements(Category.crafting,ItemStack.with(Items.copper,8,steel,4,castings,2,brick,4));
  drill=new StarterDrill("starter-power-drill");drill.requirements(Category.production,ItemStack.with(motor,2,Items.copper,8,steel,4,castings,2));
  SteamDynamo.install();ElectricChapter.install();
  Events.on(EventType.ClientLoadEvent.class,e->{for(var b:blocks())SteamArt.bind(b);SteamArt.bind(motor);});
 }
 public static Block[] blocks(){return new Block[]{dynamo,bench,drill};}
 static void port(Building b,Liquid l){Draw.color(l.color);float d=b.block.size*4-.8f;Fill.square(b.x+Angles.trnsx(b.rotdeg(),d),b.y+Angles.trnsy(b.rotdeg(),d),.65f);Draw.reset();}
}
