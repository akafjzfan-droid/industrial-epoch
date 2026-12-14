package blackstart;

import arc.struct.Seq;
import arc.util.Time;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.world.blocks.power.PowerGraph;
import java.util.*;

/** Actual finite transport dispatch, not an AC voltage solver. Battery status is the sole energy ledger. */
final class EngineeringPowerGraph extends PowerGraph {
    private static final double EPS=1e-7;
    private static boolean stockDiodeTransfer;
    static void nativeDiodeTransfer(Runnable action){boolean previous=stockDiodeTransfer;stockDiodeTransfer=true;try{action.run();}finally{stockDiodeTransfer=previous;}}
    private boolean finiteMode(){return !stockDiodeTransfer&&EngineeringGrid.active()&&EngineeringGrid.supported(this);}
    private final DirectedFlowSolver router=new DirectedFlowSolver();
    private final Seq<Building> connections=new Seq<>();
    private double lastTick=Double.NaN;
    private float produced,needed,stored,scaledIn,scaledOut,satisfaction=1;
    private double deliveredNative;
    private double batteryCharge,batteryDischarge;
    private double meterStamp=Double.NaN;
    private void beginMeters(){double stamp=Time.time+(Vars.state==null?0:Vars.state.tick);if(meterStamp!=stamp){meterStamp=stamp;batteryCharge=batteryDischarge=0;}}
    private final arc.math.WindowedMean balance=new arc.math.WindowedMean(60);
    private record Wire(Building a,Building b,double rating,int ingress,int egress,int bottleneck){}
    EngineeringPowerGraph(PowerGraph previous){
        super();produced=previous.getLastPowerProduced();needed=previous.getLastPowerNeeded();stored=previous.getLastPowerStored();
        scaledIn=previous.getLastScaledPowerIn();scaledOut=previous.getLastScaledPowerOut();
    }
    private static double finite(double v){return Double.isFinite(v)&&v>0?v:0;}
    private static boolean nativeBattery(Building b){return b.block==mindustry.content.Blocks.battery||b.block==mindustry.content.Blocks.batteryLarge;}
    private double seconds(){return finite(Time.delta)/60d;}
    private double[] budget(Building b){
        return EngineeringGrid.frameBudget(b);
    }
    double dischargeAvailable(Building b){
        if(!b.enabled||!nativeBattery(b))return 0;
        double cap=b.block.consPower.capacity,e=Math.max(0,Math.min(cap,b.power.status*cap));
        return Math.max(0,Math.min(e-cap*.20,cap/30d*EngineeringGrid.frameSeconds(b)-budget(b)[0]));
    }
    double chargeAvailable(Building b){
        if(!b.enabled||!nativeBattery(b))return 0;
        double cap=b.block.consPower.capacity,e=Math.max(0,Math.min(cap,b.power.status*cap));
        return Math.max(0,Math.min(cap-e,cap/60d*EngineeringGrid.frameSeconds(b)-budget(b)[1]));
    }
    double pay(Building b,double energy,boolean charge){
        beginMeters();
        double amount=Math.min(finite(energy),charge?chargeAvailable(b):dischargeAvailable(b));
        double cap=b.block.consPower.capacity,before=b.power.status*cap;
        b.power.status=(float)Math.max(0,Math.min(1,(before+(charge?amount:-amount))/cap));
        double actual=Math.max(0,charge?b.power.status*cap-before:before-b.power.status*cap);
        budget(b)[charge?1:0]+=actual;if(charge)batteryCharge+=actual;else batteryDischarge+=actual;return actual;
    }
    @Override public float useBatteries(float energy){
        if(!finiteMode())return super.useBatteries(energy);
        double remaining=finite(energy),used=0;for(Building b:batteries){double paid=pay(b,remaining,false);used+=paid;remaining=Math.max(0,remaining-paid);}
        return (float)used;
    }
    @Override public float chargeBatteries(float energy){
        if(!finiteMode())return super.chargeBatteries(energy);
        double remaining=finite(energy),used=0;for(Building b:batteries){double paid=pay(b,remaining,true);used+=paid;remaining=Math.max(0,remaining-paid);}
        return (float)used;
    }
    @Override public void update(){
        if(!finiteMode()){super.update();return;}
        if(Vars.net!=null&&Vars.net.client()||Vars.state==null||!Vars.state.isPlaying())return;
        double delta=finite(Time.delta),tick=Vars.state==null?Time.time:Vars.state.tick;
        if(delta==0||tick==lastTick)return;lastTick=tick;beginMeters();
        List<Building> members=new ArrayList<>();for(Building b:all)if(b.power!=null&&b.power.graph==this&&!b.dead)members.add(b);
        members.sort(Comparator.comparingInt(Building::pos));int n=members.size();if(n==0)return;
        IdentityHashMap<Building,Integer> id=new IdentityHashMap<>();for(int i=0;i<n;i++)id.put(members.get(i),i);
        double[] generation=new double[n],request=new double[n],batSupply=new double[n];double totalGeneration=0,totalDemand=0;
        for(int i=0;i<n;i++){
            Building b=members.get(i);
            generation[i]=EngineeringGrid.generationRemaining(b,finite(b.getPowerProduction())*finite(b.delta()));totalGeneration+=generation[i];
            if(b.shouldConsumePower&&b.block.consPower!=null&&!b.block.consPower.buffered)request[i]=finite(b.block.consPower.requestedPower(b))*finite(b.delta());
            request[i]=EngineeringGrid.demandRemaining(b,request[i]);totalDemand+=request[i];
            if(nativeBattery(b))batSupply[i]=dischargeAvailable(b);
        }
        List<Wire> wires=new ArrayList<>();Set<Long> seen=new HashSet<>();int finiteWires=0;
        for(int i=0;i<n;i++){
            Building a=members.get(i);connections.clear();a.getPowerConnections(connections);
            for(Building b:connections){Integer j=id.get(b);if(j==null||j==i||a.team!=b.team)continue;
                int first=Math.min(i,j),second=Math.max(i,j);long key=((long)first<<32)|(second&0xffffffffL);if(!seen.add(key))continue;
                boolean laser=!EngineeringGrid.adjacentBus(a,b)&&(a.power.links.contains(b.pos())||b.power.links.contains(a.pos()));
                double cap=laser?LineLimits.nativeCeiling(a,b)*seconds():Double.POSITIVE_INFINITY;
                int ingress=Double.isFinite(cap)?3*n+2*finiteWires++:-1;
                wires.add(new Wire(members.get(first),members.get(second),cap,ingress,ingress<0?-1:ingress+1,-1));
            }
        }
        double bound=Math.max(1,totalDemand+totalGeneration+Arrays.stream(batSupply).sum()+getTotalBatteryCapacity());
        int edgeCount=4*n+2*wires.size()+3*finiteWires,nodeCount=3*n+2*finiteWires;
        List<Wire> indexed=new ArrayList<>();double[] wireUsed=new double[wires.size()];
        double[] genUsed=new double[n];double delivered=0;deliveredNative=0;
        double[] loadServed=new double[n];
        for(int phase=0;phase<3;phase++){
            router.begin(nodeCount,edgeCount);int edge=0,wireIndex=0;
            for(int i=0;i<n;i++){
                Building b=members.get(i);double supply=phase==0?generation[i]:phase==1?dischargeAvailable(b):Math.max(0,generation[i]-genUsed[i]);
                double demand=phase<2?Math.max(0,request[i]-loadServed[i]):budget(b)[0]>EPS?0:chargeAvailable(b);
                router.node(n+i,supply,0);router.node(2*n+i,0,demand);
                router.edge(edge++,n+i,i,bound,1,3);router.edge(edge++,i,2*n+i,bound,1,b instanceof GatewayNode.GatewayNodeBuild?1:3);
                // Fixed edge count leaves two harmless zero-capacity self edges per member.
                router.edge(edge++,i,i,0,1,3);router.edge(edge++,i,i,0,1,3);
            }
            for(Wire wire:wires){
                int a=id.get(wire.a),b=id.get(wire.b),center=-1;
                if(wire.ingress>=0){
                    router.edge(edge++,a,wire.ingress,bound,1,3);router.edge(edge++,b,wire.ingress,bound,1,3);
                    center=edge;router.edge(edge++,wire.ingress,wire.egress,EngineeringProtection.gate(wire.a,wire.b,false)?Math.max(0,wire.rating-wireUsed[wireIndex]):0,1,3);
                    router.edge(edge++,wire.egress,a,bound,1,3);router.edge(edge++,wire.egress,b,bound,1,3);
                }else{router.edge(edge++,a,b,bound,1,3);router.edge(edge++,b,a,bound,1,3);}
                if(phase==0)indexed.add(new Wire(wire.a,wire.b,wire.rating,wire.ingress,wire.egress,center));wireIndex++;
            }
            router.routeFilter((from,to)->{
                Building source=members.get(from-n),target=members.get(to-2*n);
                return !nativeBattery(source)||!(target instanceof GatewayNode.GatewayNodeBuild gw)||((GatewayNode)gw.block).allowStorageExport;
            });
            router.prepareRoutes();router.solve();
            for(int i=0;i<n;i++){
                Building b=members.get(i);double served=router.served(2*n+i),used=router.sourceUsed(n+i);
                if(phase<2){
                    if(phase==0){genUsed[i]=Math.min(generation[i],used);budget(b)[2]+=genUsed[i];}
                    else if(nativeBattery(b)&&used>0)pay(b,used,false);
                    loadServed[i]+=served;
                    budget(b)[3]+=served;
                    double original=EngineeringGrid.originalDemand(b);
                    if(b.block.consPower==null||!b.block.consPower.buffered)b.power.status=(float)(original>EPS?Math.max(0,Math.min(1,budget(b)[3]/original)):1);
                    delivered+=served;if(!(b instanceof GatewayNode.GatewayNodeBuild))deliveredNative+=served;
                }else{budget(b)[2]+=used;if(nativeBattery(b)&&served>0)pay(b,served,true);}
            }
            for(int i=0;i<indexed.size();i++){Wire wire=indexed.get(i);if(wire.bottleneck>=0)wireUsed[i]+=router.flow(wire.bottleneck);}
        }
        produced=(float)totalGeneration;needed=(float)totalDemand;stored=super.getBatteryStored();
        scaledIn=(float)(totalGeneration/delta);scaledOut=(float)(totalDemand/delta);satisfaction=(float)(totalDemand>EPS?delivered/totalDemand:1);
        balance.add((float)((totalGeneration-totalDemand)/delta));
        for(int i=0;i<indexed.size();i++){
            Wire wire=indexed.get(i);if(wire.bottleneck>=0)EngineeringProtection.record(wire.a,wire.b,false,wireUsed[i]/seconds(),LineLimits.nativeRating(wire.a,wire.b),seconds());
        }
    }
    double deliveredNativePower(){return seconds()>0?deliveredNative/seconds():0;}
    double dischargePower(){return seconds()>0?batteryDischarge/seconds():0;}
    double chargePower(){return seconds()>0?batteryCharge/seconds():0;}
    @Override public float getLastPowerProduced(){return finiteMode()?produced:super.getLastPowerProduced();}
    @Override public float getLastPowerNeeded(){return finiteMode()?needed:super.getLastPowerNeeded();}
    @Override public float getLastPowerStored(){return finiteMode()?stored:super.getLastPowerStored();}
    @Override public float getLastScaledPowerIn(){return finiteMode()?scaledIn:super.getLastScaledPowerIn();}
    @Override public float getLastScaledPowerOut(){return finiteMode()?scaledOut:super.getLastScaledPowerOut();}
    @Override public float getLastCapacity(){return finiteMode()?getTotalBatteryCapacity():super.getLastCapacity();}
    @Override public float getSatisfaction(){return finiteMode()?satisfaction:super.getSatisfaction();}
    @Override public float getPowerBalance(){return finiteMode()?balance.mean():super.getPowerBalance();}
    @Override public boolean hasPowerBalanceSamples(){return finiteMode()?balance.hasEnoughData():super.hasPowerBalanceSamples();}
}
