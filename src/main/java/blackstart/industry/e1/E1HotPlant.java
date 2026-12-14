package blackstart.industry.e1;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.scene.ui.layout.Table;
import arc.util.io.Reads;
import arc.util.io.Writes;
import blackstart.industry.e1.E1RecipeRegistry.ItemAmount;
import blackstart.industry.e1.E1Steel.Fluid;
import blackstart.industry.e1.E1Steel.Recipe;
import java.io.*;
import java.util.*;
import mindustry.Vars;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.content.Liquids;
import mindustry.world.modules.LiquidModule;
import mindustry.type.Liquid;
import mindustry.ui.Bar;
import mindustry.world.Tile;
import mindustry.world.meta.Stat;

/** Electrically metered or fuel-fired batches with dedicated fluid terminals. */
public final class E1HotPlant extends E1PortBlock {
    private static final int VERSION=1, MAX_BYTES=8192;
    private static final double FINISH_EPS=1e-9;
    private final String research, defaultId;
    private final List<String> plans;
    private final Map<String,List<Liquid>> inMedia=new HashMap<>(), outMedia=new HashMap<>();

    public E1HotPlant(String name,String researchKey,int size,String... recipeIds){
        super(name,nominalPower(recipeIds),size);
        research=researchKey;
        plans=List.of(recipeIds);
        defaultId=plans.contains("e1-r18")?"e1-r18":plans.get(0);
        for(String id:plans){
            Recipe recipe=E1Steel.recipe(id);
            inMedia.put(id,recipe.fluidInputs().stream().map(Fluid::liquid).toList());
            outMedia.put(id,recipe.fluidOutputs().stream().map(Fluid::liquid).toList());
        }
        hasItems=true;itemCapacity=80;hasLiquids=true;liquidCapacity=240;
        hasPower=nominalPower(recipeIds)>0;consumesPower=hasPower;
        canOverdrive=false;alwaysUnlocked=true;showPowerObservation=false;
        configurable=true;buildType=HotBuild::new;
        if(plans.size()>1)config(String.class,(HotBuild b,String id)->b.select(id));
    }
    private static double nominalPower(String[] ids){
        double max=0;
        for(String id:ids){
            Recipe r=Objects.requireNonNull(E1Steel.recipe(id),id);
            max=Math.max(max,r.energyGE()/r.seconds());
        }
        return max;
    }
    @Override public boolean canPlaceOn(Tile tile,Team team,int rotation){
        return ((Vars.state!=null&&Vars.state.isEditor())||E1WorldState.canUse(research,team))&&super.canPlaceOn(tile,team,rotation);
    }
    @Override public void setBars(){
        super.setBars();removeBar("power");
        addBar("e1-hot-work",(HotBuild b)->new Bar(()->E1WorldState.text("factory.state."+b.stateCode()),()->Color.valueOf("d7ad71"),b::progress));
    }
    private static String components(List<ItemAmount> items,List<Fluid> fluids){
        var terms=new ArrayList<String>();
        for(var i:items)terms.add(i.amount()+" "+i.item().localizedName);
        for(var f:fluids)terms.add(fmt(f.amount())+" LU "+f.liquid().localizedName);
        return String.join(" + ",terms);
    }
    private static String fmt(double v){return arc.util.Strings.fixed((float)v,2);}
    private static String recipeText(Recipe r){
        return E1WorldState.text("hot.mode."+r.id())+"\n"+
            E1WorldState.text("factory.recipe",components(r.inputs(),r.fluidInputs()),components(r.outputs(),r.fluidOutputs()),r.seconds())+
            "\n"+E1WorldState.text("metal.energy",r.energyGE(),r.energyGE()/r.seconds());
    }
    @Override public void setStats(){
        super.setStats();stats.add(Stat.output,t->{for(String id:plans){t.add(recipeText(E1Steel.recipe(id))).width(350).wrap().left();t.row();}});
    }
    private static Map<String,Double> itemMap(List<ItemAmount> values){
        var result=new LinkedHashMap<String,Double>();
        for(var value:values)result.put(value.item().name,(double)value.amount());
        return result;
    }
    private static Map<String,Double> fluidMap(List<Fluid> values){
        var result=new LinkedHashMap<String,Double>();
        for(var value:values)result.put(value.liquid().name,value.amount());
        return result;
    }

