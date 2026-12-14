package blackstart.industry;

import arc.graphics.Color;
import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import mindustry.gen.Building;
import mindustry.world.Block;
import mindustry.world.draw.DrawDefault;

/** Presentation only: reads the crafter's existing progress/consumption state. */
public final class IndustrialOperationDraw extends DrawDefault {
    private static final Color amber=Color.valueOf("ffac47"), hot=Color.valueOf("ffe3a0"), smoke=Color.valueOf("77746f");
    private static final Color trough=Color.valueOf("343943"), mold=Color.valueOf("4a4d56"), iron=Color.valueOf("b8bdc8");
    private final boolean kiln;
    private TextureRegion table, ladle;
    public IndustrialOperationDraw(boolean kiln){this.kiln=kiln;}

    @Override public void load(Block block){
        super.load(block);
        if(!kiln){
            table=Core.atlas.find(block.name+"-base");
            ladle=Core.atlas.find(block.name+"-ladle");
        }
    }
    private static float smooth(float p){p=Mathf.clamp(p);return p*p*(3f-2f*p);}
    /** Degrees counterclockwise in world coordinates; one cycle per original batch. */
    public static float ladleAngle(float p){
        p=Mathf.clamp(p);
        if(p<.2f)return 38f;
        if(p<.5f)return 38f+6f*Mathf.sin((p-.2f)/.3f*Mathf.PI2);
        if(p<.68f)return 38f-50f*smooth((p-.5f)/.18f);
        if(p<.82f)return -12f;
        return -12f+50f*smooth((p-.82f)/.18f);
    }
    public static float pourAmount(float p){
        return p<.65f || p>.86f ? 0f : Math.min(smooth((p-.65f)/.03f),1f-smooth((p-.82f)/.04f));
    }

    /** Warmup alone is unsuitable: it remains positive after fuel ends or output blocks. */
    public static float activity(Building b){
        return b.enabled && Float.isFinite(b.efficiency) && b.efficiency>0 && b.shouldConsume()
            ? Mathf.clamp(b.efficiency) : 0f;
    }
    private static float x(Building b,float pixel){return b.x+(pixel-32f)*.25f;}
    private static float y(Building b,float pixel){return b.y+(32f-pixel)*.25f;}

    @Override public void draw(Building b){
        if(kiln)super.draw(b);
        else if(table!=null){
            Draw.rect(table,b.x,b.y,16f,16f);
        }else super.draw(b);
        float a=activity(b);
        float z=Draw.z(),stroke=Lines.getStroke();
        try{
            Draw.z(z+.01f);
            float time=b.totalProgress();
            if(kiln){
                if(a<=0)return;
                // Two small fire layers, entirely inside the masonry opening.
                float pulse=.68f+.32f*Mathf.absin(time,3f,1f);
                Draw.color(amber);Draw.alpha(a*pulse);
                Fill.rect(x(b,31),y(b,56),1.45f,1.3f);
                Draw.color(hot);Draw.alpha(a*(.45f+.4f*Mathf.absin(time,2.1f,1f)));
                Fill.rect(x(b,31),y(b,56.5f),.65f,.8f);
                // Deterministic, short-lived wisps: no global particle entities or simulation writes.
                for(int i=0;i<5;i++){
                    float p=(time/100f+i/5f)%1f;
                    Draw.color(smoke);Draw.alpha(a*.65f*(1f-p));
                    Fill.circle(x(b,52)+p*.9f+Mathf.sin(p*4f+i)*.3f,y(b,8)+p*3.5f,.4f+p*1.2f);
                }
            }else{
                float p=Mathf.clamp(b.progress()),angle=ladleAngle(p),pour=a*pourAmount(p);
                if(pour>0){
                    // New U1 anchors: spout local to the 32px ladle, channel 33..43, mold at 49,36.
                    float dx=0f,dy=-.75f;
                    float sx=22f+dx*Mathf.cosDeg(angle)-dy*Mathf.sinDeg(angle);
                    float sy=25f-dx*Mathf.sinDeg(angle)-dy*Mathf.cosDeg(angle);
                    Draw.color(amber);Draw.alpha(pour);Lines.stroke(.5f);
                    Lines.line(x(b,sx),y(b,sy),x(b,33),y(b,36));
                    Lines.line(x(b,33),y(b,36),x(b,43),y(b,36));
                    Lines.line(x(b,43),y(b,36),x(b,49),y(b,36));
                }
                if(a>0 && p>.65f){
                    Draw.color(amber);Draw.alpha(a*(.65f+.2f*Mathf.absin(time,5f,1f)));
                    Fill.rect(x(b,49),y(b,36),.75f,2.1f*smooth((p-.65f)/.17f));
                }
                if(ladle!=null){
                    Draw.color();
                    Draw.rect(ladle,x(b,22),y(b,25),8f,8f,angle);
                    if(a>0){
                        Draw.color(amber);Draw.alpha(a*(.65f+.2f*Mathf.absin(time,4f,1f)));
                        Fill.circle(x(b,22)-Mathf.sinDeg(angle)*.75f,y(b,25)+Mathf.cosDeg(angle)*.75f,1.3f);
                    }
                }
                if(a>0 && p<.2f){
                    Draw.color(iron);Draw.alpha(a);
                    for(int i=0;i<2;i++){
                        float fall=(p/.2f+i*.5f)%1f;
                        Fill.square(x(b,21+i*2),y(b,12+fall*9),.28f,20f);
                    }
                }
            }
        }finally{
            Draw.reset();Lines.stroke(stroke);Draw.z(z);
        }
    }
}
