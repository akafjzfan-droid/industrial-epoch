package blackstart;

import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.type.Item;
import java.util.*;

/** One host transaction: quote is read-only; complete inventory validation precedes payment. */
public final class LineRepairService {
    public enum Result { REPAIRED,READ_ONLY,STALE,NO_DAMAGE,CLOSED,HOT,NO_CORE,MISSING_MATERIALS,UNSUPPORTED }
    public record Cost(Item item,int amount){}
    public record Quote(List<Cost> costs,long revision,Result condition){}
    private LineRepairService(){}
    private static Building owner(Building a,Building b,boolean managed){
        if(managed)return a;
        double ra=EngineeringGrid.rating(a),rb=EngineeringGrid.rating(b);
        return ra<rb?a:rb<ra?b:a.pos()<b.pos()?a:b;
    }
    public static Quote quote(Building a,Building b,boolean managed){
        if(!RealisticLineDamage.valid(a,b))return new Quote(List.of(),0,Result.STALE);
        var s=RealisticLineDamage.snapshot(a,b,managed);Building device=owner(a,b,managed);var costs=new ArrayList<Cost>();
        if(device.block.requirements!=null)for(var stack:device.block.requirements)costs.add(new Cost(stack.item,Math.max(1,(int)Math.ceil(stack.amount*.25))));
        Result condition=Result.REPAIRED;
        if(Vars.net!=null&&Vars.net.client())condition=Result.READ_ONLY;
        else if(!RealisticLineDamage.authority(a,b))condition=Result.STALE;
        else if(!s.known()||s.damage()<=0)condition=Result.NO_DAMAGE;
        else if(costs.isEmpty())condition=Result.UNSUPPORTED;
        else if(!open(a,b,managed))condition=Result.CLOSED;
        else if(EngineeringProtection.snapshot(a,b,managed).heat()>.50)condition=Result.HOT;
        else if(a.team.core()==null||!a.team.core().isValid())condition=Result.NO_CORE;
        else for(Cost c:costs)if(a.team.core().items.get(c.item)<c.amount){condition=Result.MISSING_MATERIALS;break;}
        return new Quote(List.copyOf(costs),s.revision(),condition);
    }
    private static boolean open(Building a,Building b,boolean managed){
        if(!managed)return !a.power.links.contains(b.pos())&&!b.power.links.contains(a.pos());
        if(!(a instanceof GatewayNode.GatewayNodeBuild gw))return false;
        int index=gw.modLinks.indexOf(b.pos());return index<0||EngineeringProtection.snapshot(a,b,true).tripped()||index<gw.linkOpen.length&&!gw.linkOpen[index];
    }
    public static Result repair(Building a,Building b,boolean managed,long expectedRevision){
        if(Vars.net!=null&&Vars.net.client())return Result.READ_ONLY;
        Quote q=quote(a,b,managed);if(q.revision!=expectedRevision)return Result.STALE;
        if(q.condition!=Result.REPAIRED)return q.condition;
        var core=a.team.core();if(core==null)return Result.NO_CORE;
        // Engine main-loop callbacks are synchronous: no drawing/network callback can interleave here.
        for(Cost c:q.costs)if(core.items.get(c.item)<c.amount)return Result.MISSING_MATERIALS;
        if(!RealisticLineDamage.finishRepair(a,b,managed,expectedRevision))return Result.STALE;
        // A thermal trip is ignored in lower modes; preserve an effective manual open after payment.
        if(managed&&a instanceof GatewayNode.GatewayNodeBuild gw){int index=gw.modLinks.indexOf(b.pos());if(index>=0&&index<gw.linkOpen.length)gw.linkOpen[index]=false;}
        for(Cost c:q.costs)core.items.remove(c.item,c.amount);
        BlackstartLinks.markDirty();return Result.REPAIRED;
    }
    public static String describe(Quote q){
        var text=new StringBuilder();for(Cost c:q.costs){if(text.length()>0)text.append(" · ");text.append(c.item.localizedName).append(' ').append(c.amount);}
        return text.toString();
    }
}
