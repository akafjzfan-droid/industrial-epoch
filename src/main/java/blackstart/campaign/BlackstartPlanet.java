package blackstart.campaign;

import arc.Core;
import arc.util.Log;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Planets;
import mindustry.maps.generators.FileMapGenerator;
import mindustry.maps.planet.SerpuloPlanetGenerator;
import mindustry.type.Planet;
import mindustry.type.SectorPreset;

/**
 * Flag-gated engine registration for the 铁垣 campaign foundation.
 * Placeholder mesh/icon intentionally reuse Serpulo until the planet-art pass exists.
 * Default: disabled, so existing campaigns and saves are untouched.
 */
public final class BlackstartPlanet {
    public static final String SETTING_KEY="blackstart-campaign-planet";
    public static final String PLANET_NAME="iron-wall";
    public static Planet planet;
    public static SectorPreset foundry01;

    public static boolean enabled(){
        String property=System.getProperty(SETTING_KEY);
        if(property!=null)return Boolean.parseBoolean(property);
        return Core.settings!=null&&Core.settings.getBool(SETTING_KEY,true);
    }

    public static synchronized Planet install(){
        if(planet!=null)return planet;
        if(!enabled())return null;
        if(Vars.content==null||Planets.serpulo==null)return null;

        Planet p=new Planet(PLANET_NAME,Planets.serpulo,1f);
        p.generator=new SerpuloPlanetGenerator();
        p.icon="planets/serpulo";
        p.meshLoader=Planets.serpulo.meshLoader;
        p.cloudMeshLoader=Planets.serpulo.cloudMeshLoader;
        p.gridMeshLoader=Planets.serpulo.gridMeshLoader;
        p.grid=Planets.serpulo.grid;
        p.visible=true;
        p.accessible=true;
        p.alwaysUnlocked=true;
        p.defaultCore=Blocks.coreShard;
        p.startSector=0;
        p.allowLaunchToNumbered=false;
        p.allowSectorInvasion=false;
        p.ruleSetter=r->{
            // Do not override sector-preset waves/game-over rules here.
            r.infiniteResources=false;
        };
        planet=p;
        if(p.sectors==null)p.sectors=new arc.struct.Seq<>();
        if(p.sectors.size==0&&p.grid!=null){
            for(mindustry.graphics.g3d.PlanetGrid.Ptile tile:p.grid.tiles){
                if(tile!=null&&tile!=mindustry.graphics.g3d.PlanetGrid.Ptile.empty)p.sectors.add(new mindustry.type.Sector(p,tile));
            }
        }
        // SectorPreset.initialize divides by the planet's sector layout; the layout is
        // built during content init, so register the preset after that point.
        if(p.sectors!=null&&p.sectors.size>0)registerSectorPreset(p);
        else arc.Events.on(mindustry.game.EventType.ContentInitEvent.class,event->registerSectorPreset(p));
        BlackstartTechTree.install(p);
        return p;
    }
    private static FileMapGenerator loadSectorGenerator(SectorPreset preset){
        try{
            try(var in=BlackstartPlanet.class.getResourceAsStream("/maps/blackstart-iron-wall/blackstart-foundry-01.msav")){
                if(in!=null){
                    var temp=java.nio.file.Files.createTempFile("blackstart-foundry-", ".msav");
                    java.nio.file.Files.copy(in,temp,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    var map=mindustry.io.MapIO.createMap(new arc.files.Fi(temp.toFile()),true);
                    return new FileMapGenerator(map,preset);
                }
            }
            if(Vars.mods!=null){
                var mod=Vars.mods.getMod("blackstart");
                if(mod!=null){
                    var file=mod.root.child("maps/blackstart-iron-wall/blackstart-foundry-01.msav");
                    if(file.exists())return new FileMapGenerator(mindustry.io.MapIO.createMap(file,true),preset);
                }
            }
            if(Vars.maps!=null)return new FileMapGenerator(Vars.maps.loadInternalMap("blackstart-iron-wall/blackstart-foundry-01"),preset);
        }catch(Throwable failure){
            Log.err("[blackstart] could not load foundry sector map",failure);
        }
        return null;
    }
    static void registerSectorPreset(Planet p){
        if(foundry01!=null||p==null||p.sectors==null||p.sectors.size==0)return;
        try{
            SectorPreset preset=new SectorPreset("foundry-01",p,0);
            preset.generator=loadSectorGenerator(preset);
            preset.addStartingItems=true;
            preset.captureWave=0;
            preset.rules=r->{
                r.infiniteResources=false;r.lighting=false;r.fog=false;r.staticFog=false;r.borderDarkness=false;
                r.waves=true;r.waveTimer=true;r.waveTeam=mindustry.game.Team.crux;
                r.wavesSpawnAtCores=false;r.initialWaveSpacing=180f;r.waveSpacing=90f;
                r.spawns=mindustry.game.Waves.generate(0.35f);
                r.canGameOver=true;
            };
            foundry01=preset;
            p.preset(0,preset);
        }catch(Throwable failure){
            Log.err("[blackstart] planet placeholder sector registration failed",failure);
        }
    }
    private BlackstartPlanet(){}
}
