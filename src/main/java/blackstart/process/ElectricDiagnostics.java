package blackstart.process;

import arc.Core;
import blackstart.electric.ElectricContent;
import blackstart.electric.ProcessMotorBuild;
import blackstart.industry.IndustrialPowerPort;
import blackstart.industry.IndustrialPowerPort.Observation;
import blackstart.industry.IndustrialPowerPort.SupplyState;
import blackstart.process.ProcessRecipes.Recipe;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import mindustry.Vars;
import mindustry.type.Item;

/** Current local batch data and a separate last-settled receipt. Never advances production. */
public final class ElectricDiagnostics {
 private ElectricDiagnostics(){}
 public record Need(String contentName,String localizedName,int current,int required,int capacity,int missing){}
 public record Snapshot(String stateCode,boolean paid,boolean paused,boolean client,boolean processValid,boolean applicable,
                        String recipeName,double requiredEnergy,double workedEnergy,double remainingEnergy,
                        List<Need> inputs,List<Need> outputs,Observation receipt){
  public Snapshot{inputs=List.copyOf(inputs);outputs=List.copyOf(outputs);}
 }

 public static Snapshot inspect(ProcessMotorBuild b){
  if(b==null)return unavailable(null,false,null);
  try{return inspect(b,b.stateCode(),b.paid,b.invalid,b.work,b.paidEnergy,b.batches,b.activeRecipe(),ElectricContent.motor,true);}
  catch(RuntimeException invalidObservation){return unavailable(null,b.paid,b.observation());}
 }
 public static Snapshot inspect(WindingBench.WindingBuild b){
  if(b==null)return unavailable(null,false,null);
  try{
   String state=b.stateCode();
   return inspect(b,state,b.paid,b.invalid,b.work,b.paidEnergy,b.batches,b.activeRecipe(),ProcessContent.winding,b.paid||b.canStart()||blackstart.industry.e1.E1Context.current().enabled());
  }catch(RuntimeException invalidObservation){return unavailable(null,b.paid,b.observation());}
 }
 private static Snapshot unavailable(String state,boolean paid,Observation receipt){
  return new Snapshot(state,paid,paused(),client(),false,false,null,Double.NaN,Double.NaN,Double.NaN,List.of(),List.of(),receipt);
 }
 private static boolean paused(){return Vars.state!=null&&Vars.state.isPaused();}
 private static boolean client(){return Vars.net!=null&&Vars.net.client();}
 private static boolean quantity(double n){return Double.isFinite(n)&&n>=0;}
 private static boolean content(Item i){return i!=null&&i.name!=null&&!i.name.isBlank()&&i.localizedName!=null&&!i.localizedName.isBlank();}

