package blackstart;

import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.world.blocks.power.PowerGenerator;
import mindustry.ui.Bar;
import java.util.WeakHashMap;

/** Shared, read-only physical-step sample for native bar and hover. */
public record PowerReadoutSnapshot(double gross,double rated,double selfDemand,double selfDelivered,double net) {
    private record Sample(double stamp,PowerReadoutSnapshot value){}
    private static final WeakHashMap<Building,Sample> samples=new WeakHashMap<>();
    private static Object world,state,tiles;
    public static PowerReadoutSnapshot read(Building b){
        // Native periodic sync is not a coherent host accounting tuple. Keep dynamic client values honest.
        if(Vars.net!=null&&Vars.net.client())return new PowerReadoutSnapshot(Double.NaN,b!=null&&b.block instanceof PowerGenerator generator?finite(generator.powerProduction)*60:Double.NaN,Double.NaN,Double.NaN,Double.NaN);
        Object current=Vars.world==null?null:Vars.world.tiles;
        if(world!=Vars.world||state!=Vars.state||tiles!=current){samples.clear();world=Vars.world;state=Vars.state;tiles=current;}
        double stamp=arc.util.Time.time+(Vars.state==null?0:Vars.state.tick);
        Sample old=samples.get(b);
        double gross=Double.NaN,rated=Double.NaN,demand=0,delivered=0;
        if(b!=null&&b.power!=null&&b.block instanceof PowerGenerator generator){
            double scale=finite(b.timeScale());gross=finite(b.getPowerProduction())*scale*60; rated=finite(generator.powerProduction)*60;
            var c=b.block.consPower;
            if(c!=null&&b.block.consumesPower&&!c.buffered){
                demand=b.shouldConsumePower?finite(c.requestedPower(b))*scale*60:0;
                double status=b.power.status;
                delivered=demand==0?0:Double.isFinite(status)&&status>=0&&status<=1?demand*status:Double.NaN;
            }
        }
        var result=new PowerReadoutSnapshot(gross,rated,demand,delivered,gross-delivered);
        if(old!=null&&old.stamp==stamp&&old.value.equals(result))return old.value;
        if(b!=null)samples.put(b,new Sample(stamp,result));return result;
    }
    private static double finite(double value){return Double.isFinite(value)&&value>=0?value:Double.NaN;}
    public static String netText(Building b){
        double net=read(b).net;String number=Double.isFinite(net)?String.format(java.util.Locale.ROOT,"%.1f/s",net):"—";
        return BlackstartText.get("blackstart.hover.vanilla.net","Net output")+" "+number;
    }
    public static Bar bar(Building b){
        return new Bar(()->netText(b),()->mindustry.graphics.Pal.powerBar,()->{
            var s=read(b);return Double.isFinite(s.net)&&s.rated>0?(float)Math.max(0,Math.min(1,s.net/s.rated)):0;
        });
    }
}
