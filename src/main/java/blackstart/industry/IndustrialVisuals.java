package blackstart.industry;

import arc.graphics.Color;
import arc.graphics.g2d.*;
import arc.math.Mathf;
import blackstart.ControlledGenerator;
import mindustry.Vars;
import mindustry.content.Liquids;
import mindustry.gen.Building;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.draw.DrawDefault;

/** Read-only presentation. No inventory, power, save, sync or simulation writes. */
public final class IndustrialVisuals {
    private static final Color amber=Color.valueOf("ef9439"),hot=Color.valueOf("ffe7a8"),smoke=Color.valueOf("77746f"),
        metal=Color.valueOf("a6afbf"),dark=Color.valueOf("30343f"),water=Color.valueOf("91d6dc");
    public static double clock(){return Vars.state!=null&&Double.isFinite(Vars.state.tick)?Vars.state.tick:0;}
    public static boolean active(Building b){
        if(!b.enabled)return false;
        if(b instanceof ReductionFurnace.FurnaceBuild f){
            return f.reason()==IndustrialBatchModel.Reason.STARTING||f.reason()==IndustrialBatchModel.Reason.WORKING;
        }
        if(b instanceof CoolantPlant.PlantBuild p){
            var o=p.observation();
            return o.state()==IndustrialPowerPort.SupplyState.SUPPLIED&&o.effectiveSeconds()>0&&o.satisfaction()>0
                &&p.liquids.get(Liquids.water)>1e-6&&p.liquids.get(IndustrialContent.industrialCoolant)<30-1e-6;
        }
        if(b instanceof ControlledGenerator.ControlledGeneratorBuild g)return g.visualRunning();
        if(b instanceof GenericCrafter.GenericCrafterBuild)return IndustrialOperationDraw.activity(b)>0;
        return false;
    }
    private static float x(Building b,float px){return b.x+(px-b.block.size*16f)*.25f;}
    private static float y(Building b,float py){return b.y+(b.block.size*16f-py)*.25f;}
    private static void fire(Building b,float px,float py,float w,float h,float t){
        Draw.color(amber);Draw.alpha(.7f+.25f*Mathf.absin(t,3f,1));Fill.rect(x(b,px),y(b,py),w*.25f,h*.25f);
        Draw.color(hot);Draw.alpha(.5f+.35f*Mathf.absin(t,2f,1));Fill.rect(x(b,px),y(b,py+1),w*.12f,h*.17f);
    }
    private static void smoke(Building b,float px,float py,float t){
        for(int i=0;i<5;i++){
            float p=(t/110f+i/5f)%1f;Draw.color(smoke);Draw.alpha(.6f*(1-p));
            Fill.circle(x(b,px)+p*.8f+Mathf.sin(p*4+i)*.25f,y(b,py)+p*3.5f,.3f+p*.9f);
        }
    }
    private static void rotor(Building b,float px,float py,float radius,float angle){
        float cx=x(b,px),cy=y(b,py),r=radius*.25f;
        Draw.color(dark);Fill.circle(cx,cy,r);
        Draw.color(metal);
        for(int i=0;i<3;i++)Fill.rect(cx,cy,r*1.8f,.35f,angle+i*60f);
        Draw.color(dark);Fill.circle(cx,cy,r*.24f);Draw.color(metal);Fill.circle(cx,cy,r*.13f);
    }
    public static void draw(Building b){
        if(!active(b))return;
        float z=Draw.z(),stroke=Lines.getStroke(),t=(float)(clock()%360000);
        try{
            Draw.z(z+.01f);
            if(b instanceof ReductionFurnace.FurnaceBuild){
                fire(b,48,78,12,7,t);smoke(b,82,14,t);
            }else if(b.block instanceof SteelFurnace){
                fire(b,48,63,18,7,t);smoke(b,75,9,t);
            }else if(b instanceof CoolantPlant.PlantBuild){
                Draw.color(metal);Lines.stroke(.1f);
                Lines.lineAngleCenter(x(b,56),y(b,40),t*3f,.55f);
            }else if(b instanceof ControlledGenerator.ControlledGeneratorBuild){
                if(b.block.size==2){rotor(b,27,32.5f,12.5f,t*4);smoke(b,47.5f,13,t);}
                else{rotor(b,47,59.5f,16,t*3);smoke(b,68.5f,8.5f,t);smoke(b,80,8,t+41);}
            }
        }finally{Draw.reset();Lines.stroke(stroke);Draw.z(z);}
    }
    public static final class ProcessDrawer extends DrawDefault {
        @Override public void draw(Building b){super.draw(b);IndustrialVisuals.draw(b);}
    }
    private IndustrialVisuals(){}
}
