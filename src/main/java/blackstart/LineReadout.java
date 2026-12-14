package blackstart;

import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.world.blocks.power.PowerGraph;
import java.util.*;

/** Read-only diagnosis. A saturated wire is a proven bottleneck only across an unpowered bridge cut. */
final class LineReadout {
    private record Cached(long at,String text){}
    private static final IdentityHashMap<Building,Cached> cache=new IdentityHashMap<>();
    private static Object world,tiles,state;
    private static String text(String key,String fallback){return BlackstartText.get("blackstart.lines."+key,fallback);}
    private static String number(double n){return Double.isFinite(n)?String.format(Locale.ROOT,"%.0f",n):"-";}
    private static String at(Building b){return "("+b.tileX()+","+b.tileY()+")";}
    static String route(Building a,Building b,float signed){
        if(a==null||b==null)return "";
        if(!Float.isFinite(signed))return at(a)+" ? "+at(b);
        if(Math.abs(signed)<1e-6)return at(a)+" <> "+at(b);
        return signed<0?at(b)+" > "+at(a):at(a)+" > "+at(b);
    }
    static String delivery(Building owner,float signed){
        if(!Float.isFinite(signed))return text("direction-unavailable","Flow direction unavailable");
        if(Math.abs(signed)<1e-6)return text("no-transfer","No current transfer");
        double sent=Math.abs(signed)*60d,received=sent*(1-((GatewayNode)owner.block).effectiveLinkLoss());
        return String.format(Locale.ROOT,text("delivery","Sent %.1f/s · received %.1f/s"),sent,received);
    }
    static float managedFlow(Building a,Building b){
        if(!(a instanceof GatewayNode.GatewayNodeBuild owner)||!EngineeringFlowLimits.valid(a,b))return Float.NaN;
        if(Vars.net!=null&&Vars.net.client())return BlackstartTelemetry.flowAt(owner,b,BlackstartTelemetry.now());
        int index=owner.modLinks.indexOf(b.pos());return index>=0&&index<owner.linkFlow.length?owner.linkFlow[index]:Float.NaN;
    }
    private static boolean live(Building b){return b!=null&&b.power!=null&&!b.dead&&Vars.world!=null&&Vars.world.build(b.pos())==b;}
    static String capacityText(Building a,Building b,boolean managed){
        if(!live(a)||!live(b))return "";
        if(!managed&&!EngineeringGrid.active())return "";
        double rated=managed?((GatewayNode)a.block).linkRating*60d:LineLimits.nativeRating(a,b);
        double ceiling=managed?LineLimits.managedCeiling(a):LineLimits.nativeCeiling(a,b);
        double effective=managed?(b instanceof GatewayNode.GatewayNodeBuild peer
            ?ManagedLinePolicy.limit((GatewayNode.GatewayNodeBuild)a,peer):LineLimits.managedLimit(a,b)):ceiling;
        return String.format(Locale.ROOT,text("capacity","Continuous %s/s · short-time %s/s · set limit %s/s"),number(rated),number(ceiling),number(effective));
    }
    static String summary(Building selected){
        if(!live(selected)||!EngineeringGrid.active()||Vars.net!=null&&Vars.net.client())return "";
        if(world!=Vars.world||tiles!=Vars.world.tiles||state!=Vars.state){cache.clear();world=Vars.world;tiles=Vars.world.tiles;state=Vars.state;}
        long now=System.nanoTime()/1_000_000L;Cached old=cache.get(selected);
        if(old!=null&&now-old.at<250)return old.text;
        if(cache.size()>256)cache.clear();
        String result=diagnose(selected);cache.put(selected,new Cached(now,result));return result;
    }
    private static String diagnose(Building selected){
        Set<PowerGraph> graphs=Collections.newSetFromMap(new IdentityHashMap<>());graphs.add(selected.power.graph);
        String fallback="",interruption="";
        for(var owner:BlackstartLinks.registry)if(live(owner))for(int i=0;i<owner.modLinks.size;i++){
            Building peer=Vars.world.build(owner.modLinks.get(i));if(!live(peer)||peer.team!=owner.team||!owner.modLinkValid(peer.pos(),owner.team))continue;
            boolean automatic=ManagedLinePolicy.automatic(owner,peer);
            if(owner!=selected&&!(peer==selected&&automatic))continue;
            if(peer instanceof GatewayNode.GatewayNodeBuild other&&ManagedLinePolicy.duplicate(owner,other))continue;
            int reverse=automatic?((GatewayNode.GatewayNodeBuild)peer).modLinks.indexOf(owner.pos()):-1;
            var other=automatic?(GatewayNode.GatewayNodeBuild)peer:null;
            String reason="";
            if(i<owner.linkOpen.length&&!owner.linkOpen[i]||reverse>=0&&(reverse>=other.linkOpen.length||!other.linkOpen[reverse]))reason=text("open","Line is manually open");
            else if((peer instanceof GatewayNode.GatewayNodeBuild p?ManagedLinePolicy.limit(owner,p):LineLimits.managedLimit(owner,peer))<=0)reason=text("zero-limit","Manual transport limit is zero");
            else if(!BlackstartProtection.linkGateOpen(owner,peer)||reverse>=0&&!BlackstartProtection.linkGateOpen(peer,owner))reason=text("blocked","Line protection is open or locked");
            else if(i<owner.linkGrant.length&&owner.linkGrant[i]<=0||reverse>=0&&reverse<other.linkGrant.length&&other.linkGrant[reverse]<=0)reason=text("shed","Safety protection has shed this zone");
            if(!reason.isEmpty()){if(interruption.isEmpty())interruption=route(owner,peer,0)+" · "+reason;continue;}
            graphs.add(peer.power.graph);graphs.add(owner.power.graph);
        }
        List<EngineeringProtection.Observation> rows=new ArrayList<>(EngineeringProtection.observations());
        rows.sort(Comparator.comparingInt(EngineeringProtection.Observation::from).thenComparingInt(EngineeringProtection.Observation::to));
        for(var row:rows){
            Building a=Vars.world.build(row.from()),b=Vars.world.build(row.to());
            if(!live(a)||!live(b)||!graphs.contains(a.power.graph)&&!graphs.contains(b.power.graph))continue;
            var s=row.snapshot();
            Building sending=a,receiving=b;
            if(row.managed()&&a instanceof GatewayNode.GatewayNodeBuild owner){int i=owner.modLinks.indexOf(b.pos());
                if(i>=0&&i<owner.linkFlow.length&&owner.linkFlow[i]<0){sending=b;receiving=a;}}
            if(s.tripped())return route(a,b,0)+" · "+text("blocked","Line protection is open or locked");
            if(!(s.limit()>0))continue;
            double ceiling=row.managed()?ManagedLinePolicy.limit((GatewayNode.GatewayNodeBuild)a,(GatewayNode.GatewayNodeBuild)b):LineLimits.nativeCeiling(a,b);
            if(s.flow()>=ceiling*.995&&ceiling>0){
                if(!row.managed()&&provenCut(a,b))return String.format(Locale.ROOT,text("bottleneck","Bottleneck %s > %s: at limit %s/s; split or upgrade this branch"),at(a),at(b),number(ceiling));
                fallback=String.format(Locale.ROOT,text("full","Full line %s > %s: %s/s; demand and other sources determine actual delivery"),at(sending),at(receiving),number(ceiling));
            }else if(s.flow()>s.limit()*1.0001&&fallback.isEmpty()){
                fallback=String.format(Locale.ROOT,text("overload","Short overload %s > %s: %.0f%%; reduce sustained load"),at(sending),at(receiving),s.flow()/s.limit()*100);
            }
        }
        if(!interruption.isEmpty())return interruption;
        if(!fallback.isEmpty())return fallback;
        boolean noDemand=true,noBuffers=true;
        for(PowerGraph graph:graphs){noDemand&=PowerGraphMeasurements.read(graph).demand()<1e-6;noBuffers&=graph.batteries.isEmpty();}
        return noDemand&&noBuffers?text("idle","No current load demand; zero flow can be normal"):"";
    }
    private static boolean provenCut(Building a,Building b){
        if(a.power.graph!=b.power.graph||a.power.graph.all.size>2048)return false;
        var preview=NativeZonePreview.analyze(a,b.pos());if(!preview.connected()||preview.bypass())return false;
        Set<Integer> side=new HashSet<>();for(int p:preview.affected())side.add(p);
        double[] supply=new double[2],need=new double[2];boolean[] unpaid=new boolean[2];
        for(Building member:a.power.graph.all){
            if(!live(member))continue;int part=side.contains(member.pos())?1:0;
            if(member.block.consPower!=null&&member.block.consPower.buffered){
                // A potentially usable buffer makes this simple bridge proof inconclusive.
                if(member.enabled&&member.power.status>.20001)return false;continue;
            }
            double scale=member.delta()/Math.max(1e-9,arc.util.Time.delta);
            double p=member.getPowerProduction()*scale,d=member.shouldConsumePower&&member.block.consPower!=null?member.block.consPower.requestedPower(member)*scale:0;
            if(!Double.isFinite(p)||!Double.isFinite(d))return false;
            supply[part]+=Math.max(0,p);need[part]+=Math.max(0,d);
            unpaid[part]|=d>1e-6&&member.power.status<.995;
        }
        for(int part=0;part<2;part++)if(unpaid[part]&&need[part]>supply[part]+1e-6&&supply[1-part]>need[1-part]+1e-6)return true;
        return false;
    }
    private LineReadout(){}
}
