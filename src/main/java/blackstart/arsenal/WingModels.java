package blackstart.arsenal;

import mindustry.content.Fx;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.gen.Sounds;
import mindustry.gen.UnitEntity;
import mindustry.type.UnitType;
import mindustry.type.Weapon;

/** Fixed-wing alternatives for the Ironwall aircraft works. Distances use world units. */
public final class WingModels {
    private WingModels() {}

    public static void load() {
        var mist = plane("wing-1", 112, 1, 1.98f, 10, 5.0f, false);
        var lightShell = round(4.6f, 13, 26, 3);
        blast(lightShell, 16, 22);
        arm(mist, lightShell, 25, 4);

        var squall = plane("wing-2", 340, 3, 2.10f, 14, 4.9f, false);
        var attackShell = round(5.1f, 36, 31, 4);
        blast(attackShell, 20, 18);
        arm(squall, attackShell, 27, 6);

        var frost = plane("wing-3", 720, 3, 3.25f, 18, 7.8f, true);
        var burst = arm(frost, round(7.2f, 36, 29, 4), 23, 7);
        burst.shoot.shots = 3;
        burst.shoot.shotDelay = 3;

        var anvil = plane("wing-4", 6650, 16, 1.32f, 25, 3.1f, false);
        var siegeShell = round(5.8f, 166, 38, 8);
        blast(siegeShell, 83, 29);
        siegeShell.buildingDamageMultiplier = 2.05f;
        arm(anvil, siegeShell, 40, 9);

        var halo = plane("wing-5", 15600, 16, 2.47f, 29, 4.6f, true);
        var cannon = arm(halo, round(7.6f, 152, 33, 7), 31, 11);
        cannon.shoot.shots = 3;
        cannon.shoot.shotDelay = 4;
    }

    private static UnitType plane(String id, float hp, float armor, float speed,
                                  float hitSize, float turn, boolean intercept) {
        var unit = new UnitType(id);
        unit.constructor = UnitEntity::create;
        unit.alwaysUnlocked = true;
        unit.flying = true;
        unit.omniMovement = false;
        unit.wobble = false;
        unit.engineSize = 0;
        unit.useEngineElevation = false;
        unit.speed = speed;
        unit.accel = 0.08f;
        unit.drag = 0.05f;
        unit.rotateSpeed = turn;
        unit.hitSize = hitSize;
        unit.health = hp;
        unit.armor = armor;
        unit.targetAir = intercept;
        unit.targetGround = !intercept;
        return unit;
    }

    private static BasicBulletType round(float speed, float damage, float lifetime, float size) {
        var bullet = new BasicBulletType(speed, damage);
        bullet.keepVelocity = false;
        bullet.lifetime = lifetime;
        bullet.width = size;
        bullet.height = size * 1.6f;
        return bullet;
    }

    private static void blast(BasicBulletType bullet, float damage, float radius) {
        bullet.splashDamage = damage;
        bullet.splashDamageRadius = radius;
        bullet.hitEffect = Fx.blastExplosion;
    }

    private static Weapon arm(UnitType unit, BasicBulletType bullet, float reload, float muzzle) {
        var weapon = new Weapon();
        weapon.showStatSprite = false;
        weapon.x = 0;
        weapon.y = 0;
        weapon.mirror = false;
        weapon.shootY = muzzle;
        weapon.reload = reload;
        weapon.shootSound = unit.targetAir ? Sounds.shootSalvo : Sounds.shootArtillery;
        bullet.collidesAir = unit.targetAir;
        bullet.collidesGround = unit.targetGround;
        bullet.collidesTiles = unit.targetGround;
        bullet.targetBlocks = unit.targetGround;
        weapon.bullet = bullet;
        unit.weapons.add(weapon);
        return weapon;
    }
}
