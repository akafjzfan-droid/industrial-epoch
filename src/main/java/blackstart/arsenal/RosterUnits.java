package blackstart.arsenal;

import mindustry.ai.UnitCommand;
import mindustry.content.Fx;
import mindustry.entities.abilities.RepairFieldAbility;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.bullet.BombBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.gen.Sounds;
import mindustry.gen.TankUnit;
import mindustry.gen.UnitEntity;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.type.weapons.RepairBeamWeapon;
import mindustry.world.meta.BlockFlag;

/** Serpulo vehicles. All ranges are world units and reloads are simulation ticks. */
public final class RosterUnits {
    private RosterUnits() {}

    public static void load() {
        loadArmor();
        loadAircraft();
        loadService();
    }

    private static UnitType tracked(String id, float hp, float armor, float speed, float hitSize) {
        var unit = new UnitType(id);
        unit.constructor = TankUnit::create;
        unit.omniMovement = false;
        unit.rotateMoveFirst = true;
        unit.squareShape = true;
        unit.targetAir = false;
        unit.alwaysUnlocked = true;
        unit.health = hp;
        unit.armor = armor;
        unit.speed = speed;
        unit.hitSize = hitSize;
        return unit;
    }

    private static BasicBulletType shell(float speed, float damage, float lifetime, float size) {
        var round = new BasicBulletType(speed, damage);
        round.lifetime = lifetime;
        round.width = size;
        round.height = size * 1.5f;
        round.keepVelocity = false;
        return round;
    }

    private static void explosive(BasicBulletType round, float damage, float radius) {
        round.splashDamage = damage;
        round.splashDamageRadius = radius;
        round.hitEffect = Fx.blastExplosion;
    }

    private static Weapon cannon(UnitType unit, BasicBulletType round, float muzzle, float reload) {
        var mount = new Weapon(unit.name + "-mount");
        mount.mirror = false;
        mount.rotate = true;
        mount.x = 0;
        mount.y = 0;
        mount.shootY = muzzle;
        mount.reload = reload;
        mount.shootSound = Sounds.shootArtillery;
        round.collidesAir = false;
        mount.bullet = round;
        unit.weapons.add(mount);
        return mount;
    }

    private static void loadArmor() {
        var cruiser = tracked("armor-3", 1150, 9, 0.76f, 18);
        cruiser.rotateSpeed = 3.2f;
        var shot = shell(5.2f, 69, 37, 6);
        var turret = cannon(cruiser, shot, 9, 24);
        turret.rotateSpeed = 4.2f;

        var assault = tracked("armor-4", 7700, 17, 0.43f, 23);
        assault.rotateSpeed = 2.0f;
        var siegeShell = shell(5f, 206, 53, 9);
        explosive(siegeShell, 102, 33);
        siegeShell.buildingDamageMultiplier = 1.65f;
        var casemate = cannon(assault, siegeShell, 11, 62);
        casemate.rotationLimit = 48;
        casemate.rotateSpeed = 3;

        var heavy = tracked("armor-5", 24500, 31, 0.37f, 30);
        heavy.rotateSpeed = 1.8f;
        var heavyShell = shell(5.5f, 235, 46, 11);
        explosive(heavyShell, 140, 32);
        var heavyTurret = cannon(heavy, heavyShell, 14, 53);
        heavyTurret.rotateSpeed = 2.5f;
        heavyTurret.shoot.shots = 2;
        heavyTurret.shoot.shotDelay = 8;
        heavyTurret.shootSound = Sounds.shootReign;
    }

    private static UnitType plane(String id, float hp, float armor, float speed, float size) {
        var unit = new UnitType(id);
        unit.constructor = UnitEntity::create;
        unit.flying = true;
        unit.omniMovement = false;
        unit.wobble = false;
        unit.alwaysUnlocked = true;
        unit.health = hp;
        unit.armor = armor;
        unit.hitSize = size;
        unit.speed = speed;
        unit.accel = 0.08f;
        unit.drag = 0.05f;
        unit.engineSize = 0;
        unit.useEngineElevation = false;
        return unit;
    }

    // Fixed gun housings and the bomb bay are integral to each airframe sprite.
    private static Weapon aircraftWeapon(UnitType unit, BasicBulletType round, float reload, float muzzle) {
        var weapon = new Weapon();
        weapon.showStatSprite = false;
        weapon.x = 0;
        weapon.y = 0;
        weapon.shootY = muzzle;
        weapon.mirror = false;
        weapon.bullet = round;
        weapon.reload = reload;
        weapon.shootSound = Sounds.shootSalvo;
        round.collidesAir = unit.targetAir;
        round.collidesGround = unit.targetGround;
        if (!unit.targetGround) {
            round.collidesTiles = false;
            round.targetBlocks = false;
        }
        unit.weapons.add(weapon);
        return weapon;
    }

