package blackstart;

import arc.Events;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.game.EventType;
import mindustry.io.SaveVersion;
import mindustry.io.SaveFileReader;
import java.io.*;
import java.util.*;

/** Permanent, per-line host state. Ordinary protective trips do not cause damage. */
public final class RealisticLineDamage {
    public record Snapshot(double damage,boolean damaged,double trialRemaining,long revision,boolean known){}
    public record Observation(int from,int to,int blockFrom,int blockTo,int team,boolean managed,Snapshot snapshot){}
    private record Key(boolean managed,int from,int to){}
    private static final class State {
        final Building a,b;final boolean managed;final int team;final String nameA,nameB;
        double damage,trial;long revision;
        State(Building a,Building b,boolean managed){this.a=a;this.b=b;this.managed=managed;team=a.team.id;nameA=a.block.name;nameB=b.block.name;}
        boolean live(){return valid(a,b)&&a.team.id==team&&a.block.name.equals(nameA)&&b.block.name.equals(nameB);}
    }
    private static final LinkedHashMap<Key,State> states=new LinkedHashMap<>(),remote=new LinkedHashMap<>();
    private static final int MAX_ROWS=65536,MAX_BYTES=8*1024*1024,OBS_MAGIC=0x444d4733;
    private static final long MAX_REVISION=1L<<52;
    private static Object world,state,tiles;private static boolean installed,initialSnapshot,remoteComplete;private static long serial,remoteAt=-1;
    private static double lastStep=Double.NaN;
    private RealisticLineDamage(){}
    public static boolean active(){return EngineeringGrid.active()&&IndustrialDifficultyPolicy.snapshot().config().preset()==IndustrialDifficultyPolicy.Preset.REALISTIC;}
    private static boolean host(){return Vars.net==null||!Vars.net.client();}
    static boolean valid(Building a,Building b){return a!=null&&b!=null&&a!=b&&Vars.world!=null&&Vars.world.build(a.pos())==a&&Vars.world.build(b.pos())==b
        &&!a.dead&&!b.dead&&a.power!=null&&b.power!=null&&a.team==b.team;}
    static boolean authority(Building a,Building b){return host()&&valid(a,b)&&Vars.state!=null&&Vars.state.isPlaying()&&!Vars.state.isEditor()
        &&(Vars.player==null||Vars.player.team()==a.team);}
    private static Key key(Building a,Building b,boolean managed){return managed?new Key(true,a.pos(),b.pos()):new Key(false,Math.min(a.pos(),b.pos()),Math.max(a.pos(),b.pos()));}
    private static State create(Building a,Building b,boolean managed){return !managed&&a.pos()>b.pos()?new State(b,a,false):new State(a,b,managed);}
    private static void clear(){states.clear();clearRemote();serial=0;lastStep=Double.NaN;initialSnapshot=false;world=Vars.world;state=Vars.state;tiles=Vars.world==null?null:Vars.world.tiles;}
    static void clearRemote(){remote.clear();remoteAt=-1;remoteComplete=false;}
    private static void lifetime(){if(world!=Vars.world||state!=Vars.state||tiles!=(Vars.world==null?null:Vars.world.tiles))clear();}
    public static void install(){
        if(installed)return;installed=true;SaveVersion.addCustomChunk("blackstart-realistic-damage",new Chunk());
        Events.on(EventType.ResetEvent.class,e->clear());Events.on(EventType.WorldLoadBeginEvent.class,e->clear());
        Events.on(EventType.SaveLoadEvent.class,e->{if(e.isMap||Vars.state.isEditor())clear();});
        Events.run(EventType.Trigger.beforeGameUpdate,RealisticLineDamage::enforce);
    }
    public static Snapshot snapshot(Building a,Building b,boolean managed){
        lifetime();if(!valid(a,b))return new Snapshot(0,false,0,0,false);
        State s;
        if(!host()){
            if(remoteAt>=0&&BlackstartTelemetry.now()>=remoteAt&&BlackstartTelemetry.now()-remoteAt<=500)s=remote.get(key(a,b,managed));
            else if(initialSnapshot&&remoteAt<0)s=states.get(key(a,b,managed));
            else return new Snapshot(Double.NaN,false,0,0,false);
        }else s=states.get(key(a,b,managed));
        if(s==null||!s.live())return new Snapshot(0,false,0,0,host()||(remoteAt>=0?remoteComplete:initialSnapshot));
        return new Snapshot(s.damage,s.damage>=1,s.trial,s.revision,true);
    }
    static boolean blocked(Building a,Building b,boolean managed){return valid(a,b)&&snapshot(a,b,managed).damaged();}
    public static boolean trial(Building a,Building b,boolean managed,long expectedRevision){
        lifetime();if(!active()||!authority(a,b)||serial>=MAX_REVISION)return false;
        Snapshot before=snapshot(a,b,managed);var thermal=EngineeringProtection.snapshot(a,b,managed);
        if(!before.known||before.damaged||before.revision!=expectedRevision||before.trialRemaining>0||!thermal.tripped()||!thermal.locked())return false;
        if(states.size()>=MAX_ROWS&&!states.containsKey(key(a,b,managed)))return false;
        if(!EngineeringProtection.trialReclose(a,b,managed))return false;
        State s=states.get(key(a,b,managed));if(s==null||!s.live()){s=create(a,b,managed);states.put(key(a,b,managed),s);}
        s.trial=30;s.revision=nextRevision();return true;
    }
    static void onTrip(Building a,Building b,boolean managed,double heat,double flow,double limit){
        lifetime();if(!active()||!host()||!valid(a,b))return;
        State s=states.get(key(a,b,managed));double dt=Math.max(0,arc.util.Time.delta/60d);
        if(s==null||!s.live()||s.trial<=0||dt>s.trial+1e-9||heat<.90||limit<=0||flow/limit<.95)return;
        s.damage=Math.min(1,s.damage+.25);s.trial=0;s.revision=nextRevision();
    }
    static void step(double seconds){
        lifetime();if(!host()||Vars.state==null||!Vars.state.isPlaying()||seconds<=0||!Double.isFinite(seconds))return;
        double stamp=arc.util.Time.time+Vars.state.tick;if(lastStep==stamp)return;lastStep=stamp;
        states.values().removeIf(s->!s.live());
        for(State s:states.values())if(s.trial>0){s.trial=Math.max(0,s.trial-seconds);if(s.trial==0)s.revision=nextRevision();}
    }
    private static void enforce(){
        lifetime();if(!host()||Vars.state==null||!Vars.state.isPlaying()||Vars.state.isEditor())return;
        states.values().removeIf(s->!s.live());
        for(State s:states.values())if(s.damage>=1)EngineeringProtection.forceOpen(s.a,s.b,s.managed);
    }
    static boolean finishRepair(Building a,Building b,boolean managed,long expectedRevision){
        lifetime();State s=valid(a,b)?states.get(key(a,b,managed)):null;
        if(s==null||!s.live()||s.revision!=expectedRevision||s.damage<=0||serial>=MAX_REVISION)return false;
        s.damage=0;s.trial=0;s.revision=nextRevision();return true;
    }
    static List<Observation> observations(){
        lifetime();var rows=new ArrayList<Observation>();
        Collection<State> source=states.values();
        if(!host()){
            if(remoteAt>=0&&BlackstartTelemetry.now()>=remoteAt&&BlackstartTelemetry.now()-remoteAt<=500)source=remote.values();
            else if(!initialSnapshot||remoteAt>=0)return rows;
        }
        for(State s:source)if(s.live())rows.add(new Observation(s.a.pos(),s.b.pos(),s.a.block.id,s.b.block.id,s.team,s.managed,new Snapshot(s.damage,s.damage>=1,s.trial,s.revision,true)));
        return rows;
    }
    static void writeObservation(DataOutput out)throws IOException{
        var rows=observations();int count=Math.min(4096,rows.size());out.writeInt(OBS_MAGIC);out.writeInt(count);
        for(var r:rows.subList(0,count)){out.writeInt(r.from);out.writeInt(r.to);out.writeInt(r.blockFrom);out.writeInt(r.blockTo);out.writeInt(r.team);out.writeBoolean(r.managed);
            out.writeDouble(r.snapshot.damage);out.writeDouble(r.snapshot.trialRemaining);out.writeLong(r.snapshot.revision);}
    }
    static List<Observation> readObservation(DataInput in)throws IOException{
        if(in.readInt()!=OBS_MAGIC)throw new IOException("damage observation magic");int count=in.readInt();if(count<0||count>4096)throw new IOException("damage observation count");
        var rows=new ArrayList<Observation>();var seen=new HashSet<Key>();
        for(int i=0;i<count;i++){
            int a=in.readInt(),b=in.readInt(),ba=in.readInt(),bb=in.readInt(),team=in.readInt();boolean managed=in.readBoolean();double d=in.readDouble(),trial=in.readDouble();long rev=in.readLong();
            if(a==b||!managed&&a>b||ba<0||bb<0||team<0||team>255||!values(d,trial,rev)||!seen.add(new Key(managed,a,b)))throw new IOException("damage observation record");
            rows.add(new Observation(a,b,ba,bb,team,managed,new Snapshot(d,d>=1,trial,rev,true)));
        }return rows;
    }
    static void acceptRemote(List<Observation> rows,long time){
        lifetime();remote.clear();remoteAt=time;remoteComplete=rows.size()<4096;
        for(var r:rows){Building a=Vars.world==null?null:Vars.world.build(r.from),b=Vars.world==null?null:Vars.world.build(r.to);
            if(!valid(a,b)||a.block.id!=r.blockFrom||b.block.id!=r.blockTo||a.team.id!=r.team)continue;
            State s=create(a,b,r.managed);s.damage=r.snapshot.damage;s.trial=r.snapshot.trialRemaining;s.revision=r.snapshot.revision;remote.put(key(a,b,r.managed),s);}
    }
    private static long nextRevision(){serial=Math.min(MAX_REVISION,serial+1);return serial;}
    private static boolean values(double d,double trial,long rev){return Double.isFinite(d)&&d>=0&&d<=1&&Double.isFinite(trial)&&trial>=0&&trial<=30&&rev>=0&&rev<=MAX_REVISION;}
    public static final class Chunk implements SaveFileReader.CustomChunk {
        public boolean writeNet(){return true;}
        public boolean shouldWrite(){return host()&&Vars.state!=null&&Vars.state.isGame()&&!Vars.state.isEditor();}
        public void write(DataOutput out)throws IOException{
            lifetime();var bytes=new ByteArrayOutputStream();var data=new DataOutputStream(bytes);List<State> rows=states.values().stream().filter(State::live).toList();
            if(rows.size()>MAX_ROWS)throw new IOException("damage record count");data.writeInt(1);data.writeInt(rows.size());
            for(State s:rows){data.writeBoolean(s.managed);data.writeInt(s.a.pos());data.writeUTF(s.nameA);data.writeInt(s.b.pos());data.writeUTF(s.nameB);data.writeInt(s.team);
                data.writeDouble(s.damage);data.writeDouble(s.trial);data.writeLong(s.revision);if(bytes.size()>MAX_BYTES)throw new IOException("damage bytes");}
            out.write(bytes.toByteArray());
        }
        public void read(DataInput in)throws IOException{decode(in,-1);}
        public void read(DataInput in,int length)throws IOException{
            lifetime();states.clear();if(length<8||length>MAX_BYTES)throw new IOException("damage length");byte[] bytes=new byte[length];in.readFully(bytes);decode(new DataInputStream(new ByteArrayInputStream(bytes)),length);
        }
        private void decode(DataInput in,int length)throws IOException{
            lifetime();states.clear();var result=new LinkedHashMap<Key,State>();long highest=0,used=8;
            try{
                if(in.readInt()!=1)throw new IOException("damage schema");int count=in.readInt();if(count<0||count>MAX_ROWS)throw new IOException("damage count");
                for(int i=0;i<count;i++){
                    boolean managed=in.readBoolean();int from=in.readInt();String na=in.readUTF();int to=in.readInt();String nb=in.readUTF();int team=in.readInt();double damage=in.readDouble(),trial=in.readDouble();long rev=in.readLong();
                    used+=37+utf(na)+utf(nb);if(used>MAX_BYTES||na.length()>128||nb.length()>128||!values(damage,trial,rev))throw new IOException("damage values");
                    Building a=Vars.world.build(from),b=Vars.world.build(to);
                    if(!valid(a,b)||a.team.id!=team||!a.block.name.equals(na)||!b.block.name.equals(nb)||!managed&&from>to
                        ||managed&&(!(a instanceof GatewayNode.GatewayNodeBuild)||!(b instanceof GatewayNode.GatewayNodeBuild))
                        ||!managed&&!Double.isFinite(EngineeringGrid.rating(a))&&!Double.isFinite(EngineeringGrid.rating(b)))throw new IOException("damage endpoints");
                    State s=create(a,b,managed);s.damage=damage;s.trial=trial;s.revision=rev;
                    if(result.putIfAbsent(key(a,b,managed),s)!=null)throw new IOException("damage duplicate");highest=Math.max(highest,rev);
                }
                if(length>=0&&((DataInputStream)in).available()!=0)throw new IOException("damage trailing bytes");
                states.putAll(result);serial=highest;initialSnapshot=!host();
            }catch(IOException|RuntimeException invalid){states.clear();throw new IOException("damage rejected",invalid);}
        }
        private static int utf(String s){int n=2;for(int i=0;i<s.length();i++){char c=s.charAt(i);n+=c>=1&&c<=127?1:c<=2047?2:3;}return n;}
    }
}
