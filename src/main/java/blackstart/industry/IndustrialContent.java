package blackstart.industry;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.TextureRegion;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.gen.Sounds;
import mindustry.entities.bullet.ArtilleryBulletType;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.part.DrawPart;
import mindustry.entities.part.RegionPart;
import mindustry.game.EventType;
import mindustry.type.*;
import mindustry.type.UnitType;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.draw.DrawTurret;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.environment.OreBlock;
import mindustry.world.blocks.storage.StorageBlock;

/** Append-only content, with ordinary vanilla logistics and a stable industrial namespace. */
public final class IndustrialContent {
    public static Item ironOre,pigIron,furnaceSlag,clay,brick,castings,steel;
    public static Liquid industrialCoolant;
    public static OreBlock oreIron,oreClay;
    public static Floor clayGround;
    public static CoolantPlant coolantPlant;
    public static ReductionFurnace reductionFurnace;
    public static BrickKiln brickKiln;
    public static CastingTable castingTable;
    public static SteelFurnace steelFurnace;
    public static WaterCooledGatling waterCooledGatling;
    public static ItemTurret fieldGun,mortar,aaMachineGun;
    public static UnitType lightTrackEnemy;
    public static StorageBlock industrialDepot;
    public static String text(String key){return Core.bundle.get(key,key);}
    public static void load(){
        ironOre=new Item("iron-ore",Color.valueOf("9c6658"));ironOre.hardness=2;
        pigIron=new Item("pig-iron",Color.valueOf("a7a9ac"));
        furnaceSlag=new Item("furnace-slag",Color.valueOf("787060"));
        clay=new Item("clay",Color.valueOf("9c6a49"));clay.hardness=1;
        brick=new Item("brick",Color.valueOf("a64930"));
        castings=new Item("castings",Color.valueOf("8f969c"));
        steel=new Item("steel",Color.valueOf("b0bac0"));
        industrialCoolant=new Liquid("industrial-coolant",Color.valueOf("68c5c5"));industrialCoolant.coolant=false;
        oreIron=new OreBlock("ore-iron",ironOre);oreIron.variants=3;
        // Custom-map generation only: oreDefault feeds the editor's default filter list.
        // Campaign sectors are explicitly left clay-free until the campaign pass.
        oreClay=new OreBlock("ore-clay",clay);oreClay.variants=3;oreClay.oreDefault=false;oreClay.oreScale=24;oreClay.oreThreshold=.82f;
        // Appended after oreClay: keep the legacy ore registration/id for old maps/saves.
        clayGround=new Floor("clay-ground");clayGround.variants=3;clayGround.itemDrop=clay;clayGround.supportsOverlay=true;
        // Native default OreFilter may replace authored/native ores while loading a map.
        // Automatic iron is added separately, after those filters, only on free ground.
        oreIron.oreDefault=false;oreIron.oreScale=24;oreIron.oreThreshold=.83f;
        coolantPlant=new CoolantPlant("coolant-plant");coolantPlant.requirements(Category.crafting,ItemStack.with(Items.copper,60,Items.lead,40,Items.graphite,20));
        reductionFurnace=new ReductionFurnace("reduction-furnace");reductionFurnace.requirements(Category.crafting,ItemStack.with(Items.copper,120,Items.lead,80,Items.graphite,60,Items.silicon,40));
        brickKiln=new BrickKiln("brick-kiln");brickKiln.requirements(Category.crafting,ItemStack.with(Items.copper,80,Items.lead,60,Items.graphite,30));
        castingTable=new CastingTable("casting-table");castingTable.requirements(Category.crafting,ItemStack.with(Items.copper,70,Items.lead,50,Items.graphite,30));
        steelFurnace=new SteelFurnace("steel-furnace");steelFurnace.requirements(Category.crafting,ItemStack.with(Items.copper,90,Items.lead,70,Items.graphite,30,brick,20,castings,10));
        // Early industrial turrets: placeholder art is generated only when external sprites are absent.
        BasicBulletType gatlingRound=new BasicBulletType(7f,8f);
        gatlingRound.width=4f;gatlingRound.height=7f;gatlingRound.lifetime=20f;
        waterCooledGatling=new WaterCooledGatling("water-cooled-gatling");
        waterCooledGatling.size=2;waterCooledGatling.health=380;waterCooledGatling.range=120f;waterCooledGatling.reload=5f;
        waterCooledGatling.maxAmmo=80;waterCooledGatling.ammoPerShot=1;waterCooledGatling.targetAir=false;waterCooledGatling.targetGround=true;
        waterCooledGatling.rotateSpeed=8f;waterCooledGatling.inaccuracy=4f;waterCooledGatling.recoil=.5f;waterCooledGatling.recoils=2;waterCooledGatling.recoilTime=5f;waterCooledGatling.shootX=0f;waterCooledGatling.shootY=6.75f;waterCooledGatling.shootEffect=Fx.shootSmall;waterCooledGatling.ammoUseEffect=Fx.none;waterCooledGatling.smokeEffect=Fx.shootSmallSmoke;
        waterCooledGatling.ammo(Items.copper,gatlingRound);
        waterCooledGatling.requirements(Category.turret,ItemStack.with(Items.copper,60,Items.lead,40,Items.graphite,20,steel,5));
        configureTurretArt(waterCooledGatling,"water-cooled-gatling");

        BasicBulletType fieldShell=new BasicBulletType(12f,110f);
        fieldShell.width=8f;fieldShell.height=10f;fieldShell.lifetime=24f;
        fieldShell.pierce=true;fieldShell.pierceCap=3;fieldShell.pierceDamageFactor=.65f;fieldShell.buildingDamageMultiplier=1.3f;
        fieldShell.hitEffect=Fx.hitBulletBig;fieldShell.hitSound=Sounds.explosionDull;fieldShell.hitSoundVolume=.55f;
        fieldGun=new FieldGun("field-gun");
        fieldGun.size=3;fieldGun.health=650;fieldGun.range=280f;fieldGun.reload=90f;fieldGun.maxAmmo=20;
        fieldGun.ammoPerShot=1;fieldGun.targetAir=false;fieldGun.targetGround=true;fieldGun.rotateSpeed=1.8f;fieldGun.inaccuracy=.8f;
        fieldGun.recoil=2f;fieldGun.recoils=1;fieldGun.recoilTime=28f;fieldGun.shootCone=3f;fieldGun.shootX=0f;fieldGun.shootY=10f;fieldGun.shootEffect=Fx.shootBig;fieldGun.ammoUseEffect=Fx.none;fieldGun.smokeEffect=Fx.shootSmokeDisperse;fieldGun.shootSound=Sounds.shootArtillery;fieldGun.shootSoundVolume=.9f;fieldGun.shake=0f;
        fieldGun.ammo(steel,fieldShell);
        fieldGun.requirements(Category.turret,ItemStack.with(Items.copper,140,Items.lead,100,steel,80,brick,20));
        configureTurretArt(fieldGun,"field-gun");

        ArtilleryBulletType mortarShell=new ArtilleryBulletType(2.2f,60f);
        mortarShell.width=6f;mortarShell.height=8f;mortarShell.lifetime=120f;
        mortarShell.splashDamage=55f;mortarShell.splashDamageRadius=48f;
        mortarShell.collidesAir=false;mortarShell.collidesGround=true;mortarShell.collidesTiles=true;mortarShell.hitEffect=Fx.blastExplosion;
        mortar=new ItemTurret("mortar");
        mortar.size=3;mortar.health=520;mortar.range=340f;mortar.minRange=96f;mortar.drawMinRange=true;
        mortar.reload=150f;mortar.maxAmmo=12;mortar.ammoPerShot=1;mortar.targetAir=false;mortar.targetGround=true;
        mortar.rotateSpeed=1.2f;mortar.inaccuracy=2f;mortar.recoil=1.25f;mortar.recoils=1;mortar.recoilTime=18f;mortar.shootX=0f;mortar.shootY=6f;mortar.shootEffect=Fx.shootBigSmoke2;mortar.ammoUseEffect=Fx.none;mortar.smokeEffect=Fx.shootSmokeDisperse;
        mortar.ammo(steel,mortarShell);
        mortar.requirements(Category.turret,ItemStack.with(Items.copper,120,Items.lead,80,steel,60,brick,30));
        configureTurretArt(mortar,"mortar");

        BasicBulletType aaRound=new BasicBulletType(10f,9f);
        aaRound.width=3f;aaRound.height=6f;aaRound.lifetime=24f;aaRound.collidesAir=true;aaRound.collidesGround=false;
        aaMachineGun=new AAMachineGun("aa-machine-gun");
        aaMachineGun.size=2;aaMachineGun.health=360;aaMachineGun.range=220f;aaMachineGun.reload=4f;aaMachineGun.maxAmmo=120;
        aaMachineGun.ammoPerShot=1;aaMachineGun.targetAir=true;aaMachineGun.targetGround=false;aaMachineGun.targetBlocks=false;
        aaMachineGun.rotateSpeed=10f;aaMachineGun.inaccuracy=2f;aaMachineGun.recoil=.5f;aaMachineGun.recoils=2;aaMachineGun.recoilTime=4f;aaMachineGun.shootX=0f;aaMachineGun.shootY=6.5f;aaMachineGun.shootEffect=Fx.none;aaMachineGun.ammoUseEffect=Fx.none;aaMachineGun.smokeEffect=Fx.shootSmallSmoke;
        aaMachineGun.ammo(Items.copper,aaRound);
        aaMachineGun.requirements(Category.turret,ItemStack.with(Items.copper,70,Items.lead,50,Items.graphite,30,steel,10));
        configureTurretArt(aaMachineGun,"aa-machine-gun");

        // Test-only enemy tank prototype; all values are provisional, not a balance decision.
        lightTrackEnemy=new EnemyTankUnit("light-track-enemy");
        lightTrackEnemy.health=320f;lightTrackEnemy.speed=.95f;lightTrackEnemy.hitSize=14f;lightTrackEnemy.armor=2f;
        lightTrackEnemy.rotateSpeed=2f;lightTrackEnemy.targetGround=true;lightTrackEnemy.targetAir=false;lightTrackEnemy.faceTarget=true;lightTrackEnemy.aiController=mindustry.ai.types.GroundAI::new;
        BasicBulletType tankRound=new BasicBulletType(8f,12f);tankRound.width=3f;tankRound.height=6f;tankRound.lifetime=28f;tankRound.shootEffect=Fx.shootSmall;tankRound.smokeEffect=Fx.shootSmallSmoke;
        var tankGun=new TankMachineGun("light-track-enemy-gun");
        tankGun.bullet=tankRound;tankGun.reload=36f;tankGun.rotate=true;tankGun.autoTarget=true;tankGun.targetInterval=20f;
        tankGun.mirror=false;tankGun.x=0f;tankGun.y=0f;tankGun.shootX=0f;tankGun.shootY=8.25f;tankGun.recoil=1.2f;tankGun.recoils=1;tankGun.recoilTime=6f;tankGun.shootCone=8f;
        lightTrackEnemy.weapons.add(tankGun);

        // Steel now has its own named furnace and item sprite, loaded by the native atlas path.
        industrialDepot=new StorageBlock("industrial-depot");industrialDepot.size=2;industrialDepot.health=400;industrialDepot.itemCapacity=600;industrialDepot.coreMerge=false;
        industrialDepot.requirements(Category.effect,ItemStack.with(Items.copper,40,Items.lead,30,pigIron,30,furnaceSlag,15,brick,20,castings,10));
        for(var block:new mindustry.world.Block[]{coolantPlant,reductionFurnace,industrialDepot,brickKiln,castingTable,steelFurnace,waterCooledGatling,fieldGun,mortar,aaMachineGun})block.alwaysUnlocked=true;
        EnemyTankEntity.ensureRegistered();
        IndustrialOreGeneration.install();
        blackstart.campaign.BlackstartCampaign.install();
        blackstart.steam.SteamContent.load();
        blackstart.electric.ElectricContent.load();
    }
    private static void configureTurretArt(ItemTurret turret,String name){
        var drawer=new IndustrialTurretDrawer();
        var barrel=new RegionPart("-barrel");
        barrel.progress=DrawPart.PartProgress.recoil;
        barrel.moveX=-turret.recoil;
        barrel.rotation=90f;
        barrel.turretShading=true;
        drawer.parts.add(barrel);
        turret.drawer=drawer;
        if(Core.atlas!=null)loadTurretArt(turret,name);
        Events.on(EventType.ClientLoadEvent.class,event->loadTurretArt(turret,name));
    }
    private static void loadTurretArt(ItemTurret turret,String name){
        if(Core.atlas==null)return;
        var top=Core.atlas.find("blackstart-"+name+"-turret");
        var base=Core.atlas.find("blackstart-"+name+"-base");
        var icon=Core.atlas.find("blackstart-"+name);
        if(top.found())turret.region=top;
        if(turret.drawer instanceof DrawTurret drawer){
            if(base.found()){drawer.base=base;drawer.preview=base;}
        }
        if(icon.found()){turret.uiIcon=icon;turret.fullIcon=icon;}
        for(var part:((DrawTurret)turret.drawer).parts){
            if(part instanceof RegionPart rp){
                var barrel=Core.atlas.find("blackstart-"+name+"-barrel");
                if(barrel.found())rp.regions=new TextureRegion[]{barrel};
            }
        }
    }
    private IndustrialContent(){}
}
