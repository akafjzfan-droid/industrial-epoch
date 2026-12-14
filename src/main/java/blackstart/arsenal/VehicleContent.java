package blackstart.arsenal;

import blackstart.industry.e1.E1Content;
import blackstart.industry.e1.E1Oil;
import blackstart.industry.e1.E1WorldState;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.game.Team;
import mindustry.gen.TankUnit;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.world.Tile;
import mindustry.world.blocks.units.Reconstructor;
import mindustry.world.blocks.units.UnitFactory;

/** Two player vehicles built with the existing industrial supply chain. */
public final class VehicleContent {
    private VehicleContent() {}

    private static UnitType chassis(String name) {
        UnitType unit = new UnitType(name);
        unit.constructor = TankUnit::create;
        unit.omniMovement = false;
        unit.rotateMoveFirst = true;
        unit.squareShape = true;
        unit.targetAir = false;
        unit.alwaysUnlocked = true;
        return unit;
    }

    private static Weapon mount(String name, BasicBulletType round) {
        Weapon weapon = new Weapon("blackstart-" + name);
        weapon.mirror = false;
        weapon.rotate = true;
        weapon.x = 0f;
        weapon.y = 0f;
        round.collidesAir = false;
        weapon.bullet = round;
        return weapon;
    }

    public static void load() {
        UnitType scout = chassis("scout-car");
        scout.health = 150f;
        scout.armor = 0f;
        scout.speed = 0.90f;
        scout.rotateSpeed = 4.8f;
        scout.hitSize = 9f;
        BasicBulletType scoutRound = new BasicBulletType(3.6f, 9f);
        scoutRound.lifetime = 30f;
        scoutRound.width = 4f;
        scoutRound.height = 6f;
        Weapon scoutMount = mount("scout-mount", scoutRound);
        scoutMount.reload = 12f;
        scoutMount.rotateSpeed = 6f;
        scoutMount.shootY = 4.5f;
        scout.weapons.add(scoutMount);

        UnitType support = chassis("support-tank");
        support.health = 550f;
        support.armor = 4f;
        support.speed = 0.52f;
        support.rotateSpeed = 2.4f;
        support.hitSize = 13f;
        BasicBulletType supportRound = new BasicBulletType(3.2f, 32f);
        supportRound.lifetime = 34f;
        supportRound.width = 6f;
        supportRound.height = 9f;
        supportRound.splashDamage = 18f;
        supportRound.splashDamageRadius = 14f;
        supportRound.hitEffect = Fx.flakExplosion;
        Weapon supportMount = mount("support-mount", supportRound);
        supportMount.reload = 40f;
        supportMount.rotateSpeed = 3.2f;
        supportMount.shootY = 7.25f;
        support.weapons.add(supportMount);

        UnitFactory factory = new UnitFactory("vehicle-works") {
            @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
                return canAssemble(team) && super.canPlaceOn(tile, team, rotation);
            }
        };
        factory.size = 3;
        factory.health = 480;
        factory.alwaysUnlocked = true;
        factory.requirements(Category.units, ItemStack.with(E1Content.plate, 36, E1Content.gear, 12, E1Content.wire, 24));
        factory.consumePower(1.2f);
        factory.plans.add(new UnitFactory.UnitPlan(scout, 15f * 60f,
            ItemStack.with(E1Content.plate, 6, E1Content.gear, 2, E1Oil.engine, 1)));

        Reconstructor refit = new Reconstructor("vehicle-refit") {
            @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
                return canAssemble(team) && super.canPlaceOn(tile, team, rotation);
            }
        };
        refit.size = 3;
        refit.health = 640;
        refit.alwaysUnlocked = true;
        refit.requirements(Category.units, ItemStack.with(E1Content.plate, 56, E1Content.gear, 18, E1Content.wire, 36));
        refit.consumePower(2f);
        refit.constructTime = 15f * 60f;
        refit.consumeItems(ItemStack.with(E1Content.plate, 12, E1Content.gear, 4, E1Content.wire, 6));
        refit.addUpgrade(scout, support);
    }

    private static boolean canAssemble(Team team) {
        return Vars.state.isEditor() || E1WorldState.canUse("engineworks", team);
    }
}

