package blackstart.industry;

import mindustry.content.Fx;
import mindustry.entities.bullet.BulletType;
import mindustry.world.blocks.defense.turrets.ItemTurret;

/** Field gun variant: receiver-side visual casing, no gameplay change. */
public class FieldGun extends ItemTurret {
    public FieldGun(String name){super(name);}
    public class FieldGunBuild extends ItemTurretBuild {
        @Override protected void shoot(BulletType type){
            super.shoot(type);
            CasingFx.spawn(Fx.casing2,x,y,rotation,-3.75f,-.75f,1f);
        }
    }
}
