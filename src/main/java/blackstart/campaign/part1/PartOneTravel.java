package blackstart.campaign.part1;

import arc.files.Fi;
import arc.struct.*;
import arc.util.serialization.*;
import blackstart.industry.IndustrialContent;
import blackstart.steam.SteamContent;
import mindustry.Vars;
import mindustry.content.*;
import mindustry.core.GameState;
import mindustry.game.*;
import mindustry.io.SaveIO;
import mindustry.type.*;
import mindustry.world.blocks.storage.CoreBlock;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** A persisted source debit and receipt precede native loadout placement. Replays never pay or grant twice. */
public final class PartOneTravel {
    public static final String DEPARTURE="blackstart.part1.departure",ARRIVAL="blackstart.part1.arrival";
    private static final Set<String> F=Set.of("schema","id","campaign","from","to","sourceAttempt","carry","before","phase");
    private static final Set<String> F2=Set.of("schema","id","campaign","from","to","sourceAttempt","carry","before","phase","supplyVersion");
    private static String issue="";
    private static Object settledRules;
    private static Object checkedRules,blockedRules;
    private static final Map<String,Integer> baseCache=new HashMap<>();
    public record Ticket(String id,String campaign,int from,int to,long sourceAttempt,ItemSeq carry,ItemSeq before,String phase,int supplyVersion){}
    private PartOneTravel(){}
    public static String issue(){return issue;}
    private static Path file(){return Vars.dataDirectory.child("blackstart-early-campaign/travel/current.json").file().toPath();}
    public static ItemStack[] minimum(int destination){return switch(destination){
        case 1->ItemStack.with(Items.copper,360,Items.lead,200,Items.graphite,40,Items.silicon,40,Items.metaglass,100,Items.coal,80,IndustrialContent.steel,80,IndustrialContent.castings,48,IndustrialContent.brick,60);
        case 2->ItemStack.with(Items.copper,500,Items.lead,300,Items.metaglass,20,Items.coal,160,IndustrialContent.steel,36,IndustrialContent.castings,20,IndustrialContent.brick,30,SteamContent.mechanicalParts,8);
        default->new ItemStack[0];
    };}
    public static Schematic coreLoadout(){return new Schematic(Seq.with(new Schematic.Stile(Blocks.coreShard,1,1,null,(byte)0)),StringMap.of("name","part1-core"),3,3);}
    public static ItemSeq deployment(){return coreLoadout().requirements();}
    public static ItemSeq required(int destination){ItemSeq total=deployment();total.add(minimum(destination));return total;}
    private static ItemSeq inventory(){ItemSeq items=new ItemSeq();items.add(Vars.state.rules.defaultTeam.core().items);return items;}
    private static JsonValue items(ItemSeq items){JsonValue v=PartOneState.object();for(Item i:Vars.content.items())if(items.get(i)>0)PartOneState.put(v,i.name,items.get(i));return v;}
    private static ItemSeq items(JsonValue v){
        if(v==null||!v.isObject())throw new IllegalArgumentException("cargo_record");ItemSeq out=new ItemSeq();Set<String> names=new HashSet<>();
        for(JsonValue x:v){Item i=Vars.content.item(x.name);if(i==null||!names.add(x.name)||!x.isLong()||x.asLong()<0||x.asLong()>1000000)throw new IllegalArgumentException("cargo_item");out.set(i,(int)x.asLong());}return out;
    }
    public static Ticket pending(){
        try{
            if(!Files.exists(file())){issue="";return null;}
            String raw=Files.readString(file(),StandardCharsets.UTF_8);
            boolean modern=new JsonReader().parse(raw).has("supplyVersion");
            JsonValue v=PartOneState.parse(raw,modern?F2:F);
            int supplyVersion=modern?(int)PartOneState.number(v,"supplyVersion",2,2):1;
            String id=PartOneState.string(v,"id"),campaign=PartOneState.string(v,"campaign"),phase=PartOneState.string(v,"phase");UUID.fromString(id);UUID.fromString(campaign);
            if(!Set.of("prepared","paid","arrived").contains(phase))throw new IllegalArgumentException("travel_phase");
            int from=(int)PartOneState.number(v,"from",0,2),to=(int)PartOneState.number(v,"to",1,2);if(from==to)throw new IllegalArgumentException("travel_target");
            Ticket t=new Ticket(id,campaign,from,to,PartOneState.number(v,"sourceAttempt",1,Long.MAX_VALUE-1),items(v.get("carry")),items(v.get("before")),phase,supplyVersion);
            if(!cargoValid(to,t.carry,supplyVersion))throw new IllegalArgumentException("travel_cargo");issue="";return t;
        }catch(Exception e){issue="travel_"+e.getMessage();return null;}
    }
    /** Ordinary UI pause is safe; an unsettled or unreadable transfer is not a spending context. */
    public static boolean transactionsReady(){
        if(Vars.state!=null&&blockedRules==Vars.state.rules)return false;
        Ticket ticket=pending();return issue.isEmpty()&&(ticket==null||ticket.phase.equals("arrived"));
    }
    private static void write(Ticket t)throws Exception{
        JsonValue v=PartOneState.object();PartOneState.put(v,"schema",1);PartOneState.put(v,"id",t.id);PartOneState.put(v,"campaign",t.campaign);PartOneState.put(v,"from",t.from);PartOneState.put(v,"to",t.to);PartOneState.put(v,"sourceAttempt",t.sourceAttempt);PartOneState.put(v,"phase",t.phase);v.addChild("carry",items(t.carry));v.addChild("before",items(t.before));
        if(t.supplyVersion==2)PartOneState.put(v,"supplyVersion",2);
        Path target=file(),tmp=target.resolveSibling("current.pending");Files.createDirectories(target.getParent());
        byte[] bytes=(PartOneState.json(v)+"\n").getBytes(StandardCharsets.UTF_8);
        try(FileChannel ch=FileChannel.open(tmp,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE)){ByteBuffer data=ByteBuffer.wrap(bytes);while(data.hasRemaining())ch.write(data);ch.force(true);}
        Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        Files.write(target.resolveSibling(t.id+".json"),bytes);issue="";
    }
    private static Ticket phase(Ticket t,String phase){return new Ticket(t.id,t.campaign,t.from,t.to,t.sourceAttempt,t.carry.copy(),t.before.copy(),phase,t.supplyVersion);}
    private static boolean cargoValid(int to,ItemSeq cargo,int supplyVersion){
        if(cargo==null||to<1||to>2)return false;
        for(Item i:Vars.content.items())if(cargo.get(i)<0||cargo.get(i)>Blocks.coreShard.itemCapacity)return false;
        // Already issued 0.65 receipts remain readable and payable at their original quoted amount.
        for(ItemStack s:minimum(to))if(!(supplyVersion==1&&s.item==Items.silicon)&&cargo.get(s.item)<s.amount)return false;return true;
    }
    public record DepartureCheck(String reason,ItemSeq total,ItemSeq missing){public boolean ready(){return reason.equals("ready");}}
    public static DepartureCheck departureCheck(Sector from,int to,ItemSeq cargo){
        ItemSeq total=new ItemSeq(),missing=new ItemSeq();
        Ticket t=pending();
        if(!issue.isEmpty()||t!=null&&!t.phase.equals("arrived"))return new DepartureCheck("transfer",total,missing);
        if(!PartOneSupplies.ready())return new DepartureCheck("saving",total,missing);
        if(!PartOneState.valid()||!PartOnePolicy.valid()||!Vars.state.isGame()||Vars.state.gameOver||Vars.state.rules.defaultTeam.core()==null||from!=Vars.state.rules.sector)return new DepartureCheck("base",total,missing);
        if(!PartOneCampaign.canEnter(to))return new DepartureCheck("locked",total,missing);
        if(!cargoValid(to,cargo,2))return new DepartureCheck("cargo",total,missing);
        total=deployment();total.add(cargo);missing=PartOneResearch.shortfall(total.toArray());
        var c=PartOneState.readCampaign();var m=PartOneState.readMission();
        if(m.index()==to||!canCreateBase(to))return new DepartureCheck("destination",total,missing);
        if((c.completed()&(1<<m.index()))==0)return new DepartureCheck("goals",total,missing);
        if(missing.total>0)return new DepartureCheck("materials",total,missing);
        if(!Vars.state.isPlaying())return new DepartureCheck("paused",total,missing);
        return new DepartureCheck("ready",total,missing);
    }
    public static boolean canDepart(Sector from,int to,ItemSeq cargo){return departureCheck(from,to,cargo).ready();}
    public static synchronized boolean prepare(Sector from,int to,ItemSeq cargo){
        if(!canDepart(from,to,cargo))return false;
        var c=PartOneState.readCampaign();var m=PartOneState.readMission();
        try{
            // The baseline save makes crash-before-debit replay unambiguous.
            PartOneState.saveWorld();
            Ticket t=new Ticket(UUID.randomUUID().toString(),c.id(),m.index(),to,m.attempt(),cargo.copy(),inventory(),"prepared",2);write(t);
            ItemSeq total=deployment();total.add(t.carry);from.removeItems(total);
            Vars.state.rules.tags.put(DEPARTURE,t.id);PartOneState.saveWorld();write(phase(t,"paid"));return true;
        }catch(Exception e){issue="travel_payment_pending_"+e.getMessage();checkedRules=null;Vars.state.set(GameState.State.paused);return false;}
    }
    public static boolean depart(Sector from,int to,ItemSeq cargo){return prepare(from,to,cargo)&&launchPrepared();}
    private static boolean owner(Ticket t){var c=PartOneState.readCampaign();return c!=null&&t.campaign.equals(c.id())&&t.sourceAttempt==c.attempts()[t.from]&&PartOneCampaign.canEnter(t.to);}
    public static boolean recoverPrepared(){
        Ticket t=pending();if(t==null||!t.phase.equals("prepared")||!owner(t)||!PartOneState.valid()||PartOneState.readMission().index()!=t.from)return false;
        try{
            if(!t.id.equals(Vars.state.rules.tags.get(DEPARTURE))){
                ItemSeq actual=inventory();for(Item item:Vars.content.items())if(actual.get(item)!=t.before.get(item)){issue="travel_source_mismatch";return false;}
                ItemSeq total=deployment();total.add(t.carry);if(!actual.has(total))return false;
                Vars.state.rules.sector.removeItems(total);Vars.state.rules.tags.put(DEPARTURE,t.id);
            }
            PartOneState.saveWorld();write(phase(t,"paid"));blockedRules=null;return true;
        }catch(Exception e){issue="travel_recovery_"+e.getMessage();return false;}
    }
    static void loaded(){checkedRules=null;blockedRules=null;}
    /** Trigger.update precedes the native paused check, tick advancement and factory production. */
    static void beforeUpdate(){
        if(Vars.state==null||!Vars.state.isGame()||!PartOneState.mode())return;
        if(!PartOneSupplies.ready()){Vars.state.set(GameState.State.paused);return;}
        if(blockedRules==Vars.state.rules){Vars.state.set(GameState.State.paused);return;}
        if(checkedRules==Vars.state.rules)return;checkedRules=Vars.state.rules;
        Ticket t=pending();var m=PartOneState.readMission();
        if(t!=null&&t.phase.equals("prepared")&&m!=null&&m.index()==t.from&&!recoverPrepared()){
            blockedRules=Vars.state.rules;Vars.state.set(GameState.State.paused);
        }
    }
    static Fi savedFile(int index){
        Sector sector=PartOneCampaign.missions[index].sector;
        return Vars.control==null?Vars.dataDirectory.child("blackstart-early-campaign/checkpoints/mission-"+index+".msav"):Vars.control.saves.getSectorFile(sector);
    }
    /** 0 absent, 1 surviving, 2 defeated, -1 unreadable or foreign. Uses the saved attempt, not UI SaveSlot presence. */
    private static int baseState(int index){
        if(index<0||index>2)return -1;
        Fi f=savedFile(index);var c=PartOneState.readCampaign();
        if(!f.exists())return SaveIO.backupFileFor(f).exists()||(c!=null&&c.attempts()[index]>0)?-1:0;
        if(c==null)return -1;
        String key=f.absolutePath()+":"+f.lastModified()+":"+f.length()+":"+c.id()+":"+c.attempts()[index];
        Integer cached=baseCache.get(key);if(cached!=null)return cached;
        try{
            var meta=SaveIO.getMeta(f);var m=PartOneState.readMission(meta.rules);
            int result=-1;
            if(m!=null&&m.index()==index&&m.campaign().equals(c.id())&&m.attempt()==c.attempts()[index]){
                if(m.events().getInt("lost",0)==0&&"false".equals(meta.tags.get("nocores")))result=1;
                if(m.events().getInt("lost",0)==1&&"true".equals(meta.tags.get("nocores")))result=2;
            }
            if(baseCache.size()>24)baseCache.clear();baseCache.put(key,result);return result;
        }catch(Exception e){issue="base_record_"+e.getMessage();return -1;}
    }
    public static boolean hasBase(int index){return baseState(index)==1;}
    static void refreshNativeBase(int index){
        if(Vars.control==null||index<0||index>2||PartOneCampaign.missions[index]==null)return;
        int state=baseState(index);if(state!=1&&state!=2)return;
        Sector sector=PartOneCampaign.missions[index].sector;sector.info.hasCore=state==1;
    }
    private static void bindSavedBase(int index)throws Exception{
        if(Vars.control==null)return;Fi f=savedFile(index);Sector sector=PartOneCampaign.missions[index].sector;
        if(sector.save==null||!sector.save.file.equals(f)){
            sector.save=Vars.control.saves.getSaveSlots().find(s->s.file.equals(f));
            if(sector.save==null){sector.save=Vars.control.saves.new SaveSlot(f);sector.save.meta=SaveIO.getMeta(f);Vars.control.saves.getSaveSlots().add(sector.save);}
        }
        refreshNativeBase(index);
    }
    private static boolean canCreateBase(int index){int state=baseState(index);return state==0||state==2;}
    public static boolean canBeginFirst(){
        int state=baseState(0);var c=PartOneState.readCampaign();
        return state==2&&c!=null&&(c.completed()&1)==0||state==0&&(c==null||c.attempts()[0]==0);
    }
    private static boolean existingArrival(Ticket t){
        Fi f=savedFile(t.to);if(!f.exists())return false;
        try{return t.id.equals(SaveIO.getMeta(f).rules.tags.get(ARRIVAL));}catch(Exception e){issue="travel_destination_save";return false;}
    }
    public static boolean launchPrepared(){
        Ticket t=pending();if(t!=null&&t.phase.equals("prepared")&&recoverPrepared())t=pending();
        if(t==null||!t.phase.equals("paid")||!owner(t))return false;
        try{
            Sector from=PartOneCampaign.missions[t.from].sector,to=PartOneCampaign.missions[t.to].sector;
            boolean resume=existingArrival(t);
            if(resume?!hasBase(t.to):!canCreateBase(t.to)){issue="travel_destination_uncertain";return false;}
            Vars.universe.updateLoadout((CoreBlock)Blocks.coreShard,coreLoadout());Vars.universe.updateLaunchResources(t.carry.copy());
            if(Vars.control!=null){if(resume)bindSavedBase(t.to);Vars.control.playSector(from,to);return true;}
            // Headless equivalent uses the same native file-map and SaveIO operations, without a desktop Control/UI.
            Vars.logic.reset();
            if(resume)SaveIO.load(savedFile(t.to),Vars.world.makeSectorContext(to));else Vars.world.loadSector(to);
            Vars.logic.play();finishArrival();return true;
        }catch(Exception e){issue="travel_launch_pending_"+e.getMessage();return false;}
    }
    static void authorizeGeneration(int index){
        if(index==0){if(!canBeginFirst())throw new IllegalStateException("part1: existing or uncertain first-base record must not regenerate");return;}
        Ticket t=pending();if(t==null||!t.phase.equals("paid")||t.to!=index||!owner(t))throw new IllegalStateException("part1: a paid departure is required");
        if(!canCreateBase(index))throw new IllegalStateException("part1: existing or uncertain destination must not regenerate");
    }
    static void markArrival(int index){
        if(index==0)return;Ticket t=pending();if(t==null||t.to!=index||!owner(t))throw new IllegalStateException("part1: arrival owner");
        for(Item item:Vars.content.items())if(Vars.state.rules.defaultTeam.core().items.get(item)!=t.carry.get(item))throw new IllegalStateException("part1: cargo mismatch "+item.name);
        Vars.state.rules.tags.put(ARRIVAL,t.id);
    }
    public static void finishArrival(){
        if(Vars.state==null||Vars.state.rules==settledRules||!Vars.state.rules.tags.containsKey(ARRIVAL)||!PartOneState.valid())return;
        Ticket t=pending();if(t!=null&&t.phase.equals("arrived")){settledRules=Vars.state.rules;return;}
        if(t==null||!t.phase.equals("paid")||!owner(t)||PartOneState.readMission().index()!=t.to||!t.id.equals(Vars.state.rules.tags.get(ARRIVAL)))return;
        try{PartOneState.saveWorld();write(phase(t,"arrived"));settledRules=Vars.state.rules;}catch(Exception e){issue="travel_arrival_pending_"+e.getMessage();}
    }
    public static boolean returnTo(int index){
        if(index<0||index>2||!PartOneCampaign.canEnter(index)||!hasBase(index))return false;
        try{
            if(PartOneState.valid()&&!Vars.state.gameOver)PartOneState.saveWorld();
            if(Vars.control!=null){bindSavedBase(index);Vars.control.playSector(PartOneCampaign.missions[index].sector);}
            else{Vars.logic.reset();SaveIO.load(savedFile(index),Vars.world.makeSectorContext(PartOneCampaign.missions[index].sector));Vars.state.set(GameState.State.playing);}
            return true;
        }catch(Exception e){issue="travel_return_"+e.getMessage();return false;}
    }
}
