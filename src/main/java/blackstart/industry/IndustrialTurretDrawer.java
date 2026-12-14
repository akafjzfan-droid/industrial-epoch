package blackstart.industry;

import arc.graphics.g2d.Draw;
import mindustry.world.blocks.defense.turrets.Turret;
import mindustry.world.draw.DrawTurret;

/** DrawTurret keeps the base fixed; this variant leaves the barrel part to provide recoil. */
public class IndustrialTurretDrawer extends DrawTurret {
    @Override
    public void drawTurret(Turret turret,Turret.TurretBuild build){
        if(turret.region.found())Draw.rect(turret.region,build.x,build.y,build.drawrot()+90f);
    }
}
