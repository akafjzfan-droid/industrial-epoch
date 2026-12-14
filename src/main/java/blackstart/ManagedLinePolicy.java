package blackstart;

import mindustry.gen.Building;
import mindustry.Vars;
import java.util.HashMap;

/** Storage ownership is stable; physical direction follows demand. Protection devices stay directed. */
final class ManagedLinePolicy {
    private static final class Direction {
        final GatewayNode.GatewayNodeBuild owner,peer;int last,pending;float ticks;
        Direction(GatewayNode.GatewayNodeBuild a,GatewayNode.GatewayNodeBuild b){owner=a;peer=b;}
    }
    private static final HashMap<Long,Direction> directions=new HashMap<>();
    private static Object tiles,state;
    static void beginFrame(){
        if(tiles!=Vars.world.tiles||state!=Vars.state){directions.clear();tiles=Vars.world.tiles;state=Vars.state;}
        directions.values().removeIf(d->Vars.world.build(d.owner.pos())!=d.owner||Vars.world.build(d.peer.pos())!=d.peer||!d.owner.modLinks.contains(d.peer.pos()));
    }
    /** A sustained reversal waits 0.25 simulation seconds; no power flows in a refused direction. */
    static boolean allowDirection(GatewayNode.GatewayNodeBuild owner,GatewayNode.GatewayNodeBuild peer,float desired,float ticks){
        if(tiles!=Vars.world.tiles||state!=Vars.state)beginFrame();
        long key=((long)owner.pos()<<32)|(peer.pos()&0xffffffffL);int sign=desired>1e-8?1:desired< -1e-8?-1:0;
        Direction d=directions.get(key);
        if(d==null||d.owner!=owner||d.peer!=peer){if(sign==0)return true;d=new Direction(owner,peer);directions.put(key,d);}
        if(sign==0){d.pending=0;d.ticks=0;return true;}
        if(d.last==0||d.last==sign){d.last=sign;d.pending=0;d.ticks=0;return true;}
        if(d.pending!=sign){d.pending=sign;d.ticks=0;}
        d.ticks+=Float.isFinite(ticks)?Math.max(0,ticks):0;
        if(d.ticks<15)return false;
        d.last=sign;d.pending=0;d.ticks=0;return true;
    }
    static boolean automatic(Building a,Building b){
        return BlackstartFusionPolicy.active()&&plain(a)&&plain(b);
    }
    private static boolean plain(Building b){return b instanceof GatewayNode.GatewayNodeBuild
        &&!(b instanceof BreakerNode.BreakerNodeBuild)&&!(b instanceof ZoneSwitchNode.ZoneSwitchNodeBuild);}
    static boolean duplicate(GatewayNode.GatewayNodeBuild a,GatewayNode.GatewayNodeBuild b){
        return automatic(a,b)&&a.pos()>b.pos()&&b.modLinks.contains(a.pos());
    }
    static double limit(GatewayNode.GatewayNodeBuild a,GatewayNode.GatewayNodeBuild b){
        double limit=LineLimits.managedLimit(a,b);
        if(automatic(a,b)&&b.modLinks.contains(a.pos()))limit=Math.min(limit,LineLimits.managedLimit(b,a));
        return limit;
    }
    /** Predict the SAME atomic two-record update used by EngineeringFlowLimits.set, without writing it. */
    static double proposedLimit(GatewayNode.GatewayNodeBuild a,GatewayNode.GatewayNodeBuild b,int percent){
        double fraction=Math.max(0,Math.min(100,percent))/100d,limit=LineLimits.managedCeiling(a)*fraction;
        if(automatic(a,b)&&EngineeringFlowLimits.valid(b,a))limit=Math.min(limit,LineLimits.managedCeiling(b)*fraction);
        return limit;
    }
    static boolean peerOpen(GatewayNode.GatewayNodeBuild a,GatewayNode.GatewayNodeBuild b){
        if(!automatic(a,b))return true;int i=b.modLinks.indexOf(a.pos());
        return i<0||(i<b.linkOpen.length&&b.linkOpen[i]&&BlackstartProtection.linkGateOpen(b,a));
    }
    /** The two stored records constrain ONE physical line, just like its shared manual limit. */
    static float grant(GatewayNode.GatewayNodeBuild a,GatewayNode.GatewayNodeBuild b){
        int own=a.modLinks.indexOf(b.pos());float value=recordGrant(a,own);
        if(automatic(a,b)){
            int peer=b.modLinks.indexOf(a.pos());if(peer>=0)value=Math.min(value,recordGrant(b,peer));
        }
        return value;
    }
    private static float recordGrant(GatewayNode.GatewayNodeBuild a,int index){
        float value=index>=0&&index<a.linkGrant.length?a.linkGrant[index]:1;
        return Float.isFinite(value)?Math.max(0,Math.min(1,value)):0;
    }
    private ManagedLinePolicy(){}
}
