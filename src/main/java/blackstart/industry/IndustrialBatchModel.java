package blackstart.industry;

/** Pure per-building state and inventory deltas; contains no engine or grid ownership. */
public final class IndustrialBatchModel {
    public enum Reason { DISABLED, OUTPUT_BLOCKED, READY_TO_COMMIT, COOLANT_EMPTY, INPUT_MISSING, NO_POWER, STARTING, WORKING }
    public record State(double readySeconds,double zeroSupplySeconds,boolean batchActive,double workSeconds,long batchesCompleted){
        public static State cold(){return new State(0,0,false,0,0);}
    }
    /** dtSeconds is effective work time; zeroSupplySeconds is kept for old saves and is no longer advanced. */
    public record Input(double dtSeconds,double supplyFraction,boolean enabled,int ore,int coal,double coolant,int iron,int slag,double outageSeconds){
        public Input(double dt,double q,boolean enabled,int ore,int coal,double water,int iron,int slag){this(dt,q,enabled,ore,coal,water,iron,slag,dt);}
    }
    public record Step(State state,int oreDebit,int coalDebit,double coolantDebit,int ironCredit,int slagCredit,Reason reason){}
    public static final int ORE_CAP=30,COAL_CAP=20,IRON_CAP=20,SLAG_CAP=10;
    public static final int ORE_PER_BATCH=3,COAL_PER_BATCH=2;
    public static final double COOLANT_CAP=30,START_SECONDS=8,WORK_SECONDS=2,WATER_PER_BATCH=6;
    public static void validate(State state){
        finite(state.readySeconds,START_SECONDS);finite(state.zeroSupplySeconds,30);finite(state.workSeconds,WORK_SECONDS);
        if(!state.batchActive&&state.workSeconds!=0||state.batchesCompleted<0)throw new IllegalArgumentException("contradictory industrial batch state");
    }
    private static void finite(double v,double max){if(!Double.isFinite(v)||v<0||v>max)throw new IllegalArgumentException("invalid industrial quantity: "+v);}
    private static void validate(Input in){
        finite(in.dtSeconds,Double.MAX_VALUE);finite(in.supplyFraction,Double.MAX_VALUE);finite(in.coolant,COOLANT_CAP);
        finite(in.outageSeconds,Double.MAX_VALUE);
        if(in.ore<0||in.ore>ORE_CAP||in.coal<0||in.coal>COAL_CAP||in.iron<0||in.iron>IRON_CAP||in.slag<0||in.slag>SLAG_CAP)
            throw new IllegalArgumentException("industrial inventory outside per-item capacity");
    }
    private static Reason reason(State s,Input in){
        if(!in.enabled)return Reason.DISABLED;
        if(in.iron>IRON_CAP-2||in.slag>SLAG_CAP-1)return Reason.OUTPUT_BLOCKED;
        if(s.batchActive&&s.workSeconds>=WORK_SECONDS)return Reason.READY_TO_COMMIT;
        if(in.coolant<=1e-9)return Reason.COOLANT_EMPTY;
        if(!s.batchActive&&(in.ore<ORE_PER_BATCH||in.coal<COAL_PER_BATCH))return Reason.INPUT_MISSING;
        if(s.readySeconds<START_SECONDS)return Reason.STARTING;
        if(!s.batchActive&&in.coolant<WATER_PER_BATCH-1e-9)return Reason.COOLANT_EMPTY;
        return Reason.WORKING;
    }
    public static Step step(State state,Input input){
        validate(state);validate(input);
        double ready=state.readySeconds,work=state.workSeconds;
        boolean active=state.batchActive;long count=state.batchesCompleted;
        int ore=input.ore,coal=input.coal,iron=input.iron,slag=input.slag;double water=input.coolant;
        double left=input.dtSeconds*Math.min(1,input.supplyFraction);
        if(!input.enabled){ready=0;left=0;}
        if(input.enabled)for(int transitions=0;transitions<64;transitions++){
            if(active&&work>=WORK_SECONDS-1e-9){
                work=WORK_SECONDS;
                if(iron>IRON_CAP-2||slag>SLAG_CAP-1)break;
                iron+=2;slag++;active=false;work=0;if(count<Long.MAX_VALUE)count++;
            }
            if(left<=1e-12||water<=1e-9||iron>IRON_CAP-2||slag>SLAG_CAP-1||!active&&(ore<ORE_PER_BATCH||coal<COAL_PER_BATCH))break;
            if(ready<START_SECONDS){double used=Math.min(left,START_SECONDS-ready);ready+=used;left-=used;if(left<=1e-12)break;}
            if(!active){
                // A batch is charged only when its full water share is present.
                // Partial liquid may finish an already-paid batch but cannot buy a new one.
                if(water<WATER_PER_BATCH-1e-9)break;
                ore-=ORE_PER_BATCH;coal-=COAL_PER_BATCH;active=true;
            }
            double rate=WATER_PER_BATCH/WORK_SECONDS;
            double used=Math.min(left,Math.min(WORK_SECONDS-work,water/rate));
            work+=used;water-=used*rate;left-=used;
        }
        State next=new State(ready,0,active,work,count);
        Input after=new Input(0,input.supplyFraction,input.enabled,ore,coal,water,iron,slag);
        return new Step(next,input.ore-ore,input.coal-coal,input.coolant-water,iron-input.iron,slag-input.slag,reason(next,after));
    }
    private IndustrialBatchModel(){}
}
