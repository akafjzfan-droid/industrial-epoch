package blackstart.art;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.*;
import arc.math.geom.Rect;
import blackstart.ControlledGenerator;
import blackstart.industry.IndustrialContent;
import blackstart.industry.IndustrialVisuals;
import blackstart.industry.e1.ArtEdge;
import blackstart.industry.e1.E1HotPlant;
import blackstart.industry.e1.E1Extractor;
import blackstart.industry.e1.E1FuelGenerator;
import blackstart.industry.e1.E1MaterialPlant;
import blackstart.industry.e1.E1ResidueCell;
import blackstart.steam.BatchMachine;
import blackstart.electric.StarterDrill;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.EventType.Trigger;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.graphics.Layer;
import mindustry.world.blocks.distribution.*;
import mindustry.world.blocks.liquid.Conduit;
import mindustry.world.blocks.environment.OverlayFloor;
import mindustry.world.blocks.storage.StorageBlock;
import mindustry.world.blocks.Autotiler;
import java.util.Set;

/** Client rendering for valid item contacts. Never queries inventory to pretend the interface is transferring. */
public final class EditionArt {
    private EditionArt() {}
    private static final Rect visible=new Rect();
    private static final TextureRegion strip=new TextureRegion(), cover=new TextureRegion();
    private static TextureRegion starterRotor,auxRotor;
    private static final int[] connected=new int[4],paired=new int[4];
    private static final Building[][] neighbours=new Building[4][];
    private static final int[] dx={1,0,-1,0},dy={0,1,0,-1};
    private static final Color shoulder=Color.valueOf("495348"),lit=Color.valueOf("969b84"),dark=Color.valueOf("282f29");
    private static final Set<String> hatches=Set.of(
        "blackstart-casting-table","blackstart-brick-kiln","blackstart-steel-furnace","blackstart-reduction-furnace","blackstart-industrial-depot",
        "blackstart-feedwater-conditioner","blackstart-fuel-boiler","blackstart-steam-workshop","blackstart-starter-assembly-bench","blackstart-electric-motor-bench",
        "blackstart-motor-winding-bench","blackstart-starter-power-drill","blackstart-e1-wireworks","blackstart-e1-ceramic-kiln",
        "blackstart-e1-roller","blackstart-e1-gearworks","blackstart-e1-remelter","blackstart-e1-drill","blackstart-e1-crusher","blackstart-e1-limekiln",
        "blackstart-e1-refractory-kiln","blackstart-e1-cement-kiln","blackstart-e1-cement-mill","blackstart-e1-glassworks","blackstart-e1-recovery",
        "blackstart-e1-residue-cell","blackstart-e1-cokery","blackstart-e1-blast-furnace","blackstart-e1-open-hearth"
    );
    public static void registerContentArt(){
        if(Vars.headless)return;
        IndustrialContent.castingTable.drawer=new FoundryRoof();
        for(String name:new String[]{"limestone","gypsum","soda-ash","bauxite","salt","cryolite","magnetite-low","magnetite-high"}){
            var deposit=Vars.content.block("blackstart-e1-deposit-"+name);
            if(deposit instanceof OverlayFloor floor)floor.variants=3;
        }
    }
    public static void install(){
        if(Vars.headless)return;
        WorldArtClarity.install();
        // Native conveyor drawing stays in control of phase, blend, ownership, movement and items.
        Conveyor belt=(Conveyor)Blocks.conveyor;
        for(int shape=0;shape<5;shape++)for(int frame=0;frame<4;frame++){
            TextureRegion t=belt.regions[shape][frame];
            t.scale=32f/t.width;
        }
        belt.region=belt.fullIcon=belt.uiIcon=belt.regions[0][0];
        starterRotor=Core.atlas.find("blackstart-starter-generator-rotor");
        auxRotor=Core.atlas.find("blackstart-auxiliary-generator-rotor");
        Events.on(mindustry.game.EventType.ResetEvent.class,e->StageMachines.clear());
        Events.on(mindustry.game.EventType.WorldLoadEvent.class,e->StageMachines.clear());
        Events.run(Trigger.draw,EditionArt::drawVisible);
    }
    private static boolean hasArt(Building b){
        return b!=null&&b.tile!=null&&!b.inFogTo(Vars.player.team())&&
            (b.block instanceof ControlledGenerator || hatches.contains(b.block.name)&&b.block.hasItems
            || StageMachines.hasOverlay(b));
    }
    private static void drawVisible(){
        if(Vars.player==null||Vars.state.isMenu()||Vars.indexer==null)return;
        Core.camera.bounds(visible);
        StageMachines.beginFrame();
        float color=Draw.getColorPacked(),mix=Draw.getMixColorPacked(),z=Draw.z();
        try{
            Draw.z(Layer.block+.065f);Draw.color();Draw.mixcol();
            Team viewer=Vars.player.team();
            Vars.indexer.eachBlock(viewer,visible,EditionArt::hasArt,EditionArt::drawBuilding);
            for(var team:Vars.state.teams.present)if(team.team!=viewer)
                Vars.indexer.eachBlock(team.team,visible,EditionArt::hasArt,EditionArt::drawBuilding);
        }finally{Draw.color(color);Draw.mixcol(mix);Draw.z(z);}
    }
    private static void drawBuilding(Building b){
        StageMachines.draw(b);
        if(b.block instanceof ControlledGenerator){
            if(IndustrialVisuals.active(b)){
                boolean small=b.block.size==2;
                float x=b.x+((small?27f:47f)-b.block.size*16f)/4f;
                float y=b.y+(b.block.size*16f-(small?32.5f:59.5f))/4f;
                float diameter=(small?25:32)*.25f;
                Draw.color();
                Draw.rect(small?starterRotor:auxRotor,x,y,diameter,diameter,(float)(IndustrialVisuals.clock()%360000)*(small?4:3));
            }
        }
        if(!b.block.hasItems || !canHandleItems(b))return;
        int n=b.block.size,first=-(n-1)/2,last=n/2;
        float half=n*4f;
        boolean any=false;
        for(int side=0;side<4;side++){
            connected[side]=paired[side]=0;
            if(neighbours[side]==null||neighbours[side].length<n)neighbours[side]=new Building[n];
            for(int slot=0;slot<n;slot++){
                int t=first+slot;
                int tx=b.tileX()+(side==0?last+1:side==2?first-1:t);
                int ty=b.tileY()+(side==1?last+1:side==3?first-1:t);
                Building other=Vars.world.build(tx,ty);
                neighbours[side][slot]=other;
                if(other==null||other.team!=b.team||other==b||other.block instanceof Conduit||other.inFogTo(Vars.player.team()))continue;
                if(matches(b,other)){connected[side]|=1<<slot;any=true;}
            }
        }
        if(!any)return;
        for(int sx=-1;sx<=1;sx+=2)for(int sy=-1;sy<=1;sy+=2){
            int horizontal=sx>0?0:2,vertical=sy>0?1:3,hSlot=sy>0?n-1:0,vSlot=sx>0?n-1:0;
            if((connected[horizontal]&(1<<hSlot))==0||(connected[vertical]&(1<<vSlot))==0)continue;
            paired[horizontal]|=1<<hSlot;paired[vertical]|=1<<vSlot;
            cornerBacking(b,half,sx,sy);
        }
        float depth=Math.min(3.35f,n*.72f);
        for(int side=0;side<4;side++)for(int slot=0;slot<n;slot++){
            if((connected[side]&(1<<slot))==0)continue;
            float along=4f-half+slot*8f,ex=b.x+(side%2==0?dx[side]*half:along);
            float ey=b.y+(side%2==0?along:dy[side]*half);
            boolean pair=(paired[side]&(1<<slot))!=0;
            mouth(neighbours[side][slot],ex,ey,side,pair?Math.min(1f,depth):depth,pair);
        }
        for(int sx=-1;sx<=1;sx+=2)for(int sy=-1;sy<=1;sy+=2){
            int horizontal=sx>0?0:2,slot=sy>0?n-1:0;
            if((paired[horizontal]&(1<<slot))==0)continue;
            float cx=b.x+sx*(half-.5f),cy=b.y+sy*(half-.5f);
            Draw.color(dark);Fill.rect(cx,cy,1,1);
            Draw.color(shoulder);Fill.rect(cx,cy,.74f,.74f);
            Draw.color(lit);Fill.rect(cx,cy+.31f,.7f,.09f);
        }
        Draw.color();
    }
    private static void cornerBacking(Building b,float half,int sx,int sy){
        float size=Math.min(7.9f,half*.50f), cx=b.x+sx*(half-size/2), cy=b.y+sy*(half-size/2);
        // Source coordinates and the crop must use the actual roof's rotation.
        int r=roofRotation(b);
        int lx=sx,ly=sy;
        for(int i=0;i<r;i++){int oldX=lx;lx=ly;ly=-oldX;}
        TextureRegion face=b.block.region;
        float du=face.u2-face.u,dv=face.v2-face.v,f=size/(half*2);
        cover.set(face);
        cover.u=face.u+(lx>0?1f-f:0f)*du;cover.u2=cover.u+f*du;
        cover.v=face.v+(ly>0?0f:1f-f)*dv;cover.v2=cover.v+f*dv;
        Draw.color(dark);Fill.rect(cx,cy,size,size);Draw.color(shoulder);Fill.rect(cx,cy,size-.17f,size-.17f);
        Draw.color();Draw.rect(cover,cx,cy,size,size,r*90f);
    }
    static int roofRotation(Building b){
        return b instanceof E1HotPlant.HotBuild || b instanceof E1FuelGenerator.FuelBuild ? b.rotation&3 : 0;
    }
    private static final int INPUT=1, OUTPUT=2;
    private static int solidRoles(Building host){
        if(!host.block.hasItems)return 0;
        if(host instanceof E1HotPlant.HotBuild hot){
            var recipe=hot.activeRecipe();
            return recipe==null?0:(recipe.inputs().isEmpty()?0:INPUT)|(recipe.outputs().isEmpty()?0:OUTPUT);
        }
        if(host.block instanceof ControlledGenerator || host.block instanceof StorageBlock || host.block instanceof E1ResidueCell)return INPUT;
        if(host.block instanceof E1Extractor extractor)return extractor.pump?0:OUTPUT;
        if(host.block instanceof StarterDrill)return OUTPUT;
        if(host.block instanceof BatchMachine batch)
            return (batch.inputs==null||batch.inputs.length==0?0:INPUT)|(batch.outputs==null||batch.outputs.length==0?0:OUTPUT);
        if(host.block instanceof E1MaterialPlant || hatches.contains(host.block.name))return INPUT|OUTPUT;
        return 0;
    }
    private static boolean canHandleItems(Building host){return solidRoles(host)!=0;}
    static boolean matches(Building host,Building neighbour){
        if(host==null||neighbour==null||host==neighbour||host.team!=neighbour.team || !host.proximity.contains(neighbour,true))return false;
        int roles=solidRoles(host);
        if(roles==0 || !ArtEdge.permitsItemContact(host,neighbour))return false;
        if(neighbour.block instanceof Conveyor){
            if(neighbour.front()==host)return (roles&INPUT)!=0;
            // Native armored belts accept a non-conveyor only from the rear, ordinary belts also accept sideways.
            return (roles&OUTPUT)!=0 && (!(neighbour.block instanceof ArmoredConveyor)||neighbour.back()==host);
        }
        if(neighbour.block==Blocks.unloader)return ((roles&OUTPUT)!=0 && host.block.unloadable) || (roles&INPUT)!=0;
        if(neighbour.block instanceof Autotiler tiler){
            return neighbour.block.hasItems && tiler.blends(neighbour.tile,neighbour.rotation,host.tileX(),host.tileY(),host.rotation,host.block);
        }
        if(neighbour.block instanceof StorageBlock)return (roles&OUTPUT)!=0;
        return neighbour.block instanceof Router||neighbour.block instanceof Junction||neighbour.block instanceof Sorter||
            neighbour.block instanceof OverflowGate;
    }
    private static void box(float ex,float ey,int s,float u,float v,float w,float h){
        Fill.rect(ex+dx[s]*u-dy[s]*v,ey+dy[s]*u+dx[s]*v,w,h,s*90f);
    }
    private static void taperedGuide(float ex,float ey,int s,float depth,float v){
        float sign=Math.signum(v),outer=v,near=v-sign*.24f,far=v-sign*.72f;
        float tx=dx[s],ty=dy[s];
        Fill.quad(ex-ty*outer,ey+tx*outer,
            ex-tx*depth-ty*outer,ey-ty*depth+tx*outer,
            ex-tx*depth-ty*far,ey-ty*depth+tx*far,
            ex-ty*near,ey+tx*near);
    }
    private static void mouth(Building other,float ex,float ey,int side,float depth,boolean pairedAtCorner){
        // Leave a narrow metal joint at each outer corner and a genuine break under the inner lip.
        float width=pairedAtCorner?6.7f:7.65f;
        Draw.color(dark);box(ex,ey,side,-depth/2,0,depth,width);
        if(other instanceof Conveyor.ConveyorBuild belt){
            Conveyor type=(Conveyor)belt.block;
            int phase=belt.enabled&&belt.clogHeat<=.5f&&!Vars.state.rules.editor?
                (int)(arc.util.Time.time*type.speed*8f*belt.timeScale()*belt.efficiency)%4:0;
            int rot=(belt.rotation==side||belt.rotation==(side+2)%4)?belt.rotation:side;
            TextureRegion src=type.regions[0][Math.floorMod(phase,4)];strip.set(src);
            float du=src.u2-src.u,dv=src.v2-src.v;
            if(rot==side)strip.u=src.u2-du*(depth/8f);else strip.u2=src.u+du*(depth/8f);
            float top=(8f-width)/16f;strip.v=src.v+dv*top;strip.v2=src.v2-dv*top;
            Draw.color();Draw.rect(strip,ex-dx[side]*depth/2,ey-dy[side]*depth/2,depth,width,rot*90f);
        }else{
            Draw.color(shoulder);for(float d=.45f;d<depth;d+=1.15f)box(ex,ey,side,-d,0,.26f,width-.7f);
        }
        // Keep the front of a paired inlet in the same light as the corresponding
        // single inlet. Sliding the long recess shadow toward the edge darkens the belt.
        if(!pairedAtCorner) {
            Draw.color(Color.black);Draw.alpha(.18f);
            box(ex,ey,side,-depth*.71f,0,depth*.58f,width-.32f);
        }
        Draw.color(shoulder);
        box(ex,ey,side,-depth*.5f,width*.5f-.23f,depth,.46f);
        box(ex,ey,side,-depth*.5f,-width*.5f+.23f,depth,.46f);
        if(!pairedAtCorner){
            taperedGuide(ex,ey,side,depth,width/2);
            taperedGuide(ex,ey,side,depth,-width/2);
        }
        Draw.color(lit);box(ex,ey,side,-depth*.55f,-width*.5f+.13f,depth*.9f,.15f);
        if(pairedAtCorner){
            // The nose behind the belt is narrower than one tile. It cannot paint
            // across the adjacent, perpendicular belt's front edge.
            Draw.color(dark);box(ex,ey,side,-1.18f,0,.27f,5.58f);
            Draw.color(shoulder);box(ex,ey,side,-1.38f,0,.14f,5.58f);
        }else{
            Draw.color(dark);box(ex,ey,side,-depth+.15f,0,.32f,width-.48f);
            Draw.color(shoulder);box(ex,ey,side,-depth-.12f,0,.23f,width+.10f);
        }
        Draw.color();
    }
}
