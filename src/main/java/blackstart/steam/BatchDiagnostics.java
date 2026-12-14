package blackstart.steam;

import arc.Core;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import mindustry.Vars;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;

/** Read-only, current local-buffer observations. Quantities retain native game units. */
public final class BatchDiagnostics {
 private BatchDiagnostics(){}

 public record Need(String kind,String contentName,String localizedName,double current,double required,double capacity,double missing){}
 public record Snapshot(String stateCode,boolean paid,boolean paused,boolean observationValid,List<Need> inputs,List<Need> outputs){
  public Snapshot{inputs=List.copyOf(inputs);outputs=List.copyOf(outputs);}
 }

 public static Snapshot inspect(BatchMachine.BatchBuild b){
  String state=null;
  boolean paid=b!=null&&b.paid,paused=false;
  try{
   if(b==null)return unavailable(state,paid,paused);
   // The production state remains authoritative, including its existing priority order.
   state=b.stateCode();
   if(Vars.state==null)return unavailable(state,paid,paused);
   paused=Vars.state.isPaused();
   if(b.invalid||state==null||state.isEmpty()||state.equals("invalid")||!(b.block instanceof BatchMachine machine))return unavailable(state,paid,paused);
   if(machine.itemCapacity<0||!quantity(machine.liquidCapacity)||!quantity(machine.workTicks)||machine.workTicks==0||!quantity(b.elapsed)||b.elapsed>machine.workTicks||b.batches<0||!paid&&b.elapsed!=0)return unavailable(state,paid,paused);

   ItemStack[] inputItems=machine.inputs;
   if(b instanceof ProcessWorkshopBuild workshop){
    var recipe=workshop.activeRecipe();
    if(recipe==null||!quantity(recipe.ticks)||recipe.ticks==0||!quantity(workshop.workedTicks())||workshop.workedTicks()>recipe.ticks)return unavailable(state,paid,paused);
    inputItems=recipe.inputs();
   }
   var inputs=new ArrayList<Need>();
   var outputs=new ArrayList<Need>();
   if(!observeItems(b,inputItems,machine.itemCapacity,false,paid,inputs)
    ||!observeItems(b,machine.outputs,machine.itemCapacity,true,false,outputs)
    ||!observeLiquid(b,machine.inputLiquid,machine.inputAmount,machine.liquidCapacity,false,paid,inputs)
    ||!observeLiquid(b,machine.outputLiquid,machine.outputAmount,machine.liquidCapacity,true,false,outputs))return unavailable(state,paid,paused);
   return new Snapshot(state,paid,paused,true,inputs,outputs);
  }catch(RuntimeException unavailableObservation){
   // Missing or malformed live data must not turn a detail refresh into an inventory mutation or a fabricated zero.
   return unavailable(state,paid,paused);
  }
 }

 private static Snapshot unavailable(String state,boolean paid,boolean paused){return new Snapshot(state,paid,paused,false,List.of(),List.of());}
 private static boolean quantity(double n){return Double.isFinite(n)&&n>=0;}
 private static boolean content(String name,String localizedName){return name!=null&&!name.isEmpty()&&localizedName!=null&&!localizedName.isEmpty();}

 private static boolean observeItems(BatchMachine.BatchBuild b,ItemStack[] stacks,int capacity,boolean output,boolean paid,List<Need> needs){
  if(stacks==null)return false;
  for(var stack:stacks){
   if(stack==null||stack.item==null||stack.amount<0||!content(stack.item.name,stack.item.localizedName)||b.items==null)return false;
   double current=b.items.get(stack.item),required=stack.amount;
   if(!quantity(current))return false;
   if(paid)continue;
   double missing=output?Math.max(0,current+required-capacity):Math.max(0,required-current);
   if(!quantity(missing))return false;
   if(missing>0)needs.add(new Need(output?"item-output":"item-input",stack.item.name,stack.item.localizedName,current,required,capacity,missing));
  }
  return true;
 }

 private static boolean observeLiquid(BatchMachine.BatchBuild b,Liquid liquid,double required,double capacity,boolean output,boolean paid,List<Need> needs){
  if(!quantity(required))return false;
  if(liquid==null)return required==0;
  if(b.liquids==null||!content(liquid.name,liquid.localizedName))return false;
  double current=b.liquids.get(liquid);
  if(!quantity(current))return false;
  if(paid)return true;
  double missing=output?Math.max(0,current+required-capacity):Math.max(0,required-current);
  if(!quantity(missing))return false;
  if(missing>0)needs.add(new Need(output?"liquid-output":"liquid-input",liquid.name,liquid.localizedName,current,required,capacity,missing));
  return true;
 }

 public static String describe(BatchMachine.BatchBuild b){
  Snapshot snapshot=inspect(b);
  var lines=new ArrayList<String>();
  lines.add(Core.bundle.get("steam.diagnostic.heading"));
  if(snapshot.stateCode()!=null)lines.add(Core.bundle.format("steam.diagnostic.state",Core.bundle.get("steam.diagnostic.state."+snapshot.stateCode())));
  if(snapshot.paused())lines.add(Core.bundle.get("steam.diagnostic.paused"));
  if(!snapshot.observationValid()){
   lines.add(Core.bundle.get("steam.diagnostic.unavailable"));
   return String.join("\n",lines);
  }
  if(snapshot.stateCode().equals("disabled"))lines.add(Core.bundle.get("steam.diagnostic.enable"));
  if(snapshot.paid())lines.add(Core.bundle.get("steam.diagnostic.paid"));
  else if(snapshot.inputs().isEmpty())lines.add(Core.bundle.get("steam.diagnostic.inputs-ready"));
  for(var need:snapshot.inputs())lines.add(describe(need));
  if(snapshot.outputs().isEmpty())lines.add(Core.bundle.get("steam.diagnostic.outputs-ready"));
  for(var need:snapshot.outputs())lines.add(describe(need));
  return String.join("\n",lines);
 }

 private static String describe(Need need){
  return Core.bundle.format("steam.diagnostic."+need.kind(),need.localizedName(),amount(need.missing()),amount(need.current()),amount(need.required()),amount(need.capacity()));
 }

 private static String amount(double n){
  if(n>0&&n<0.1)return Core.bundle.get("steam.diagnostic.less-than-tenth");
  BigDecimal exact=BigDecimal.valueOf(n),rounded=exact.setScale(1,RoundingMode.HALF_UP).stripTrailingZeros();
  String text=rounded.toPlainString();
  return exact.compareTo(rounded)==0?text:Core.bundle.format("steam.diagnostic.approximate",text);
 }
}