    public class HotBuild extends PortBuildBase {
        public boolean paid,invalid;
        public int recipeRevision;
        public String recipeId="",invalidReason="";
        public double workSeconds,energySpent,totalEnergy;
        public long batches;
        private long separationEvents, soluteEvents;
        public Map<String,Long> environmentEvents(){
            var counts=new LinkedHashMap<String,Long>();
            switch(research){
                case "anodeworks" -> counts.put("process-exhaust",batches);
                case "aluminium_smelter" -> { counts.put("anode-exhaust",batches); counts.put("captured-fluoride-residue",batches); }
                case "hydrogen_burner" -> { counts.put("air",batches); counts.put("combustion-exhaust",batches); }
                case "water_treatment" -> {
                    counts.put("separation-ledger",separationEvents);
                    counts.put("removed-water-and-solute-ledger",soluteEvents);
                    long historical=batches-separationEvents-soluteEvents;
                    if(historical>0) counts.put("legacy-unclassified",historical);
                }
            }
            return counts;
        }
        private String selected=defaultId;
        private Map<String,Double> paidItems=new LinkedHashMap<>(), spentFluids=new LinkedHashMap<>(),
            pendingItems=new LinkedHashMap<>(), pendingFluids=new LinkedHashMap<>();
        // Native liquid tanks store floats. Retain the sub-ULP rounding of each own debit,
        // including across a save, so 720 small draws can use an exactly sized 16-LU charge.
        private Map<String,Double> tankRounding=new LinkedHashMap<>();
        // The refinery receives ordinary water and also issues a water coproduct. Pumps fill
        // the native input module; only finished batches credit the independent outlet.
        private final LiquidModule returnWater = research.equals("alumina_refinery") ? new LiquidModule() : null;
        @Override protected LiquidModule outletTank(Liquid liquid) {
            return returnWater != null && liquid == Liquids.water ? returnWater : liquids;
        }
        @Override protected boolean meterOutletTransfers() {
            return selected.equals("e1-r25") || selected.equals("e1-r31b");
        }
        private byte[] opaque;
        private byte opaqueRevision;

        public Recipe activeRecipe(){return E1Steel.recipe(selected);}
        @Override protected List<Liquid> inputMedia(){return inMedia.getOrDefault(selected,List.of());}
        @Override protected List<Liquid> outputMedia(){return outMedia.getOrDefault(selected,List.of());}
        @Override protected boolean portIdle(){return !paid&&healthy();}
        private boolean modeAllowed(String id){
            if (id.equals("e1-r31b")) return E1WorldState.canUse("alumina_refinery",team);
            return !(id.equals("e1-r31c") || id.equals("e1-r31d")) || E1WorldState.canUse("gas_treatment",team);
        }
        private boolean allowed(){return E1WorldState.canUse(research,team) && modeAllowed(selected);}
        @Override protected boolean transferAllowed(){return (Vars.net==null||!Vars.net.client())&&healthy();}

