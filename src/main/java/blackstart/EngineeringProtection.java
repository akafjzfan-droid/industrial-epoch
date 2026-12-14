package blackstart;

import arc.Events;
import arc.struct.Seq;
import arc.util.Time;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.world.blocks.power.PowerNode;
import mindustry.io.SaveFileReader;
import mindustry.io.SaveVersion;
import java.io.*;
import java.util.*;

/** Per-line thermal state, selective first action, cooling and one bounded automatic reclose. */
public final class EngineeringProtection {
    public record Snapshot(double heat,double flow,double limit,double cooldown,int attempts,
                           boolean tripped,boolean locked,boolean enabled,String reason){}
    public record Observation(int from,int to,int blockFrom,int blockTo,int team,boolean managed,Snapshot snapshot){}
    record EventContext(Building peer,Building receiving,boolean managed){}
    private record Bound(Observation observation,Building a,Building b){}
    private static final Map<Key,Bound> remote=new HashMap<>();private static long remoteAt=-1;
    private static boolean initialSnapshot;private static EventContext eventContext;
    private record Key(boolean managed,int from,int to){}
    private static final TreeMap<Key,Edge> edges=new TreeMap<>(Comparator.comparing(Key::managed).thenComparingInt(Key::from).thenComparingInt(Key::to));
    private static boolean installed;private static Object world,state,tiles;
    private static double lastFinish=Double.NaN;
    private static final class Edge {
        final Building a,b;final boolean managed;final int team;final String blockA,blockB;
        double heat,flow,limit,cooldown,lastSample=Double.NaN;int attempts;
        boolean tripped,locked,enabled=true,manual;
        Edge(Building a,Building b,boolean managed){this.a=a;this.b=b;this.managed=managed;team=a.team.id;blockA=a.block.name;blockB=b.block.name;}
        boolean live(){return Vars.world!=null&&Vars.world.build(a.pos())==a&&Vars.world.build(b.pos())==b&&!a.dead&&!b.dead
            &&a.team.id==team&&b.team.id==team&&a.block.name.equals(blockA)&&b.block.name.equals(blockB);}
    }
    private EngineeringProtection(){}
    public static void install(){
        if(installed)return;installed=true;
        SaveVersion.addCustomChunk("blackstart-engineering-protection",new Chunk());
        Events.on(EventType.ResetEvent.class,e->clear());Events.on(EventType.WorldLoadBeginEvent.class,e->clear());
        Events.on(EventType.SaveLoadEvent.class,e->{if(e.isMap||Vars.state.isEditor())clear();});
    }
    private static void clear(){edges.clear();clearRemote();initialSnapshot=false;world=null;state=null;tiles=null;lastFinish=Double.NaN;}
    static void clearRemote(){remote.clear();remoteAt=-1;}
    static EventContext eventContext(){return eventContext;}
    private static void lifetime(){
        Object current=Vars.world==null?null:Vars.world.tiles;
        if(world!=Vars.world||state!=Vars.state||tiles!=current){clear();world=Vars.world;state=Vars.state;tiles=current;}
    }
    private static double stamp(){return Time.time+(Vars.state==null?0:Vars.state.tick);}
    private static Key key(Building a,Building b,boolean managed){return managed?new Key(true,a.pos(),b.pos()):new Key(false,Math.min(a.pos(),b.pos()),Math.max(a.pos(),b.pos()));}
    static void record(Building first,Building second,boolean managed,double power,double limit,double seconds){
        if(!EngineeringGrid.active()||seconds<=0||!Double.isFinite(power)||!Double.isFinite(limit)||limit<=0)return;
        lifetime();Building a=first,b=second;if(!managed&&a.pos()>b.pos()){a=second;b=first;}
        Key key=key(a,b,managed);Edge edge=edges.get(key);
        if(edge==null||edge.a!=a||edge.b!=b||!edge.live()){edge=new Edge(a,b,managed);edges.put(key,edge);}
        if(edge.lastSample==stamp())return;
        edge.flow=Math.max(0,power);edge.limit=limit;edge.lastSample=stamp();
        double ratio=Math.min(10,edge.flow/limit);
        if(ratio<=1+1e-8){
            double target=.5*ratio*ratio;
            edge.heat=target+(edge.heat-target)*Math.exp(-seconds/60d);
        }else edge.heat=Math.min(100,edge.heat+(ratio*ratio-1)*seconds/30d);
    }
    public static Snapshot snapshot(Building a,Building b,boolean managed){
        lifetime();Edge e=a==null||b==null?null:edges.get(key(a,b,managed));
        if(Vars.net!=null&&Vars.net.client()){
            Bound value=a==null||b==null?null:remote.get(key(a,b,managed));
            if(value!=null&&remoteAt>=0&&BlackstartTelemetry.now()>=remoteAt&&BlackstartTelemetry.now()-remoteAt<=500
                &&(value.a==a&&value.b==b||!managed&&value.a==b&&value.b==a)
                &&Vars.world.build(value.a.pos())==value.a&&Vars.world.build(value.b.pos())==value.b&&value.a.block.id==value.observation.blockFrom&&value.b.block.id==value.observation.blockTo
                &&value.a.team.id==value.observation.team&&value.b.team.id==value.observation.team)return value.observation.snapshot;
            if(!(initialSnapshot&&remoteAt<0&&e!=null&&e.live()))return new Snapshot(Double.NaN,Double.NaN,Double.NaN,0,0,false,false,false,"unavailable");
        }
        if(e==null||!e.live())return new Snapshot(0,0,0,0,0,false,false,true,"unobserved");
        return new Snapshot(e.heat,e.flow,e.limit,e.cooldown,e.attempts,e.tripped,e.locked,e.enabled,e.locked?"locked":e.manual?"manual-open":e.tripped?"cooling":"normal");
    }
    static boolean gate(Building a,Building b,boolean managed){return !RealisticLineDamage.blocked(a,b,managed)&&(!EngineeringGrid.active()||!snapshot(a,b,managed).tripped());}
    public static boolean setEnabled(Building a,Building b,boolean managed,boolean enabled){
        if(a==null||b==null||Vars.net!=null&&Vars.net.client()||Vars.state==null||!Vars.state.isGame()||Vars.state.isEditor()||Vars.player!=null&&Vars.player.team()!=a.team)return false;
        lifetime();Edge e=edges.get(key(a,b,managed));if(e==null||!e.live())return false;e.enabled=enabled;return true;
    }
    static List<Observation> observations(){
        if(Vars.net!=null&&Vars.net.client()){
            lifetime();List<Observation> current=new ArrayList<>();
            if(remoteAt>=0){for(Bound bound:remote.values())if(snapshot(bound.a,bound.b,bound.observation.managed).reason().equals("remote"))current.add(bound.observation);}
            else if(initialSnapshot){for(Edge e:edges.values())if(e.live())current.add(new Observation(e.a.pos(),e.b.pos(),e.a.block.id,e.b.block.id,e.team,e.managed,snapshot(e.a,e.b,e.managed)));}
            current.sort(Comparator.comparing(Observation::managed).thenComparingInt(Observation::from).thenComparingInt(Observation::to));return current;
        }
        lifetime();List<Observation> result=new ArrayList<>();for(Edge e:edges.values())if(e.live())result.add(new Observation(e.a.pos(),e.b.pos(),e.a.block.id,e.b.block.id,e.team,e.managed,
            new Snapshot(e.heat,e.flow,e.limit,e.cooldown,e.attempts,e.tripped,e.locked,e.enabled,"remote")));return result;
    }
    static void acceptRemote(List<Observation> rows,long now){
        lifetime();Map<Key,Bound> next=new HashMap<>();for(Observation row:rows){
            Building a=Vars.world==null?null:Vars.world.build(row.from),b=Vars.world==null?null:Vars.world.build(row.to);
            if(a!=null&&b!=null&&a.block.id==row.blockFrom&&b.block.id==row.blockTo&&a.team.id==row.team&&b.team.id==row.team)next.put(key(a,b,row.managed),new Bound(row,a,b));
        }
        remote.clear();remote.putAll(next);remoteAt=now;initialSnapshot=false;
    }
    static void finish(double seconds){
        if(Vars.net!=null&&Vars.net.client()||Vars.state==null||!Vars.state.isPlaying()||seconds<=0||!Double.isFinite(seconds))return;
        lifetime();double now=stamp();if(lastFinish==now)return;lastFinish=now;edges.values().removeIf(e->!e.live());
        if(!EngineeringGrid.active()){
            // Retained fault state cools in lower modes; no new heating, trip or reclose.
            for(Edge e:edges.values()){e.flow=0;e.heat*=Math.exp(-seconds/60d);if(e.tripped)e.cooldown+=seconds;}
            return;
        }
        for(var owner:BlackstartLinks.registry)if(owner.tile!=null&&Vars.world.build(owner.pos())==owner)
            for(int i=0;i<owner.modLinks.size;i++){
                Building peer=Vars.world.build(owner.modLinks.get(i));
                if(peer instanceof GatewayNode.GatewayNodeBuild&&i<owner.linkFlow.length)
                    record(owner,peer,true,Math.abs(owner.linkFlow[i])*60d,((GatewayNode)owner.block).linkRating*60d,seconds);
            }
        Map<Integer,List<Edge>> candidates=new TreeMap<>();
        for(Edge e:edges.values()){
            if(e.lastSample!=now){e.flow=0;e.heat*=Math.exp(-seconds/60d);}
            if(e.tripped){
                e.cooldown+=seconds;
                if(!e.managed&&connected(e))setNative(e,false);
                if(!e.locked&&!e.manual&&e.heat<=.50&&e.cooldown>=10){
                    e.attempts++;
                    if(e.managed||setNative(e,true)){e.tripped=false;e.cooldown=0;event(e,BlackstartEvents.Kind.RECLOSE);}
                    else{e.locked=true;event(e,BlackstartEvents.Kind.RECLOSE_FAIL);}
                }
            }else if(e.enabled&&e.limit>0&&e.flow/e.limit>1+1e-6&&e.heat>=.90){
                var island=BlackstartDynamics.snapshotAt(e.a.pos());int group=island==null?Math.min(e.a.pos(),e.b.pos()):island.island();
                candidates.computeIfAbsent(group,k->new ArrayList<>()).add(e);
            }
        }
        for(List<Edge> group:candidates.values()){
            group.sort(Comparator.comparingInt(EngineeringProtection::consumerDistance).thenComparingInt(e->e.a.pos()).thenComparingInt(e->e.b.pos()));
            Edge e=group.get(0);e.tripped=true;e.locked=e.attempts>=1;e.cooldown=0;
            if(!e.managed&&!setNative(e,false))e.locked=true;
            event(e,e.locked?BlackstartEvents.Kind.RECLOSE_FAIL:BlackstartEvents.Kind.TRIP);BlackstartLinks.markDirty();
        }
    }
    private static int consumerDistance(Edge edge){
        ArrayDeque<Building> queue=new ArrayDeque<>();IdentityHashMap<Building,Integer> distance=new IdentityHashMap<>();Seq<Building> nearby=new Seq<>();
        Building receiving=receiving(edge);
        queue.add(receiving);distance.put(receiving,0);if(!edge.managed){queue.add(edge.a);distance.put(edge.a,0);}
        while(!queue.isEmpty()){
            Building b=queue.removeFirst();int depth=distance.get(b);
            if(!(b instanceof GatewayNode.GatewayNodeBuild)&&b.shouldConsumePower&&b.block.consPower!=null&&!b.block.consPower.buffered&&b.block.consPower.requestedPower(b)>0)return depth;
            if(distance.size()>8192)return Integer.MAX_VALUE;
            nearby.clear();b.getPowerConnections(nearby);
            if(b instanceof GatewayNode.GatewayNodeBuild gw)for(int i=0;i<gw.modLinks.size;i++){
                Building peer=Vars.world.build(gw.modLinks.get(i));if(peer!=null&&(i>=gw.linkOpen.length||gw.linkOpen[i])&&BlackstartProtection.linkGateOpen(gw,peer))nearby.add(peer);
            }
            for(Building next:nearby)if(next!=null&&next.power!=null&&next.team==b.team&&!distance.containsKey(next)){distance.put(next,depth+1);queue.addLast(next);}
        }
        return Integer.MAX_VALUE;
    }
    private static Building owner(Edge e){return Double.isFinite(EngineeringGrid.rating(e.a))?e.a:Double.isFinite(EngineeringGrid.rating(e.b))?e.b:null;}
    private static boolean connected(Edge e){return e.a.power!=null&&e.b.power!=null&&(e.a.power.links.contains(e.b.pos())||e.b.power.links.contains(e.a.pos()));}
    private static boolean setNative(Edge e,boolean closed){
        Building owner=owner(e),peer=owner==e.a?e.b:e.a;if(owner==null||owner.power==null||peer.power==null)return false;
        if(connected(e)==closed)return true;
        if(closed&&(!((PowerNode)owner.block).linkValid(owner,peer)||owner.power.links.size>=((PowerNode)owner.block).maxNodes))return false;
        owner.configureAny(peer.pos());if(connected(e)!=closed)return false;
        if(Vars.net!=null&&Vars.net.server()){
            var packet=new mindustry.gen.TileConfigCallPacket();packet.player=null;packet.build=owner;packet.value=owner.config();Vars.net.send(packet,true);
        }
        return true;
    }
    private static Building receiving(Edge edge){
        if(edge.managed&&edge.a instanceof GatewayNode.GatewayNodeBuild gw){int i=gw.modLinks.indexOf(edge.b.pos());if(i>=0&&i<gw.linkFlow.length&&gw.linkFlow[i]<0)return edge.a;}
        return edge.b;
    }
    private static void event(Edge e,BlackstartEvents.Kind kind){
        if(kind==BlackstartEvents.Kind.TRIP||kind==BlackstartEvents.Kind.RECLOSE_FAIL)RealisticLineDamage.onTrip(e.a,e.b,e.managed,e.heat,e.flow,e.limit);
        eventContext=new EventContext(e.b,receiving(e),e.managed);
        try{BlackstartEvents.push(kind,e.a.tileX(),e.a.tileY(),e.b.pos(),(float)(e.heat*100));}finally{eventContext=null;}
    }

