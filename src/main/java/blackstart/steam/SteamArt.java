package blackstart.steam;
import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.world.Block;
import mindustry.world.blocks.liquid.Conduit;
import mindustry.type.Item;
/** Original generated PNGs stay intact; native region scale controls their game size. */
public final class SteamArt {
 public static void bind(Block b){
  if(Core.atlas==null)return;TextureRegion r=Core.atlas.find(b.name);
  if(r.found()){r.scale=b.size*32f/r.width;b.region=r;b.fullIcon=r;b.uiIcon=r;}
 }
 public static void bind(Item i){if(Core.atlas==null)return;TextureRegion r=Core.atlas.find(i.name);if(r.found()){r.scale=32f/r.width;i.fullIcon=r;i.uiIcon=r;}}

 @FunctionalInterface public interface ConnectionConsumer{void accept(float edgeX,float edgeY,int side);}
 private static final Color couplingDark=Color.valueOf("232a31"),couplingSteel=Color.valueOf("424c56"),couplingRim=Color.valueOf("76818a"),couplingShade=Color.valueOf("303944");
 /** Edge coordinates shared by rendering and its geometry audit; independent of stored liquid amounts. */
 public static int forEachLiquidConnection(Building b,ConnectionConsumer sink){
  if(b==null||b.tile==null||!b.block.hasLiquids)return 0;
  int count=0,min=-(b.block.size-1)/2,max=b.block.size/2;
  float half=b.block.size*4f;
  for(int side=0;side<4;side++)for(int offset=min;offset<=max;offset++){
   int px=b.tileX()+(side==0?max+1:side==2?min-1:offset);
   int py=b.tileY()+(side==1?max+1:side==3?min-1:offset);
   if(!(Vars.world.build(px,py) instanceof Conduit.ConduitBuild pipe)||pipe.team!=b.team)continue;
   Conduit conduit=(Conduit)pipe.block;
   if(!conduit.blends(pipe.tile,pipe.rotation,b.tileX(),b.tileY(),b.rotation,b.block))continue;
   // A pipe facing back into the dedicated output cannot receive from its front or feed that output port.
   if(side==b.rotation&&b.block.outputsLiquid&&pipe.rotation==(side+2)%4)continue;
   float edgeX=side==0?b.x+half:side==2?b.x-half:pipe.x;
   float edgeY=side==1?b.y+half:side==3?b.y-half:pipe.y;
   sink.accept(edgeX,edgeY,side);count++;
  }
  return count;
 }
 /** Small neutral metal joints sit below the original body and never represent liquid flow or status. */
 public static void drawLiquidConnections(Building b){
  float color=Draw.getColorPacked(),mix=Draw.getMixColorPacked();
  try{Draw.mixcol();forEachLiquidConnection(b,SteamArt::drawLiquidConnection);}
  finally{Draw.color(color);Draw.mixcol(mix);}
 }
 private static void drawLiquidConnection(float x,float y,int side){
  // Local u is outward; one tile is 8 world. The 22/32 pipe body is 5.5 wide.
  // Keep 3.5 hidden depth for the measured boiler silhouette; taper into the casing.
  Draw.color(couplingDark);quad(x,y,side,-3.5f,-1.9f,.3f,-2.65f,.3f,2.65f,-3.5f,1.9f);
  Draw.color(couplingSteel);quad(x,y,side,-3.5f,-1.5f,.3f,-2.2f,.3f,2.2f,-3.5f,1.5f);
  Draw.color(couplingShade);quad(x,y,side,-3.5f,-1.5f,.3f,-2.2f,.3f,-.9f,-3.5f,-.6f);
  Draw.color(couplingRim);quad(x,y,side,-3.5f,.45f,.3f,.75f,.3f,1.05f,-3.5f,.7f);
  // One short collar at the grid seam, not a long external sleeve.
  Draw.color(couplingDark);plate(x,y,side,-.4f,.25f,2.9f,.18f);
  Draw.color(couplingSteel);plate(x,y,side,-.25f,.1f,2.65f,.12f);
  Draw.color(couplingRim);quad(x,y,side,-.2f,-2.35f,-.05f,-2.35f,-.05f,2.35f,-.2f,2.35f);
 }
 /** Narrow mount seats overlay the rim only; original machinery remains unchanged underneath. */
 public static void drawLiquidConnectionMounts(Building b){
  float color=Draw.getColorPacked(),mix=Draw.getMixColorPacked();
  try{Draw.mixcol();forEachLiquidConnection(b,SteamArt::drawLiquidConnectionMount);}
  finally{Draw.color(color);Draw.mixcol(mix);}
 }
 private static void drawLiquidConnectionMount(float x,float y,int side){
  // A shallow seat follows the casing edge. No paired box or bolt field at corners.
  Draw.color(couplingDark);plate(x,y,side,-2.85f,-2.05f,2.35f,.2f);
  Draw.color(couplingSteel);plate(x,y,side,-2.7f,-2.2f,2.1f,.15f);
  Draw.color(couplingRim);quad(x,y,side,-2.6f,.6f,-2.3f,.6f,-2.3f,1.7f,-2.6f,1.7f);
 }
 private static void plate(float x,float y,int side,float lo,float hi,float half,float bevel){
  quad(x,y,side,lo,-half+bevel,hi,-half+bevel,hi,half-bevel,lo,half-bevel);
  quad(x,y,side,lo,half-bevel,hi,half-bevel,hi-bevel,half,lo+bevel,half);
  quad(x,y,side,lo+bevel,-half,hi-bevel,-half,hi,-half+bevel,lo,-half+bevel);
 }
 private static void quad(float x,float y,int side,float u1,float v1,float u2,float v2,float u3,float v3,float u4,float v4){
  float dx=side==0?1:side==2?-1:0,dy=side==1?1:side==3?-1:0;
  Fill.quad(x+dx*u1-dy*v1,y+dy*u1+dx*v1,x+dx*u2-dy*v2,y+dy*u2+dx*v2,
   x+dx*u3-dy*v3,y+dy*u3+dx*v3,x+dx*u4-dy*v4,y+dy*u4+dx*v4);
 }
}