        private boolean healthy(){return !invalid&&allowed()&&stockValid(activeRecipe());}
        private boolean compatible(Recipe next){
            Recipe current=activeRecipe();
            for(var i:current.inputs())
                if(items.get(i.item())>0 && next.inputs().stream().noneMatch(n->n.item()==i.item()))return false;
            for(var f:current.fluidInputs())
                if(liquids.get(f.liquid())>0 && next.fluidInputs().stream().noneMatch(n->n.liquid()==f.liquid()))return false;
            if(research.equals("water_treatment")){
                for(var i:current.outputs())
                    if(items.get(i.item())>0 && next.outputs().stream().noneMatch(n->n.item()==i.item())) return false;
                for(var f:current.fluidOutputs())
                    if(liquids.get(f.liquid())>0 && next.fluidOutputs().stream().noneMatch(n->n.liquid()==f.liquid())) return false;
            }
            return true;
        }
        private boolean selectable(String id){return portIdle()&&plans.contains(id)&&modeAllowed(id)&&compatible(E1Steel.recipe(id));}
        private void select(String id){if(transferAllowed()&&!selected.equals(id)&&selectable(id)){
                selected=id;
                if(research.equals("water_treatment")) restorePortMap(0);
                tankRounding.keySet().removeIf(key -> inputMedia().stream().noneMatch(l -> l.name.equals(key)));
            }}
        @Override public Object config(){if(research.equals("water_treatment") && selected.equals(defaultId)) return super.config();
            return plans.size()>1?selected:super.config();}
        @Override public void buildConfiguration(Table table){
            super.buildConfiguration(table);
            if(plans.size()>1)for(String id:plans){
                table.button(E1WorldState.text("hot.mode."+id),()->configure(id))
                    .disabled(button->selected.equals(id)||!selectable(id)).growX();
                table.row();
            }
        }
        @Override public int getMaximumAccepted(Item i){return itemCapacity;}
        @Override public boolean acceptItem(Building from,Item i){
            return (Vars.net==null||!Vars.net.client())&&itemPort(from)&&acceptsInputItem(i);
        }
        @Override protected boolean acceptsInputItem(Item i){
            if(i==null||!healthy()||items.get(i)>=itemCapacity)return false;
            for(var input:activeRecipe().inputs())if(i==input.item())return true;
            return false;
        }
        private static boolean amount(double v){return Double.isFinite(v)&&v>=0;}
        private boolean stockValid(Recipe r){
            for(var i:r.inputs())if(items.get(i.item())<0||items.get(i.item())>itemCapacity)return false;
            for(var i:r.outputs())if(items.get(i.item())<0||items.get(i.item())>itemCapacity)return false;
            for(var f:r.fluidInputs())if(!validTank(f.liquid()))return false;
            for(var f:r.fluidOutputs()){
                float stored=outletTank(f.liquid()).get(f.liquid());
                if(!amount(stored)||stored>liquidCapacity)return false;
            }
            return true;
        }
        private boolean validTank(Liquid l){float stock=liquids.get(l);return amount(stock)&&stock<=liquidCapacity;}
        private boolean room(Recipe r){
            for(var i:r.outputs())if(items.get(i.item())>itemCapacity-i.amount())return false;
            for(var f:r.fluidOutputs())if(outletTank(f.liquid()).get(f.liquid())>liquidCapacity-f.amount())return false;
            return true;
        }
        private boolean enoughItems(Recipe r){
            for(var i:r.inputs())if(items.get(i.item())<i.amount())return false;
            return true;
        }
        private double available(Liquid liquid){
            float stock=liquids.get(liquid);
            return stock<=0?0:Math.max(0,stock+tankRounding.getOrDefault(liquid.name,0d));
        }
        private double possibleSeconds(Recipe r,double seconds){
            double limit=Math.min(seconds,Math.max(0,r.seconds()-workSeconds));
            for(var f:r.fluidInputs())limit=Math.min(limit,available(f.liquid())*r.seconds()/f.amount());
            return limit;
        }
        private boolean ready(Recipe r){return enabled&&!invalid&&allowed()&&stockValid(r)&&room(r)&&(paid||enoughItems(r));}
        @Override protected double demandPower(){
            Recipe r=activeRecipe();
            if(r==null||r.energyGE()<=0||!ready(r))return 0;
            double interval=delta()/60d;
            return amount(interval)&&interval>0?possibleSeconds(r,interval)*(r.energyGE()/r.seconds())/interval:0;
        }
        private void begin(Recipe r){
            paidItems=itemMap(r.inputs());pendingItems=itemMap(r.outputs());pendingFluids=fluidMap(r.fluidOutputs());
            spentFluids=new LinkedHashMap<>();
            for(var f:r.fluidInputs())spentFluids.put(f.liquid().name,0d);
            for(var i:r.inputs())items.remove(i.item(),i.amount());
            paid=true;recipeId=r.id();recipeRevision=VERSION;
        }
        private void consume(Fluid f,double work,Recipe r){
            Liquid liquid=f.liquid();
            double cost=work*f.amount()/r.seconds();
            double remainder=Math.max(0,available(liquid)-cost);
            float stored=(float)remainder;
            liquids.set(liquid,stored);
            tankRounding.put(liquid.name,remainder-stored);
            spentFluids.merge(liquid.name,cost,Double::sum);
        }
        private void finish(Recipe r){
            if(!paid||!room(r))return;
            if(batches==Long.MAX_VALUE){invalid=true;invalidReason="batch-overflow";return;}
            for(var i:r.outputs())items.add(i.item(),i.amount());
            for(var f:r.fluidOutputs())outletTank(f.liquid()).add(f.liquid(),(float)f.amount());
            if(research.equals("water_treatment")){
                if(selected.equals("e1-r31a")) separationEvents++; else soluteEvents++;
            }
            batches++;paid=false;recipeId="";recipeRevision=0;workSeconds=0;energySpent=0;
            paidItems.clear();spentFluids.clear();pendingItems.clear();pendingFluids.clear();
        }
        @Override protected void settle(Observation receipt){
            // The parent checks authority and valid routes. Finished output can leave
            // while stopped, with no additional work, payment or new batch.
            Recipe r=activeRecipe();
            if(!invalid&&allowed()&&!stockValid(r)){invalid=true;invalidReason="stock";}
            flushPorts();
            if(!transferAllowed())return;

            for(var output:r.outputs())if(items.get(output.item())>0)dump(output.item());
            if(!ready(r))return;
            if(paid&&workSeconds>=r.seconds()-FINISH_EPS){finish(r);return;}
            double budget=receipt.effectiveSeconds();
            if(r.energyGE()>0)budget=Math.min(budget,receipt.receivedEnergy()*r.seconds()/r.energyGE());
            if(!amount(budget)||budget<=0)return;
            double work=possibleSeconds(r,budget);
            if(work<=0)return;
            double cost=work*r.energyGE()/r.seconds();
            if(!Double.isFinite(totalEnergy+cost)){invalid=true;invalidReason="energy-overflow";return;}
            if(!paid)begin(r);
            for(var f:r.fluidInputs())consume(f,work,r);
            workSeconds+=work;energySpent+=cost;totalEnergy+=cost;
            if(workSeconds>=r.seconds()-FINISH_EPS)finish(r);
        }
        public float progress(){Recipe r=activeRecipe();return paid&&!invalid&&r!=null?(float)Math.min(1,workSeconds/r.seconds()):0;}
        public String stateCode(){
            Recipe r=activeRecipe();var context=E1Context.industrial();
            if(invalid||r==null||!stockValid(r)||!context.valid()&&context.enabled())return "invalid";
            if(!context.enabled())return "world";
            if(!allowed())return E1WorldState.unavailableState();
            if(!enabled)return "disabled";
            if(Vars.state!=null&&Vars.state.isPaused())return "paused";
            if(!room(r))return "blocked";
            if(!paid&&!enoughItems(r))return "items";
            if(possibleSeconds(r,1)<=0&&workSeconds<r.seconds()-FINISH_EPS)return "fluid";
            if(r.energyGE()>0&&observation().receivedEnergy()<=0)return "power";
            return paid?"working":"ready";
        }
        @Override public void draw(){Draw.reset();Draw.rect(region,x,y,size*8f,size*8f,rotation*90f);Draw.reset();drawPorts();}
        @Override public void display(Table t){super.display(t);t.row();t.label(this::description).width(350).wrap().left();}
        public String description(){
            var lines=new ArrayList<String>();lines.add(E1WorldState.text("factory.state."+stateCode()));
            Recipe r=activeRecipe();if(r==null||invalid)return String.join("\n",lines);
            lines.add(recipeText(r));
            environmentEvents().forEach((key,count)->lines.add(E1WorldState.text("environment.row",E1WorldState.text("environment."+key),Long.toString(count))));
            if(paid)lines.add(E1WorldState.text("metal.paid",fmt(workSeconds),r.seconds(),fmt(energySpent)));
            for(var i:r.inputs())lines.add(E1WorldState.text("hot.input-stock",i.item().localizedName,items.get(i.item()),itemCapacity,i.amount(),paidItems.getOrDefault(i.item().name,0d).intValue()));
            for(var i:r.outputs())lines.add(E1WorldState.text("factory.output",i.item().localizedName,items.get(i.item()),itemCapacity,i.amount()));
            for(var f:r.fluidInputs())lines.add(E1WorldState.text("hot.input-fluid",f.liquid().localizedName,fmt(liquids.get(f.liquid())),liquidCapacity,f.amount(),fmt(spentFluids.getOrDefault(f.liquid().name,0d))));
            for(var f:r.fluidOutputs())lines.add(E1WorldState.text("hot.output-fluid",f.liquid().localizedName,fmt(outletTank(f.liquid()).get(f.liquid())),liquidCapacity,f.amount()));
            if(r.energyGE()==0)lines.add(E1WorldState.text("hot.no-electric"));
            else if(observation().state()==SupplyState.UNAVAILABLE)lines.add(E1WorldState.text("metal.unobserved"));
            else lines.add(E1WorldState.text("hot.electric",fmt(observation().receivedEnergy()),fmt(observation().deliveredPowerPerSecond())));
            return String.join("\n",lines);
        }

