package blackstart.steam;
import arc.*;
import arc.graphics.Color;
import arc.graphics.g2d.*;
import blackstart.industry.IndustrialContent;
import mindustry.content.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.gen.Building;
import static blackstart.industry.IndustrialContent.*;
public final class SteamContent {
 public static Item carbonResidue,metalOffcut,mechanicalParts,electricalKit;
 public static Liquid feedwater,steam;
 public static BatchMachine conditioner,boiler,workshop,assembly;
 public static Block generatorFrame;
 public static void load(){
  carbonResidue=new Item("carbon-residue",Color.valueOf("706252"));
  metalOffcut=new Item("metal-offcut",Color.valueOf("9ca6b2"));
  mechanicalParts=new Item("basic-mechanical-parts",Color.valueOf("b4bdc7"));
  electricalKit=new Item("starter-electrical-kit",Color.valueOf("d8ab67"));
  feedwater=new Liquid("treated-feedwater",Color.valueOf("8fcbd2"));feedwater.coolant=false;
  steam=new Liquid("process-steam",Color.valueOf("d1d8e2"));steam.coolant=false;steam.gas=true;
  conditioner=machine("feedwater-conditioner",2,0,Blocks.waterExtractor,ItemStack.with(Items.copper,6,Items.lead,4,Items.metaglass,4,brick,4));
  conditioner.inputs=ItemStack.with(Items.coal,1);conditioner.outputs=ItemStack.with(carbonResidue,1);
  conditioner.inputLiquid=Liquids.water;conditioner.inputAmount=24;conditioner.outputLiquid=feedwater;conditioner.outputAmount=24;conditioner.workTicks=60;
  boiler=machine("fuel-boiler",3,1,Blocks.combustionGenerator,ItemStack.with(steel,10,castings,2,brick,10,Items.lead,6));
  boiler.inputs=ItemStack.with(Items.coal,1);boiler.outputs=ItemStack.with(carbonResidue,1);
  boiler.inputLiquid=feedwater;boiler.inputAmount=12;boiler.outputLiquid=steam;boiler.outputAmount=12;boiler.workTicks=120;
  workshop=machine("steam-workshop",3,2,Blocks.pneumaticDrill,ItemStack.with(steel,8,castings,2,Items.copper,8,brick,4));
  workshop.inputs=ItemStack.with(castings,2,steel,1);workshop.outputs=ItemStack.with(mechanicalParts,2,metalOffcut,1);
  workshop.inputLiquid=steam;workshop.inputAmount=12;workshop.outputLiquid=feedwater;workshop.outputAmount=12;workshop.workTicks=180;
  assembly=machine("starter-assembly-bench",2,3,Blocks.siliconSmelter,ItemStack.with(steel,2,brick,4,Items.copper,6));
  assembly.hasLiquids=false;assembly.inputs=ItemStack.with(mechanicalParts,2,Items.copper,4,Items.metaglass,2);assembly.outputs=ItemStack.with(electricalKit,1);
  generatorFrame=new Block("steam-generator-frame"){
   {size=3;solid=true;destructible=true;alwaysUnlocked=true;requirements(Category.crafting,ItemStack.with(electricalKit,2,steel,4,castings,2,brick,4));buildType=FrameBuild::new;}
   @Override public void load(){super.load();SteamArt.bind(this);}
   class FrameBuild extends Building{@Override public void draw(){
    Draw.reset();Draw.rect(region,x,y,size*8f,size*8f);
   }}
  };
  Events.on(mindustry.game.EventType.ClientLoadEvent.class,e->{
   for(var b:blocks())SteamArt.bind(b);
   for(var item:new Item[]{carbonResidue,metalOffcut,mechanicalParts,electricalKit})SteamArt.bind(item);
  });
  SteamChapter.install();
 }
 static BatchMachine machine(String name,int size,int appearance,Block icon,ItemStack[] cost){var b=new BatchMachine(name);b.size=size;b.appearance=appearance;b.iconSource=icon;b.requirements(Category.crafting,cost);return b;}
 public static Block[] blocks(){return new Block[]{conditioner,boiler,workshop,assembly,generatorFrame};}
}
