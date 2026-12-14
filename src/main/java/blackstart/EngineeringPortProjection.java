package blackstart;

import arc.struct.Seq;
import arc.util.Time;
import mindustry.gen.Building;
import mindustry.world.blocks.power.PowerGraph;
import java.util.*;

/** Read-only physical-port feasibility, before managed carriers advertise a paid arriving leg. */
final class EngineeringPortProjection {
    record Result(IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]> fractions,double localDemand,double localServed,double exports,double extra){}
    /** Read-only future powers are per second; projection results and pools are interval energies. */
    record Forecast(double seconds,Map<Building,Double> generationPower,Map<Building,Double> demandPower){}
    static boolean nativeBattery(Building b){return b.block==mindustry.content.Blocks.battery||b.block==mindustry.content.Blocks.batteryLarge;}
    static double batteryEnergy(Building b,double seconds,double reserve){
        if(!b.enabled||!nativeBattery(b)||!(seconds>0)||!Double.isFinite(seconds))return 0;
        double cap=b.block.consPower.capacity,energy=finite(b.power.status)*cap;
        return Math.max(0,Math.min(Math.min(cap,energy)-cap*Math.max(.20,Math.min(1,reserve)),cap/30d*seconds));
    }
    static Result forecast(PowerGraph graph,IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]> portPower,Forecast profile){
        return project(graph,portPower,true,.20f,null,true,profile);
    }
    private record Wire(int a,int b,double energy,int in,int out){}
    private static double finite(double value){return Double.isFinite(value)&&value>0?value:0;}
    static Result project(PowerGraph graph,IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]> ports,boolean batteries,float reserve){
        return project(graph,ports,batteries,reserve,null);
    }
    static Result project(PowerGraph graph,IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]> ports,boolean batteries,float reserve,Building extraAt){
        return project(graph,ports,batteries,reserve,extraAt,false);
    }
    static Result project(PowerGraph graph,IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]> ports,boolean batteries,float reserve,Building extraAt,boolean continuous){
        return project(graph,ports,batteries,reserve,extraAt,continuous,null);
    }
    private static Result project(PowerGraph graph,IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]> ports,boolean batteries,float reserve,Building extraAt,boolean continuous,Forecast profile){
        var fractions=new IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]>();
        boolean future=profile!=null;
        double delta=future?finite(profile.seconds)*60:finite(Time.delta),seconds=delta/60d;
        List<Building> members=new ArrayList<>();for(Building b:graph.all)if(b.power!=null&&b.power.graph==graph&&!b.dead)members.add(b);
        members.sort(Comparator.comparingInt(Building::pos));int n=members.size();
        IdentityHashMap<Building,Integer> ids=new IdentityHashMap<>();for(int i=0;i<n;i++)ids.put(members.get(i),i);
        double exportFloor=.20;
        if(future)for(Building b:members)if(b instanceof GatewayNode.GatewayNodeBuild gw&&((GatewayNode)gw.block).allowStorageExport){
            double floor=((GatewayNode)gw.block).storageReserveFrac;
            exportFloor=Math.max(exportFloor,Double.isFinite(floor)?Math.max(0,Math.min(1,floor)):1);
        }
        double[] supply=new double[n],batterySupply=new double[n],batteryExport=new double[n],batteryUsed=new double[n],demand=new double[n];double total=1;
        for(int i=0;i<n;i++){
            Building b=members.get(i);double[] requested=b instanceof GatewayNode.GatewayNodeBuild gw?ports.get(gw):null;
            if(b instanceof GatewayNode.GatewayNodeBuild){
                if(requested!=null){double scale=future?seconds:finite(b.delta());demand[i]=requested[0]*scale;supply[i]=requested[1]*scale;}
            }else{
                supply[i]=future?finite(profile.generationPower.getOrDefault(b,0d))*seconds
                    :Math.max(0,finite(b.getPowerProduction())*finite(b.delta())-(continuous?0:EngineeringGrid.frameBudget(b)[2]));
                if(future)demand[i]=finite(profile.demandPower.getOrDefault(b,0d))*seconds;
                else if(b.shouldConsumePower&&b.block.consPower!=null&&!b.block.consPower.buffered)demand[i]=Math.max(0,finite(b.block.consPower.requestedPower(b))*finite(b.delta())-(continuous?0:EngineeringGrid.frameBudget(b)[3]));
                if(future){batterySupply[i]=batteryEnergy(b,seconds,.20);batteryExport[i]=batteryEnergy(b,seconds,exportFloor);}
                else if(batteries&&b.enabled&&nativeBattery(b)){
                    double cap=b.block.consPower.capacity,floor=Math.max(.20,Float.isFinite(reserve)?Math.max(0,Math.min(1,reserve)):1);
                    double energy=Math.max(0,Math.min(cap,b.power.status*cap));
                    batterySupply[i]=Math.max(0,Math.min(energy-cap*floor,cap/30d*EngineeringGrid.frameSeconds(b)-EngineeringGrid.frameBudget(b)[0]));
                }
            }
            total+=supply[i]+batterySupply[i]+demand[i];
        }
        List<Wire> wires=new ArrayList<>();Set<Long> seen=new HashSet<>();Seq<Building> neighbours=new Seq<>();int bounded=0;
        for(int i=0;i<n;i++){
            Building a=members.get(i);neighbours.clear();a.getPowerConnections(neighbours);
            for(Building b:neighbours){Integer j=ids.get(b);if(j==null||j==i||a.team!=b.team)continue;
                int first=Math.min(i,j),second=Math.max(i,j);long key=((long)first<<32)|(second&0xffffffffL);if(!seen.add(key))continue;
                boolean laser=!EngineeringGrid.adjacentBus(a,b)&&(a.power.links.contains(b.pos())||b.power.links.contains(a.pos()));
                double energy=laser?(continuous?LineLimits.nativeRating(a,b):LineLimits.nativeCeiling(a,b))*seconds:Double.POSITIVE_INFINITY;
                if(Double.isFinite(energy)&&!EngineeringProtection.gate(a,b,false))energy=0;
                int ingress=Double.isFinite(energy)?3*n+2*bounded++:-1;wires.add(new Wire(first,second,energy,ingress,ingress<0?-1:ingress+1));
            }
        }
        int extraIndex=3*n+2*bounded;boolean extra=extraAt!=null&&ids.containsKey(extraAt);
        // Match the actual paid graph: generation first, then batteries using the remaining wire budget.
        // A joint source solve can promise exports by substituting batteries for already-paid local generation.
        DirectedFlowSolver solver=new DirectedFlowSolver();double[] served=new double[n],used=new double[n],wireUsed=new double[wires.size()];double extraServed=0;
        for(int phase=0;phase<(future?3:batteries?2:1);phase++){
            solver.begin(extraIndex+(extra?1:0),2*n+2*wires.size()+3*bounded+(extra?1:0));int edge=0;
            for(int i=0;i<n;i++){
                Building b=members.get(i);
                double source=phase==0?supply[i]:future?Math.max(0,(phase==1?batterySupply[i]:batteryExport[i])-batteryUsed[i]):batterySupply[i];
                double request=Math.max(0,demand[i]-served[i]);
                if(future&&phase>0&&(b instanceof GatewayNode.GatewayNodeBuild)!=(phase==2))request=0;
                solver.node(n+i,source,0);solver.node(2*n+i,0,request);
                solver.edge(edge++,n+i,i,total,1,3);solver.edge(edge++,i,2*n+i,total,1,b instanceof GatewayNode.GatewayNodeBuild?(extra?2:1):3);
            }
            int index=0;int[] centers=new int[wires.size()];Arrays.fill(centers,-1);
            for(Wire w:wires){
                if(w.in>=0){
                    solver.edge(edge++,w.a,w.in,total,1,3);solver.edge(edge++,w.b,w.in,total,1,3);centers[index]=edge;
                    solver.edge(edge++,w.in,w.out,Math.max(0,w.energy-wireUsed[index]),1,3);
                    solver.edge(edge++,w.out,w.a,total,1,3);solver.edge(edge++,w.out,w.b,total,1,3);
                }else{solver.edge(edge++,w.a,w.b,total,1,3);solver.edge(edge++,w.b,w.a,total,1,3);}index++;
            }
            if(extra){solver.node(extraIndex,0,Math.max(0,total-extraServed));solver.edge(edge++,ids.get(extraAt),extraIndex,total,1,1);}
            solver.routeFilter((from,to)->{
                if(to==extraIndex)return true;
                Building source=members.get(from-n),target=members.get(to-2*n);
                return !(source.block==mindustry.content.Blocks.battery||source.block==mindustry.content.Blocks.batteryLarge)
                    ||!(target instanceof GatewayNode.GatewayNodeBuild gw)||((GatewayNode)gw.block).allowStorageExport;
            });
            solver.prepareRoutes();solver.solve();for(int i=0;i<n;i++){
                served[i]+=solver.served(2*n+i);
                if(phase==0)used[i]+=solver.sourceUsed(n+i);else if(future)batteryUsed[i]+=solver.sourceUsed(n+i);
            }
            for(int i=0;i<wires.size();i++)if(centers[i]>=0)wireUsed[i]+=solver.flow(centers[i]);if(extra)extraServed+=solver.served(extraIndex);
        }
        double localDemand=0,localServed=0,exports=0;
        for(int i=0;i<n;i++){
            Building b=members.get(i);
            if(b instanceof GatewayNode.GatewayNodeBuild gw){
                fractions.put(gw,new double[]{demand[i]>1e-8?Math.min(1,served[i]/demand[i]):1,supply[i]>1e-8?Math.min(1,used[i]/supply[i]):1});
                exports+=served[i];
            }else{localDemand+=demand[i];localServed+=served[i];}
        }
        return new Result(fractions,localDemand,localServed,exports,extraServed);
    }
    static NativeExportBudget.Budget intrinsicBudget(PowerGraph graph,boolean allowStorage,float reserve){
        if(!(Time.delta>0))return new NativeExportBudget.Budget(0,0,0);
        var empty=new IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]>();
        // Native batteries serve local loads independently of the managed-export permission.
        Result local=project(graph,empty,true,.20f);
        if(local.localServed+1e-6<local.localDemand)return new NativeExportBudget.Budget((float)(local.localServed/Time.delta),(float)(local.localDemand/Time.delta),0);
        var ports=new IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]>();
        for(Building b:graph.all)if(b instanceof GatewayNode.GatewayNodeBuild gw)ports.put(gw,new double[]{1e10,0});
        Result available=project(graph,ports,allowStorage,reserve);double export=available.exports/Time.delta;
        return new NativeExportBudget.Budget((float)(local.localServed/Time.delta+export),(float)(local.localDemand/Time.delta),(float)export);
    }
}
