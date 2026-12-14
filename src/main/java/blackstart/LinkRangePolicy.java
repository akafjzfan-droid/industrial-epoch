package blackstart;

import arc.Events;
import arc.util.Log;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.io.*;
import java.io.*;
import java.util.*;

/** Directed managed range. Only complete-save provenance can grant a legacy edge. */
public final class LinkRangePolicy {
    public static final String CHUNK="blackstart-link-range";
    private static final int SCHEMA=1,MAX_RECORDS=65536,MAX_BYTES=8*1024*1024;
    private record Edge(int ownerPos,String ownerBlock,int team,int peerPos,String peerBlock,
                        GatewayNode.GatewayNodeBuild owner,Building peer){}
    private static final Map<Long,Edge> legacy=new HashMap<>();
    private static Object state,world,tiles;
    private static boolean installed,chunkSeen;
    private LinkRangePolicy(){}
    public static void install(){
        if(installed)return;installed=true;
        SaveVersion.addCustomChunk(CHUNK,new Chunk());
        Events.on(EventType.ResetEvent.class,e->reset());
        Events.on(EventType.WorldLoadBeginEvent.class,e->reset());
        Events.on(EventType.BuildTeamChangeEvent.class,e->revoked(e.build));
        Events.on(EventType.SaveLoadEvent.class,e->{
            lifetime();
            if(e.isMap || Vars.state.isEditor()){legacy.clear();return;}
            if(!chunkSeen && (Vars.net==null || !Vars.net.client()))migrateCompleteSave();
        });
    }
    private static void reset(){legacy.clear();chunkSeen=false;state=world=tiles=null;}
    private static void lifetime(){
        Object currentTiles=Vars.world==null?null:Vars.world.tiles;
        if(state!=Vars.state||world!=Vars.world||tiles!=currentTiles){reset();state=Vars.state;world=Vars.world;tiles=currentTiles;}
    }
    private static long key(int owner,int peer){return ((long)owner<<32)|(peer&0xffffffffL);}
    public static boolean inRange(GatewayNode.GatewayNodeBuild owner,int packed){
        float radius=((GatewayNode)owner.block).managedLinkRange;
        if(!Float.isFinite(radius)||radius<0)return false;
        double dx=arc.math.geom.Point2.x(packed)-owner.tileX(),dy=arc.math.geom.Point2.y(packed)-owner.tileY();
        return dx*dx+dy*dy<=(double)radius*radius;
    }
    private static boolean valid(Edge e){
        return e.owner!=null && e.peer!=null && !e.owner.dead && !e.peer.dead
            && Vars.world.build(e.ownerPos)==e.owner && Vars.world.build(e.peerPos)==e.peer
            && e.owner.block.name.equals(e.ownerBlock)&&e.peer.block.name.equals(e.peerBlock)
            && e.owner.team.id==e.team&&e.peer.team.id==e.team&&e.peer.power!=null
            && e.owner.modLinks.contains(e.peerPos);
    }
    public static boolean legacy(GatewayNode.GatewayNodeBuild owner,int packed){
        lifetime();long key=key(owner.pos(),packed);Edge edge=legacy.get(key);
        if(edge==null)return false;
        if(edge.owner!=owner || !valid(edge)){legacy.remove(key);return false;}return true;
    }
    public static boolean permits(GatewayNode.GatewayNodeBuild owner,int packed){return inRange(owner,packed)||legacy(owner,packed);}
    public static String preview(GatewayNode.GatewayNodeBuild owner,int packed){
        double dx=arc.math.geom.Point2.x(packed)-owner.tileX(),dy=arc.math.geom.Point2.y(packed)-owner.tileY();
        String reason=legacy(owner,packed)?BlackstartText.get("blackstart.range.legacy","Legacy line: relay/upgrade required")
            :inRange(owner,packed)?BlackstartText.get("blackstart.range.normal","Within range"):BlackstartText.get("blackstart.range.over","Over range: no transfer");
        return String.format(java.util.Locale.ROOT,"(%d,%d) > (%d,%d) · %.1f / %.0f · %s",owner.tileX(),owner.tileY(),arc.math.geom.Point2.x(packed),arc.math.geom.Point2.y(packed),Math.sqrt(dx*dx+dy*dy),((GatewayNode)owner.block).managedLinkRange,reason);
    }
    public static int legacyCount(){lifetime();legacy.values().removeIf(e->!valid(e));return legacy.size();}
    static void removed(GatewayNode.GatewayNodeBuild owner,int packed){lifetime();legacy.remove(key(owner.pos(),packed));}
    static void revoked(Building building){lifetime();legacy.values().removeIf(e->e.owner==building||e.peer==building);}
    private static Edge edge(GatewayNode.GatewayNodeBuild owner,Building peer){
        return new Edge(owner.pos(),owner.block.name,owner.team.id,peer.pos(),peer.block.name,owner,peer);
    }
    private static void migrateCompleteSave(){
        var records=new LinkedHashMap<Long,Edge>();
        for(var tile:Vars.world.tiles){
            if(!tile.isCenter()||!(tile.build instanceof GatewayNode.GatewayNodeBuild owner))continue;
            for(int packed:owner.modLinks.toArray()){
                if(inRange(owner,packed))continue;
                Building peer=Vars.world.build(packed);
                if(peer==null||peer==owner||peer.team!=owner.team||peer.power==null){
                    Log.warn("[bs] legacy range ignored invalid edge (@,@) -> (@,@)",owner.tileX(),owner.tileY(),arc.math.geom.Point2.x(packed),arc.math.geom.Point2.y(packed));continue;
                }
                records.putIfAbsent(key(owner.pos(),packed),edge(owner,peer));
                if(records.size()>MAX_RECORDS)throw new IllegalStateException("legacy range record count="+records.size()+" at owner="+owner.pos()+" peer="+packed);
            }
        }
        // Bound the entire transaction before any exemptions become usable.
        try{encode(records.values());}catch(IOException tooLarge){throw new IllegalStateException(tooLarge);}
        legacy.putAll(records);chunkSeen=true;
        if(!records.isEmpty())Log.info("[bs] legacy long lines retained=@; new ranges=24/60/120 tiles",records.size());
    }
    private static byte[] encode(Collection<Edge> records)throws IOException{
        if(records.size()>MAX_RECORDS)throw new IOException("range count="+records.size());
        var sorted=new ArrayList<>(records);sorted.sort(Comparator.comparingInt(Edge::ownerPos).thenComparingInt(Edge::peerPos));
        var buffer=new ByteArrayOutputStream();var out=new DataOutputStream(buffer);out.writeInt(SCHEMA);out.writeInt(sorted.size());
        for(Edge e:sorted){
            out.writeInt(e.ownerPos);out.writeUTF(e.ownerBlock);out.writeInt(e.team);out.writeInt(e.peerPos);out.writeUTF(e.peerBlock);
            if(buffer.size()>MAX_BYTES)throw new IOException("range bytes="+buffer.size()+" at owner="+e.ownerPos+" peer="+e.peerPos);
        }
        return buffer.toByteArray();
    }
    static final class Chunk implements SaveFileReader.CustomChunk {
        @Override public boolean writeNet(){return true;}
        @Override public boolean shouldWrite(){return Vars.world!=null&&Vars.state!=null&&!Vars.state.isMenu()&&!Vars.state.isEditor()&&(Vars.net==null||!Vars.net.client());}
        @Override public void write(DataOutput out)throws IOException{legacyCount();out.write(encode(legacy.values()));}
        @Override public void read(DataInput in)throws IOException{parse(in);}
        @Override public void read(DataInput in,int length)throws IOException{
            lifetime();legacy.clear();chunkSeen=true;
            if(length<8||length>MAX_BYTES)throw new IOException("range chunk bytes="+length);
            byte[] bytes=new byte[length];in.readFully(bytes);var stream=new DataInputStream(new ByteArrayInputStream(bytes));
            try{var records=decode(stream);if(stream.available()!=0)throw new IOException("range trailing bytes="+stream.available());legacy.putAll(records);}
            catch(IOException|RuntimeException damaged){legacy.clear();throw new IOException("range chunk rejected: "+damaged.getMessage(),damaged);}
        }
        private void parse(DataInput in)throws IOException{
            lifetime();legacy.clear();chunkSeen=true;
            try{legacy.putAll(decode(in));}catch(IOException|RuntimeException damaged){legacy.clear();throw new IOException("range chunk rejected: "+damaged.getMessage(),damaged);}
        }
        private Map<Long,Edge> decode(DataInput in)throws IOException{
            int schema=in.readInt(),count=in.readInt();if(schema!=SCHEMA||count<0||count>MAX_RECORDS)throw new IOException("range schema="+schema+" count="+count);
            var records=new LinkedHashMap<Long,Edge>();long bytes=8;
            for(int i=0;i<count;i++){
                int ownerPos=in.readInt();String ownerBlock=in.readUTF();int team=in.readInt(),peerPos=in.readInt();String peerBlock=in.readUTF();
                bytes+=16+utfBytes(ownerBlock)+utfBytes(peerBlock);
                if(bytes>MAX_BYTES)throw new IOException("range bytes="+bytes+" at record="+i+" owner="+ownerPos+" peer="+peerPos);
                Building owner=Vars.world.build(ownerPos),peer=Vars.world.build(peerPos);
                if(ownerBlock.length()>256||peerBlock.length()>256||!(owner instanceof GatewayNode.GatewayNodeBuild gw)||peer==owner||peer==null)
                    throw new IOException("range record="+i+" owner="+ownerPos+" peer="+peerPos+" missing/malformed endpoint");
                Edge edge=new Edge(ownerPos,ownerBlock,team,peerPos,peerBlock,gw,peer);
                if(!valid(edge)||inRange(gw,peerPos))throw new IOException("range record="+i+" owner="+ownerPos+" peer="+peerPos+" block/team/edge mismatch");
                long key=key(ownerPos,peerPos);Edge previous=records.putIfAbsent(key,edge);
                if(previous!=null&&!previous.equals(edge))throw new IOException("ambiguous range owner="+ownerPos+" peer="+peerPos);
            }
            return records;
        }
        private static int utfBytes(String text){
            int bytes=0;for(int i=0;i<text.length();i++){char c=text.charAt(i);bytes+=c>=1&&c<=127?1:c<=2047?2:3;}return bytes;
        }
    }
}
