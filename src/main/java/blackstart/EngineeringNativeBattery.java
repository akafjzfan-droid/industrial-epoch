package blackstart;

import arc.func.Prov;
import arc.scene.ui.layout.Table;
import arc.util.Log;
import mindustry.content.Blocks;
import mindustry.gen.Building;
import mindustry.world.Block;
import mindustry.world.blocks.power.Battery;

/** Adds a native battery readout without adding saved fields or a second energy ledger. */
final class EngineeringNativeBattery {
    static void install(){
        for(Block value:new Block[]{Blocks.battery,Blocks.batteryLarge}){
            if(!(value instanceof Battery block)||block.minfo.mod!=null)continue;
            Prov<Building> original=block.buildType;if(original instanceof Factory)continue;
            if(original==null||original.getClass().getNestHost()!=Block.class||original.get().getClass()!=Battery.BatteryBuild.class){Log.warn("[bs] engineering battery skipped foreign factory: @",block.name);continue;}
            block.buildType=new Factory(block);block.configurable=true;
        }
    }
    private record Factory(Battery block) implements Prov<Building>{public Building get(){return new BatteryBuild(block);}}
    private static final class BatteryBuild extends Battery.BatteryBuild{
        BatteryBuild(Battery block){block.super();}
        @Override public void buildConfiguration(Table table){super.buildConfiguration(table);EngineeringUi.addEntry(table,this);}
    }
}
