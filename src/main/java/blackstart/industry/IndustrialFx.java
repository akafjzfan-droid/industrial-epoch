package blackstart.industry;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import mindustry.entities.Effect;

/** Tiny brass casing; visual only, no gameplay state. */
public final class IndustrialFx {
    public static final Effect casing=new Effect(18f,e->{
        Draw.color(Color.valueOf("d8a15d"),Color.valueOf("6e7080"),e.fin());
        Draw.alpha(1f-e.fin());
        Draw.rect("white",e.x,e.y,2f,3f,e.rotation);
    });
    public static final Effect casingBig=new Effect(26f,e->{
        Draw.color(Color.valueOf("d8a15d"),Color.valueOf("6e7080"),e.fin());
        Draw.alpha(1f-e.fin());
        Draw.rect("white",e.x,e.y,3f,5f,e.rotation);
    });
    private IndustrialFx(){}
}