 private static Snapshot inspect(IndustrialPowerPort.PortBuild b,String state,boolean paid,boolean invalid,double work,double paidEnergy,long batches,Recipe recipe,Item output,boolean applicable){
  Observation receipt=b.observation();
  if(invalid||state==null||state.equals("invalid")||recipe==null||b.items==null||b.block==null||b.block.itemCapacity<0
   ||!quantity(recipe.energy)||recipe.energy==0||!quantity(work)||paid&&work>=recipe.energy||!paid&&work!=0
   ||!quantity(paidEnergy)||batches<0||!content(output))return unavailable(state,paid,receipt);
  int capacity=b.block.itemCapacity;
  var inputs=new ArrayList<Need>();var outputs=new ArrayList<Need>();
  for(var stack:recipe.inputs()){
   if(stack==null||!content(stack.item)||stack.amount<0)return unavailable(state,paid,receipt);
   int current=b.items.get(stack.item);if(current<0)return unavailable(state,paid,receipt);
   if(!paid&&applicable&&current<stack.amount)inputs.add(new Need(stack.item.name,stack.item.localizedName,current,stack.amount,capacity,stack.amount-current));
  }
  int current=b.items.get(output);if(current<0)return unavailable(state,paid,receipt);
  if(applicable&&current>=capacity){
   long missing=(long)current+1-capacity;if(missing>Integer.MAX_VALUE)return unavailable(state,paid,receipt);
   outputs.add(new Need(output.name,output.localizedName,current,1,capacity,(int)missing));
  }
  return new Snapshot(state,paid,paused(),client(),true,applicable,recipe.name(),recipe.energy,work,recipe.energy-work,inputs,outputs,receipt);
 }
 public static String describe(ProcessMotorBuild b){return describe(inspect(b));}
 public static String describe(WindingBench.WindingBuild b){return describe(inspect(b));}
 public static String stateText(ProcessMotorBuild b){return stateText(inspect(b));}
 public static String stateText(WindingBench.WindingBuild b){return stateText(inspect(b));}
 private static String text(String suffix){return Core.bundle.get("electric.diagnostic."+suffix);}
 private static String format(String suffix,Object...args){return Core.bundle.format("electric.diagnostic."+suffix,args);}
 private static String stateText(Snapshot s){
  if(!s.processValid())return text("state.invalid");
  String state=s.stateCode();
  if("disabled".equals(state))return text("state.disabled");
  if(s.paused())return text("state.paused");
  if("research".equals(state))return blackstart.industry.e1.E1WorldState.text("state.research");
  if(!s.applicable())return text("state.not-required");
  if("blocked".equals(state))return text("state.blocked");
  if("items".equals(state))return text("state.items");
  return text(s.paid()?"state.paid":"state.ready");
 }
 private static String describe(Snapshot s){
  var lines=new ArrayList<String>();lines.add(text("heading"));lines.add(format("current",stateText(s)));
  if(s.paused())lines.add(text("paused"));
  if(!s.processValid())lines.add(text("unavailable-process"));
  else if(!s.applicable())lines.add(text("not-required"));
  else{
   if("disabled".equals(s.stateCode()))lines.add(text("enable"));
   if(s.paid())lines.add(format("paid",amount(s.workedEnergy()),amount(s.requiredEnergy()),amount(s.remainingEnergy())));
   else lines.add(format("next",amount(s.requiredEnergy())));
   for(var n:s.inputs())lines.add(format("item-input",n.localizedName(),n.missing(),n.current(),n.required()));
   if(!s.paid()&&s.inputs().isEmpty())lines.add(text("inputs-ready"));
   for(var n:s.outputs())lines.add(format("item-output",n.localizedName(),n.missing(),n.current(),n.capacity()));
   if(s.outputs().isEmpty())lines.add(text("outputs-ready"));
  }
  lines.add(text("receipt-heading"));lines.add(text(s.client()?"receipt-client":"receipt-local"));
  Observation o=s.receipt();
  if(!validReceipt(o)||o.state()==SupplyState.UNAVAILABLE){lines.add(text("receipt-unavailable"));}
  else{
   lines.add(text("supply."+o.state().name()));
   if(o.worldSeconds()>0){
    lines.add(format("receipt-power",amount(o.deliveredPowerPerSecond()),amount(o.requestedPowerPerSecond())));
    lines.add(format("receipt-energy",amount(o.receivedEnergy()),amount(o.worldSeconds())));
   }else lines.add(text("receipt-no-window"));
  }
  return String.join("\n",lines);
 }
 private static boolean validReceipt(Observation o){
  // A synchronized receipt deliberately uses frame=-1; availability is not inferred from that field.
  boolean numeric=o!=null&&o.state()!=null&&quantity(o.requestedPowerPerSecond())&&quantity(o.deliveredPowerPerSecond())
   &&o.deliveredPowerPerSecond()<=o.requestedPowerPerSecond()+1e-6&&quantity(o.receivedEnergy())
   &&quantity(o.effectiveSeconds())&&quantity(o.worldSeconds())&&quantity(o.satisfaction())&&o.satisfaction()<=1;
  if(!numeric)return false;
  if(o.state()==SupplyState.NO_DEMAND)return o.requestedPowerPerSecond()==0&&o.deliveredPowerPerSecond()==0&&o.receivedEnergy()==0;
  if(o.state()==SupplyState.OUTAGE)return o.requestedPowerPerSecond()>0&&o.deliveredPowerPerSecond()==0&&o.receivedEnergy()==0&&o.satisfaction()==0;
  // DISABLED may retain energy already settled before the disable action.
  return true;
 }
 private static String amount(double value){
  if(value>0&&value<.001)return text("less-than-thousandth");
  BigDecimal exact=BigDecimal.valueOf(value),rounded=exact.setScale(3,RoundingMode.HALF_UP).stripTrailingZeros();
  return exact.compareTo(rounded)==0?rounded.toPlainString():format("approximate",rounded.toPlainString());
 }
}