    static void removed(GatewayNode.GatewayNodeBuild owner,int peer){lifetime();edges.remove(new Key(true,owner.pos(),peer));}
    static List<NativeNodeZones.Link> openNativeConnections(Building node){
        lifetime();List<NativeNodeZones.Link> result=new ArrayList<>();
        if(Vars.net!=null&&Vars.net.client()){
            for(Observation e:observations())if(!e.managed&&e.snapshot.tripped){if(e.from==node.pos())result.add(new NativeNodeZones.Link(e.to,false));else if(e.to==node.pos())result.add(new NativeNodeZones.Link(e.from,false));}return result;
        }
        for(Edge e:edges.values())if(!e.managed&&e.live()&&e.tripped){if(e.a==node)result.add(new NativeNodeZones.Link(e.b.pos(),false));else if(e.b==node)result.add(new NativeNodeZones.Link(e.a.pos(),false));}
        return result;
    }
    /** Explicit owner action after cooling; it never clears accumulated heat. */
    public static boolean reset(Building a,Building b,boolean managed){
        if(RealisticLineDamage.blocked(a,b,managed))return false;
        if(a==null||b==null||Vars.net!=null&&Vars.net.client()||Vars.state==null||!Vars.state.isPlaying()||Vars.state.isEditor()
            ||!EngineeringGrid.active()||Vars.player!=null&&Vars.player.team()!=a.team)return false;
        lifetime();Edge e=edges.get(key(a,b,managed));if(e==null||!e.live()||!e.tripped||e.heat>.50)return false;
        if(managed){if(!(e.a instanceof GatewayNode.GatewayNodeBuild gw)||!gw.modLinks.contains(e.b.pos()))return false;}
        else if(!setNative(e,true))return false;
        e.tripped=e.locked=e.manual=false;e.attempts=0;e.cooldown=0;BlackstartLinks.markDirty();event(e,BlackstartEvents.Kind.RECLOSE);return true;
    }
    static Boolean userSetClosed(Building node,int peer,boolean closed){
        lifetime();Building other=Vars.world.build(peer);if(other==null)return null;
        if(closed&&RealisticLineDamage.blocked(node,other,false))return false;
        Edge e=edges.get(key(node,other,false));
        if(e==null||!e.live()||!e.tripped)return null;
        if(!closed){e.manual=true;return true;}
        if(EngineeringGrid.active()&&e.heat>.50||!setNative(e,true))return false;
        e.tripped=false;e.locked=false;e.manual=false;e.attempts=0;e.cooldown=0;return true;
    }
    static boolean trialReclose(Building a,Building b,boolean managed){
        lifetime();Edge e=edges.get(key(a,b,managed));if(e==null||!e.live()||!e.tripped||!e.locked)return false;
        if(managed){if(!(e.a instanceof GatewayNode.GatewayNodeBuild gw)||!gw.modLinks.contains(e.b.pos()))return false;}
        else if(!setNative(e,true))return false;
        e.tripped=e.locked=e.manual=false;e.attempts=1;e.cooldown=0;BlackstartLinks.markDirty();return true;
    }
    static void forceOpen(Building a,Building b,boolean managed){
        lifetime();if(!RealisticLineDamage.valid(a,b))return;
        // Removed managed connections keep D independently; the thermal chunk requires a real modLink.
        if(managed&&(!(a instanceof GatewayNode.GatewayNodeBuild gw)||!gw.modLinks.contains(b.pos())))return;
        Key key=key(a,b,managed);Edge e=edges.get(key);if(e==null||!e.live()){e=!managed&&a.pos()>b.pos()?new Edge(b,a,false):new Edge(a,b,managed);edges.put(key,e);}
        if(e.tripped&&e.locked&&(managed||!connected(e)))return;
        e.tripped=e.locked=true;e.attempts=1;if(!managed&&connected(e))setNative(e,false);BlackstartLinks.markDirty();
    }
    /** Atomic, bounded persistence of identity-bound thermal/recovery state, never battery energy. */
    public static final class Chunk implements SaveFileReader.CustomChunk {
        private static final int MAX_BYTES=8*1024*1024,MAX_RECORDS=65536;
        @Override public boolean writeNet(){return true;}
        @Override public boolean shouldWrite(){return Vars.state!=null&&Vars.world!=null&&Vars.state.isGame()&&!Vars.state.isEditor()&&(Vars.net==null||!Vars.net.client());}
        @Override public void write(DataOutput out)throws IOException{
            lifetime();List<Edge> records=new ArrayList<>();for(Edge e:edges.values())if(e.live()&&(e.heat>1e-9||e.tripped||!e.enabled))records.add(e);
            if(records.size()>MAX_RECORDS)throw new IOException("engineering records="+records.size());
            var bytes=new ByteArrayOutputStream();var data=new DataOutputStream(bytes);data.writeInt(1);data.writeInt(records.size());
            for(Edge e:records){
                data.writeBoolean(e.managed);data.writeInt(e.a.pos());data.writeUTF(e.blockA);data.writeInt(e.b.pos());data.writeUTF(e.blockB);data.writeInt(e.team);
                data.writeDouble(e.heat);data.writeDouble(e.limit);data.writeDouble(e.cooldown);
                data.writeByte((e.tripped?1:0)|(e.locked?2:0)|(e.enabled?4:0)|(e.manual?8:0));data.writeByte(e.attempts);
                if(bytes.size()>MAX_BYTES)throw new IOException("engineering bytes="+bytes.size());
            }
            out.write(bytes.toByteArray());
        }
        @Override public void read(DataInput in)throws IOException{decodeAtomic(in,-1);}
        @Override public void read(DataInput in,int length)throws IOException{
            lifetime();edges.clear();if(length<8||length>MAX_BYTES)throw new IOException("engineering chunk length="+length);
            byte[] bytes=new byte[length];in.readFully(bytes);decodeAtomic(new DataInputStream(new ByteArrayInputStream(bytes)),length);
        }
        private void decodeAtomic(DataInput in,int length)throws IOException{
            lifetime();edges.clear();var result=new LinkedHashMap<Key,Edge>();
            try{
                int schema=in.readInt(),count=in.readInt();if(schema!=1||count<0||count>MAX_RECORDS)throw new IOException("engineering schema="+schema+" count="+count);
                long used=8;
                for(int i=0;i<count;i++){
                    boolean managed=in.readBoolean();int from=in.readInt();String blockA=in.readUTF();int to=in.readInt();String blockB=in.readUTF();int team=in.readInt();
                    double heat=in.readDouble(),limit=in.readDouble(),cooldown=in.readDouble();int flags=in.readUnsignedByte(),attempts=in.readUnsignedByte();
                    used+=39+utfBytes(blockA)+utfBytes(blockB);if(used>MAX_BYTES||blockA.length()>128||blockB.length()>128)throw new IOException("engineering bytes/names at record="+i);
                    if(!Double.isFinite(heat)||heat<0||heat>100||!Double.isFinite(limit)||limit<0||limit>1e15||!Double.isFinite(cooldown)||cooldown<0||cooldown>1e9
                        ||flags>15||attempts>1||(flags&2)!=0&&(flags&1)==0||(flags&8)!=0&&(flags&1)==0)throw new IOException("engineering invalid values at record="+i);
                    Building a=Vars.world.build(from),b=Vars.world.build(to);
                    if(a==null||b==null||a==b||a.power==null||b.power==null||a.team.id!=team||b.team.id!=team||!a.block.name.equals(blockA)||!b.block.name.equals(blockB)
                        ||!managed&&from>to||managed&&(!(a instanceof GatewayNode.GatewayNodeBuild gw)||!(b instanceof GatewayNode.GatewayNodeBuild)||!gw.modLinks.contains(to))
                        ||!managed&&!Double.isFinite(EngineeringGrid.rating(a))&&!Double.isFinite(EngineeringGrid.rating(b)))throw new IOException("engineering endpoint mismatch record="+i+" from="+from+" to="+to);
                    Edge e=new Edge(a,b,managed);e.heat=heat;e.limit=limit;e.cooldown=cooldown;e.tripped=(flags&1)!=0;e.locked=(flags&2)!=0;e.enabled=(flags&4)!=0;e.manual=(flags&8)!=0;e.attempts=attempts;
                    if(result.putIfAbsent(key(a,b,managed),e)!=null)throw new IOException("engineering duplicate record="+i);
                }
                if(length>=0&&((DataInputStream)in).available()!=0)throw new IOException("engineering trailing bytes");
                edges.putAll(result);
                initialSnapshot=Vars.net!=null&&Vars.net.client();
            }catch(IOException|RuntimeException damaged){edges.clear();throw new IOException("engineering protection rejected: "+damaged.getMessage(),damaged);}
        }
        private static int utfBytes(String value){int bytes=2;for(int i=0;i<value.length();i++){char c=value.charAt(i);bytes+=c>=1&&c<=127?1:c<=2047?2:3;}return bytes;}
    }
}