    private static void loadAircraft() {
        var patrol = plane("air-1", 92, 0, 2.55f, 10);
        patrol.rotateSpeed = 6;
        aircraftWeapon(patrol, shell(4.5f, 11f, 26, 3), 12, 4);

        var interceptor = plane("air-2", 310, 2, 3.12f, 14);
        interceptor.rotateSpeed = 7;
        interceptor.targetGround = false;
        var machineGuns = aircraftWeapon(interceptor, shell(6f, 18, 29, 4), 19, 5);
        machineGuns.shoot.shots = 3;
        machineGuns.shoot.shotDelay = 3;

        var attacker = plane("air-3", 850, 6, 1.85f, 19);
        attacker.rotateSpeed = 4.8f;
        attacker.targetAir = false;
        var cannonShell = shell(5f, 44, 34, 6);
        explosive(cannonShell, 28, 21);
        aircraftWeapon(attacker, cannonShell, 19, 7);

        var fighter = plane("air-4", 6300, 14, 1.65f, 24);
        fighter.rotateSpeed = 4.1f;
        var heavyRound = shell(6.4f, 69f, 31, 6);
        heavyRound.pierce = true;
        heavyRound.pierceCap = 2;
        var battery = aircraftWeapon(fighter, heavyRound, 26, 9);
        battery.shoot.shots = 4;
        battery.shoot.shotDelay = 3;

        var bomber = plane("air-5", 20000, 20, 1.02f, 31);
        bomber.rotateSpeed = 2.4f;
        bomber.targetAir = false;
        bomber.circleTarget = true;
        bomber.circleTargetRadius = 38;
        bomber.faceTarget = false;
        bomber.autoDropBombs = true;
        bomber.range = 145;
        bomber.targetFlags = new BlockFlag[]{BlockFlag.factory, BlockFlag.turret, null};
        var bomb = new BombBulletType(320, 54);
        bomb.damage = 160;
        bomb.width = 10;
        bomb.height = 16;
        bomb.hitEffect = Fx.massiveExplosion;
        bomb.shootEffect = bomb.smokeEffect = Fx.none;
        var bay = aircraftWeapon(bomber, bomb, 65, 0);
        bay.shoot.shots = 3;
        bay.shoot.shotDelay = 7;
        bay.shootCone = 180;
        bay.ignoreRotation = true;
        bay.shootSound = Sounds.shootHorizon;
    }

    private static UnitType service(String id, float hp, float armor, float speed, float size) {
        var unit = tracked(id,hp,armor,speed,size);
        unit.rotateSpeed = 3.2f;
        unit.targetGround = false;
        unit.canAttack = false;
        unit.canHeal = true;
        unit.commands.add(UnitCommand.moveCommand, UnitCommand.repairCommand);
        unit.defaultCommand = UnitCommand.moveCommand;
        return unit;
    }

    private static void repairArm(UnitType unit, float range, float rate, float reach) {
        var arm = new RepairBeamWeapon(unit.name + "-mount");
        arm.mirror = false;
        arm.x = arm.y = 0;
        arm.shootY = reach;
        arm.targetUnits = arm.targetBuildings = true;
        arm.repairSpeed = rate;
        arm.rotateSpeed = 6;
        arm.bullet = new BulletType(0,0);
        arm.bullet.rangeOverride = range;
        unit.weapons.add(arm);
        unit.range = range;
    }

    private static void engineer(UnitType unit, float buildSpeed, float range) {
        unit.buildSpeed = buildSpeed;
        unit.buildRange = range;
        unit.commands.add(UnitCommand.assistCommand,UnitCommand.rebuildCommand);
    }

    private static void loadService() {
        var tractor = service("service-1", 180, 1, 1.02f, 9);
        repairArm(tractor, 68, 0.40f, 4);

        var halftrack = service("service-2", 410, 3, 0.90f, 13);
        repairArm(halftrack, 84, 0.65f, 5);
        engineer(halftrack, 0.85f, 132);

        var recovery = service("service-3", 780, 7, 0.82f, 17);
        repairArm(recovery, 96, 1.2f, 7);
        engineer(recovery, 1.25f, 144);
        recovery.abilities.add(new RepairFieldAbility(45, 150, 72));

        var workshop = service("service-4", 5600, 12, 0.61f, 23);
        repairArm(workshop, 120, 2.2f, 9);
        engineer(workshop, 2.6f, 168);
        workshop.abilities.add(new RepairFieldAbility(105, 135, 98));

        var depot = service("service-5", 19800, 19, 0.46f, 29);
        repairArm(depot, 144, 3.5f, 11);
        engineer(depot, 4.5f, 196);
        depot.abilities.add(new RepairFieldAbility(220, 120, 128));
    }
}
