package blackstart.industry;

import arc.Events;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.gen.Call;
import mindustry.type.Item;
import java.io.*;
import java.util.*;

/** Replays committed furnace exports into native client logistics; never crafts or debits on a client. */
public final class IndustrialItemTransfers {
    private static final String CHANNEL="bs05-industrial-item-export-v1";
    private static final int SIZE=35;
    private record Transfer(Building source,Building target,Item item){}
    private static final ArrayDeque<Transfer> pending=new ArrayDeque<>();
    private static boolean installed;
    private IndustrialItemTransfers(){}
    private static boolean client(){return Vars.net!=null&&Vars.net.client();}
    private static void reset(){
        pending.clear();
    }
    public static void install(){
        if(installed)return;installed=true;reset();
        if(Vars.netClient!=null)Vars.netClient.addBinaryPacketHandler(CHANNEL,IndustrialItemTransfers::receive);
        Events.on(EventType.ResetEvent.class,e->reset());
        Events.on(EventType.WorldLoadEvent.class,e->reset());
        Events.run(EventType.Trigger.afterGameUpdate,IndustrialItemTransfers::drain);
    }
    /** Called only after native dump has accepted, delivered and debited one real item. */
    static void committed(ReductionFurnace.FurnaceBuild source,Building target,Item item){
        if(Vars.net==null||!Vars.net.server()||target==null)return;
        try{
            var bytes=new ByteArrayOutputStream(SIZE);var out=new DataOutputStream(bytes);
            out.writeInt(1);out.writeLong(source.exportIdentity);out.writeLong(source.exportCount);
            out.writeInt(source.pos());out.writeShort(source.block.id);out.writeByte(source.team.id);
            out.writeInt(target.pos());out.writeShort(target.block.id);out.writeShort(item.id);
            Call.clientBinaryPacketReliable(CHANNEL,bytes.toByteArray());
        }catch(IOException impossible){throw new UncheckedIOException(impossible);}
    }
    private static void receive(byte[] bytes){
        if(!client()||Vars.state==null||!Vars.state.isPlaying()||bytes==null||bytes.length!=SIZE)return;
        try{
            var in=new DataInputStream(new ByteArrayInputStream(bytes));
            if(in.readInt()!=1)return;
            long stream=in.readLong(),next=in.readLong();
            int sourcePos=in.readInt(),sourceBlock=in.readUnsignedShort(),team=in.readUnsignedByte();
            int targetPos=in.readInt(),targetBlock=in.readUnsignedShort(),itemId=in.readUnsignedShort();
            Building source=Vars.world.build(sourcePos),target=Vars.world.build(targetPos);
            if(itemId>=Vars.content.items().size)return;
            Item item=Vars.content.item(itemId);
            if(!(source instanceof ReductionFurnace.FurnaceBuild furnace)||source.block.id!=sourceBlock||source.team.id!=team
                ||target==null||target.block.id!=targetBlock||target.team.id!=team
                ||item!=IndustrialContent.pigIron&&item!=IndustrialContent.furnaceSlag)return;
            if(!furnace.acceptExport(stream,next))return;
            pending.addLast(new Transfer(source,target,item));
            drain();
        }catch(IOException malformed){/* Packet size and schema are checked before applying anything. */}
    }
    private static void drain(){
        if(!client()||Vars.state==null||!Vars.state.isPlaying()||Vars.state.isPaused())return;
        Set<Building> blocked=Collections.newSetFromMap(new IdentityHashMap<>());
        for(var it=pending.iterator();it.hasNext();){
            Transfer transfer=it.next();Building target=transfer.target;
            // Never replay an old transfer into a replacement at the same coordinates.
            if(target.dead||Vars.world.build(target.pos())!=target||target.team!=transfer.source.team){it.remove();continue;}
            if(blocked.contains(target))continue;
            if(target.acceptItem(transfer.source,transfer.item)){
                target.handleItem(transfer.source,transfer.item);it.remove();
            }else{
                // A slow client may still have the preceding item on this belt. Keep its order
                // and wait for native movement instead of overflowing ConveyorBuild's arrays.
                blocked.add(target);
            }
        }
    }
}
