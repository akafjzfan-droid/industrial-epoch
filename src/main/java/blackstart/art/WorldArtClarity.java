package blackstart.art;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import mindustry.Vars;
import mindustry.world.Block;
import mindustry.world.blocks.defense.Wall;

/** Assign the dedicated world roofs after Mindustry has generated the original menu and plan icons. */
final class WorldArtClarity {
    private WorldArtClarity() {}

    static void install() {
        for (Block block : Vars.content.blocks()) {
            if (!block.name.startsWith("blackstart-e1-") || !block.hasBuilding() || block instanceof Wall) continue;
            // The explicit fallback also filters the atlas error region.
            TextureRegion roof = Core.atlas.find(block.name + "-world-hd", (TextureRegion)null);
            if (roof == null || roof.width <= 0 || roof.width != roof.height) continue;
            // Native Building.draw uses width * scale * Draw.scl. Other E1 builds pass their footprint explicitly.
            roof.scale = block.size * Vars.tilesize / (roof.width * Draw.scl);
            block.region = roof;
        }
    }
}
