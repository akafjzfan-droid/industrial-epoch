package blackstart.art;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.*;
import arc.math.Mathf;
import blackstart.industry.IndustrialOperationDraw;
import mindustry.gen.Building;
import mindustry.world.Block;
import mindustry.world.draw.DrawDefault;

/** The enclosed roof covers the legacy pouring mechanism. Furnace light follows the real crafter. */
final class FoundryRoof extends DrawDefault {
    private TextureRegion roof;
    private static final Color warmGlass = Color.valueOf("f5a358");
    private static final Color soot = Color.valueOf("9b9483");
    private static final Color metal = Color.valueOf("b2b198");
    @Override public void load(Block block) {
        super.load(block);
        roof=Core.atlas.find(block.name+"-base");
    }
    @Override public void draw(Building b) {
        float savedColor=Draw.getColorPacked(),savedZ=Draw.z();
        try {
            float width=b.block.size*8f, px=width/64f;
            Draw.color();
            Draw.rect(roof,b.x,b.y,width,width);
            float fanX=b.x+(50.5f-32)*px, fanY=b.y+(32-15.5f)*px;
            float activity=IndustrialOperationDraw.activity(b);
            float spin=activity>0f?b.progress()*360f:0f;
            Draw.z(savedZ+.012f);
            Draw.color(metal);
            for(int i=0;i<3;i++) {
                float a=spin+120*i;
                float dx=Mathf.cosDeg(a)*.64f*px, dy=Mathf.sinDeg(a)*.64f*px;
                Fill.rect(fanX+dx,fanY+dy,1.32f*px,.45f*px,a+17f);
            }
            if(activity<=0f)return;
            Draw.color(warmGlass);
            Draw.alpha(activity*(.66f+.13f*Mathf.sin(b.totalProgress()/9f)));
            Fill.rect(b.x,b.y-16f*px,7.5f*px,1.25f*px);
            float sx=b.x+(12.5f-32)*px,sy=b.y+(32-11.5f)*px;
            for(int i=0;i<3;i++) {
                float p=(b.totalProgress()/70f+i/3f)%1f;
                Draw.color(soot);Draw.alpha(activity*.26f*(1f-p));
                Fill.circle(sx+p*1.8f*px,sy+p*5.8f*px,(.6f+p)*px);
            }
        } finally{Draw.color(savedColor);Draw.z(savedZ);}
    }
}
