package blackstart;

import arc.func.Prov;
import arc.util.Log;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.gen.Building;
import mindustry.world.Block;
import mindustry.world.blocks.power.PowerDiode;

/** The native diode exchanges stored charge between two sides, not arbitrary one-way generation. */
final class EngineeringDiode {
    static void install(){
        if(!(Blocks.diode instanceof PowerDiode block)||block.minfo.mod!=null)return;
        Prov<Building> original=block.buildType;if(original instanceof Factory)return;
        if(original==null||original.getClass().getNestHost()!=Block.class||original.get().getClass()!=PowerDiode.PowerDiodeBuild.class){
            Log.warn("[bs] engineering diode skipped foreign factory: @",block.name);return;
        }
        block.buildType=new Factory(block);block.configurable=true;
    }
    private record Factory(PowerDiode block) implements Prov<Building>{public Building get(){return new DiodeBuild(block);}}
    private static final class DiodeBuild extends PowerDiode.PowerDiodeBuild {
        DiodeBuild(PowerDiode block){block.super();}
        @Override public void buildConfiguration(arc.scene.ui.layout.Table table){super.buildConfiguration(table);EngineeringUi.addEntry(table,this);}
        @Override public void updateTile(){
            if(!EngineeringGrid.active()){super.updateTile();return;}
            if(Vars.net!=null&&Vars.net.client()||Vars.state==null||!Vars.state.isPlaying()||!enabled)return;
            Building back=back(),front=front();
            if(back==null||front==null||back.team!=team||front.team!=team||back.power==null||front.power==null)return;
            if(!EngineeringGrid.supported(back.power.graph)||!EngineeringGrid.supported(front.power.graph)){
                EngineeringPowerGraph.nativeDiodeTransfer(()->super.updateTile());return;
            }
            if(!(back.power.graph instanceof EngineeringPowerGraph from)||!(front.power.graph instanceof EngineeringPowerGraph to)||from==to)return;
            double source=from.getBatteryStored(),target=to.getBatteryStored(),sourceCapacity=from.getTotalBatteryCapacity(),targetCapacity=to.getTotalBatteryCapacity();
            if(sourceCapacity<=0||targetCapacity<=0||source/sourceCapacity<=target/targetCapacity)return;
            double desired=((source+target)/(sourceCapacity+targetCapacity)*targetCapacity-target)/2;
            double discharge=0,charge=0;for(Building b:from.batteries)discharge+=from.dischargeAvailable(b);for(Building b:to.batteries)charge+=to.chargeAvailable(b);
            double transferable=Math.max(0,Math.min(desired,Math.min(discharge,charge)));if(transferable<=1e-6)return;
            double paid=from.useBatteries((float)transferable),accepted=to.chargeBatteries((float)paid);
            // Both budgets were frozen above; only float status quantization can differ.
            if(paid-accepted>.001)throw new IllegalStateException("Engineering diode charge budget changed during transfer");
        }
    }
}
