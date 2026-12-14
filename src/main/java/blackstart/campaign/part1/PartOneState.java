package blackstart.campaign.part1;

import arc.Core;
import arc.files.Fi;
import arc.util.serialization.*;
import mindustry.Vars;
import mindustry.game.Rules;
import mindustry.io.SaveIO;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Persistent knowledge and per-attempt facts have distinct ownership and lifetimes. */
public final class PartOneState {
    public static final String DATA="blackstart.part1.mission";
    private static final Set<String> CF=Set.of("schema","id","research","completed","firstPower","proof","nextAttempt","revision","localRevision","attempts");
    private static final Set<String> MF=Set.of("schema","campaign","index","attempt","team","researchMask","researchRevision","events","baseBans");
    public record Campaign(String id,int research,int completed,boolean firstPower,String proof,long nextAttempt,long revision,long[] localRevision,long[] attempts){}
    public record Mission(String campaign,int index,long attempt,int team,int researchMask,long researchRevision,JsonValue events,JsonValue baseBans){}
    private static String issue="";
    private static String cachedRaw;
    private static Path cachedPath;
    private static long cachedModified=-1,cachedSize=-1;
    private static Campaign cachedCampaign;
    private PartOneState(){}

    static JsonValue object(){return new JsonValue(JsonValue.ValueType.object);}
    static JsonValue array(){return new JsonValue(JsonValue.ValueType.array);}
    static void put(JsonValue v,String name,long value){v.addChild(name,new JsonValue(value));}
    static void put(JsonValue v,String name,String value){v.addChild(name,new JsonValue(value));}
    static void put(JsonValue v,String name,boolean value){v.addChild(name,new JsonValue(value));}
    static String json(JsonValue v){return v.toJson(JsonWriter.OutputType.json);}
    static JsonValue parse(String raw,Set<String> fields){
        if(raw==null||raw.length()>65536)throw new IllegalArgumentException("missing_or_oversize_record");
        JsonValue v=new JsonReader().parse(raw);
        if(!v.isObject())throw new IllegalArgumentException("record_not_object");
        Set<String> names=new HashSet<>();for(JsonValue x:v)if(!names.add(x.name))throw new IllegalArgumentException("duplicate_field");
        if(!names.equals(fields)||number(v,"schema",1,1)!=1)throw new IllegalArgumentException("record_schema");
        return v;
    }
    static long number(JsonValue v,String key,long min,long max){
        JsonValue x=v.get(key);if(x==null||!x.isLong()||x.asLong()<min||x.asLong()>max)throw new IllegalArgumentException("invalid_"+key);return x.asLong();
    }
    static String string(JsonValue v,String key){JsonValue x=v.get(key);if(x==null||!x.isString())throw new IllegalArgumentException("invalid_"+key);return x.asString();}
    static boolean bool(JsonValue v,String key){JsonValue x=v.get(key);if(x==null||!x.isBoolean())throw new IllegalArgumentException("invalid_"+key);return x.asBoolean();}
    static Path file(){return Vars.dataDirectory.child("blackstart-early-campaign/progress.json").file().toPath();}
    public static String issue(){return issue;}
    public static boolean mode(){return Vars.state!=null&&PartOneCampaign.missionIndex(Vars.state.rules)>=0;}
    public static boolean supported(){return mode()&&!Vars.state.rules.infiniteResources&&!Vars.state.rules.editor&&!Vars.state.rules.pvp&&!Vars.state.rules.blockWhitelist&&(Vars.net==null||!Vars.net.active());}

