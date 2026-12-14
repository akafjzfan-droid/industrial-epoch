package blackstart.industry;

import mindustry.content.Liquids;
import mindustry.gen.Building;
import mindustry.type.Liquid;

public final class CoolantPlant extends IndustrialPowerPort {
    public CoolantPlant(String name){super(name,120);size=2;health=240;liquidCapacity=30;outputsLiquid=true;buildType=PlantBuild::new;}
    @Override public void setBars(){super.setBars();removeBar("power");}
    public class PlantBuild extends PortBuild {
        @Override public void draw(){super.draw();IndustrialVisuals.draw(this);}
        @Override protected double demandPower(){return liquids.get(Liquids.water)>1e-6&&liquids.get(IndustrialContent.industrialCoolant)<30-1e-6?120:0;}
        @Override protected void settle(Observation supply){
            if(enabled){
                double amount=Math.min(2*supply.effectiveSeconds()*supply.satisfaction(),Math.min(liquids.get(Liquids.water),Math.max(0,30-liquids.get(IndustrialContent.industrialCoolant))));
                liquids.remove(Liquids.water,(float)amount);liquids.add(IndustrialContent.industrialCoolant,(float)amount);
                dumpLiquid(IndustrialContent.industrialCoolant);
            }
        }
        @Override public boolean acceptLiquid(Building source,Liquid liquid){return liquid==Liquids.water&&liquids.get(liquid)<30;}
        @Override public boolean canDumpLiquid(Building target,Liquid liquid){return liquid==IndustrialContent.industrialCoolant;}
    }
}
