package blackstart;

import arc.struct.Seq;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.gen.Building;
import mindustry.world.blocks.power.PowerGraph;
import java.util.*;

/** Read-only permission to retry a shed zone. Forecast watts never enter the paid energy ledger. */
final class RecoveryForecast {
    private static final double HORIZON=5, MARGIN=1.05;
    private record Edge(int from,int to,double capacity,double efficiency){}
    private record Carrier(GatewayNode.GatewayNodeBuild owner,GatewayNode.GatewayNodeBuild peer,int input,int output,int center,boolean automatic,double efficiency){}
    static boolean canSupply(Set<PowerGraph> active,PowerGraph retry){
        if(!BlackstartFusionPolicy.active()||active.isEmpty()||!(arc.util.Time.delta>0))return false;
        List<Building> members=new ArrayList<>();
        for(PowerGraph graph:active)for(Building b:graph.all)
            if(b.power!=null&&b.power.graph==graph&&!b.dead&&Vars.world.build(b.pos())==b)members.add(b);
        members.sort(Comparator.comparingInt(Building::pos));int n=members.size();
        // A bounded read-only recovery proof; an unavailable proof cannot authorize a retry.
        if(n==0||n>2048)return false;
        IdentityHashMap<Building,Integer> ids=new IdentityHashMap<>();
        Set<PowerGraph> engineered=Collections.newSetFromMap(new IdentityHashMap<>());
        if(EngineeringGrid.active())for(PowerGraph graph:active)
            if(graph instanceof EngineeringPowerGraph&&EngineeringGrid.supported(graph))engineered.add(graph);
        double[] generation=new double[n],demand=new double[n];double total=1;
        for(int i=0;i<n;i++){
            Building b=members.get(i);ids.put(b,i);
            if(b instanceof GatewayNode.GatewayNodeBuild)continue; // Old carrier commands are not sources.
            double actual=Math.max(0,b.getPowerProduction()*60d),available=actual;
            if(engineered.contains(b.power.graph)&&EngineeringPortProjection.nativeBattery(b))
                available=EngineeringPortProjection.batteryEnergy(b,HORIZON,.20)/HORIZON;
            if(b instanceof ControlledStorage.ControlledStorageBuild storage){
                var block=(ControlledStorage)b.block;
                available=b.enabled&&storage.mode()==2
                    ?Math.min(block.dischargeLimit,storage.storedEnergy()/HORIZON):0;
            }
            if(b instanceof ControlledGenerator.ControlledGeneratorBuild gen){
                available=0;
                if(b.enabled&&gen.machine().running()&&gen.machine().requested()){
                    var block=(ControlledGenerator)b.block;
                    double fuel=gen.fuelEnergy()+(b.items==null?0:b.items.get(Items.coal)*ControlledGenerator.COAL_ENERGY);
                    double energyLimit=Math.max(0,fuel/HORIZON-ControlledGenerator.IDLE_POWER);
                    available=Math.min(actual,energyLimit);
                    if(gen.dispatchPermille()<0){
                        double response=block.ratedPower+(actual-block.ratedPower)*Math.exp(-HORIZON/block.responseSeconds);
                        available=Math.min(energyLimit,Math.min(response,actual+block.rampPerSecond*HORIZON));
                    }else available=Math.min(available,block.ratedPower*gen.dispatchPermille()/1000d);
                }
            }
            double timeScale=b.delta()/arc.util.Time.delta;
            if(!Double.isFinite(timeScale)||timeScale<0)return false;
            generation[i]=Double.isFinite(available)?Math.max(0,available)*timeScale:0;
            if(b.shouldConsumePower&&b.block.consPower!=null&&!b.block.consPower.buffered)
                demand[i]=Math.max(0,b.block.consPower.requestedPower(b)*60d)*timeScale*MARGIN;
            if(!Double.isFinite(demand[i]))return false;
            total+=generation[i]+demand[i];
        }
        List<Edge> edges=new ArrayList<>();List<Carrier> carriers=new ArrayList<>();Set<Long> seen=new HashSet<>();Seq<Building> neighbours=new Seq<>();int next=3*n;
        for(int i=0;i<n;i++){
            Building a=members.get(i);neighbours.clear();a.getPowerConnections(neighbours);
            for(Building b:neighbours){
                Integer j=ids.get(b);if(j==null||j==i||a.team!=b.team)continue;
                long key=((long)Math.min(i,j)<<32)|(Math.max(i,j)&0xffffffffL);if(!seen.add(key))continue;
                boolean laser=!EngineeringGrid.adjacentBus(a,b)&&(a.power.links.contains(b.pos())||b.power.links.contains(a.pos()));
                // Recovery proof requires continuous capability, never speculative short-time overload.
                double capacity=EngineeringGrid.active()&&laser?LineLimits.nativeRating(a,b):total;
                if(!EngineeringProtection.gate(a,b,false))continue;
                if(Double.isFinite(capacity)&&capacity<total){
                    int in=next++,out=next++;
                    edges.add(new Edge(i,in,total,1));edges.add(new Edge(j,in,total,1));edges.add(new Edge(in,out,capacity,1));
                    edges.add(new Edge(out,i,total,1));edges.add(new Edge(out,j,total,1));
                }else{edges.add(new Edge(i,j,total,1));edges.add(new Edge(j,i,total,1));}
            }
            if(a instanceof GatewayNode.GatewayNodeBuild owner)for(int k=0;k<owner.modLinks.size;k++){
                Building b=Vars.world.build(owner.modLinks.get(k));Integer j=ids.get(b);
                if(j==null||!(b instanceof GatewayNode.GatewayNodeBuild)||b.power.graph==a.power.graph
                    ||!owner.modLinkValid(b.pos(),owner.team)||k<owner.linkOpen.length&&!owner.linkOpen[k]
                    ||!BlackstartProtection.linkGateOpen(owner,b))continue;
                GatewayNode block=(GatewayNode)a.block;
                var peer=(GatewayNode.GatewayNodeBuild)b;
                boolean auto=ManagedLinePolicy.automatic(owner,peer);
                if(ManagedLinePolicy.duplicate(owner,peer)||!ManagedLinePolicy.peerOpen(owner,peer))continue;
                // Only the candidate's actual restore action releases BOTH records of an automatic line.
                // Other partial/zero quotas cannot be borrowed by this proof.
                if(b.power.graph!=retry&&(!auto||a.power.graph!=retry)&&ManagedLinePolicy.grant(owner,peer)<1)continue;
                double cap=Math.min(block.linkRating*60d,ManagedLinePolicy.limit(owner,peer));
                // A retry still needs the physical carrier to ramp up within the forecast horizon.
                cap=Math.min(cap,(k<owner.linkFlow.length?Math.abs(owner.linkFlow[k])*60d:0)+block.linkRating*60d*block.linkSlew*HORIZON);
                double efficiency=Math.max(0,1-block.effectiveLinkLoss());
                if(auto){
                    // Both directions pass through ONE capacity, with loss paid once on exit.
                    int in=next++,out=next++;
                    int input=edges.size(),center=input+2,output=input+3;
                    edges.add(new Edge(i,in,total,1));edges.add(new Edge(j,in,total,1));edges.add(new Edge(in,out,cap,1));
                    edges.add(new Edge(out,i,total,efficiency));edges.add(new Edge(out,j,total,efficiency));
                    carriers.add(new Carrier(owner,peer,input,output,center,true,efficiency));
                }else{
                    int center=edges.size();edges.add(new Edge(i,j,cap,efficiency));
                    carriers.add(new Carrier(owner,peer,center,-1,center,false,efficiency));
                }
            }
        }
        if(edges.size()>16384)return false;
        // A following inverter cannot borrow a reference across a rejected line. Use the very
        // same effective, directed edges as the power proof, including only the candidate's release.
        boolean[] referenced=new boolean[next];List<List<Integer>> adjacency=new ArrayList<>();
        for(int i=0;i<next;i++)adjacency.add(new ArrayList<>());
        for(Edge e:edges)if(e.capacity>1e-8&&e.efficiency>0)adjacency.get(e.from).add(e.to);
        ArrayDeque<Integer> queue=new ArrayDeque<>();
        for(int i=0;i<n;i++){
            Building b=members.get(i);
            boolean source=b instanceof ControlledGenerator.ControlledGeneratorBuild
                ||b instanceof ControlledStorage.ControlledStorageBuild storage&&((ControlledStorage)storage.block).forming
                ||b.block.minfo.mod==null&&(b.block instanceof mindustry.world.blocks.power.PowerGenerator
                    ||b.block instanceof mindustry.world.blocks.sandbox.PowerSource);
            if(source&&generation[i]>1e-8){referenced[i]=true;queue.add(i);}
        }
        while(!queue.isEmpty())for(int target:adjacency.get(queue.removeFirst()))if(!referenced[target]){
            referenced[target]=true;queue.add(target);
        }
        for(int i=0;i<n;i++)if(members.get(i) instanceof ControlledStorage.ControlledStorageBuild storage
            &&!((ControlledStorage)storage.block).forming&&!referenced[i])generation[i]=0;
        DirectedFlowSolver solver=new DirectedFlowSolver();solver.begin(next,edges.size()+2*n);int edge=0;
        for(int i=0;i<n;i++){
            solver.node(n+i,generation[i],0);solver.node(2*n+i,0,demand[i]);
            solver.edge(edge++,n+i,i,total,1,3);solver.edge(edge++,i,2*n+i,total,1,3);
        }
        for(Edge e:edges)solver.edge(edge++,e.from,e.to,e.capacity,e.efficiency,3);
        solver.prepareRoutes();
        var futureGeneration=new IdentityHashMap<Building,Double>();var futureDemand=new IdentityHashMap<Building,Double>();
        for(int i=0;i<n;i++){
            // Native battery energy is owned by the port projection, never also advertised as a generator.
            futureGeneration.put(members.get(i),EngineeringPortProjection.nativeBattery(members.get(i))?0:generation[i]);
            futureDemand.put(members.get(i),demand[i]);
        }
        var profile=new EngineeringPortProjection.Forecast(HORIZON,futureGeneration,futureDemand);
        for(int iteration=0;iteration<32;iteration++){
            solver.solve();
            for(int i=0;i<n;i++)if(solver.served(2*n+i)+1e-5<demand[i])return false;
            if(!EngineeringGrid.active())return true;
            var ports=new IdentityHashMap<PowerGraph,IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]>>();
            for(PowerGraph graph:active)ports.put(graph,new IdentityHashMap<>());
            for(Carrier line:carriers){
                double net=solver.flow(2*n+line.input)-(line.automatic?solver.flow(2*n+line.output):0),flow=Math.abs(net);
                var sender=net<0?line.peer:line.owner;var receiver=net<0?line.owner:line.peer;
                ports.get(sender.power.graph).computeIfAbsent(sender,k->new double[2])[0]+=flow;
                ports.get(receiver.power.graph).computeIfAbsent(receiver,k->new double[2])[1]+=flow*line.efficiency;
            }
            var fractions=new IdentityHashMap<GatewayNode.GatewayNodeBuild,double[]>();boolean localCovered=true;
            for(var entry:ports.entrySet())if(engineered.contains(entry.getKey())){
                var paid=EngineeringPortProjection.forecast(entry.getKey(),entry.getValue(),profile);
                fractions.putAll(paid.fractions());localCovered&=paid.localServed()+1e-5>=paid.localDemand();
            }
            boolean changed=false;
            for(Carrier line:carriers){
                double net=solver.flow(2*n+line.input)-(line.automatic?solver.flow(2*n+line.output):0),flow=Math.abs(net);
                var sender=fractions.get(net<0?line.peer:line.owner);var receiver=fractions.get(net<0?line.owner:line.peer);
                double ratio=Math.min(sender==null?1:sender[0],receiver==null?1:receiver[1]);
                if(flow>1e-8&&ratio<1-1e-6){solver.capacity(2*n+line.center,flow*Math.max(0,ratio));changed=true;}
            }
            if(!changed)return localCovered;
        }
        return false; // An unavailable proof does not alter the actual paid carrier commands.
    }
}
