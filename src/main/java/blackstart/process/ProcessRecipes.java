package blackstart.process;

import blackstart.IndustrialDifficultyPolicy;
import blackstart.IndustrialDifficultyPolicy.Preset;
import blackstart.campaign.part1.PartOneState;
import blackstart.industry.IndustrialContent;
import blackstart.steam.SteamContent;
import mindustry.content.Items;
import mindustry.type.ItemStack;
import arc.Core;
import blackstart.electric.ElectricContent;

/** One recipe contract for settlement and presentation. Energy is received game energy, time is world ticks. */
public final class ProcessRecipes {
 private ProcessRecipes(){}
 public enum Recipe {
  WORKSHOP_STANDARD(1,180,0), WORKSHOP_EASY(2,300,0), MOTOR_DIRECT(3,0,120), MOTOR_WOUND(4,0,80), WINDING(5,0,40), E1_WINDING(6,0,40);
  public final int id;public final double ticks,energy;
  Recipe(int id,double ticks,double energy){this.id=id;this.ticks=ticks;this.energy=energy;}
  public ItemStack[] inputs(){return switch(this){
   case WORKSHOP_STANDARD->ItemStack.with(IndustrialContent.castings,2,IndustrialContent.steel,1);
   case WORKSHOP_EASY->ItemStack.with(IndustrialContent.pigIron,2,Items.coal,1,IndustrialContent.steel,1);
   case MOTOR_DIRECT->ItemStack.with(SteamContent.mechanicalParts,2,Items.copper,4,Items.metaglass,2);
   case MOTOR_WOUND->ItemStack.with(SteamContent.mechanicalParts,2,ProcessContent.winding,1);
   case WINDING->ItemStack.with(Items.copper,4,Items.metaglass,2);
   case E1_WINDING->blackstart.industry.e1.E1RecipeRegistry.items(blackstart.industry.e1.E1RecipeRegistry.find("e1-r03",1).inputs());
  };}
  public String key(){return "process.recipe."+name().toLowerCase(java.util.Locale.ROOT);}
 }
 public record Plan(Recipe workshop,Recipe motor,boolean windingRequired){}
 public static Plan forPreset(Preset preset){return new Plan(preset==Preset.EASY?Recipe.WORKSHOP_EASY:Recipe.WORKSHOP_STANDARD,preset==Preset.ENGINEERING||preset==Preset.REALISTIC?Recipe.MOTOR_WOUND:Recipe.MOTOR_DIRECT,preset==Preset.ENGINEERING||preset==Preset.REALISTIC);}
 /** Null means no new batch is authorized. Paid, validated recipe snapshots do not consult this decision. */
 public static Plan current(){
  var e1=blackstart.industry.e1.E1Context.current();
  if(e1.enabled())return e1.valid()&&blackstart.industry.e1.E1Profiles.scaled(e1.preset())?new Plan(Recipe.WORKSHOP_STANDARD,Recipe.MOTOR_WOUND,true):null;
  if(!PartOneState.mode())return forPreset(Preset.STANDARD);
  if(!PartOneState.valid())return null;
  var snapshot=IndustrialDifficultyPolicy.snapshot();
  return snapshot.state()==IndustrialDifficultyPolicy.ConfigState.INVALID?null:forPreset(snapshot.config().preset());
 }
 public static boolean windingAvailable(){if(!blackstart.industry.e1.E1Context.current().enabled() && blackstart.industry.e1.E1Context.outsideCampaign())return true; Plan p=current();return (PartOneState.mode()||blackstart.industry.e1.E1Context.current().enabled())&&p!=null&&p.windingRequired;}
 public static Recipe winding(){var e1=blackstart.industry.e1.E1Context.industrial();return e1.enabled()?(e1.valid()&&blackstart.industry.e1.E1Profiles.scaled(e1.preset())?Recipe.E1_WINDING:null):Recipe.WINDING;}
 public static Recipe workshop(){Plan p=current();return p==null?null:p.workshop;}
 public static Recipe motor(){Plan p=current();return p==null?null:p.motor;}
 public static Recipe byId(int id){for(var r:Recipe.values())if(r.id==id)return r;return null;}
 private static String amount(double n){return n==Math.rint(n)?Long.toString((long)n):Double.toString(n);}
 private static String items(ItemStack[] stacks){var parts=new java.util.ArrayList<String>();for(var s:stacks)parts.add(amount(s.amount)+" "+s.item.localizedName);return String.join(" + ",parts);}
 /** Parameters: {0} is the live recipe's material/liquid flow; {1} is seconds or received game energy per batch. */
 public static String describe(Recipe recipe){
  if(recipe==null)return Core.bundle.get("process.recipe.invalid");
  String input=items(recipe.inputs()),output;double measure;
  if(recipe==Recipe.WORKSHOP_STANDARD||recipe==Recipe.WORKSHOP_EASY){
   var b=SteamContent.workshop;input+=" + "+amount(b.inputAmount)+" "+b.inputLiquid.localizedName;output=items(b.outputs)+" + "+amount(b.outputAmount)+" "+b.outputLiquid.localizedName;measure=recipe.ticks/60d;
  }else{output="1 "+((recipe==Recipe.WINDING||recipe==Recipe.E1_WINDING)?ProcessContent.winding:ElectricContent.motor).localizedName;measure=recipe.energy;}
  return Core.bundle.format(recipe.key(),Core.bundle.format("process.recipe.flow",input,output),amount(measure));
 }
 public static String describe(Plan plan){if(plan==null)return describe((Recipe)null);return describe(plan.workshop)+(plan.windingRequired?"\n"+describe(winding()):"")+"\n"+describe(plan.motor);}
}
