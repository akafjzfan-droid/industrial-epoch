package blackstart.industry;

import mindustry.content.Fx;
import mindustry.entities.units.WeaponMount;
import mindustry.gen.Unit;
import mindustry.type.Weapon;

/** Small unit gun with one original casing per actual shot and a receiver-side port. */
public class TankMachineGun extends Weapon {
    public TankMachineGun(String name){super(name);}
    @Override public void update(Unit unit,WeaponMount mount){
        int before=mount.totalShots;
        super.update(unit,mount);
        if(mount.totalShots>before)CasingFx.spawn(Fx.casing1,unit.x,unit.y,unit.rotation+mount.rotation,-3f,-2.625f,1f);
    }
}
