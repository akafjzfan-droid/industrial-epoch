package blackstart.industry;

import arc.Events;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import arc.util.io.*;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.world.Block;
import java.util.*;

/** Industrial boundary: native/managed grids own payment; this port owns only device receipts.
 * No island capacity, frequency or scheduling promise is usable as delivered energy here. */
public abstract class IndustrialPowerPort extends Block {
    public enum SupplyState { DISABLED, NO_DEMAND, UNAVAILABLE, OUTAGE, SUPPLIED }
    /** Powers are per world second; effectiveSeconds includes local timeScale, energy is this interval. */
    public record Observation(int position,long frame,SupplyState state,double requestedPowerPerSecond,
                              double deliveredPowerPerSecond,double receivedEnergy,double effectiveSeconds,double worldSeconds,double satisfaction){}
    private static final Set<PortBuild> ports=Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean installed;private static long frame;
    protected final boolean selfPowered;
    protected boolean showPowerObservation=true;
    public static void install(){
        IndustrialItemTransfers.install();
        if(installed)return;installed=true;
        Events.on(EventType.ResetEvent.class,e->{ports.clear();frame++;});
        Events.on(EventType.WorldLoadEvent.class,e->{
            ports.clear();frame++;
            if(Vars.world!=null)for(var tile:Vars.world.tiles)if(tile.isCenter()&&tile.build instanceof PortBuild b)ports.add(b);
        });
        Events.run(EventType.Trigger.beforeGameUpdate,()->{
            if(Vars.state==null||!Vars.state.isPlaying()||Vars.state.isPaused()||Vars.net!=null&&Vars.net.client())return;
            frame++;
            ports.removeIf(b->b.dead||b.tile==null||Vars.world.build(b.pos())!=b);
            for(var b:ports)b.prepare();
        });
    }
    protected IndustrialPowerPort(String name,double nominalPower){
        super(name);update=true;solid=true;hasPower=true;consumesPower=true;outputsPower=false;
        hasLiquids=true;sync=true;canPickup=false;allowedInPayloads=false;noUpdateDisabled=false;
        selfPowered=nominalPower<=0;
        consumePowerDynamic((float)(nominalPower/60),(PortBuild b)->(float)(b.announcedPower/60));
    }
    public abstract class PortBuild extends Building {
        private double announcedPower,preparedSeconds,worldSeconds;private long preparedFrame=-1,processedFrame=-1;
        // No settled interval exists yet: unavailable observation, with zero spendable work budget.
        private Observation receipt=new Observation(0,-1,SupplyState.UNAVAILABLE,0,0,0,0,0,0);
        protected abstract double demandPower();
        protected abstract void settle(Observation observation);
        public final Observation observation(){return receipt;}
        public final double nominalDemandPower(){return enabled?demandPower():0;}
        private void invalidateReceipt(){receipt=new Observation(pos(),-1,SupplyState.UNAVAILABLE,0,0,0,0,0,0);}
        @Override public void created(){super.created();ports.add(this);invalidateReceipt();}
        @Override public void afterRead(){super.afterRead();ports.add(this);preparedFrame=-1;processedFrame=-1;invalidateReceipt();}
        private void prepare(){
            announcedPower=nominalDemandPower();
            if(!Double.isFinite(announcedPower)||announcedPower<0)throw new IllegalStateException("industrial demand at "+tileX()+","+tileY());
            preparedSeconds=Math.max(0,delta()/60d);worldSeconds=Math.max(0,Time.delta/60d);
            preparedFrame=frame;shouldConsumePower=announcedPower>0;
        }
        @Override public boolean shouldConsume(){return enabled&&announcedPower>0;}
        @Override public final void updateTile(){
            if(Vars.net!=null&&Vars.net.client()||Vars.state!=null&&Vars.state.isPaused())return;
            if(preparedFrame!=frame||processedFrame==frame)return;
            processedFrame=frame;
            if(selfPowered){
                // No grid observation is manufactured here. The device contributes its own
                // effective time budget; the receipt only says that no external power is needed.
                SupplyState selfState=enabled?SupplyState.NO_DEMAND:SupplyState.DISABLED;
                receipt=new Observation(pos(),frame,selfState,0,0,0,enabled?preparedSeconds:0,worldSeconds,enabled?1:0);
                settle(receipt);
                return;
            }
            boolean valid=power!=null&&Float.isFinite(power.status)&&power.graph!=null;
            double fraction=valid?Math.max(0,Math.min(1,power.status)):0;
            double requested=worldSeconds>0?announcedPower*preparedSeconds/worldSeconds:0;
            SupplyState state=!enabled?SupplyState.DISABLED:announcedPower==0?SupplyState.NO_DEMAND:!valid?SupplyState.UNAVAILABLE:fraction==0?SupplyState.OUTAGE:SupplyState.SUPPLIED;
            // The receipt describes the already settled interval. A later disable may stop
            // industrial work, but cannot erase electricity that the grid has already paid.
            double q=announcedPower>0&&valid?fraction:0;
            receipt=meterGridInterval(new Observation(pos(),frame,state,requested,requested*q,announcedPower*preparedSeconds*q,preparedSeconds,worldSeconds,q));
            settle(receipt);
        }
        @Override public void display(Table table){
            super.display(table);
            if(showPowerObservation){
                table.row();table.label(()->IndustrialContent.text("industry.power")+String.format(Locale.ROOT," %.1f / %.1f /s",receipt.deliveredPowerPerSecond,receipt.requestedPowerPerSecond)).left();
                table.row();table.label(()->IndustrialContent.text("industry.supply."+receipt.state.name())).left();
            }
        }
        @Override public void writeSync(Writes w){
            super.writeSync(w);w.b(receipt.state.ordinal());w.d(receipt.requestedPowerPerSecond);w.d(receipt.deliveredPowerPerSecond);
            w.d(receipt.receivedEnergy);w.d(receipt.effectiveSeconds);w.d(receipt.worldSeconds);w.d(receipt.satisfaction);
        }
        @Override public void readSync(Reads r,byte revision){
            super.readSync(r,revision);int status=r.ub();double request=r.d(),delivered=r.d(),energy=r.d(),seconds=r.d(),world=r.d(),q=r.d();
            if(status>=SupplyState.values().length||!Double.isFinite(request)||!Double.isFinite(delivered)||!Double.isFinite(energy)||!Double.isFinite(seconds)||!Double.isFinite(q)
                ||!Double.isFinite(world)||world<0||request<0||delivered<0||delivered>request+1e-6||energy<0||seconds<0||q<0||q>1)
                throw new IllegalArgumentException("invalid industrial receipt at "+pos());
            receipt=new Observation(pos(),-1,SupplyState.values()[status],request,delivered,energy,seconds,world,q);
        }
        /** This device's settled interval: GE, GE per world second, and effective/world seconds.
         * A device with its own native rate adapter can supply its dispatch-time meter here. */
        protected Observation meterGridInterval(Observation standard){return standard;}
    }
}
