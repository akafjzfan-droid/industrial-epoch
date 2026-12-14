package blackstart.art;

import arc.Core;
import arc.Events;
import arc.graphics.g2d.TextureRegion;
import arc.util.Eachable;
import arc.util.Log;
import mindustry.Vars;
import mindustry.entities.units.BuildPlan;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.world.Block;
import mindustry.world.blocks.defense.turrets.Turret;
import mindustry.world.draw.DrawTurret;

/** The original drawer owns plan/icon regions; the inherited world draw uses double-density layers. */
public final class TurretWorldArt extends DrawTurret {
    private final DrawTurret plans;

    private TurretWorldArt(DrawTurret original, TextureRegion baseHd, TextureRegion heatHd, TextureRegion liquidHd) {
        super(original.basePrefix);
        plans = original;
        iconOverride = original.iconOverride;
        parts = original.parts;
        ammoParts = original.ammoParts;
        liquidDraw = original.liquidDraw;
        turretLayer = original.turretLayer;
        shadowLayer = original.shadowLayer;
        heatLayer = original.heatLayer;
        preview = original.preview;
        outline = original.outline;
        top = original.top;
        base = baseHd;
        heat = heatHd;
        liquid = liquidHd;
    }

    public static void register() {
        if (Vars.headless) return;
        Events.on(ClientLoadEvent.class, event -> {
            install("twin-autocannon", true);
            install("battery-3", false);
            install("battery-4", false);
            install("battery-5", false);
        });
    }

    private static void install(String id, boolean hasWindow) {
        if (!(Vars.content.block("blackstart-" + id) instanceof Turret turret)
                || turret.drawer.getClass() != DrawTurret.class) return;
        DrawTurret original = (DrawTurret)turret.drawer;
        TextureRegion body = paired(turret.name, turret.region);
        TextureRegion base = paired(turret.name + "-base", original.base);
        TextureRegion heat = paired(turret.name + "-heat", original.heat);
        TextureRegion liquid = hasWindow ? paired(turret.name + "-liquid", original.liquid) : original.liquid;
        if (body == null || base == null || heat == null || (hasWindow && liquid == null)) {
            Log.warn("Industrial Epoch: incomplete double-density layers for @, retaining native turret art.", turret.name);
            return;
        }
        body.scale = turret.region.scale * 0.5f;
        base.scale = original.base.scale * 0.5f;
        heat.scale = original.heat.scale * 0.5f;
        if (hasWindow) liquid.scale = original.liquid.scale * 0.5f;
        turret.drawer = new TurretWorldArt(original, base, heat, liquid);
        turret.region = body;
    }

    private static TextureRegion paired(String name, TextureRegion nativeRegion) {
        TextureRegion hd = Core.atlas.find(name + "-world-hd", (TextureRegion)null);
        return hd != null && nativeRegion.found()
                && hd.width == nativeRegion.width * 2 && hd.height == nativeRegion.height * 2 ? hd : null;
    }

    @Override
    public void drawPlan(Block block, BuildPlan plan, Eachable<BuildPlan> list) {
        plans.drawPlan(block, plan, list);
    }

    @Override
    public TextureRegion[] icons(Block block) {
        return plans.icons(block);
    }
}
