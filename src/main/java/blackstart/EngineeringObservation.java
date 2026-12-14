package blackstart;

import java.io.*;
import java.util.*;

/** Observation-only extension of the existing nonce/epoch-bound telemetry envelope. */
final class EngineeringObservation {
    private static final int MAGIC=0x454e4732,MAX_ROWS=4096;
    static void write(DataOutput out)throws IOException{
        var rows=EngineeringProtection.observations();int count=Math.min(MAX_ROWS,rows.size());out.writeInt(MAGIC);out.writeInt(count);
        for(int i=0;i<count;i++){
            var r=rows.get(i);var s=r.snapshot();out.writeInt(r.from());out.writeInt(r.to());out.writeInt(r.blockFrom());out.writeInt(r.blockTo());out.writeInt(r.team());out.writeBoolean(r.managed());
            out.writeDouble(s.heat());out.writeDouble(s.flow());out.writeDouble(s.limit());out.writeDouble(s.cooldown());out.writeInt(s.attempts());out.writeByte((s.tripped()?1:0)|(s.locked()?2:0)|(s.enabled()?4:0));
        }
    }
    static List<EngineeringProtection.Observation> read(DataInput in)throws IOException{
        if(in.readInt()!=MAGIC)throw new IOException("engineering observation magic");int count=in.readInt();if(count<0||count>MAX_ROWS)throw new IOException("engineering observation count");
        List<EngineeringProtection.Observation> rows=new ArrayList<>();Set<String> keys=new HashSet<>();
        for(int i=0;i<count;i++){
            int a=in.readInt(),b=in.readInt(),blockA=in.readInt(),blockB=in.readInt(),team=in.readInt();boolean managed=in.readBoolean();
            double heat=in.readDouble(),flow=in.readDouble(),limit=in.readDouble(),cool=in.readDouble();int tries=in.readInt(),flags=in.readUnsignedByte();
            if(a==b||!managed&&a>b||blockA<0||blockB<0||team<0||team>255||!valid(heat,100)||!valid(flow,1e15)||!valid(limit,1e15)||!valid(cool,1e9)||tries<0||tries>1||flags>7||(flags&2)!=0&&(flags&1)==0
                ||!keys.add(managed+":"+a+":"+b))throw new IOException("engineering observation record="+i);
            rows.add(new EngineeringProtection.Observation(a,b,blockA,blockB,team,managed,new EngineeringProtection.Snapshot(heat,flow,limit,cool,tries,(flags&1)!=0,(flags&2)!=0,(flags&4)!=0,"remote")));
        }
        return rows;
    }
    private static boolean valid(double value,double maximum){return Double.isFinite(value)&&value>=0&&value<=maximum;}
}
