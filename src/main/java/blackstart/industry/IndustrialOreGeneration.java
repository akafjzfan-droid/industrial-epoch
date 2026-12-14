package blackstart.industry;

import arc.util.Log;
import arc.Events;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Planets;
import mindustry.game.EventType.SaveLoadEvent;
import mindustry.maps.filters.GenerateFilter.GenerateInput;
import mindustry.maps.filters.OreFilter;
import mindustry.maps.planet.SerpuloPlanetGenerator;
import mindustry.type.Sector;
import mindustry.world.Tile;
import mindustry.world.Tiles;
import mindustry.world.WorldParams;

/** New-world generation only: no WorldLoad hook and no save-time terrain migration. */
public final class IndustrialOreGeneration {
    private static boolean customMapHookInstalled;
    private static final java.lang.reflect.Method nativeIndexReload=findNativeIndexReload();
    static int lastMigratedClay;
    private static java.lang.reflect.Method findNativeIndexReload(){
        java.lang.reflect.Method found=null;
        // Pinned engine has no public ore-index rebuild API. Bind by event signature,
        // not a compiler-generated lambda name, and never broadcast another world load.
        for(var method:mindustry.ai.BlockIndexer.class.getDeclaredMethods()){
            if(!java.lang.reflect.Modifier.isStatic(method.getModifiers())&&method.getReturnType()==void.class
                &&java.util.Arrays.equals(method.getParameterTypes(),new Class<?>[]{mindustry.game.EventType.WorldLoadEvent.class})){
                if(found!=null)throw new IllegalStateException("Ambiguous native ore-index reload interface");
                found=method;
            }
        }
        if(found==null)throw new IllegalStateException("Unsupported native ore-index reload interface");
        found.setAccessible(true);return found;
    }
    public static void install(){
        if(!customMapHookInstalled){
            customMapHookInstalled=true;
            Events.on(SaveLoadEvent.class,IndustrialOreGeneration::afterMapRead);
        }
        var current=Planets.serpulo.generator;
        if(current instanceof IronSerpuloGenerator)return;
        // Preserve another mod's generator rather than silently discarding its rules.
        if(current==null||current.getClass()!=SerpuloPlanetGenerator.class){
            Log.warn("[industrial-epoch] Custom Serpulo generator preserved; automatic campaign iron/clay adapter not installed.");
            return;
        }
        var replacement=new IronSerpuloGenerator();
        replacement.baseSeed=current.baseSeed;
        replacement.seed=current.seed;
        replacement.defaultLoadout=current.defaultLoadout;
        Planets.serpulo.generator=replacement;
    }
    /** SaveIO fires this after FilterContext has finished native map filters. */
    private static void afterMapRead(SaveLoadEvent event){
        if(Vars.state==null||Vars.world==null||Vars.net!=null&&Vars.net.client())return;
        var rules=Vars.state.rules;
        if(rules.editor||!Vars.headless&&Vars.ui!=null&&Vars.ui.editor!=null&&Vars.ui.editor.isShown())return;
        // Old maps/saves may still carry the legacy clay overlay. Migrate only that
        // exact overlay, after writing a save snapshot; never re-randomize on reload.
        boolean changed=migrateLegacyClay(Vars.world.tiles);
        if(event.isMap&&rules.sector==null&&rules.planet==Planets.serpulo){
            int seed=0x49524f4e;
            seed=31*seed+Vars.world.width();seed=31*seed+Vars.world.height();
            if(Vars.state.map!=null)seed=31*seed+Vars.state.map.tags.get("name","").hashCode();
            changed|=addIron(Vars.world.tiles,seed);
            changed|=addClay(Vars.world.tiles,seed^0x434c4159);
        }
        if(changed&&Vars.indexer!=null){
            try{nativeIndexReload.invoke(Vars.indexer,new mindustry.game.EventType.WorldLoadEvent());}
            catch(ReflectiveOperationException failure){throw new IllegalStateException("Native ore index could not follow generated clay",failure);}
        }
    }
    /** Only old authored ore-clay overlays are migrated; other floors/overlays are untouched. */
    public static boolean migrateLegacyClay(Tiles tiles){
        int count=0;
        for(var tile:tiles)if(tile!=null&&tile.overlay()==IndustrialContent.oreClay)count++;
        lastMigratedClay=count;
        if(count==0)return false;
        try{
            if(Vars.saveDirectory!=null){
                var backup=Vars.saveDirectory.child("blackstart-clay-legacy-backup-"+System.currentTimeMillis()+".txt");
                var data=new StringBuilder("x,y,floor,block,overlay\n");
                for(var tile:tiles)if(tile!=null&&tile.overlay()==IndustrialContent.oreClay)
                    data.append(tile.x).append(',').append(tile.y).append(',').append(tile.floor().name).append(',').append(tile.block().name).append(',').append(tile.overlay().name).append('\n');
                backup.writeString(data.toString());Log.info("[industrial-epoch] legacy clay backup: @",backup.absolutePath());
            }
        }catch(Throwable failure){Log.err("[industrial-epoch] clay backup failed; migration aborted",failure);return false;}
        for(var tile:tiles){
            if(tile==null||tile.overlay()!=IndustrialContent.oreClay)continue;
            tile.setFloor(IndustrialContent.clayGround);tile.clearOverlay();
        }
        Log.info("[industrial-epoch] migrated @ legacy clay overlay tiles to clay-ground",count);
        return true;
    }
    private static final class IronSerpuloGenerator extends SerpuloPlanetGenerator {
        @Override public void generate(Tiles tiles,Sector sector,WorldParams params){
            super.generate(tiles,sector,params);
            if(sector.planet==Planets.serpulo&&sector.preset==null){
                addIron(tiles,seed^(sector.id*0x9e3779b9)^0x49524f4e);
            }
        }
    }
    private static boolean freeSurface(Tile tile){
        return tile!=null&&tile.block()==Blocks.air&&tile.floor().hasSurface()&&!tile.floor().isLiquid
            &&(tile.overlay()==Blocks.air||tile.overlay()==IndustrialContent.oreIron);
    }
    private static boolean freeClaySurface(Tile tile){
        return tile!=null&&tile.block()==Blocks.air&&tile.floor().hasSurface()&&!tile.floor().isLiquid
            &&tile.floor()!=IndustrialContent.clayGround&&tile.overlay()==Blocks.air;
    }
    /**
     * New campaign sectors only. A drill-sized 4x4 clay yard is placed on untouched,
     * walkable ground near the spawn before the sparse native-style filter runs.
     * Existing ore, buildings, spawn markers, water and walls are never replaced.
     */
    static boolean addClay(Tiles tiles,int seed){
        // Deterministic broad patches, like sand: dry, walkable, empty ground only.
        // No OreFilter/overlay is used for new clay; existing resources/buildings survive.
        java.util.Random random=new java.util.Random(seed);
        int patches=3+random.nextInt(2);
        int changed=0;
        Tile spawn=null;for(var tile:tiles)if(tile.overlay()==Blocks.spawn){spawn=tile;break;}
        for(int p=0;p<patches;p++){
            int radius=6+random.nextInt(4);
            boolean placed=false;
            for(int attempt=0;attempt<160&&!placed;attempt++){
                int cx,cy;
                if(p==0&&spawn!=null){
                    int distance=10+random.nextInt(22);double angle=random.nextDouble()*Math.PI*2;
                    cx=spawn.x+Math.round((float)Math.cos(angle)*distance);
                    cy=spawn.y+Math.round((float)Math.sin(angle)*distance);
                }else{
                    cx=radius+1+random.nextInt(Math.max(1,tiles.width-2*radius-2));
                    cy=radius+1+random.nextInt(Math.max(1,tiles.height-2*radius-2));
                }
                if(cx-radius<1||cy-radius<1||cx+radius>=tiles.width-1||cy+radius>=tiles.height-1)continue;
                boolean free=true;
                for(int dy=-radius;dy<=radius&&free;dy++)for(int dx=-radius;dx<=radius;dx++){
                    if(dx*dx+dy*dy>radius*radius)continue;
                    var t=tiles.get(cx+dx,cy+dy);
                    if(!freeClaySurface(t)){free=false;break;}
                }
                if(!free)continue;
                for(int dy=-radius;dy<=radius;dy++)for(int dx=-radius;dx<=radius;dx++){
                    if(dx*dx+dy*dy>radius*radius)continue;
                    var t=tiles.get(cx+dx,cy+dy);
                    if(freeClaySurface(t)){t.setFloor(IndustrialContent.clayGround);changed++;}
                }
                placed=true;
            }
        }
        return changed>0;
    }
    /** Shares native editor noise settings; only untouched, open land may receive new ore. */
    static boolean addIron(Tiles tiles,int seed){
        boolean changed=false;
        OreFilter filter=new OreFilter();filter.ore=IndustrialContent.oreIron;
        filter.seed=seed;filter.scl=IndustrialContent.oreIron.oreScale;filter.threshold=IndustrialContent.oreIron.oreThreshold;
        var input=new GenerateInput();input.begin(tiles.width,tiles.height,(x,y)->tiles.get(x,y));
        for(var tile:tiles){
            if(!freeSurface(tile)||tile.overlay()!=Blocks.air)continue;
            input.set(tile);filter.apply(input);
            if(input.overlay==IndustrialContent.oreIron){tile.setOverlay(IndustrialContent.oreIron);changed=true;}
        }
        // Retain one drill-sized patch when terrain permits. Prefer extending a natural
        // deposit; never clear a wall, replace an ore/spawn marker or touch a building.
        Tile best=null;int bestScore=-1;
        for(int y=0;y<tiles.height-1;y++)for(int x=0;x<tiles.width-1;x++){
            int score=0;boolean valid=true;
            for(int dy=0;dy<2;dy++)for(int dx=0;dx<2;dx++){
                var tile=tiles.get(x+dx,y+dy);
                if(!freeSurface(tile)){valid=false;break;}
                if(tile.overlay()==IndustrialContent.oreIron)score++;
            }
            if(!valid)continue;
            if(score==4)return changed;
            if(score>bestScore){bestScore=score;best=tiles.get(x,y);}
        }
        if(best!=null)for(int dy=0;dy<2;dy++)for(int dx=0;dx<2;dx++){
            var tile=tiles.get(best.x+dx,best.y+dy);
            if(tile.overlay()!=IndustrialContent.oreIron){tile.setOverlay(IndustrialContent.oreIron);changed=true;}
        }
        return changed;
    }
    private IndustrialOreGeneration(){}
}
