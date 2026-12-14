package blackstart.visual;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.graphics.Drawf;
import mindustry.type.Liquid;
import mindustry.world.blocks.Autotiler.SliceMode;
import mindustry.world.blocks.liquid.Conduit;

/** Rendering only: the engine retains conduit topology, transport and serialization. */
public final class RoundConduitSkin {
    private static Conduit conduit;
    private static TextureRegion plain, flange, window;
    private static final Color emptySight = Color.valueOf("23282f");
    private static final TextureRegion[][] fluidWindows = new TextureRegion[2][50];

    private RoundConduitSkin(){}

    public static void install(){
        conduit = (Conduit)Blocks.conduit;
        conduit.buildType = () -> new RoundBuild(conduit);
        if(!Vars.headless){
            plain = region("blackstart-round-conduit-plain");
            flange = region("blackstart-round-conduit-flange");
            window = region("blackstart-round-conduit-window");
        }
    }

    private static TextureRegion region(String name){
        TextureRegion r = Core.atlas.find(name);
        if(!r.found()) throw new IllegalStateException("Missing round conduit region: " + name);
        return r;
    }

    /** Decorative cadence is world-aligned and unchanged by reversing a pipe. */
    public static int phase(int tileX, int tileY, int rotation){
        return Math.floorMod((rotation & 1) == 0 ? tileX : tileY, 4);
    }

    private static TextureRegion fluidWindow(Liquid liquid){
        int group = liquid.gas ? 1 : 0, frame = liquid.getAnimationFrame();
        TextureRegion full = Vars.renderer.fluidFrames[group][frame];
        TextureRegion cropped = fluidWindows[group][frame];
        if(cropped == null || cropped.texture != full.texture){
            // Same native animated pixels, cropped to PNG x=[18,23), y=[15,17).
            cropped = new TextureRegion(full, 18, 15, 5, 2);
            fluidWindows[group][frame] = cropped;
        }
        return cropped;
    }

    public static class RoundBuild extends Conduit.ConduitBuild {
        public RoundBuild(Conduit owner){ owner.super(); }

        @Override
        protected void drawAt(float drawX, float drawY, int bits, int rotation, SliceMode slice, boolean bottom){
            float color = Draw.getColorPacked(), mix = Draw.getMixColorPacked();
            float scaleX = Draw.xscl, scaleY = Draw.yscl, z = Draw.z();
            try{
                // Native half-tile extensions use a continuous plain tube. No partial
                // glass or extra collar is introduced at these geometry-only joints.
                if(slice != SliceMode.none){
                    if(!bottom){
                        Draw.color();
                        Draw.rect(conduit.sliced(plain, slice), drawX, drawY, rotation * 90f);
                    }
                    return;
                }
                int decoration = phase(tileX(), tileY(), rotation);
                boolean sight = bits == 0 && decoration == 2;
                if(bottom){
                    if(sight){
                        Draw.color(emptySight);
                        Draw.rect(conduit.botRegions[0], drawX, drawY, rotation * 90f);
                    }
                    return;
                }
                if(sight){
                    // The window centre is (20.5,16) in the native 32px canvas:
                    // local +X = 1.125 world, local Y = 0. Do not draw fluid outside it.
                    float angle = rotation * 90f;
                    float forward = 1.125f * scaleX;
                    Liquid liquid = liquids.current();
                    Drawf.liquid(fluidWindow(liquid),
                        drawX + Mathf.cosDeg(angle) * forward,
                        drawY + Mathf.sinDeg(angle) * forward,
                        smoothLiquid, liquid.color.write(Tmp.c1).a(1f), angle);
                }
                TextureRegion shell = bits != 0 ? conduit.topRegions[bits]
                    : decoration == 0 ? flange : sight ? window : plain;
                Draw.color();
                Draw.rect(shell, drawX, drawY, rotation * 90f);
            }finally{
                Draw.color(color);
                Draw.mixcol(mix);
                Draw.scl(scaleX, scaleY);
                Draw.z(z);
            }
        }
    }
}
