package blackstart.campaign.part1;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.io.MapIO;
import mindustry.maps.generators.FileMapGenerator;
import mindustry.type.*;
import mindustry.world.*;

/** Immutable authored terrain, native file-map loading, and one explicit new-attempt boundary. */
public final class PartOneMaps {
    public static boolean generating;
    private static Rules newRules;
    private static int newIndex=-1;
    private PartOneMaps(){}
    /** In-memory native generation ticket only; never inferred from a missing/invalid saved record. */
    public static boolean initializingFreshMission(){return generating||newIndex>=0&&newRules==Vars.state.rules;}
    public static void afterWorldLoad(){
        if(generating)return;
        if(newRules==Vars.state.rules){
            int index=newIndex;
            try{
                // Profile authority must precede begin/first save, while native map bans are still unowned.
                blackstart.PlanetIndustrialPolicy.synchronize();
                if(!PartOneCampaign.onNewMission(index))throw new IllegalStateException("part1: new mission rejected: "+PartOneState.issue());
                PartOneTravel.markArrival(index);
            }finally{newRules=null;newIndex=-1;}
        }
    }
    public static ItemStack[] landing(){return ItemStack.with(Items.copper,900,Items.lead,700,Items.graphite,180,Items.silicon,200,Items.metaglass,360,Items.coal,120);}
    public static void rules(Rules r,int index){
        r.infiniteResources=false;r.editor=false;r.pvp=false;r.attackMode=false;r.canGameOver=true;
        r.defaultTeam=Team.sharded;r.waveTeam=Team.crux;r.waves=true;r.waveTimer=false;r.waitEnemies=true;r.winWave=0;
        r.fog=false;r.staticFog=false;r.buildCostMultiplier=1;r.buildSpeedMultiplier=1;r.unitCap=30;
        r.env=Planets.serpulo.defaultEnv;r.planet=PartOneCampaign.planet;
        r.weather.clear();r.spawns.clear();r.loadout.clear();if(index==0)r.loadout.addAll(landing());
        r.tags.put("blackstart.part1.map",PartOneCampaign.IDS[index]+":1");
        r.tags.put("blackstart.part1.enemyRoster","0701-1");
        // New generations only: finite native waves mix the existing industrial vehicle with Serpulo units.
        for(int wave=0;wave<6;wave++){
            boolean track=wave>=5-index;
            SpawnGroup g=new SpawnGroup(UnitTypes.dagger);g.begin=wave;g.end=wave;g.unitAmount=(wave<3?1+index:3+index*2)+(wave%3)-(track?2:0);g.max=g.unitAmount;g.unitScaling=Float.MAX_VALUE;r.spawns.add(g);
            if(index>0&&wave>=4){SpawnGroup crawler=new SpawnGroup(UnitTypes.crawler);crawler.begin=wave;crawler.end=wave;crawler.unitAmount=index;crawler.max=index;crawler.unitScaling=Float.MAX_VALUE;r.spawns.add(crawler);}
            if(track){SpawnGroup tank=new SpawnGroup(blackstart.industry.IndustrialContent.lightTrackEnemy);tank.begin=wave;tank.end=wave;tank.unitAmount=1;tank.max=1;tank.unitScaling=Float.MAX_VALUE;r.spawns.add(tank);}
            if(index>0&&wave>=6-index){SpawnGroup air=new SpawnGroup(UnitTypes.flare);air.begin=wave;air.end=wave;air.unitAmount=1;air.max=1;air.unitScaling=Float.MAX_VALUE;r.spawns.add(air);}
        }
    }
    public static final class Generator extends FileMapGenerator {
        final int index;
        public Generator(SectorPreset p,int index){super(p);this.index=index;}
        @Override public void generate(Tiles tiles,WorldParams params){
            if(!PartOneCampaign.canEnter(index))throw new IllegalStateException("part1: predecessor not complete");
            PartOneTravel.authorizeGeneration(index);
            try{
                generating=true;
                var loaded=Vars.mods.getMod("blackstart");var file=loaded.root.child("maps").child("part1").child(PartOneCampaign.IDS[index]+".msav");
                var map=MapIO.createMap(file,true);if(Vars.maps.byName(map.name())==null)Vars.maps.all().add(map);
                new FileMapGenerator(map,PartOneCampaign.missions[index]).generate(tiles,params);
                rules(Vars.state.rules,index);
                // This branch only runs for fresh generation, never when loading a saved base.
                Vars.state.rules.tags.remove(PartOneBriefings.LAYOUT_KEY);
                String layout=map.tags.get(PartOneBriefings.LAYOUT_KEY);
                if(layout!=null)Vars.state.rules.tags.put(PartOneBriefings.LAYOUT_KEY,layout);
                // Core registration finishes in World.endMapLoad; only this in-memory generation ticket may initialize it.
                newRules=Vars.state.rules;newIndex=index;
            }catch(java.io.IOException e){throw new RuntimeException(e);}
            finally{generating=false;}
        }
    }
}
