package blackstart.industry.e1;

import arc.graphics.Color;
import arc.scene.ui.layout.Table;
import arc.util.io.Reads;
import arc.util.io.Writes;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import blackstart.industry.IndustrialPowerPort;
import java.io.*;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Teamc;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.Wall;

/** Finite, labelled minerals cross ordinary ItemModule only as indivisible, fixed-spec packages. */
public final class E1MaterialPlant extends IndustrialPowerPort {
    public static E1MaterialPlant station;
    public static Block gabion;
    public static Item low, high, concentrate, tailings;
    private static E1MaterialLot lowSpec, highSpec, concentrateSpec, tailingsSpec;
    private static final double RATE = 12, PER_FEED = 24, EPS = 1e-7;
    private static final int PAYLOAD_LIMIT = 256;
    private static final int FORMAT = 1;
    private static final byte RECEIPT_VERSION = 1;

    private static Item item(String name, String color) {
        Item item = new Item("e1-"+name, Color.valueOf(color));
        item.alwaysUnlocked = true;
        item.hardness = 1;
        return item;
    }
    private static E1MaterialLot spec(JsonValue specs, String id) {
        JsonValue row = specs.require(id);
        E1MaterialLot lot = new E1MaterialLot(row.getLong("magnetiteMg"), row.getLong("quartzMg"));
        if (lot.massMg() != row.getLong("massMg")) throw new IllegalArgumentException("invalid material mass "+id);
        return lot;
    }
    public static void registerContent() {
        var data = Vars.mods.getMod("blackstart").root.child("stage1").child("material-specs.json");
        JsonValue root = new JsonReader().parse(data);
        if (root.getInt("format") != FORMAT) throw new IllegalArgumentException("unknown material format");
        var specs = root.require("packages");
        lowSpec = spec(specs,"magnetite-low");
        highSpec = spec(specs,"magnetite-high");
        concentrateSpec = spec(specs,"magnetic-concentrate");
        tailingsSpec = spec(specs,"siliceous-tailings");
        low = item("magnetite-low","b5a59d");
        high = item("magnetite-high","6c7987");
        concentrate = item("magnetic-concentrate","678da0");
        tailings = item("siliceous-tailings","d7c1a9");
        E1Deposits.qualifiedSeam("magnetite-low",low);
        E1Deposits.qualifiedSeam("magnetite-high",high);
        station = new E1MaterialPlant();
        station.requirements(Category.crafting,ItemStack.with(Items.copper,24,Items.lead,12));
        gabion = new Wall("e1-mineral-gabion"){
            @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
                return allowedPlacement() && super.canPlaceOn(tile,team,rotation);
            }
        };
        gabion.alwaysUnlocked=true;
        gabion.health=460;
        gabion.requirements(Category.defense,ItemStack.with(concentrate,2,tailings,2,Items.copper,1));
    }
    public static boolean raw(Item item) { return item != null && (item == low || item == high); }
    private static boolean allowedPlacement(){ return Vars.state.isEditor() || E1Profiles.materialModel(); }
    private static boolean host(){ return Vars.net == null || !Vars.net.client(); }
    private E1MaterialPlant(){
        super("e1-mineral-bench",RATE);
        size=2; hasItems=true; itemCapacity=80; hasLiquids=false;
        alwaysUnlocked=true; canOverdrive=false; buildType=MaterialBuild::new;
    }
    @Override public boolean canPlaceOn(Tile tile,Team team,int rotation) {
        return allowedPlacement() && super.canPlaceOn(tile,team,rotation);
    }

    public class MaterialBuild extends PortBuild {
        // Nonzero masks are immutable paid inputs: low, high or one of each.
        private int paid;
        private double spent;
        private long completed;
        private byte[] opaque;
        private byte savedVersion;
        public int paidMask(){ return paid; }
        public double paidGE(){ return spent; }
        public long batches(){ return completed; }
        public boolean invalid(){ return opaque!=null; }

        private int next() {
            int mask = (items.get(low)>0?1:0) | (items.get(high)>0?2:0);
            if(mask == 3 && !"realistic".equals(E1Context.current().preset())){
                // Alternate ties so a continuously supplied low slot cannot starve high material.
                return (completed & 1)==0 ? 1 : 2;
            }
            return mask;
        }
        private E1MaterialLot feed(int mask) {
            return switch (mask) {
                case 1 -> lowSpec;
                case 2 -> highSpec;
                case 3 -> lowSpec.merge(highSpec);
                default -> throw new IllegalArgumentException("missing qualified feed");
            };
        }
        private E1MaterialLot.Products products(int mask) {
            return feed(mask).separate(concentrateSpec,tailingsSpec);
        }
        private double target(int mask) { return Integer.bitCount(mask)*PER_FEED; }
        private boolean room(E1MaterialLot.Products p) {
            return items.get(concentrate)<=itemCapacity-p.concentrate() && items.get(tailings)<=itemCapacity-p.tailings();
        }
        private boolean quantitiesValid(){
            return items.get(low)>=0 && items.get(high)>=0 && items.get(concentrate)>=0 && items.get(tailings)>=0
                && items.get(low)<=itemCapacity && items.get(high)<=itemCapacity && items.get(concentrate)<=itemCapacity && items.get(tailings)<=itemCapacity;
        }
        @Override public int getMaximumAccepted(Item item){ return raw(item)?itemCapacity:0; }
        @Override public boolean acceptItem(Building source,Item item){
            return !invalid() && E1Profiles.materialModel() && raw(item) && (source==null || source.team==team)
                && items.get(item)>=0 && items.get(item)<itemCapacity;
        }
        @Override public void handleItem(Building source,Item item){
            if(host() && acceptItem(source,item))super.handleItem(source,item);
        }
        @Override public void handleStack(Item item,int n,Teamc source){
            if(host() && n>0) {
                int count=acceptStack(item,n,source);
                if(count>0)super.handleStack(item,count,source);
            }
        }
        @Override protected double demandPower(){
            if(invalid()||!enabled||!E1Profiles.materialModel()||!quantitiesValid()||completed==Long.MAX_VALUE)return 0;
            int mask=paid!=0?paid:next();
            if(mask==0 || paid==0 && !room(products(mask)))return 0;
            double seconds=delta()/60d;
            return Double.isFinite(seconds)&&seconds>0?Math.min(RATE,Math.max(0,target(mask)-spent)/seconds):0;
        }
        @Override protected void settle(Observation receipt){
            if(!host()||invalid()||!enabled||!E1Profiles.materialModel()||!quantitiesValid())return;
            if(items.get(concentrate)>0)dump(concentrate);
            if(items.get(tailings)>0)dump(tailings);
            if(completed==Long.MAX_VALUE)return;
            int mask=paid!=0?paid:next();
            if(mask==0)return;
            var p=products(mask);
            if(paid==0){
                if(receipt.receivedEnergy()<=0 || !room(p))return;
                if((mask&1)!=0)items.remove(low,1);
                if((mask&2)!=0)items.remove(high,1);
                paid=mask;
            }
            spent=Math.min(target(paid),spent+receipt.receivedEnergy());
            if(target(paid)-spent>EPS || !room(p))return;
            items.add(concentrate,p.concentrate());
            items.add(tailings,p.tailings());
            completed++;
            paid=0;spent=0;
        }

        public String readout(){
            if(invalid()||!quantitiesValid())return E1WorldState.text("factory.state.invalid");
            if(!E1Profiles.materialModel())return E1WorldState.text("material.inactive");
            int mask=paid==0?next():paid;
            if(mask==0)return E1WorldState.text("material.feed");
            var p=products(mask);
            var f=feed(mask);
            String text=E1WorldState.text(paid!=0?"material.paid":"material.next",mask&1,(mask>>1)&1,
                   f.massMg(),f.magnetiteMg(),f.quartzMg());
            text+="\n"+E1WorldState.text("material.products",p.concentrate(),p.tailings(),spent,target(mask));
            if(!enabled)text+="\n"+E1WorldState.text("factory.state.disabled");
            if(items.get(concentrate)>itemCapacity-p.concentrate())text+="\n"+shortage(concentrate,p.concentrate());
            if(items.get(tailings)>itemCapacity-p.tailings())text+="\n"+shortage(tailings,p.tailings());
            return text;
        }
        private String shortage(Item item,int required){
            return E1WorldState.text("material.outlet",item.localizedName,itemCapacity-items.get(item),required);
        }
        @Override public void display(Table table){
            super.display(table);
            table.row();
            table.label(this::readout).width(340f).wrap().left();
        }
        @Override public byte version(){return opaque==null?RECEIPT_VERSION:savedVersion;}
        @Override public void write(Writes w){
            super.write(w);
            if(opaque!=null){w.i(opaque.length);w.b(opaque);return;}
            w.i(1+8+8+8+8);
            w.b(paid);w.d(spent);w.l(completed);
            w.l(paid==0?0:feed(paid).magnetiteMg());w.l(paid==0?0:feed(paid).quartzMg());
        }
        @Override public void read(Reads r,byte version){
            super.read(r,version);
            int length=r.i();
            if(length<0||length>PAYLOAD_LIMIT)throw new IllegalArgumentException("invalid material payload size");
            byte[] bytes=r.b(length);
            opaque=bytes;savedVersion=version;paid=0;spent=0;completed=0;
            if(version!=RECEIPT_VERSION)return;
            try(var in=new DataInputStream(new ByteArrayInputStream(bytes))){
                int mask=in.readUnsignedByte();double energy=in.readDouble();long count=in.readLong();
                long m=in.readLong(),q=in.readLong();
                if(in.available()!=0 || mask>3 || !Double.isFinite(energy) || energy<0 || energy>target(mask)
                        || count<0 || mask!=0 && energy==0)return;
                if(mask==0?m!=0||q!=0:m!=feed(mask).magnetiteMg()||q!=feed(mask).quartzMg())return;
                paid=mask;spent=energy;completed=count;opaque=null;
            }catch(IOException ignored){ /* keep bounded original payload cold, including unknown formats */ }
        }
    }
}