    public static Campaign readCampaign(){
        try{
            Path p=file();if(!Files.exists(p)){issue="campaign_missing";return null;}
            long modified=Files.getLastModifiedTime(p).toMillis(),size=Files.size(p);
            if(size>65536)throw new IllegalArgumentException("campaign_oversize");
            if(p.equals(cachedPath)&&modified==cachedModified&&size==cachedSize&&cachedCampaign!=null)return cachedCampaign;
            String raw=Files.readString(p,StandardCharsets.UTF_8);JsonValue v=parse(raw,CF);
            String id=string(v,"id");UUID.fromString(id);
            int research=(int)number(v,"research",0,63),completed=(int)number(v,"completed",0,7);
            if((completed&2)!=0&&(completed&1)==0||(completed&4)!=0&&(completed&3)!=3)throw new IllegalArgumentException("completion_order");
            if(!PartOneResearch.validMask(research))throw new IllegalArgumentException("research_order");
            long revision=number(v,"revision",0,6),next=number(v,"nextAttempt",1,Long.MAX_VALUE-1);
            if(Long.bitCount(research)!=revision)throw new IllegalArgumentException("research_revision");
            boolean first=bool(v,"firstPower");String proof=string(v,"proof");if(first==proof.isEmpty())throw new IllegalArgumentException("first_power_evidence");
            JsonValue a=v.get("localRevision");if(a==null||!a.isArray()||a.size!=3)throw new IllegalArgumentException("local_revision");
            long[] local=new long[3];for(int i=0;i<3;i++){JsonValue x=a.get(i);if(!x.isLong()||x.asLong()<0||x.asLong()>revision)throw new IllegalArgumentException("local_revision");local[i]=x.asLong();}
            JsonValue attempts=v.get("attempts");if(attempts==null||!attempts.isArray()||attempts.size!=3)throw new IllegalArgumentException("attempts");
            long[] ids=new long[3];Set<Long> used=new HashSet<>();for(int i=0;i<3;i++){JsonValue x=attempts.get(i);if(!x.isLong()||x.asLong()<0||x.asLong()>=next||x.asLong()>0&&!used.add(x.asLong()))throw new IllegalArgumentException("attempts");ids[i]=x.asLong();}
            if(first){
                String[] parts=proof.split(":",4);
                if((completed&1)==0||parts.length!=4||!parts[0].equals("1")||!parts[1].matches("[1-9][0-9]*")||!parts[2].equals(Integer.toString(mindustry.game.Team.sharded.id)))throw new IllegalArgumentException("first_power_lineage");
                long proofAttempt=Long.parseLong(parts[1]);
                if(proofAttempt>ids[1]||!blackstart.electric.FirstSteamPower.validCompletedRecord(parts[3],mindustry.game.Team.sharded.id))throw new IllegalArgumentException("first_power_proof");
            }else if((completed&2)!=0)throw new IllegalArgumentException("missing_historical_power");
            Campaign c=new Campaign(id,research,completed,first,proof,next,revision,local,ids);
            cachedCampaign=c;cachedPath=p;cachedRaw=raw;cachedModified=modified;cachedSize=size;issue="";return c;
        }catch(Exception e){issue="campaign_"+e.getMessage();return null;}
    }
    public static Mission readMission(){return Vars.state==null?null:readMission(Vars.state.rules);}
    static Mission readMission(Rules rules){
        if(PartOneCampaign.missionIndex(rules)<0)return null;
        try{
            JsonValue v=parse(rules.tags.get(DATA),MF);
            String id=string(v,"campaign");UUID.fromString(id);
            int index=(int)number(v,"index",0,2),team=(int)number(v,"team",0,255),mask=(int)number(v,"researchMask",0,63);
            if(index!=PartOneCampaign.missionIndex(rules)||team!=rules.defaultTeam.id||!PartOneResearch.validMask(mask))throw new IllegalArgumentException("mission_owner");
            long attempt=number(v,"attempt",1,Long.MAX_VALUE-1),revision=number(v,"researchRevision",0,6);
            if(Integer.bitCount(mask)!=revision)throw new IllegalArgumentException("mission_research_revision");
            JsonValue events=v.get("events"),bans=v.get("baseBans");
            if(events==null||!events.isObject()||bans==null||!bans.isArray())throw new IllegalArgumentException("mission_records");
            Set<String> keys=new HashSet<>();for(JsonValue x:events)if(!keys.add(x.name)||!PartOneProgress.LIMIT.containsKey(x.name)||!x.isLong()||x.asLong()<0||x.asLong()>PartOneProgress.LIMIT.get(x.name))throw new IllegalArgumentException("mission_event");
            Set<String> names=new HashSet<>();for(JsonValue x:bans)if(!x.isString()||!names.add(x.asString()))throw new IllegalArgumentException("base_bans");
            issue="";return new Mission(id,index,attempt,team,mask,revision,events,bans);
        }catch(Exception e){issue="mission_"+e.getMessage();return null;}
    }
    public static boolean valid(){
        if(!supported()){issue="unsupported_mode";return false;}
        Campaign c=readCampaign();Mission m=readMission();
        if(c==null||m==null)return false;
        if(!m.campaign.equals(c.id)||m.attempt!=c.attempts[m.index]||m.researchRevision<c.localRevision[m.index]||m.researchRevision>c.revision||(m.researchMask|c.research)!=c.research){issue="mission_lineage";return false;}
        if(m.index==1){String state=blackstart.electric.FirstSteamPower.status().state();if(!state.equals("pending")&&!state.equals("completed")){issue="mission_witness";return false;}}
        return true;
    }
    static void writeMission(Mission m){
        JsonValue v=object();put(v,"schema",1);put(v,"campaign",m.campaign);put(v,"index",m.index);put(v,"attempt",m.attempt);put(v,"team",m.team);
        put(v,"researchMask",m.researchMask);put(v,"researchRevision",m.researchRevision);
        // JsonValue.addChild retains existing sibling pointers; never re-parent parsed children.
        v.addChild("events",new JsonReader().parse(json(m.events)));
        v.addChild("baseBans",new JsonReader().parse(json(m.baseBans)));
        Vars.state.rules.tags.put(DATA,json(v));
    }
    static void writeCampaign(Campaign c)throws Exception{
        JsonValue v=object();put(v,"schema",1);put(v,"id",c.id);put(v,"research",c.research);put(v,"completed",c.completed);put(v,"firstPower",c.firstPower);put(v,"proof",c.proof);
        put(v,"nextAttempt",c.nextAttempt);put(v,"revision",c.revision);JsonValue a=array();for(long n:c.localRevision)a.addChild(new JsonValue(n));v.addChild("localRevision",a);
        JsonValue attempts=array();for(long n:c.attempts)attempts.addChild(new JsonValue(n));v.addChild("attempts",attempts);
        Path target=file();Files.createDirectories(target.getParent());Path pending=target.resolveSibling("progress.pending");
        byte[] bytes=(json(v)+"\n").getBytes(StandardCharsets.UTF_8);
        try(FileChannel ch=FileChannel.open(pending,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE)){ByteBuffer buffer=ByteBuffer.wrap(bytes);while(buffer.hasRemaining())ch.write(buffer);ch.force(true);}
        Files.move(pending,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        cachedPath=null;cachedCampaign=null;cachedRaw=null;
    }
    static boolean begin(int index){
        if(!supported()||PartOneCampaign.missionIndex(Vars.state.rules)!=index||Vars.state.rules.tags.containsKey(DATA)||Vars.state.tick!=0||Vars.state.rules.defaultTeam.core()==null)return false;
        try{
            Campaign c=readCampaign();
            if(c==null){if(index!=0||Files.exists(file()))return false;c=new Campaign(UUID.randomUUID().toString(),0,0,false,"",1,0,new long[3],new long[3]);}
            if((c.completed&(1<<index))!=0||index>0&&(c.completed&(1<<(index-1)))==0)return false;
            JsonValue bans=array();var names=new ArrayList<String>();for(var b:Vars.state.rules.bannedBlocks)names.add(b.name);Collections.sort(names);for(String name:names)bans.addChild(new JsonValue(name));
            Mission m=new Mission(c.id,index,c.nextAttempt,Vars.state.rules.defaultTeam.id,c.research,c.revision,object(),bans);
            long[] attempts=c.attempts.clone();attempts[index]=c.nextAttempt;
            writeCampaign(new Campaign(c.id,c.research,c.completed,c.firstPower,c.proof,c.nextAttempt+1,c.revision,c.localRevision.clone(),attempts));writeMission(m);issue="";return true;
        }catch(Exception e){issue="initialize_"+e.getMessage();return false;}
    }
    static void saveWorld(){
        if(Vars.control!=null)Vars.control.saves.saveSector(Vars.state.rules.sector);
        else{
            // Headless native lifecycle uses the same SaveIO writer; there is no desktop SaveSlot controller.
            Fi checkpoint=Vars.dataDirectory.child("blackstart-early-campaign/checkpoints/mission-"+readMission().index+".msav");
            checkpoint.parent().mkdirs();Vars.state.rules.sector.info.prepare(Vars.state.rules.sector);SaveIO.write(checkpoint);
        }
    }
    static void recordDefeat(){
        if(!supported()||Vars.state.rules.defaultTeam.core()!=null)return;
        Campaign c=readCampaign();Mission m=readMission();
        if(c==null||m==null||!m.campaign.equals(c.id)||m.attempt!=c.attempts[m.index])return;
        var old=m.events.get("lost");if(old==null)put(m.events,"lost",1);else old.set(1L,null);
        writeMission(m);
        try{saveWorld();}catch(Exception e){issue="defeat_persist_"+e.getMessage();}
    }
    static boolean commitResearch(int node){
        if(!valid())return false;
        Campaign c=readCampaign();Mission m=readMission();int after=c.research|(1<<node);long next=c.revision+1;
        if(after==c.research||!PartOneResearch.validMask(after))return false;
        Mission paid=new Mission(m.campaign,m.index,m.attempt,m.team,after,next,m.events,m.baseBans);
        writeMission(paid);
        try{
            // Persist the debit and receipt before promoting permanent knowledge.
            saveWorld();long[] local=c.localRevision.clone();local[m.index]=next;
            writeCampaign(new Campaign(c.id,after,c.completed,c.firstPower,c.proof,c.nextAttempt,next,local,c.attempts.clone()));return true;
        }catch(Exception e){issue="payment_pending_"+e.getMessage();return false;}
    }
    public static void recoverPayment(){
        if(!supported())return;
        Campaign c=readCampaign();Mission m=readMission();if(c==null||m==null||!m.campaign.equals(c.id)||m.attempt!=c.attempts[m.index])return;
        if(m.researchRevision==c.revision+1&&(m.researchMask|c.research)==m.researchMask&&Integer.bitCount(m.researchMask^c.research)==1){
            try{long[] local=c.localRevision.clone();local[m.index]=m.researchRevision;writeCampaign(new Campaign(c.id,m.researchMask,c.completed,c.firstPower,c.proof,c.nextAttempt,m.researchRevision,local,c.attempts.clone()));}
            catch(Exception e){issue="payment_recovery_"+e.getMessage();}
        }
    }
    static void promotePower(){
        if(!valid())return;Campaign c=readCampaign();Mission m=readMission();if(c.firstPower||m.index!=1)return;
        if(!blackstart.electric.FirstSteamPower.status().state().equals("completed"))return;
        try{
            saveWorld();String proof=m.index+":"+m.attempt+":"+m.team+":"+Vars.state.rules.tags.get("blackstart.part1.steam-witness.progress");
            writeCampaign(new Campaign(c.id,c.research,c.completed,true,proof,c.nextAttempt,c.revision,c.localRevision.clone(),c.attempts.clone()));PartOnePolicy.apply();
        }catch(Exception e){issue="power_persist_"+e.getMessage();}
    }
    static boolean capture(){
        Campaign c=readCampaign();Mission m=readMission();int bit=1<<m.index;if((c.completed&bit)!=0)return false;
        try{
            PartOneProgress.set("captured",1);saveWorld();
            writeCampaign(new Campaign(c.id,c.research,c.completed|bit,c.firstPower,c.proof,c.nextAttempt,c.revision,c.localRevision.clone(),c.attempts.clone()));
            mindustry.gen.Call.sectorCapture();PartOneCampaign.syncUnlocks();PartOnePolicy.apply();return true;
        }catch(Exception e){issue="capture_persist_"+e.getMessage();return false;}
    }
}
