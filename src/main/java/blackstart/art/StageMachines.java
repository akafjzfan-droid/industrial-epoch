package blackstart.art;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Mathf;
import blackstart.industry.IndustrialPowerPort;
import blackstart.industry.e1.E1Extractor;
import blackstart.industry.e1.E1FuelGenerator;
import blackstart.industry.e1.E1HotPlant;
import blackstart.industry.e1.E1MaterialPlant;
import blackstart.industry.e1.E1ThermalStore;
import java.util.Map;
import java.util.WeakHashMap;
import mindustry.Vars;
import mindustry.gen.Building;

/** Roof machinery reads the building's settled ledger. The world clock never drives a stage-one machine. */
final class StageMachines {
    private StageMachines() {}

    private enum Kind { VENT, SHAFT, WINDOW }
    private record Mount(Kind kind,float x,float y,float width,float height,float angle) {}
    private static final Map<String,Mount> mounts = Map.ofEntries(
        // Authored roof anchors occupy native image pixels, origin at top left.
        Map.entry("blackstart-e1-alumina-refinery",new Mount(Kind.VENT,156,143,13,6,0)),
        Map.entry("blackstart-e1-aluminium-smelter",new Mount(Kind.WINDOW,50,68,13,4,0)),
        Map.entry("blackstart-e1-anodeworks",new Mount(Kind.WINDOW,58,48,8,4,0)),
        Map.entry("blackstart-e1-chloralkali",new Mount(Kind.VENT,80,27,10,5,0)),
        Map.entry("blackstart-e1-engineworks",new Mount(Kind.SHAFT,67,94,10,10,0)),
        Map.entry("blackstart-e1-fuelgen",new Mount(Kind.VENT,68,52,13,7,0)),
        Map.entry("blackstart-e1-gas-treatment",new Mount(Kind.VENT,31,23,12,5,0)),
        Map.entry("blackstart-e1-hydrogen-burner",new Mount(Kind.WINDOW,23,65,8,4,0)),
        Map.entry("blackstart-e1-industrial-drill",new Mount(Kind.SHAFT,80,81,14,14,0)),
        Map.entry("blackstart-e1-lubricated-gearworks",new Mount(Kind.SHAFT,80,90,13,13,0)),
        Map.entry("blackstart-e1-mineral-bench",new Mount(Kind.SHAFT,12,30,7,7,0)),
        Map.entry("blackstart-e1-motorworks",new Mount(Kind.VENT,63,61,15,4,0)),
        Map.entry("blackstart-e1-refinery",new Mount(Kind.VENT,137,45,21,7,0)),
        Map.entry("blackstart-e1-thermal-store",new Mount(Kind.VENT,32,51,14,6,0)),
        Map.entry("blackstart-e1-waste-stabilizer",new Mount(Kind.SHAFT,46,64,10,10,0)),
        Map.entry("blackstart-e1-water-treatment",new Mount(Kind.SHAFT,52,82,11,11,0))
    );

    private static class Sample {
        double work;
        long seen, worldUpdate;
        Object receipt;
        boolean moving;
    }
    // Samples are only a client drawing cache. Leaving/re-entering view starts a new observation.
    private static final Map<Building,Sample> samples=new WeakHashMap<>();
    private static long frame;
    private static final Color liner=Color.valueOf("303832"), blade=Color.valueOf("9d9e85");
    private static final Color rim=Color.valueOf("5d695e"), window=Color.valueOf("e6a46c"), filament=Color.valueOf("ffe1ac");
    static void clear(){samples.clear();frame=0;}
    static void beginFrame(){frame++;}
    static boolean hasOverlay(Building b){return mounts.containsKey(b.block.name);}

    // These are decorative shaft turns. The only inputs are work already paid or energy returned.
    // Keep completed batch counts bounded so sub-batch motion survives long-running worlds.
    static double settledWork(Building b){
        if(b instanceof E1HotPlant.HotBuild h){
            var recipe=h.activeRecipe();
            if(h.invalid || recipe==null || recipe.seconds()<=0)return Double.NaN;
            return 6*((h.batches&8191)+h.workSeconds/recipe.seconds());
        }
        if(b instanceof E1Extractor.ExtractorBuild d){
            var device=(E1Extractor)d.block;
            return d.invalid?Double.NaN:d.totalEnergy/device.ratedPower;
        }
        if(b instanceof E1FuelGenerator.FuelBuild g){
            return g.invalid?Double.NaN:g.lightSpent+g.heavySpent;
        }
        if(b instanceof E1MaterialPlant.MaterialBuild m){
            if(m.invalid())return Double.NaN;
            return 3*((m.batches()&8191)+m.paidGE()/64);
        }
        if(b instanceof E1ThermalStore.StoreBuild s){
            return s.invalid?Double.NaN:s.paidGE*.001+s.returnedGE*.02;
        }
        return Double.NaN;
    }

