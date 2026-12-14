package blackstart.industry;

import arc.Core;
import blackstart.steam.BatchDiagnostics.Need;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import mindustry.Vars;
import mindustry.type.Item;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.blocks.production.GenericCrafter.GenericCrafterBuild;
import mindustry.world.consumers.ConsumeItems;

/** Native crafter inventory gates. Progress never means that solid inputs were prepaid. */
public final class GenericCrafterDiagnostics {
 private GenericCrafterDiagnostics(){}
 public record Snapshot(boolean supported,boolean observationValid,boolean paused,boolean enabled,
                        boolean client,boolean materialExempt,double progress,boolean shouldConsume,
                        List<Need> inputs,List<Need> outputs){
  public Snapshot{inputs=List.copyOf(inputs);outputs=List.copyOf(outputs);}
 }
 private static boolean paused(){return Vars.state!=null&&Vars.state.isPaused();}
 private static boolean client(){return Vars.net!=null&&Vars.net.client();}
 private static boolean content(Item i){return i!=null&&i.name!=null&&!i.name.isBlank()&&i.localizedName!=null&&!i.localizedName.isBlank();}
 private static Snapshot unavailable(GenericCrafterBuild b,boolean supported){
  return new Snapshot(supported,false,paused(),b!=null&&b.enabled,client(),false,Double.NaN,false,List.of(),List.of());
 }
 public static Snapshot inspect(GenericCrafterBuild b){
  boolean supported=b!=null&&b.block!=null&&(b.block==IndustrialContent.brickKiln||b.block==IndustrialContent.castingTable||b.block==IndustrialContent.steelFurnace);
  if(!supported)return unavailable(b,false);
  try{
   GenericCrafter machine=(GenericCrafter)b.block;
   if(b.items==null||machine.nonOptionalConsumers==null||machine.outputItems==null||machine.outputItems.length==0
    ||machine.hasPower||machine.hasLiquids||machine.outputLiquids!=null||machine.itemCapacity<0
    ||!Float.isFinite(machine.craftTime)||machine.craftTime<=0||!Float.isFinite(b.progress)||b.progress<0||b.progress>1)return unavailable(b,true);
   boolean exempt=b.cheating();int capacity=machine.itemCapacity;
   var inputs=new ArrayList<Need>();var outputs=new ArrayList<Need>();var seen=new HashSet<Item>();
   for(var consumer:machine.nonOptionalConsumers){
    if(!(consumer instanceof ConsumeItems c)||c.items==null||c.multiplier==null)return unavailable(b,true);
    float multiplier=c.multiplier.get(b);
    if(!Float.isFinite(multiplier)||multiplier<0)return unavailable(b,true);
    for(var stack:c.items){
     if(stack==null||!content(stack.item)||stack.amount<0||!seen.add(stack.item))return unavailable(b,true);
     float scaled=(float)stack.amount*multiplier;
     if(!Float.isFinite(scaled)||scaled<0)return unavailable(b,true);
     // Matches both ConsumeItems.trigger and ItemModule.has(ItemStack[], float).
     int required=Math.round(scaled),current=b.items.get(stack.item);
     if(current<0)return unavailable(b,true);
     if(!exempt&&current<required)inputs.add(new Need("item-input",stack.item.name,stack.item.localizedName,current,required,capacity,(double)required-current));
    }
   }
   seen.clear();
   for(var stack:machine.outputItems){
    if(stack==null||!content(stack.item)||stack.amount<0||!seen.add(stack.item))return unavailable(b,true);
    float scaled=b.scaleOutput((float)stack.amount);int current=b.items.get(stack.item);
    if(!Float.isFinite(scaled)||scaled<0||current<0||!fits(0,scaled,capacity))return unavailable(b,true);
    if(!fits(current,scaled,capacity)){
     // Native addition is float. Find the minimum INTEGER removal satisfying that exact gate.
     // ceil(double(current)+scaled-capacity) is wrong when float addition rounds at capacity.
     int lo=0,hi=current;
     while(lo<hi){int mid=lo+(hi-lo)/2;if(fits(current-mid,scaled,capacity))hi=mid;else lo=mid+1;}
     outputs.add(new Need("item-output",stack.item.name,stack.item.localizedName,current,scaled,capacity,lo));
    }
   }
   boolean consumes=b.shouldConsume();
   return new Snapshot(true,true,paused(),b.enabled,client(),exempt,b.progress,consumes,inputs,outputs);
  }catch(RuntimeException invalidObservation){return unavailable(b,true);}
 }
 private static boolean fits(int current,float output,int capacity){return (float)current+output<=(float)capacity;}
 private static String text(String suffix){return Core.bundle.get("crafter.diagnostic."+suffix);}
 private static String format(String suffix,Object...args){return Core.bundle.format("crafter.diagnostic."+suffix,args);}
 private static String amount(double value){
  BigDecimal exact=BigDecimal.valueOf(value),rounded=exact.setScale(3,RoundingMode.HALF_UP).stripTrailingZeros();
  return exact.compareTo(rounded)==0?rounded.toPlainString():format("approximate",rounded.toPlainString());
 }
 public static String describe(GenericCrafterBuild b){
  Snapshot s=inspect(b);var lines=new ArrayList<String>();lines.add(text("heading"));
  if(!s.supported()){lines.add(text("unsupported"));return String.join("\n",lines);}
  if(!s.observationValid()){lines.add(text("unavailable"));return String.join("\n",lines);}
  String state=!s.enabled()?"disabled":s.paused()?"paused":!s.outputs().isEmpty()?"output":!s.inputs().isEmpty()?"items":s.shouldConsume()?"ready":"waiting";
  lines.add(format("current",text("state."+state)));
  if(s.paused())lines.add(text("paused"));
  if(!s.enabled())lines.add(text("enable"));
  lines.add(text("settlement"));lines.add(format("progress",amount(s.progress()*100)));
  if(s.materialExempt())lines.add(text("exemption"));
  else{
   for(var n:s.inputs())lines.add(format("input",n.localizedName(),amount(n.missing()),amount(n.current()),amount(n.required())));
   if(s.inputs().isEmpty())lines.add(text("inputs-ready"));
  }
  for(var n:s.outputs())lines.add(format("output",n.localizedName(),amount(n.missing()),amount(n.current()),amount(n.capacity())));
  if(s.outputs().isEmpty())lines.add(text("outputs-ready"));
  if(s.client())lines.add(text("client"));
  return String.join("\n",lines);
 }
}
