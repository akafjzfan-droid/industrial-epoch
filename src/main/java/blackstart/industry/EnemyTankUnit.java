package blackstart.industry;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.IntFloatMap;
import arc.util.Time;
import mindustry.entities.units.WeaponMount;
import mindustry.gen.Unit;
import mindustry.type.unit.TankUnitType;
import mindustry.world.blocks.defense.turrets.Turret;

/** Simple enemy tank: body fixed to hull, small turret follows the mount, barrel recoils. */
public class EnemyTankUnit extends TankUnitType {
    public TextureRegion bodyRegion,hullRegion,turretRegion,barrelRegion,cellRegion;
    public TextureRegion[] upperTreadRegions=new TextureRegion[8],lowerTreadRegions=new TextureRegion[8];
    public float visualScale=1.5f;
    /** Legacy UnitEntity/TankUnit saves have no custom phase; keep a per-id compatibility phase. */
    public static final IntFloatMap legacyPhases=new IntFloatMap();
    public EnemyTankUnit(String name){super(name);constructor=EnemyTankEntity::create;}

    @Override public void load(){
        super.load();
        String atlasName=name.startsWith("blackstart-")?name:"blackstart-"+name;
        bodyRegion=Core.atlas.find(atlasName+"-body");
        hullRegion=Core.atlas.find(atlasName+"-hull");
        for(int i=0;i<8;i++){upperTreadRegions[i]=Core.atlas.find(atlasName+"-upper"+(i+1));lowerTreadRegions[i]=Core.atlas.find(atlasName+"-lower"+(i+1));}
        turretRegion=Core.atlas.find(atlasName+"-turret");
        barrelRegion=Core.atlas.find(atlasName+"-barrel");
        cellRegion=Core.atlas.find(atlasName+"-cell");
    }

    @Override public void draw(Unit unit){
        applyColor(unit);
        if(bodyRegion!=null&&bodyRegion.found())Draw.rect(bodyRegion,unit.x,unit.y,bodyRegion.width*.25f*visualScale,bodyRegion.height*.25f*visualScale,unit.rotation);
        Draw.color();
        if(cellRegion!=null&&cellRegion.found()){
            Draw.color(cellColor(unit));
            Draw.rect(cellRegion,unit.x,unit.y,cellRegion.width*.25f*visualScale,cellRegion.height*.25f*visualScale,unit.rotation);
            Draw.color();
        }
        float phase;
        if(unit instanceof EnemyTankEntity e){
            phase=e.trackPhase;
        }else{
            float forward=unit.vel.x*Mathf.cosDeg(unit.rotation)+unit.vel.y*Mathf.sinDeg(unit.rotation);
            phase=legacyPhases.get(unit.id,0f);
            if(Math.abs(forward)>.01f){phase+=forward*Time.delta*.12f;legacyPhases.put(unit.id,phase);}
        }
        int frame=((int)Math.abs(phase))%8;
        if(phase<0f)frame=(8-frame)%8;
        for(int i=0;i<2;i++){
            TextureRegion region=i==0?upperTreadRegions[frame]:lowerTreadRegions[frame];
            float side=i==0?4.5f:-4.5f;
            if(region!=null&&region.found())Draw.rect(region,unit.x+Angles.trnsx(unit.rotation,0f,side),unit.y+Angles.trnsy(unit.rotation,0f,side),24f,3f,unit.rotation);
        }
        if(unit.mounts!=null&&unit.mounts.length>0){
            WeaponMount mount=unit.mounts[0];
            // Unit weapon local +Y is forward; +X is lateral. Turret world direction:
            float weaponAngle=unit.rotation+mount.rotation;
            if(turretRegion!=null&&turretRegion.found())Draw.rect(turretRegion,unit.x,unit.y,turretRegion.width*.25f*visualScale,turretRegion.height*.25f*visualScale,weaponAngle);
            if(barrelRegion!=null&&barrelRegion.found()){
                float recoil=mount.recoil*1.5f;
                Draw.rect(barrelRegion,unit.x+Angles.trnsx(weaponAngle,-recoil),unit.y+Angles.trnsy(weaponAngle,-recoil),barrelRegion.width*.25f*visualScale,barrelRegion.height*.25f*visualScale,weaponAngle);
            }
        }
    }
}
