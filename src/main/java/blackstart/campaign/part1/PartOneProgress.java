package blackstart.campaign.part1;

import arc.Events;
import blackstart.industry.IndustrialContent;
import blackstart.steam.*;
import blackstart.electric.*;
import mindustry.Vars;
import mindustry.content.*;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.world.blocks.defense.turrets.ItemTurret.ItemTurretBuild;
import mindustry.world.blocks.production.GenericCrafter;
import java.util.*;

/** Successful local commits, never stock deltas. Counts belong to this map and attempt. */
public final class PartOneProgress {
    public static final Map<String,Integer> LIMIT=Map.ofEntries(
        Map.entry("pig",40),Map.entry("slag",20),Map.entry("brick",20),Map.entry("cast",10),Map.entry("steel",40),
        Map.entry("graphite",90),Map.entry("glass",8),Map.entry("silicon",40),Map.entry("workshop",4),Map.entry("assembly",2),
        Map.entry("frame",1),Map.entry("dynamo",1),Map.entry("motors",4),Map.entry("minedCopper",8),
        Map.entry("firstDrill",Integer.MAX_VALUE),Map.entry("secondDrill",Integer.MAX_VALUE),Map.entry("kiln",1),Map.entry("furnace",1),
        Map.entry("defenseStarted",1),Map.entry("defenseWon",1),Map.entry("captured",1),Map.entry("lost",1),Map.entry("raids",3),Map.entry("finalWaves",3),Map.entry("nextWaveAt",Integer.MAX_VALUE));
    private PartOneProgress(){}
    public static int amount(String key){var m=PartOneState.readMission();return m==null?-1:m.events().getInt(key,0);}
    static boolean active(){return PartOneState.valid()&&PartOnePolicy.valid()&&Vars.state.isPlaying()&&!Vars.state.gameOver;}
    static boolean local(Building b){return active()&&b!=null&&b.team==Vars.state.rules.defaultTeam&&b.tile!=null&&Vars.world.build(b.pos())==b;}
    static void add(String key,int n){
        if(!active()||n<=0)return;var m=PartOneState.readMission();int limit=LIMIT.get(key),old=m.events().getInt(key,0);
        int next=(int)Math.min(limit,(long)old+n);if(next==old)return;
        var existing=m.events().get(key);if(existing==null)PartOneState.put(m.events(),key,next);else existing.set((long)next,null);
        PartOneState.writeMission(m);
    }
    static void set(String key,int value){
        if(!active()||value<0||value>LIMIT.get(key))return;var m=PartOneState.readMission();var old=m.events().get(key);
        if(old==null)PartOneState.put(m.events(),key,value);else old.set((long)value,null);PartOneState.writeMission(m);
    }
    public static void produced(Building b,Item item,int n){
        if(!local(b)||n<=0)return;String key=null;
        if(b.block==IndustrialContent.reductionFurnace)key=item==IndustrialContent.pigIron?"pig":item==IndustrialContent.furnaceSlag?"slag":null;
        else if(b.block==IndustrialContent.brickKiln&&item==IndustrialContent.brick)key="brick";
        else if(b.block==IndustrialContent.castingTable&&item==IndustrialContent.castings)key="cast";
        else if(b.block==IndustrialContent.steelFurnace&&item==IndustrialContent.steel)key="steel";
        else if(b.block==Blocks.graphitePress&&item==Items.graphite)key="graphite";
        else if(b.block==Blocks.kiln&&item==Items.metaglass)key="glass";
        else if(b.block==Blocks.siliconSmelter&&item==Items.silicon)key="silicon";
        if(key!=null)add(key,n);
    }
    public static void steamCommitted(BatchMachine.BatchBuild b){
        if(!local(b))return;
        if(b.block==SteamContent.workshop)add("workshop",1);
        if(b.block==SteamContent.assembly)add("assembly",1);
        PartOnePolicy.apply();
    }
    public static void motorCommitted(MotorBench.MotorBuild b){
        if(!local(b))return;
        if(PartOneState.readMission().index()!=2||amount("glass")>=8)add("motors",1);
    }
    public static void mined(StarterDrill.StarterDrillBuild b,Item item){
        if(local(b)&&item==Items.copper&&b.pos()==amount("firstDrill")-1)add("minedCopper",1);
    }
    private static boolean exists(int value,mindustry.world.Block block){
        Building b=value>0?Vars.world.build(value-1):null;return b!=null&&b.block==block&&b.team==Vars.state.rules.defaultTeam;
    }
    public static int survivingDrills(){return (exists(amount("firstDrill"),ElectricContent.drill)?1:0)+(exists(amount("secondDrill"),ElectricContent.drill)?1:0);}
    public static boolean armed(){
        for(Building b:mindustry.gen.Groups.build)if(b.team==Vars.state.rules.defaultTeam&&b instanceof ItemTurretBuild t&&t.hasAmmo())return true;
        return false;
    }
    public record Goal(String key,int current,int target){public boolean complete(){return current>=target;}}
    private static Goal counter(String key,int target){return new Goal(key,amount(key),target);}
    private static Goal research(int node){return new Goal("research-"+node,PartOneResearch.known(node)?1:0,1);}
    /** Read-only industrial facts, valid while paused. Stock, production and surviving buildings stay distinct. */
    public static List<Goal> goals(){
        if(!PartOneState.valid()||!PartOnePolicy.valid())return List.of();
        var m=PartOneState.readMission();var core=Vars.state.rules.defaultTeam.core();
        return switch(m.index()){
            case 0->List.of(research(0),counter("pig",40),counter("slag",20),research(1),counter("brick",20),research(2),counter("cast",10),research(4),counter("steel",40),research(3),
                new Goal("depot",Vars.state.rules.defaultTeam.data().getBuildings(IndustrialContent.industrialDepot).isEmpty()?0:1,1),research(5),
                new Goal("supplies",core!=null&&core.items.has(PartOneTravel.required(1).toArray())?1:0,1));
            case 1->List.of(counter("workshop",4),counter("assembly",2),counter("frame",1),counter("dynamo",1),counter("motors",1),
                new Goal("power",FirstSteamPower.status().state().equals("completed")?1:0,1));
            default->List.of(counter("graphite",30),counter("kiln",1),counter("glass",8),counter("motors",2),
                new Goal("first-drill",exists(amount("firstDrill"),ElectricContent.drill)?1:0,1),counter("minedCopper",8),counter("graphite",90),counter("silicon",40),counter("furnace",1),counter("motors",4),
                new Goal("second-drill",exists(amount("secondDrill"),ElectricContent.drill)?1:0,1));
        };
    }
    public static boolean industrialReady(){var goals=goals();return !goals.isEmpty()&&goals.stream().allMatch(Goal::complete);}
    public static boolean industrialComplete(){return active()&&industrialReady();}
    public static void install(){
        Events.on(EventType.BlockBuildEndEvent.class,e->{
            if(e.breaking||!active()||e.team!=Vars.state.rules.defaultTeam||e.tile.build==null)return;
            var b=e.tile.block();
            if(b==SteamContent.generatorFrame&&amount("assembly")>=2)add("frame",1);
            if(b==ElectricContent.dynamo&&amount("frame")==1)add("dynamo",1);
            if(b==Blocks.kiln&&amount("graphite")>=30)add("kiln",1);
            if(b==IndustrialContent.reductionFurnace&&amount("graphite")>=90&&amount("silicon")>=40)add("furnace",1);
            if(b==ElectricContent.drill){
                int pos=e.tile.pos()+1;
                if(!exists(amount("firstDrill"),ElectricContent.drill)&&pos!=amount("secondDrill")&&amount("motors")>=2)set("firstDrill",pos);
                else if(pos!=amount("firstDrill")&&!exists(amount("secondDrill"),ElectricContent.drill)&&amount("motors")>=4&&amount("minedCopper")>=8)set("secondDrill",pos);
            }
            PartOnePolicy.apply();
        });
        Events.on(EventType.ContentInitEvent.class,e->{
            for(var block:List.of(Blocks.graphitePress,Blocks.kiln,Blocks.siliconSmelter)){
                GenericCrafter crafter=(GenericCrafter)block;
                if(crafter.buildType.get().getClass()!=GenericCrafter.GenericCrafterBuild.class)throw new IllegalStateException("unexpected vanilla crafter type: "+block.name);
                crafter.buildType=()->crafter.new GenericCrafterBuild(){
                    boolean committing;
                    @Override public void craft(){committing=true;try{super.craft();}finally{committing=false;}}
                    @Override public void offload(Item item){super.offload(item);if(committing)PartOneProgress.produced(this,item,1);}
                };
            }
        });
    }
}
