package blackstart;

import arc.Events;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Planets;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.world.blocks.power.PowerGraph;
import java.util.*;

/** World-owned engineering graph attachment; native IDs, inventories and charge remain intact. */
public final class EngineeringGrid {
    private static boolean installed;
    private static final IdentityHashMap<Building,Frame> frames=new IdentityHashMap<>();
    private static boolean frameOpen;
    private static long frameUpdateId=-1;
    private static final class Frame {
        double tick,seconds,generation=Double.NaN,demand=Double.NaN;
        final double[] used=new double[4];
        Frame(double tick){this.tick=tick;seconds=Double.isFinite(arc.util.Time.delta)?Math.max(0,arc.util.Time.delta)/60d:0;}
    }
    private static Frame frame(Building b){
        double tick=arc.util.Time.time+(Vars.state==null?0:Vars.state.tick);Frame state=frames.get(b);
        if(state==null||!frameOpen&&state.tick!=tick){state=new Frame(tick);frames.put(b,state);}return state;
    }
    /** Logic advances tick/Time after beforeGameUpdate. Projection and payment still share one budget. */
    static void beginFrame(){frames.clear();frameOpen=true;frameUpdateId=Vars.state==null?-1:Vars.state.updateId+1;}
    static void endFrame(){
        double tick=arc.util.Time.time+(Vars.state==null?0:Vars.state.tick);
        for(Frame f:frames.values())f.tick=tick;
        frameOpen=false;
    }
    static double[] frameBudget(Building b){return frame(b).used;}
    static double frameSeconds(Building b){return frame(b).seconds;}
    static double generationRemaining(Building b,double computed){Frame f=frame(b);if(Double.isNaN(f.generation))f.generation=computed;return Math.max(0,f.generation-f.used[2]);}
    static double demandRemaining(Building b,double computed){Frame f=frame(b);if(Double.isNaN(f.demand))f.demand=computed;return Math.max(0,f.demand-f.used[3]);}
    static double originalDemand(Building b){return frame(b).demand;}
    private EngineeringGrid(){}
    public static boolean deferLoadUpdate(){
        // afterReadAll runs after the native WorldLoad event too: topology repair is not a paid frame.
        return IndustrialDifficultyPolicy.engineeringPreset();
    }
    public static boolean active(){
        if(Vars.state==null||Vars.state.rules==null||!BlackstartFusionPolicy.active())return false;
        var rules=Vars.state.rules;
        if(rules.sector!=null){
            if(!PlanetIndustrialPolicy.supportedPlanet(rules.sector.planet))return false;
            if(rules.sector.planet!=Planets.serpulo&&!PlanetIndustrialPolicy.enforced())return false;
        }else if(rules.planet==Planets.erekir)return false;
        return IndustrialDifficultyPolicy.engineeringPreset();
    }
    /** Exact known implementation only; subclasses do not gain witness authority. */
    public static boolean isEngineeringGraph(PowerGraph graph){return graph!=null&&graph.getClass()==EngineeringPowerGraph.class;}
    public static boolean isEngineeringUpdate(StackWalker.StackFrame frame){return frame.getDeclaringClass()==EngineeringPowerGraph.class&&frame.getMethodName().equals("update");}
    public static boolean finiteSettlement(PowerGraph graph){return isEngineeringGraph(graph)&&active()&&supported(graph);}
    /** Actual energy allocated to this load in the currently open native update; NaN means unavailable. */
    public static double settledLoadEnergy(Building load){
        if(!frameOpen||Vars.state==null||Vars.state.updateId!=frameUpdateId||load==null||load.power==null||!finiteSettlement(load.power.graph))return Double.NaN;
        Frame state=frames.get(load);return state==null||!Double.isFinite(state.demand)?Double.NaN:state.used[3];
    }
    static boolean supported(PowerGraph graph){
        boolean nativePower=false;
        for(Building b:graph.all){
            if(b.block==Blocks.beamNode||b.block==Blocks.beamTower||b.block==Blocks.beamLink
                ||b.block==Blocks.turbineCondenser||b.block==Blocks.chemicalCombustionChamber
                ||b.block==Blocks.pyrolysisGenerator||b.block==Blocks.fluxReactor||b.block==Blocks.neoplasiaReactor)return false;
            if(b.block.minfo.mod==null)nativePower=true;
        }
        return nativePower;
    }
    public static void install(){
        EngineeringDiode.install();
        NativeNodeRetrofit.install();
        EngineeringStartupPower.install();
        EngineeringProtection.install();
        EngineeringNativeBattery.install();
        if(installed)return;installed=true;
        Events.on(EventType.ResetEvent.class,e->{frames.clear();frameOpen=false;frameUpdateId=-1;});
        Events.on(EventType.WorldLoadBeginEvent.class,e->{frames.clear();frameOpen=false;frameUpdateId=-1;});
        Events.run(EventType.Trigger.beforeGameUpdate,EngineeringGrid::prepare);
    }
    public static void prepare(){
        // Clients attach a read-only updater too; leaving vanilla here predicts unlimited battery discharge.
        if(!active()||!Vars.state.isPlaying()||Vars.state.isEditor())return;
        frames.keySet().removeIf(b->b.dead||Vars.world.build(b.pos())!=b);
        Set<PowerGraph> graphs=Collections.newSetFromMap(new IdentityHashMap<>());
        for(Building b:Groups.build)if(b.power!=null&&b.power.graph!=null)graphs.add(b.power.graph);
        for(Building b:NativeGridRegistry.nodes())graphs.add(b.power.graph);
        for(PowerGraph old:graphs)if(!(old instanceof EngineeringPowerGraph)&&supported(old)){
            var members=old.all.copy();EngineeringPowerGraph next=new EngineeringPowerGraph(old);
            for(Building b:members)if(b.power.graph==old)next.add(b);
            next.checkAdd();
        }
    }
    static double rating(Building b){
        // 2026-10-17 用户确认：普通/大型/巨浪三档统一抬高，1:3.33:13.33，避免普通高于大型的倒挂。
        return b.block==Blocks.powerNode?4500:b.block==Blocks.powerNodeLarge?15000:b.block==Blocks.surgeTower?60000:Double.POSITIVE_INFINITY;
    }
    static boolean adjacentBus(Building a,Building b){return a.block.connectedPower&&b.block.connectedPower&&(a.proximity.contains(b)||b.proximity.contains(a));}
}
