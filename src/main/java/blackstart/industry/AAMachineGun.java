package blackstart.industry;

import arc.math.Angles;
import mindustry.content.Fx;
import mindustry.entities.Mover;
import mindustry.entities.bullet.BulletType;
import mindustry.world.blocks.defense.turrets.ItemTurret;

/** Alternates the two visual muzzle positions without changing ammo or target logic. */
public class AAMachineGun extends ItemTurret {
    public float muzzleForward=6.5f,sideTop=0.5f,sideBottom=-0.75f;

    public AAMachineGun(String name){super(name);}

    public class AAMachineGunBuild extends ItemTurretBuild {
        private boolean right;
        private float currentSide;
        @Override protected void shoot(BulletType type){
            currentSide=right?sideTop:sideBottom;
            float casingSide=right?1f:-.75f;
            right=!right;
            super.shoot(type);
            float mx=x+Angles.trnsx(rotation,muzzleForward,currentSide);
            float my=y+Angles.trnsy(rotation,muzzleForward,currentSide);
            Fx.shootSmall.at(mx,my,rotation);
            CasingFx.spawn(Fx.casing1,x,y,rotation,-1.75f,casingSide,casingSide>0?-1f:1f);
        }
        @Override protected void bullet(BulletType type,float x,float y,float angle,Mover mover){
            super.bullet(type,x+currentSide,y,angle,mover);
        }
    }
}
