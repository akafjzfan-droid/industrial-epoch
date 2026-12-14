package blackstart.industry;

import mindustry.content.Fx;
import mindustry.content.Liquids;
import mindustry.entities.bullet.BulletType;
import mindustry.world.blocks.defense.turrets.ItemTurret;

/** Optional water coolant raises the gatling's cyclic rate and therefore its ammo use. */
public class WaterCooledGatling extends ItemTurret {
    public float waterUse=0.12f;
    public float waterBoost=2f;

    public WaterCooledGatling(String name){
        super(name);
        hasLiquids=true;
        liquidCapacity=60f;
    }

    public class WaterCooledGatlingBuild extends ItemTurretBuild {
        public boolean cooled(){
            return liquids!=null&&liquids.get(Liquids.water)>0.001f;
        }
        @Override public boolean acceptLiquid(mindustry.gen.Building source,mindustry.type.Liquid liquid){
            return liquid==Liquids.water&&liquids.get(Liquids.water)<liquidCapacity;
        }
        @Override protected void shoot(BulletType type){
            super.shoot(type);
            CasingFx.spawn(Fx.casing1,x,y,rotation,-1.0f,-1.5f,1f);
        }
        @Override public void updateTile(){
            int before=totalShots;
            // Water only accelerates an already-engaged turret. It is not a passive drain.
            if(cooled()&&hasAmmo()&&isShooting())reloadCounter+=delta()*(waterBoost-1f);
            super.updateTile();
            if(cooled()&&totalShots>before)liquids.remove(Liquids.water,waterUse/12f);
        }
    }
}
