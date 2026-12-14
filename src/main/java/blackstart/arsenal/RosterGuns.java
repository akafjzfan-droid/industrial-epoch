package blackstart.arsenal;

import arc.graphics.Color;
import blackstart.industry.IndustrialContent;
import blackstart.industry.e1.E1Content;
import blackstart.industry.e1.E1Materials;
import blackstart.industry.e1.E1Oil;
import blackstart.industry.e1.E1WorldState;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.entities.UnitSorts;
import mindustry.entities.Units;
import mindustry.entities.bullet.ArtilleryBulletType;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.FlakBulletType;
import mindustry.entities.pattern.ShootAlternate;
import mindustry.game.Team;
import mindustry.gen.Posc;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatCat;
import mindustry.world.meta.StatUnit;

public final class RosterGuns {
    private static final float shotEnergy = 240f;
    private static final Stat minDistance = new Stat("blackstart-min-aim-range", StatCat.function);
    private static final Stat energyPerRound = new Stat("blackstart-shot-energy", StatCat.function);

    private static class Battery extends ItemTurret {
        final String research;
        Battery(String name, String research) {
            super(name);
            this.research = research;
            alwaysUnlocked = true;
        }
        @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
            return available(research, team) && super.canPlaceOn(tile, team, rotation);
        }
    }

    private static boolean available(String key, Team team) {
        return Vars.state.isEditor() || E1WorldState.canUse(key, team);
    }

    private static class SiegeBattery extends Battery {
        SiegeBattery() {
            super("battery-4","engineworks");
            buildType = SiegeBuild::new;
        }
        @Override public void setStats() {
            super.setStats();
            stats.add(minDistance, minRange / Vars.tilesize, StatUnit.blocks);
        }
        class SiegeBuild extends ItemTurretBuild {
            private boolean outsideBlindSpot(arc.math.geom.Position point) {
                return dst2(point) >= minRange * minRange;
            }
            @Override protected Posc findEnemy(float searchRange) {
                return Units.bestTarget(team, x, y, searchRange,
                    u -> !u.dead && u.isGrounded() && unitFilter.get(u) && outsideBlindSpot(u),
                    b -> buildingFilter.get(b) && outsideBlindSpot(b), unitSort);
            }
            @Override protected boolean validateTarget() {
                return super.validateTarget() && (controlled() || logicControlled() || target != null && outsideBlindSpot(target));
            }
            @Override protected void updateShooting() {
                if (outsideBlindSpot(targetPos)) super.updateShooting();
            }
        }
    }

    private static class CoastalBattery extends Battery {
        CoastalBattery() {
            super("battery-5","motorworks");
            // Joining the native battery pool lets the real graph charge, discharge and save this reserve.
            outputsPower = true;
            consumePowerBuffered(2f * shotEnergy);
            buildType = CoastalBuild::new;
        }
        @Override public void setStats() {
            super.setStats();
            stats.add(energyPerRound, shotEnergy, StatUnit.powerUnits);
        }
        class CoastalBuild extends ItemTurretBuild {
            @Override public boolean hasAmmo() {
                return enabled && power.status * consPower.capacity >= shotEnergy && super.hasAmmo();
            }
            @Override public BulletType useAmmo() {
                BulletType round = super.useAmmo();
                power.status -= shotEnergy / consPower.capacity;
                return round;
            }
        }
    }

    private static void ammunition(Item round) {
        GenericCrafter press = new GenericCrafter("battery-ammo-press") {
            @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
                return available("engineworks", team) && super.canPlaceOn(tile, team, rotation);
            }
        };
        press.size = 3;
        press.health = 900;
        press.alwaysUnlocked = true;
        press.itemCapacity = 18;
        press.craftTime = 90f;
        press.requirements(Category.crafting, ItemStack.with(E1Content.plate,60,E1Content.gear,20,E1Content.wire,32));
        press.consumeItems(ItemStack.with(E1Content.plate,2,E1Content.gear,1));
        press.consumePower(2.4f);
        press.outputItem = new ItemStack(round,3);
        press.craftEffect = Fx.pulverizeMedium;
    }

    private static void flak() {
        Battery gun = new Battery("battery-3","gearworks");
        gun.size = 3;
        gun.health = 1450;
        gun.range = 28f * Vars.tilesize;
        gun.reload = 18f;
        gun.maxAmmo = 45;
        gun.displayAmmoMultiplier = false;
        gun.targetGround = false;
        gun.targetBlocks = false;
        gun.shoot = new ShootAlternate(6f);
        gun.shootY = 10f;
        gun.rotateSpeed = 6f;
        gun.requirements(Category.turret,ItemStack.with(E1Content.plate,70,E1Content.gear,26,E1Content.wire,36));
        FlakBulletType flak = new FlakBulletType(6f,42f);
        flak.lifetime = 41f;
        flak.splashDamage = 80f;
        flak.splashDamageRadius = 36f;
        flak.collidesGround = false;
        flak.collidesTiles = false;
        flak.explodeRange = 18f;
        flak.ammoMultiplier = 3f;
        flak.displayAmmoMultiplier = false;
        gun.ammo(IndustrialContent.steel,flak);
    }

    private static void siege(Item round) {
        SiegeBattery gun = new SiegeBattery();
        gun.size = 4;
        gun.health = 2400;
        gun.range = 42f * Vars.tilesize;
        gun.minRange = 10f * Vars.tilesize;
        gun.drawMinRange = true;
        gun.reload = 84f;
        gun.maxAmmo = 12;
        gun.targetAir = false;
        gun.rotateSpeed = 2.3f;
        gun.shootY = 13f;
        gun.recoil = 3.5f;
        gun.requirements(Category.turret,ItemStack.with(E1Content.plate,130,E1Content.gear,45,E1Materials.cement,60,E1Oil.engine,2));
        ArtilleryBulletType shell = new ArtilleryBulletType(4.4f,0f);
        shell.lifetime = 83f;
        shell.width = 11f;
        shell.height = 14f;
        shell.splashDamage = 340f;
        shell.splashDamageRadius = 44f;
        shell.ammoMultiplier = 1f;
        shell.collidesAir = false;
        shell.hitEffect = Fx.massiveExplosion;
        shell.despawnEffect = Fx.massiveExplosion;
        gun.ammo(round,shell);
    }

    private static void coastal(Item round) {
        CoastalBattery gun = new CoastalBattery();
        gun.size = 5;
        gun.health = 4600;
        gun.range = 38f * Vars.tilesize;
        gun.reload = 60f;
        gun.maxAmmo = 18;
        gun.targetAir = false;
        gun.unitSort = UnitSorts.strongest;
        gun.rotateSpeed = 2f;
        gun.shootY = 17f;
        gun.recoil = 4f;
        gun.shoot = new ShootAlternate(10f);
        gun.requirements(Category.turret,ItemStack.with(E1Content.plate,200,E1Content.gear,72,E1Content.wire,100,
            E1Materials.cement,95,Vars.content.item("blackstart-e1-power-motor"),4));
        BasicBulletType shell = new BasicBulletType(7.2f,880f);
        shell.lifetime = 45f;
        shell.width = 12f;
        shell.height = 19f;
        shell.ammoMultiplier = 1f;
        shell.splashDamage = 130f;
        shell.splashDamageRadius = 28f;
        shell.collidesAir = false;
        shell.hitEffect = Fx.massiveExplosion;
        gun.ammo(round,shell);
    }

    public static void load() {
        Item round = new Item("siege-round",Color.valueOf("ccb17c"));
        round.alwaysUnlocked = true;
        ammunition(round);
        flak();
        siege(round);
        coastal(round);
    }
}