        @Override public byte version(){return opaque==null?(byte)(research.equals("water_treatment")?2:VERSION):opaqueRevision;}
        private void writeMap(DataOutputStream out,Map<String,Double> map)throws IOException{
            out.writeInt(map.size());
            for(var entry:map.entrySet()){out.writeUTF(entry.getKey());out.writeDouble(entry.getValue());}
        }
        @Override public void write(Writes w){
            super.write(w);
            if(opaque!=null){w.i(opaque.length);w.b(opaque);return;}
            try{
                var bytes=new ByteArrayOutputStream();var out=new DataOutputStream(bytes);
                out.writeUTF(selected);out.writeBoolean(paid);out.writeUTF(recipeId);out.writeInt(recipeRevision);
                out.writeDouble(workSeconds);out.writeDouble(energySpent);out.writeDouble(totalEnergy);
                out.writeLong(batches);out.writeBoolean(invalid);out.writeUTF(invalidReason);out.writeInt(portMapCode());
                writeMap(out,paidItems);writeMap(out,spentFluids);writeMap(out,pendingItems);writeMap(out,pendingFluids);writeMap(out,tankRounding);
                if(research.equals("water_treatment")){out.writeLong(separationEvents);out.writeLong(soluteEvents);}
                if(returnWater!=null)out.writeFloat(returnWater.get(Liquids.water));
                out.flush();byte[] data=bytes.toByteArray();w.i(data.length);w.b(data);
            }catch(IOException bad){throw new IllegalStateException(bad);}
        }
        private Map<String,Double> readMap(DataInputStream in)throws IOException{
            int n=in.readInt();if(n<0||n>16)throw new IOException("hot batch entry count");
            var values=new LinkedHashMap<String,Double>();
            for(int i=0;i<n;i++){
                String key=in.readUTF();double value=in.readDouble();
                if(!Double.isFinite(value)||values.put(key,value)!=null)throw new IOException("invalid or repeated quantity");
            }
            return values;
        }
        private boolean snapshotValid(){
            Recipe r=activeRecipe();
            if(!plans.contains(selected)||r==null||!amount(totalEnergy)||!amount(workSeconds)||!amount(energySpent)
                ||totalEnergy<energySpent||batches<0||invalid||!invalidReason.isEmpty())return false;
            for(var entry:tankRounding.entrySet()){
                if(Math.abs(entry.getValue())>Math.ulp(liquidCapacity)/2)return false;
                if(r.fluidInputs().stream().noneMatch(f->f.liquid().name.equals(entry.getKey())))return false;
            }
            if(!paid)return recipeId.isEmpty()&&recipeRevision==0&&workSeconds==0&&energySpent==0&&paidItems.isEmpty()&&spentFluids.isEmpty()&&pendingItems.isEmpty()&&pendingFluids.isEmpty();
            if(!selected.equals(recipeId)||recipeRevision!=VERSION||!paidItems.equals(itemMap(r.inputs()))
                ||!pendingItems.equals(itemMap(r.outputs()))||!pendingFluids.equals(fluidMap(r.fluidOutputs()))
                ||spentFluids.size()!=r.fluidInputs().size()||workSeconds<=0||workSeconds>r.seconds()+FINISH_EPS
                ||Math.abs(energySpent-workSeconds*r.energyGE()/r.seconds())>1e-7)return false;
            for(var f:r.fluidInputs()){
                Double spent=spentFluids.get(f.liquid().name);
                if(spent==null||!amount(spent)||Math.abs(spent-workSeconds*f.amount()/r.seconds())>1e-7)return false;
            }
            return true;
        }
        @Override public void read(Reads r,byte revision){
            super.read(r,revision);int length=r.i();
            if(length<0||length>MAX_BYTES)throw new IllegalArgumentException("hot batch frame size "+length);
            byte[] raw=r.b(length);opaque=null;opaqueRevision=revision;
            if(revision!=VERSION && !(revision==2 && research.equals("water_treatment"))){opaque=raw;invalid=true;invalidReason="revision";return;}
            try{
                var in=new DataInputStream(new ByteArrayInputStream(raw));
                selected=in.readUTF();paid=in.readBoolean();recipeId=in.readUTF();recipeRevision=in.readInt();
                workSeconds=in.readDouble();energySpent=in.readDouble();totalEnergy=in.readDouble();
                batches=in.readLong();invalid=in.readBoolean();invalidReason=in.readUTF();int map=in.readInt();
                paidItems=readMap(in);spentFluids=readMap(in);pendingItems=readMap(in);pendingFluids=readMap(in);tankRounding=readMap(in);
                separationEvents=soluteEvents=0;
                if(revision==2){
                    separationEvents=in.readLong();soluteEvents=in.readLong();
                    if(separationEvents<0||soluteEvents<0||separationEvents>batches||soluteEvents>batches-separationEvents)
                        throw new IOException("event counts");
                }
                if(returnWater!=null){
                    float water=in.readFloat();
                    if(!Float.isFinite(water)||water<0||water>liquidCapacity)throw new IOException("return water");
                    returnWater.set(Liquids.water,water);
                }
                if(in.available()!=0||!snapshotValid()||!restorePortMap(map)){opaque=raw;invalid=true;if(invalidReason.isEmpty())invalidReason="snapshot";}
            }catch(IOException|RuntimeException bad){opaque=raw;invalid=true;invalidReason="payload";}
        }
    }
}
