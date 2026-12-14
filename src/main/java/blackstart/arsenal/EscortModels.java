package blackstart.arsenal;

import mindustry.content.Fx;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.pattern.ShootAlternate;
import mindustry.gen.Sounds;
import mindustry.gen.TankUnit;
import mindustry.type.UnitType;
import mindustry.type.Weapon;

/** Tracked escorts. Distances are world units and reload is in simulation ticks. */
public final class EscortModels {
    private EscortModels() {}

    public static void load() {
        var whistle = tracked("escort-1", 125, 1, 1.40f, 9, 5.0f);
        gun(whistle, shot(5, 12, 26, 3), 4, 14);

        var pointsman = tracked("escort-2", 340, 3, 1.08f, 13, 4.5f);
        var twin = gun(pointsman, shot(6, 21, 29, 3), 6, 25);
        burst(twin, 2, 3, 3);

        var cinder = tracked("escort-3", 930, 6, 0.70f, 17, 3.0f);
        gun(cinder, flak(8.4f, 18, 24.7f, 5, 58, 34), 8, 36);

        var express = tracked("escort-4", 5300, 11, 1.02f, 21, 4.0f);
        var rapid = gun(express, shot(7.0f, 67, 34, 5), 10, 37);
        burst(rapid, 4, 4, 3);

        var cupola = tracked("escort-5", 18300, 22, 0.36f, 28, 1.9f);
        var battery = gun(cupola, flak(6.0f, 94, 55, 8, 135, 55), 14, 54);
        burst(battery, 6, 1, 0);
        battery.rotateSpeed = 3.2f;
    }

    private static UnitType tracked(String id, float hp, float armor, float speed, float size, float turn) {
        var unit = new UnitType(id);
        unit.constructor = TankUnit::create;
        unit.alwaysUnlocked = true;
        unit.omniMovement = false;
        unit.rotateMoveFirst = true;
        unit.squareShape = true;
        unit.targetAir = true;
        unit.targetGround = false;
        unit.crushDamage = 0;
        unit.health = hp;
        unit.armor = armor;
        unit.speed = speed;
        unit.hitSize = size;
        unit.rotateSpeed = turn;
        return unit;
    }

    private static BasicBulletType shot(float speed, float damage, float lifetime, float size) {
        var bullet = new BasicBulletType(speed, damage);
        bullet.keepVelocity = false;
        bullet.collidesAir = true;
        bullet.collidesGround = false;
        bullet.collidesTiles = false;
        bullet.targetBlocks = false;
        bullet.width = size;
        bullet.height = size * 1.6f;
        bullet.lifetime = lifetime;
        return bullet;
    }

    private static BasicBulletType flak(float speed, float direct, float lifetime, float size, float blast, float radius) {
        var shell = shot(speed, direct, lifetime, size);
        shell.splashDamage = blast;
        shell.splashDamageRadius = radius;
        shell.hitEffect = Fx.flakExplosion;
        return shell;
    }

    private static Weapon gun(UnitType unit, BasicBulletType shot, float muzzle, float reload) {
        var mount = new Weapon(unit.name + "-mount");
        mount.mirror = false;
        mount.rotate = true;
        mount.rotateSpeed = 7;
        mount.x = mount.y = 0;
        mount.shootY = muzzle;
        mount.reload = reload;
        mount.bullet = shot;
        mount.shootSound = shot.splashDamage > 0 ? Sounds.shootArtillery : Sounds.shootSalvo;
        unit.weapons.add(mount);
        return mount;
    }

    private static void burst(Weapon mount, float spacing, int shots, float delay) {
        var pattern = new ShootAlternate(spacing);
        pattern.shots = shots;
        pattern.shotDelay = delay;
        mount.shoot = pattern;
    }
}
