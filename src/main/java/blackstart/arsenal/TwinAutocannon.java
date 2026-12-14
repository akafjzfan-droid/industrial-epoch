package blackstart.arsenal;

import arc.scene.ui.layout.Table;
import blackstart.industry.IndustrialContent;
import blackstart.industry.e1.E1Content;
import blackstart.industry.e1.E1WorldState;
import mindustry.Vars;
import mindustry.content.Liquids;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.pattern.ShootAlternate;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.LiquidStack;
import mindustry.ui.ReqImage;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.consumers.ConsumeLiquids;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatCat;
import mindustry.world.meta.StatUnit;
import mindustry.world.meta.Stats;

public final class TwinAutocannon extends ItemTurret {
    private static final float waterPerShot = 0.5f;
    private static final Stat coolingPerShot = new Stat("blackstart-cooling-per-shot", StatCat.function);
    private static final Stat shotsPerSteel = new Stat("blackstart-shots-per-steel", StatCat.function);

    public TwinAutocannon() {
        super("twin-autocannon");
        size = 2;
        health = 580;
        range = 22f * Vars.tilesize;
        reload = 12f;
        rotateSpeed = 8f;
        recoil = 1f;
        shootY = 7f;
        shoot = new ShootAlternate(5f);
        targetAir = targetGround = true;
        maxAmmo = 32;
        liquidCapacity = 12f;
        alwaysUnlocked = true;
        displayAmmoMultiplier = false;
        requirements(Category.turret, ItemStack.with(E1Content.plate, 32, E1Content.gear, 12, E1Content.wire, 18));
        BasicBulletType shell = new BasicBulletType(4.8f, 24f);
        shell.lifetime = 38f;
        shell.ammoMultiplier = 4f;
        shell.displayAmmoMultiplier = false;
        shell.width = 5f;
        shell.height = 8f;
        ammo(IndustrialContent.steel, shell);
        consumePower(0.8f);
        // The native optional coolant consumer speeds reload and drains per tick.
        // This input is paid at the same instant as the native ammo charge.
        consume(new ConsumeLiquids(LiquidStack.with(Liquids.water, waterPerShot)) {
            @Override public float efficiency(Building building) {
                return hasWater(building) ? 1f : 0f;
            }
            @Override public void build(Building building, Table table) {
                table.add(new ReqImage(Liquids.water.uiIcon, () -> hasWater(building))).size(32);
            }
            @Override public void display(Stats stats) {
                stats.add(coolingPerShot, Liquids.water, waterPerShot, false);
            }
        }.update(false));
        buildType = TwinBuild::new;
    }

    private static boolean hasWater(Building building) {
        return building.liquids.get(Liquids.water) >= waterPerShot;
    }

    @Override public void setStats() {
        super.setStats();
        stats.add(shotsPerSteel, ammoTypes.get(IndustrialContent.steel).ammoMultiplier / ammoPerShot, StatUnit.shots);
    }

    @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
        return (Vars.state.isEditor() || E1WorldState.canUse("gearworks", team)) && super.canPlaceOn(tile, team, rotation);
    }

    public class TwinBuild extends ItemTurretBuild {
        @Override public boolean shouldConsume() {
            // A loaded, cooled mount keeps its electric drive on even at full reload.
            return enabled && totalAmmo > 0 && hasWater(this);
        }

        @Override public boolean hasAmmo() {
            return enabled && hasWater(this) && power.status > 0f && super.hasAmmo();
        }

        @Override public BulletType useAmmo() {
            BulletType shot = super.useAmmo();
            liquids.remove(Liquids.water, waterPerShot);
            return shot;
        }
    }
}

