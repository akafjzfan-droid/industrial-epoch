package blackstart.industry;

import arc.scene.ui.layout.Table;
import arc.util.io.*;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.gen.Building;
import mindustry.type.*;
import blackstart.industry.IndustrialBatchModel.*;

public final class ReductionFurnace extends IndustrialPowerPort {
    public ReductionFurnace(String name){
        super(name,0);size=3;health=600;hasItems=true;itemCapacity=30;liquidCapacity=30;buildType=FurnaceBuild::new;
        showPowerObservation=false;
    }
    @Override public boolean outputsItems(){return true;}
    @Override public void setBars(){super.setBars();removeBar("power");}
    public class FurnaceBuild extends PortBuild {
        @Override public void draw(){super.draw();IndustrialVisuals.draw(this);}
        public State batch=State.cold();private Reason reason=Reason.INPUT_MISSING;
        private boolean recordingDump;private Building dumpTarget;
        // Identity/count are persisted so a joining world snapshot is an export checkpoint.
        long exportIdentity=java.util.concurrent.ThreadLocalRandom.current().nextLong(),exportCount;
        private long receivedExports;private boolean identityKnown,readingSync;
        // Industrial coolant is accepted only while the old tank inventory is being drained.
        // The budget is persisted in revision 3 so a resave cannot turn an upgraded furnace
        // into a brand-new one or reset the remaining old-liquid allowance.
        private double legacyCoolantBudget;
        private double liquidCarry;
        boolean acceptExport(long identity,long count){
            if(count<=0||identityKnown&&identity!=exportIdentity||count<=receivedExports)return false;
            if(!identityKnown){exportIdentity=identity;identityKnown=true;}
            receivedExports=count;return true;
        }
        private double legacyAvailable(){
            return legacyCoolantBudget>1e-9?Math.min(liquids.get(IndustrialContent.industrialCoolant),legacyCoolantBudget):0;
        }
        private double processLiquid(){
            return Math.max(0,Math.min(IndustrialBatchModel.COOLANT_CAP,liquids.get(Liquids.water)+legacyAvailable()+liquidCarry));
        }
        private double totalLiquid(){
            return liquids.get(Liquids.water)+liquids.get(IndustrialContent.industrialCoolant);
        }
        public Reason reason(){return reason;}
        public double legacyBudgetForTest(){return legacyCoolantBudget;}
        private String reasonText(){
            if(reason==Reason.OUTPUT_BLOCKED)return IndustrialContent.text(items.get(IndustrialContent.furnaceSlag)>=10?"industry.slagBlocked":"industry.ironBlocked");
            return IndustrialContent.text("industry.reason."+reason.name());
        }
        private Input input(double seconds,double q){return input(seconds,q,0);}
        private Input input(double seconds,double q,double outageSeconds){return new Input(seconds,q,enabled,
            items.get(IndustrialContent.ironOre),items.get(Items.coal),processLiquid(),
            items.get(IndustrialContent.pigIron),items.get(IndustrialContent.furnaceSlag),outageSeconds);}
        @Override protected double demandPower(){return 0;}
        @Override protected void settle(Observation supply){
            double before=processLiquid();
            var result=IndustrialBatchModel.step(batch,input(supply.effectiveSeconds(),supply.satisfaction(),0));
            items.remove(IndustrialContent.ironOre,result.oreDebit());items.remove(Items.coal,result.coalDebit());
            double debit=Math.max(0,Math.min(result.coolantDebit(),before));
            if(legacyCoolantBudget>0&&debit>0){
                double use=Math.min(debit,Math.min(liquids.get(IndustrialContent.industrialCoolant),legacyCoolantBudget));
                if(use>0){
                    liquids.remove(IndustrialContent.industrialCoolant,(float)use);
                    legacyCoolantBudget=Math.max(0,legacyCoolantBudget-use);
                    debit-=use;
                }
            }
            if(debit>0)liquids.remove(Liquids.water,(float)debit);
            double actual=liquids.get(Liquids.water)+legacyAvailable();
            double carry=(before-result.coolantDebit())-actual;
            liquidCarry=Math.max(-0.0001,Math.min(0.0001,carry));
            items.add(IndustrialContent.pigIron,result.ironCredit());items.add(IndustrialContent.furnaceSlag,result.slagCredit());
            batch=result.state();reason=result.reason();
            blackstart.campaign.FoundryChapter.produced(this,IndustrialContent.pigIron,result.ironCredit());
            blackstart.campaign.FoundryChapter.produced(this,IndustrialContent.furnaceSlag,result.slagCredit());
            if(enabled){dump(IndustrialContent.pigIron);dump(IndustrialContent.furnaceSlag);}
        }
        @Override public boolean acceptItem(Building source,Item item){return item==IndustrialContent.ironOre?items.get(item)<30:item==Items.coal&&items.get(item)<20;}
        @Override public boolean canDump(Building target,Item item){
            boolean accepted=super.canDump(target,item);
            if(recordingDump&&accepted)dumpTarget=target;
            return accepted;
        }
        @Override public boolean dump(Item item){
            if(mindustry.Vars.net!=null&&mindustry.Vars.net.client())return false;
            dumpTarget=null;recordingDump=true;
            boolean exported;
            try{exported=super.dump(item);}finally{recordingDump=false;}
            if(exported&&(item==IndustrialContent.pigIron||item==IndustrialContent.furnaceSlag)){
                exportCount=Math.incrementExact(exportCount);
                IndustrialItemTransfers.committed(this,dumpTarget,item);
            }
            return exported;
        }
        @Override public int getMaximumAccepted(Item item){return item==IndustrialContent.ironOre?30:item==Items.coal?20:item==IndustrialContent.pigIron?20:item==IndustrialContent.furnaceSlag?10:0;}
        @Override public boolean acceptLiquid(Building source,Liquid liquid){
            if(liquid==Liquids.water)return totalLiquid()<IndustrialBatchModel.COOLANT_CAP-1e-9;
            if(liquid==IndustrialContent.industrialCoolant&&legacyCoolantBudget>1e-9)
                return totalLiquid()<IndustrialBatchModel.COOLANT_CAP-1e-9&&liquids.get(liquid)<legacyCoolantBudget-1e-9;
            return false;
        }
        @Override public boolean canDumpLiquid(Building to,Liquid liquid){return false;}
        @Override public byte version(){return 3;}
        @Override public void write(Writes w){
            super.write(w);
            w.d(batch.readySeconds());w.d(batch.zeroSupplySeconds());w.bool(batch.batchActive());w.d(batch.workSeconds());w.l(batch.batchesCompleted());
            w.d(liquidCarry);w.d(legacyCoolantBudget);w.l(exportIdentity);w.l(exportCount);
        }
        @Override public void read(Reads r,byte revision){
            super.read(r,revision);
            if(revision<0||revision>3)throw new IllegalArgumentException("unsupported furnace revision "+revision+" at "+pos());
            State next;double carry=0,legacy=0;long identity=exportIdentity,count=0;
            if(revision==0){
                next=State.cold();
            }else{
                double ready=r.d(),zero=r.d();boolean active=r.bool();double work=r.d();long completed=r.l();
                carry=r.d();
                if(revision>=3)legacy=r.d();
                identity=revision>=2?r.l():exportIdentity;
                count=revision>=2?r.l():0;
                if(revision<3){
                    // Every old revision used a 6 second work budget; map by progress
                    // fraction even when the old value is already <= the new 2 second max.
                    work=work*IndustrialBatchModel.WORK_SECONDS/6.0;
                    if(work>=IndustrialBatchModel.WORK_SECONDS-1e-9)work=IndustrialBatchModel.WORK_SECONDS;
                    zero=0;
                    legacy=Math.max(0,Math.min(IndustrialBatchModel.COOLANT_CAP,liquids.get(IndustrialContent.industrialCoolant)));
                }
                next=new State(ready,zero,active,work,completed);
            }
            if(count<0)throw new IllegalArgumentException("invalid furnace export count at "+pos());
            if(!Double.isFinite(carry)||Math.abs(carry)>0.0001)throw new IllegalArgumentException("invalid furnace liquid residual at "+pos());
            if(!Double.isFinite(legacy)||legacy<0||legacy>IndustrialBatchModel.COOLANT_CAP)throw new IllegalArgumentException("invalid furnace legacy liquid at "+pos());
            try{IndustrialBatchModel.validate(next);}catch(IllegalArgumentException invalid){throw new IllegalArgumentException("invalid furnace state at "+tileX()+","+tileY(),invalid);}
            batch=next;liquidCarry=carry;legacyCoolantBudget=legacy;reason=Reason.INPUT_MISSING;
            // Ordinary block snapshots use an unreliable channel and may belong to a
            // demolished furnace at this position. Only a full world read establishes
            // an export checkpoint; a newly built client binds its first reliable export.
            if(!readingSync){exportIdentity=identity;exportCount=count;receivedExports=count;identityKnown=revision>=2;}
        }
        @Override public void writeSync(Writes w){super.writeSync(w);w.b(reason.ordinal());}
        @Override public void readSync(Reads r,byte revision){
            readingSync=true;
            try{super.readSync(r,revision);}finally{readingSync=false;}
            int value=r.ub();
            if(value>=Reason.values().length)throw new IllegalArgumentException("invalid furnace reason at "+pos());
            reason=Reason.values()[value];
        }
        @Override public void display(Table table){
            super.display(table);table.row();table.label(this::reasonText).left();
            table.row();table.label(()->String.format(java.util.Locale.ROOT,IndustrialContent.text("industry.progress"),batch.readySeconds(),batch.workSeconds(),batch.batchActive()?1:0)).left();
            table.row();table.label(()->String.format(java.util.Locale.ROOT,IndustrialContent.text("industry.stock"),items.get(IndustrialContent.ironOre),items.get(Items.coal),
                liquids.get(Liquids.water),liquids.get(IndustrialContent.industrialCoolant),items.get(IndustrialContent.pigIron),items.get(IndustrialContent.furnaceSlag))).left();
            table.row();table.label(()->IndustrialContent.text("industry.rate")).left();
        }
    }
}
