package blackstart.industry.e1;

import arc.Core;
import arc.Events;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import blackstart.electric.ElectricContent;
import blackstart.industry.IndustrialContent;
import blackstart.process.ProcessContent;
import blackstart.steam.SteamContent;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.game.EventType;
import mindustry.game.Rules;
import mindustry.game.Team;
import mindustry.gen.Call;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.io.JsonIO;
import mindustry.world.Block;
import static blackstart.industry.e1.E1RecipeRegistry.ItemAmount;

/** One world/team authority stored inside the native msav Rules record. No global settings or files. */
public final class E1WorldState {
    private E1WorldState(){}
    public static final String STATE_KEY="blackstart-e1-state",WORLD_KEY="blackstart-e1-world-id";
    private static final String REQUEST="blackstart-e1-research-v1";
    private static final int MAX_RECORD=4096,MAX_SEQUENCE=1_000_000;
    private static boolean installed;
    private static Object registeredServer;
    private static Rules cachedRules;
    private static Object cachedSector;
    private static String cachedRaw,cachedWorld,cachedStart;
    private static State cachedState;
    private static E1Context.Snapshot cachedSnapshot;
    private static final Set<String> fields=Set.of("schema","revision","world","preset","sequence","teams");
    private static final class State {
        final String world,profile;final int sequence,revision;final long[] masks;
        State(String world,int sequence,long[] masks,int revision,String profile){this.world=world;this.profile=profile;this.sequence=sequence;this.masks=masks.clone();this.revision=revision;}
        State with(int team,long bit){long[] copy=masks.clone();copy[team]|=bit;return new State(world,sequence+1,copy,10,profile);}
        String json(){
            StringBuilder out=new StringBuilder("{\"schema\":1,\"revision\":").append(revision).append(",\"world\":\"").append(world).append("\",\"preset\":\"").append(profile).append("\",\"sequence\":").append(sequence).append(",\"teams\":{");
            boolean comma=false;for(int i=0;i<masks.length;i++)if(masks[i]!=0){if(comma)out.append(',');out.append('"').append(i).append("\":").append(masks[i]);comma=true;}
            return out.append("}}").toString();
        }
    }
    public record ResearchCheck(boolean ready,boolean known,String reason,List<ItemAmount> cost){public ResearchCheck{cost=List.copyOf(cost);}}
    public record ResearchResult(boolean accepted,String reason){}
    public static String text(String suffix,Object... args){return args.length==0?Core.bundle.get("e1."+suffix):Core.bundle.format("e1."+suffix,args);}
    private static Rules rules(){return Vars.state==null?null:Vars.state.rules;}
    private static boolean client(){return Vars.net!=null&&Vars.net.client();}
    private static void clearCache(){cachedRules=null;cachedSector=null;cachedRaw=null;cachedWorld=null;cachedStart=null;cachedState=null;cachedSnapshot=null;}
    private static boolean validUuid(String s){return s!=null&&s.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");}
    private static int integer(JsonValue value,int min,int max){
        if(value==null||!value.isNumber())throw new IllegalArgumentException("integer");
        double d=value.asDouble();if(!Double.isFinite(d)||d!=Math.rint(d)||d<min||d>max)throw new IllegalArgumentException("range");return (int)d;
    }
    private static long teamMask(JsonValue value,int revision){
        int bits = switch(revision){
            case 1 -> 2; case 2 -> 7; case 3 -> 16; case 4 -> 21;
            case 5 -> 26; case 6 -> 29; case 7 -> 31; case 8 -> 34; case 9, 10 -> 36;
            default -> throw new IllegalArgumentException("unknown research revision");
        };
        if(!value.isNumber()) throw new IllegalArgumentException("team mask");
        double n=value.asDouble();
        if(!Double.isFinite(n)||n!=Math.rint(n)||n<1||n>=(1L<<bits)) throw new IllegalArgumentException("team mask range");
        return (long)n;
    }
    private static State decode(String raw,String marker){
        if(raw==null||raw.length()>MAX_RECORD||!validUuid(marker))throw new IllegalArgumentException("record");
        JsonValue root=new JsonReader().parse(raw);
        if(!root.isObject())throw new IllegalArgumentException("object");
        Set<String> found=new HashSet<>();for(JsonValue v=root.child;v!=null;v=v.next)if(!fields.contains(v.name)||!found.add(v.name))throw new IllegalArgumentException("fields");
        if(!found.equals(fields)||integer(root.get("schema"),1,1)!=1)throw new IllegalArgumentException("schema");
        int revision=integer(root.get("revision"),1,10);
        if(!root.get("world").isString()||!marker.equals(root.getString("world"))||!root.get("preset").isString())throw new IllegalArgumentException("identity");
        String profile=root.getString("preset");
        if(!E1Profiles.supported(profile)||(revision<10 && !profile.equals("standard"))) throw new IllegalArgumentException("preset");
        JsonValue teams=root.get("teams");if(!teams.isObject() || (E1Profiles.bounded(profile) && teams.size!=0))throw new IllegalArgumentException("teams");
        long[] masks=new long[256];Set<Integer> ids=new HashSet<>();
        for(JsonValue v=teams.child;v!=null;v=v.next){
            if(v.name==null||!v.name.matches("0|[1-9][0-9]{0,2}"))throw new IllegalArgumentException("team-id");
            int id=Integer.parseInt(v.name);if(id>255||!ids.add(id))throw new IllegalArgumentException("team-id");masks[id]=teamMask(v,revision);
            long mask=masks[id];
            if(revision>=3 && !E1Materials.validMask(mask))throw new IllegalArgumentException("materials-prerequisite");
            if((mask&12)!=0&&(mask&3)!=3||(mask&16)!=0&&(mask&8)==0||(mask&96)!=0&&(mask&12)!=12)throw new IllegalArgumentException("research-prerequisite");
        }
        return new State(marker,integer(root.get("sequence"),0,MAX_SEQUENCE),masks,revision,profile);
    }
    static E1Context.Snapshot snapshot(){
        Rules r=rules();String raw=r==null?null:r.tags.get(STATE_KEY),marker=r==null?null:r.tags.get(WORLD_KEY),start=r==null?null:r.tags.get(E1Context.START_KEY);
        Object sector=r==null?null:r.sector;
        if(cachedSnapshot!=null&&cachedRules==r&&cachedSector==sector&&java.util.Objects.equals(raw,cachedRaw)&&java.util.Objects.equals(marker,cachedWorld)&&java.util.Objects.equals(start,cachedStart))return cachedSnapshot;
        cachedRules=r;cachedSector=sector;cachedRaw=raw;cachedWorld=marker;cachedStart=start;cachedState=null;
        if(raw==null&&marker==null&&start==null)return cachedSnapshot=new E1Context.Snapshot(false,true,"","",0,"inactive");
        try{
            if(r==null||r.sector!=null||start!=null)throw new IllegalArgumentException("not-initialized");
            cachedState=decode(raw,marker);
            return cachedSnapshot=new E1Context.Snapshot(true,true,marker,cachedState.profile,cachedState.revision,"valid");
        }catch(RuntimeException invalid){return cachedSnapshot=new E1Context.Snapshot(true,false,marker==null?"":marker,"",0,"invalid");}
    }
    private static boolean fits(Rules target,String world,String raw){
        try{
            Rules copy=target.copy();copy.tags.put(STATE_KEY,raw);copy.tags.put(WORLD_KEY,world);copy.tags.remove(E1Context.START_KEY);
            try(DataOutputStream out=new DataOutputStream(new ByteArrayOutputStream())){out.writeUTF(JsonIO.write(copy));}
            return raw.length()<=MAX_RECORD;
        }catch(Exception tooLargeOrInvalid){return false;}
    }
    private static void onRules(EventType.RulesLoadEvent event){
        clearCache();Rules r=event.rules;
        if(client()||event.fromSave||r==null||r!=rules()||r.sector!=null)return;
        String profile=r.tags.get(E1Context.START_KEY);
        if(!E1Profiles.supported(profile)||r.tags.containsKey(STATE_KEY)||r.tags.containsKey(WORLD_KEY))return;
        State first=new State(UUID.randomUUID().toString(),0,new long[256],10,profile);String raw=first.json();
        Rules checked=r.copy();
        E1Profiles.restrict(checked,profile);
        if(!fits(checked,first.world,raw))return;
        r.bannedBlocks=checked.bannedBlocks;
        r.tags.put(STATE_KEY,raw);r.tags.put(WORLD_KEY,first.world);r.tags.remove(E1Context.START_KEY);clearCache();
    }
    public static void install(){
        if(installed)return;installed=true;
        Events.on(EventType.ResetEvent.class,e->clearCache());
        Events.on(EventType.RulesLoadEvent.class,E1WorldState::onRules);
        Events.on(EventType.ClientLoadEvent.class,e->registerNetwork());
        Events.on(EventType.ServerLoadEvent.class,e->registerNetwork());
        registerNetwork();
    }
    private static void registerNetwork(){
        if(Vars.netServer==null||registeredServer==Vars.netServer)return;registeredServer=Vars.netServer;
        Vars.netServer.addPacketHandler(REQUEST,(player,payload)->{
            if(payload==null||payload.length()>180)return;
            String[] bits=payload.split("\\|",-1);
            if(bits.length!=5||!bits[0].equals("1")||!validUuid(bits[1])||!validUuid(bits[4]))return;
            int expectedTeam;try{expectedTeam=Integer.parseInt(bits[2]);}catch(NumberFormatException bad){return;}
            if(expectedTeam<0||expectedTeam>255||keyBit(bits[3])==0)return;
            Core.app.post(()->{
                if(player==null||player.con==null||player.con.kicked||player.team().id!=expectedTeam)return;
                var now=E1Context.current();if(!now.valid()||!now.worldId().equals(bits[1]))return;
                requestResearch(player.team(),bits[3]);
                if(Vars.net!=null&&Vars.net.server())Call.setRules(player.con,Vars.state.rules);
            });
        });
    }
    public static void requestFromPlayer(String key){
        Player player=Vars.player;if(player==null)return;
        if(client()){
            var s=E1Context.current();if(s.enabled()&&s.valid()&&keyBit(key)!=0)Call.serverPacketReliable(REQUEST,"1|"+s.worldId()+"|"+player.team().id+"|"+key+"|"+UUID.randomUUID());
        }else requestResearch(player.team(),key);
    }
    static long keyBit(String key){if(key==null)return 0;var node=E1Materials.node(key);if(node!=null)return node.bit();return switch(key){case "wireworks"->1;case "ceramic_kiln"->2;case "roller"->4;case "gearworks"->8;case "remelter"->16;case "pump"->32;case "drill"->64;default->0;};}
    private static boolean teamValid(Team team){return team!=null&&team.id>=0&&team.id<256;}
    public static boolean known(Team team,String key){
        var s=E1Context.current();if(!s.enabled()||!s.valid()||!teamValid(team))return false;
        long bit=keyBit(key);return bit!=0?(cachedState.masks[team.id]&bit)!=0:("winder_existing".equals(key)||"motor_existing".equals(key))&&(cachedState.masks[team.id]&3)==3;
    }
    public static boolean canUse(String key,Team team){
        if(!teamValid(team))return false;
        var context=E1Context.industrial();
        if(!context.valid())return false;
        if(E1Context.outsideCampaign()){
            return context.enabled() && E1Profiles.scaled(context.preset())
                && (keyBit(key)!=0 || "winder_existing".equals(key) || "motor_existing".equals(key));
        }
        return known(team,key);
    }
    static String unavailableState(){
        return E1Profiles.bounded(E1Context.current().preset()) ? "profile" : "research";
    }
    public static boolean canPlace(Block block,Team team){
        if(Vars.state!=null&&Vars.state.isEditor())return true;
        var state=E1Context.current();if(!state.enabled())return true;if(!state.valid())return false;
        if(block==ProcessContent.winder)return canUse("winder_existing",team);
        if(block==ElectricContent.bench)return canUse("motor_existing",team);
        return true;
    }
    private static List<ItemAmount> cost(String key){
        var node=E1Materials.node(key);if(node!=null)return node.researchCost();
        if("wireworks".equals(key))return List.of(new ItemAmount(IndustrialContent.brick,80),new ItemAmount(IndustrialContent.castings,60),new ItemAmount(SteamContent.mechanicalParts,24),new ItemAmount(Items.copper,40));
        if("ceramic_kiln".equals(key))return List.of(new ItemAmount(IndustrialContent.brick,100),new ItemAmount(IndustrialContent.castings,40),new ItemAmount(Items.copper,20));
        if("roller".equals(key))return List.of(new ItemAmount(IndustrialContent.steel,100),new ItemAmount(SteamContent.mechanicalParts,40),new ItemAmount(ElectricContent.motor,4),new ItemAmount(Items.copper,60));
        if("gearworks".equals(key))return List.of(new ItemAmount(IndustrialContent.steel,90),new ItemAmount(SteamContent.mechanicalParts,40),new ItemAmount(ElectricContent.motor,4),new ItemAmount(Items.copper,50));
        if("remelter".equals(key))return List.of(new ItemAmount(IndustrialContent.brick,120),new ItemAmount(IndustrialContent.castings,60),new ItemAmount(IndustrialContent.steel,60),new ItemAmount(SteamContent.mechanicalParts,24));
        if("pump".equals(key))return List.of(new ItemAmount(E1Content.plate,60),new ItemAmount(E1Content.gear,16),new ItemAmount(ElectricContent.motor,4),new ItemAmount(SteamContent.mechanicalParts,40));
        if("drill".equals(key))return List.of(new ItemAmount(E1Content.plate,100),new ItemAmount(E1Content.gear,32),new ItemAmount(ElectricContent.motor,8),new ItemAmount(SteamContent.mechanicalParts,60));
        return List.of();
    }
    public static List<String> researchParents(String key){var node=E1Materials.node(key);if(node!=null)return node.parents();return switch(key){case "roller","gearworks"->List.of("motor_existing");case "remelter"->List.of("gearworks");case "pump","drill"->List.of("roller","gearworks");default->List.of();};}
    private static boolean prerequisite(Team team,String key){
        var parents=researchParents(key);
        if (!parents.isEmpty()) {
            for (String parent : parents) {
                if (parent.equals("legacy-brick-kiln")) {
                    if (!builtBy(team,IndustrialContent.brickKiln)) return false;
                } else if (!known(team,parent)) return false;
            }
            return true;
        }
        Block needed="wireworks".equals(key)?SteamContent.workshop:IndustrialContent.brickKiln;
        return builtBy(team, needed);
    }
    private static boolean builtBy(Team team, Block needed){
        for(var b:Groups.build)if(b.block==needed&&b.team==team&&!b.dead&&b.tile!=null&&b.tile.build==b)return true;
        return false;
    }
    public static ResearchCheck checkResearch(Team team,String key){
        var state=E1Context.current();
        if(E1Context.outsideCampaign() && state.valid() && (!state.enabled() || E1Profiles.scaled(state.preset())))
            return new ResearchCheck(false,false,"free",List.of());
        List<ItemAmount> cost=cost(key);
        if(!state.enabled())return new ResearchCheck(false,false,"inactive",cost);
        if(!state.valid())return new ResearchCheck(false,false,"invalid",cost);
        if(!E1Profiles.scaled(state.preset()))return new ResearchCheck(false,false,"profile",cost);
        if(!teamValid(team)||Vars.state==null||!Vars.state.isGame()||Vars.state.gameOver)return new ResearchCheck(false,false,"no-world",cost);
        if(keyBit(key)==0)return new ResearchCheck(false,known(team,key),known(team,key)?"known":"prerequisite",cost);
        if(known(team,key))return new ResearchCheck(false,true,"known",cost);
        if(!prerequisite(team,key))return new ResearchCheck(false,false,"prerequisite",cost);
        var core=team.core();if(core==null||core.items==null||core.tile==null||core.tile.build!=core)return new ResearchCheck(false,false,"no-core",cost);
        if(!core.items.has(E1RecipeRegistry.items(cost)))return new ResearchCheck(false,false,"items",cost);
        return new ResearchCheck(true,false,"ready",cost);
    }
    public static ResearchResult requestResearch(Team team,String key){
        if(client())return new ResearchResult(false,"client");
        var check=checkResearch(team,key);if(!check.ready())return new ResearchResult(false,check.reason());
        Rules owner=rules();String previous=owner.tags.get(STATE_KEY);State state=cachedState;
        if(state==null||state.sequence>=MAX_SEQUENCE)return new ResearchResult(false,"invalid");
        var core=team.core();var stacks=E1RecipeRegistry.items(check.cost());
        State next=state.with(team.id,keyBit(key));String raw=next.json();
        if(!fits(owner,next.world,raw))return new ResearchResult(false,"record-full");
        // All decisions and debit happen on the simulation thread; there is no asynchronous gap here.
        if(owner!=rules()||!previous.equals(owner.tags.get(STATE_KEY))||core!=team.core()||core.tile==null||core.tile.build!=core||!core.items.has(stacks))return new ResearchResult(false,"changed");
        core.items.remove(stacks);owner.tags.put(STATE_KEY,raw);clearCache();
        if(Vars.net!=null&&Vars.net.server())Call.setRules(owner);
        return new ResearchResult(true,"known");
    }
}