    private static boolean moving(Building b,double work){
        var previous=samples.get(b);
        Object receipt=b instanceof IndustrialPowerPort.PortBuild port?port.observation():null;
        long update=Vars.state.updateId;
        boolean live=Double.isFinite(work)&&b.enabled&&Vars.state.isPlaying()&&!Vars.state.isPaused();
        if(previous==null){
            previous=new Sample();
            samples.put(b,previous);
        }else if(live && previous.seen==frame-1 && Double.isFinite(previous.work)){
            if(work!=previous.work)previous.moving=true;
            else if(receipt!=null){
                // A remote client can render several frames between native building snapshots.
                // The most recent pose holds until a new authoritative observation arrives.
                if(previous.receipt!=receipt)previous.moving=false;
            }else if(Vars.net!=null && Vars.net.client() && b instanceof E1ThermalStore.StoreBuild s){
                String state=s.stateCode();
                if(!"charge".equals(state)&&!"release".equals(state))previous.moving=false;
            }else if(previous.worldUpdate!=update)previous.moving=false;
        }else previous.moving=false;
        previous.seen=frame;
        previous.work=work;
        previous.receipt=receipt;
        previous.worldUpdate=update;
        return live&&previous.moving;
    }

    static void draw(Building b){
        Mount m=mounts.get(b.block.name);
        if(m==null)return;
        double work=settledWork(b);
        if(!moving(b,work))return;
        float roofAngle=EditionArt.roofRotation(b)*90f;
        float x=(m.x-b.block.size*16f)*.25f, y=(b.block.size*16f-m.y)*.25f;
        // Same CCW transform as native Draw.rect(region, ..., rotation*90).
        float cos=Mathf.cosDeg(roofAngle),sin=Mathf.sinDeg(roofAngle);
        float cx=b.x+cos*x-sin*y, cy=b.y+sin*x+cos*y;
        float spin=(float)((work%1)*360), angle=roofAngle+m.angle, w=m.width*.25f,h=m.height*.25f;
        float color=Draw.getColorPacked();
        try{
            switch(m.kind){
                case SHAFT->shaft(cx,cy,Math.min(w,h)*.5f,angle+spin);
                case VENT->vent(cx,cy,w,h,angle,spin);
                case WINDOW->window(cx,cy,w,h,angle,spin);
            }
        }finally{Draw.color(color);}
    }
    private static void shaft(float x,float y,float radius,float angle){
        Draw.color(liner);Fill.circle(x,y,radius);
        for(int i=0;i<3;i++){
            float theta=angle+i*120f;
            float cx=x+Mathf.cosDeg(theta)*radius*.47f,cy=y+Mathf.sinDeg(theta)*radius*.47f;
            Draw.color(rim);Fill.rect(cx,cy,radius*.92f,radius*.36f,theta+16);
            Draw.color(blade);Fill.rect(cx,cy,radius*.91f,radius*.17f,theta+23);
        }
        Draw.color(rim);Fill.circle(x,y,radius*.23f);
        Draw.color(blade);Fill.circle(x,y,radius*.12f);
    }
    private static void vent(float x,float y,float w,float h,float angle,float phase){
        Draw.color(liner);Fill.rect(x,y,w,h,angle);
        float dx=Mathf.cosDeg(angle),dy=Mathf.sinDeg(angle),tilt=(1+Mathf.sinDeg(phase))*.5f;
        float thickness=w*(.065f+.065f*tilt);
        for(int i=-1;i<=1;i++){
            float offset=i*w*.27f;
            float cx=x+dx*offset, cy=y+dy*offset;
            Draw.color(rim);Fill.rect(cx,cy,thickness,h*.85f,angle);
            Draw.color(blade);Fill.rect(cx-dx*thickness*.28f,cy-dy*thickness*.28f,thickness*.30f,h*.76f,angle);
        }
    }
    private static void window(float x,float y,float w,float h,float angle,float phase){
        Draw.color(window);Draw.alpha(.58f+.18f*Mathf.sinDeg(phase));Fill.rect(x,y,w,h,angle);
        Draw.color(filament);Draw.alpha(.49f+.18f*Mathf.sinDeg(phase-35));
        Fill.rect(x,y,w*.78f,h*.32f,angle);
    }
}
