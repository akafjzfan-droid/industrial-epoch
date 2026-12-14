package blackstart;

import arc.util.Time;
import mindustry.Vars;
import mindustry.gen.Building;
import java.util.IdentityHashMap;

/** Current-output, location-specific reserve estimate. Nameplate sums do not bypass paths. */
public final class EngineeringReserve {
    public record Snapshot(boolean known,double generation,double demand,double served,double sparePower,
                           double storedEnergy,double usableEnergy,double chargePower,double dischargePower,
                           double dischargeLimit,double supportSeconds,boolean coversLoad){}
    private EngineeringReserve(){}
    private static Snapshot unavailable(){return new Snapshot(false,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,false);}
    public static Snapshot snapshot(Building selected){
        if(selected==null||selected.power==null||Vars.world==null||Vars.world.build(selected.pos())!=selected||!EngineeringGrid.active()
            ||Vars.net!=null&&Vars.net.client()||!(selected.power.graph instanceof EngineeringPowerGraph graph)||!EngineeringGrid.supported(graph))return unavailable();
        double total=0,usable=0,limit=0;var ports=new IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]>();
        for(Building b:graph.all){
            if(b instanceof GatewayNode.GatewayNodeBuild gw)ports.put(gw,new double[]{Math.max(0,gw.linkDrawCmd),Math.max(0,gw.linkInjCmd)});
            if(b.enabled&&(b.block==mindustry.content.Blocks.battery||b.block==mindustry.content.Blocks.batteryLarge)){
                double cap=b.block.consPower.capacity,e=Math.max(0,Math.min(cap,b.power.status*cap));total+=e;usable+=Math.max(0,e-.20*cap);limit+=cap/30d;
            }else if(b instanceof ControlledStorage.ControlledStorageBuild storage){
                total+=storage.storedEnergy();if(b.enabled&&storage.mode()==2&&(storage.referenceReady()||storage.getPowerProduction()>1e-7)){usable+=storage.storedEnergy();limit+=((ControlledStorage)b.block).dischargeLimit;}
            }
        }
        var reading=PowerGraphMeasurements.read(graph);if(reading.unknownSource())return unavailable();double demand=reading.demand(),served=graph.deliveredNativePower(),discharge=graph.dischargePower()+reading.storagePower();
        double spare=Time.delta>0?EngineeringPortProjection.project(graph,ports,false,.20f,selected,true).extra()*60d/Time.delta:Double.NaN;
        return new Snapshot(true,reading.legacyPower()+reading.controlledPower()+reading.storagePower(),demand,served,spare,total,usable,graph.chargePower(),discharge,limit,
            discharge>1e-7?usable/discharge:Double.NaN,served+1e-4>=demand);
    }
}
