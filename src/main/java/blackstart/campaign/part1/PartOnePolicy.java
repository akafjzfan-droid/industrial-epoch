package blackstart.campaign.part1;

import arc.util.serialization.*;
import blackstart.industry.IndustrialContent;
import blackstart.steam.SteamContent;
import blackstart.electric.ElectricContent;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.world.Block;
import java.util.*;

/** Native bans enforce the same catalog as research. Authored map prohibitions always win. */
public final class PartOnePolicy {
    public static final String DATA="blackstart.part1.access";
    private static final Map<Block,Boolean> prior=new IdentityHashMap<>();
    private static final Set<String> F=Set.of("schema","campaign","attempt","owned");
    private PartOnePolicy(){}
    public static Block[][] researchBlocks(){return new Block[][]{
        {IndustrialContent.reductionFurnace},{IndustrialContent.brickKiln},{IndustrialContent.castingTable},
        {IndustrialContent.industrialDepot},{IndustrialContent.steelFurnace},
        {IndustrialContent.waterCooledGatling,IndustrialContent.fieldGun,IndustrialContent.mortar,IndustrialContent.aaMachineGun}};}
    public static Block[] startingBlocks(){return new Block[]{Blocks.coreShard,Blocks.mechanicalDrill,Blocks.pneumaticDrill,Blocks.mechanicalPump,
            Blocks.conveyor,Blocks.junction,Blocks.router,Blocks.distributor,Blocks.sorter,Blocks.invertedSorter,
            Blocks.overflowGate,Blocks.underflowGate,Blocks.itemBridge,Blocks.conduit,Blocks.liquidJunction,
            Blocks.liquidRouter,Blocks.bridgeConduit,Blocks.liquidContainer,Blocks.liquidTank,Blocks.graphitePress,
            Blocks.duo,Blocks.scatter,Blocks.copperWall,Blocks.copperWallLarge};}
    public static Block[] powerBlocks(){return new Block[]{Blocks.powerNode,Blocks.powerNodeLarge,Blocks.combustionGenerator,Blocks.battery,Blocks.kiln,Blocks.siliconSmelter,Blocks.incinerator};}
    static Set<Block> catalog(){
        Set<Block> out=new HashSet<>(List.of(startingBlocks()));
        for(var bs:researchBlocks())Collections.addAll(out,bs);
        for(var b:SteamContent.blocks())out.add(b);
        for(var b:ElectricContent.blocks())out.add(b);
        if(blackstart.process.ProcessContent.winder!=null)out.add(blackstart.process.ProcessContent.winder);
        out.addAll(List.of(powerBlocks()));
        return out;
    }
    public static boolean permitted(Block b){return PartOneState.valid()&&valid()&&allowed().contains(b)&&!Vars.state.rules.bannedBlocks.contains(b);}
    public static void registerPlanet(){
        // 160.7 checks shownPlanets independently of unlocks and rules.
        for(Block b:catalog())b.shownPlanets.add(PartOneCampaign.planet);
        for(var item:Vars.content.items())if(item.isOnPlanet(mindustry.content.Planets.serpulo)||item.minfo.mod!=null)item.shownPlanets.add(PartOneCampaign.planet);
    }
    /** The renderer and native admission consume this exact gate; this does not mint knowledge. */
    public record Access(boolean allowed,String reason,int research){}
    public static int researchIndex(Block block){
        var groups=researchBlocks();for(int i=0;i<groups.length;i++)for(var b:groups[i])if(b==block)return i;return -1;
    }
    private static Access gate(Block b,PartOneState.Campaign c,PartOneState.Mission m){
        int research=researchIndex(b);
        if(research>=0&&(c.research()&(1<<research))==0)return new Access(false,"research",research);
        if((c.completed()&1)==0)for(var steam:SteamContent.blocks())if(b==steam)return new Access(false,"first-mission",-1);
        boolean electric=c.firstPower()||m.events().getLong("frame",0)>0&&m.events().getLong("workshop",0)>=3&&m.events().getLong("assembly",0)>=2;
        if(!electric)for(var block:ElectricContent.blocks())if(b==block)return new Access(false,"electric-objectives",-1);
        if(b==blackstart.process.ProcessContent.winder){
            if(!blackstart.process.ProcessRecipes.windingAvailable())return new Access(false,"process-mode",-1);
            if(!electric)return new Access(false,"electric-objectives",-1);
        }
        if((b==Blocks.powerNode||b==Blocks.powerNodeLarge)&&(c.completed()&1)==0)return new Access(false,"first-mission",-1);
        if((b==Blocks.combustionGenerator||b==Blocks.battery||b==Blocks.kiln||b==Blocks.siliconSmelter||b==Blocks.incinerator)&&!c.firstPower())return new Access(false,"first-power",-1);
        return new Access(true,"available",research);
    }
    public static Access access(Block b){
        if(Vars.state==null||!Vars.state.isGame()||!PartOneState.mode())return new Access(false,"base",researchIndex(b));
        if(!PartOneState.valid()||!valid())return new Access(false,"record",researchIndex(b));
        if(!catalog().contains(b))return new Access(false,"outside",-1);
        var mission=PartOneState.readMission();
        for(var ban:mission.baseBans())if(b.name.equals(ban.asString()))return new Access(false,"map-ban",researchIndex(b));
        Access gate=gate(b,PartOneState.readCampaign(),mission);
        if(!gate.allowed())return gate;
        return Vars.state.rules.bannedBlocks.contains(b)?new Access(false,"map-ban",gate.research()):gate;
    }
    private static Set<Block> allowed(){
        Set<Block> out=catalog();var c=PartOneState.readCampaign();var m=PartOneState.readMission();
        out.removeIf(b->!gate(b,c,m).allowed());return out;
    }
    static Set<String> readOwned(){
        try{
            JsonValue v=PartOneState.parse(Vars.state.rules.tags.get(DATA),F);var m=PartOneState.readMission();
            if(m==null||!PartOneState.string(v,"campaign").equals(m.campaign())||PartOneState.number(v,"attempt",1,Long.MAX_VALUE-1)!=m.attempt())return null;
            JsonValue a=v.get("owned");if(a==null||!a.isArray())return null;Set<String> out=new HashSet<>();
            for(JsonValue x:a)if(!x.isString()||Vars.content.block(x.asString())==null||!out.add(x.asString()))return null;
            for(JsonValue x:m.baseBans())if(out.contains(x.asString()))return null;
            return out;
        }catch(Exception e){return null;}
    }
    private static void write(Set<String> owned){
        var m=PartOneState.readMission();JsonValue v=PartOneState.object();PartOneState.put(v,"schema",1);PartOneState.put(v,"campaign",m.campaign());PartOneState.put(v,"attempt",m.attempt());
        JsonValue a=PartOneState.array();for(String name:new TreeSet<>(owned))a.addChild(new JsonValue(name));v.addChild("owned",a);Vars.state.rules.tags.put(DATA,PartOneState.json(v));
    }
    static void initialize(){if(PartOneState.valid()&&!Vars.state.rules.tags.containsKey(DATA)){write(new HashSet<>());apply();}}
    public static boolean valid(){return !PartOneState.mode()||readOwned()!=null;}
    public static void apply(){
        if(!PartOneState.mode()){restore();return;}
        boolean changed=false;
        Set<String> owned=readOwned();boolean valid=PartOneState.valid()&&owned!=null;
        Set<Block> allow=valid?allowed():Set.of();Set<String> base=new HashSet<>();
        if(valid)for(JsonValue x:PartOneState.readMission().baseBans())base.add(x.asString());
        for(Block b:Vars.content.blocks()){
            if(!b.placeablePlayer)continue;
            if(!prior.containsKey(b))prior.put(b,b.alwaysUnlocked);
            boolean available=valid&&allow.contains(b);if(b.alwaysUnlocked!=available)changed=true;b.alwaysUnlocked=available;
            if(valid&&allow.contains(b)&&!base.contains(b.name)){
                if(owned.remove(b.name)&&Vars.state.rules.bannedBlocks.remove(b))changed=true;
            }else if(!Vars.state.rules.bannedBlocks.contains(b)){
                Vars.state.rules.bannedBlocks.add(b);changed=true;if(valid&&!base.contains(b.name))owned.add(b.name);
            }
        }
        if(valid)write(owned);
        if(changed)PartOneUi.refreshBuildMenu();
    }
    public static void restore(){for(var e:prior.entrySet())e.getKey().alwaysUnlocked=e.getValue();prior.clear();}
}
