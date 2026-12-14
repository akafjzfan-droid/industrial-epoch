package blackstart.campaign.part1;

import arc.Events;
import arc.struct.Seq;
import mindustry.content.Blocks;
import mindustry.content.Planets;
import mindustry.content.TechTree;
import mindustry.game.EventType;
import mindustry.maps.planet.SerpuloPlanetGenerator;
import mindustry.type.ItemStack;
import mindustry.type.Planet;
import mindustry.type.Sector;
import mindustry.type.SectorPreset;
import mindustry.game.Rules;

/** Published sector identities stay stable while the player-facing campaign becomes one Ironwall. */
public final class PartOneCampaign {
    public static final String[] IDS={"early-landing","early-steamworks","early-expansion"};
    public static Planet planet;
    public static final SectorPreset[] missions=new SectorPreset[3];
    private PartOneCampaign(){}

    public static void load(){
        if(planet!=null)return;
        Planet p=new Planet("iron-wall-early",Planets.serpulo,1f){
            @Override public void clearStats(){
                PartOneCampaignReset.onNativeClear();
                super.clearStats();
            }
            @Override public void setLastSector(Sector sector){
                // Native Control calls this before deciding whether a saved sector must regenerate.
                if(sector instanceof PartOneSector local)PartOneTravel.refreshNativeBase(local.mission);
                super.setLastSector(sector);
            }
        };
        p.generator=new SerpuloPlanetGenerator();
        p.icon="planets/serpulo";
        p.meshLoader=Planets.serpulo.meshLoader;
        p.cloudMeshLoader=Planets.serpulo.cloudMeshLoader;
        p.gridMeshLoader=Planets.serpulo.gridMeshLoader;
        p.grid=Planets.serpulo.grid;
        p.visible=true;p.accessible=true;p.alwaysUnlocked=true;
        p.defaultCore=Blocks.coreShard;p.startSector=0;p.defaultEnv=Planets.serpulo.defaultEnv;
        p.allowLaunchToNumbered=false;p.allowSectorInvasion=false;p.allowWaves=true;p.clearSectorOnLose=true;
        p.allowLaunchSchematics=false;p.allowLaunchLoadout=true;p.allowCampaignRules=false;
        p.ruleSetter=r->{r.infiniteResources=false;};
        planet=p;
        if(p.sectors==null)p.sectors=new Seq<>();
        if(p.sectors.isEmpty()&&p.grid!=null){
            for(var tile:p.grid.tiles)if(tile!=null&&tile!=mindustry.graphics.g3d.PlanetGrid.Ptile.empty)p.sectors.add(new Sector(p,tile));
        }
        if(!p.sectors.isEmpty())register();
        else Events.on(EventType.ContentInitEvent.class,e->register());
        Events.on(EventType.ContentInitEvent.class,e->PartOnePolicy.registerPlanet());
        Events.on(EventType.WorldLoadEvent.class,e->{if(!PartOneMaps.generating){PartOneMaps.afterWorldLoad();PartOneState.recoverPayment();PartOnePolicy.apply();}});
        Events.on(EventType.SaveLoadEvent.class,e->{if(!PartOneMaps.generating){PartOneState.recoverPayment();PartOnePolicy.apply();PartOneTravel.loaded();}});
        Events.on(EventType.ResetEvent.class,e->{PartOnePolicy.restore();PartOneTravel.loaded();});
        PartOneProgress.install();
    }

    public static int missionIndex(Rules rules){
        if(rules==null||rules.sector==null||rules.sector.planet!=planet||planet==null)return -1;
        for(int i=0;i<missions.length;i++)if(rules.sector.preset==missions[i]&&missions[i]!=null)return i;
        return -1;
    }
    public static boolean onNewMission(int index){
        boolean begun=PartOneState.begin(index);
        if(begun){if(index==1)blackstart.electric.FirstSteamPower.initializeForNewWorld();PartOnePolicy.initialize();PartOneSupplies.initialize(index);}
        return begun;
    }
    public static boolean powerWitnessEnabled(){return PartOneState.valid()&&PartOnePolicy.valid()&&PartOneState.readMission().index()==1&&PartOneProgress.amount("dynamo")==1;}
    public static void install(){
        Events.run(EventType.Trigger.update,PartOneTravel::beforeUpdate);
        Events.run(EventType.Trigger.afterGameUpdate,()->{
            if(powerWitnessEnabled()&&blackstart.electric.FirstSteamPower.status().state().equals("completed"))PartOneState.promotePower();
            PartOneDefense.update();
            if(mindustry.Vars.state.isPlaying())PartOneTravel.finishArrival();
        });
        Events.on(EventType.SectorLaunchEvent.class,e->PartOneTravel.finishArrival());
        Events.on(EventType.GameOverEvent.class,e->{if(e.winner!=mindustry.Vars.state.rules.defaultTeam)PartOneState.recordDefeat();});
    }
    public static boolean capture(){
        if(!PartOneProgress.active()||!PartOneProgress.industrialComplete()||PartOneProgress.amount("defenseWon")!=1||PartOneDefense.enemies()!=0||mindustry.Vars.state.rules.defaultTeam.core()==null)return false;
        return PartOneState.capture();
    }
    public static void syncUnlocks(){for(int i=0;i<3;i++)if(canEnter(i))missions[i].quietUnlock();}
    public static boolean canEnter(int index){
        if(index==0)return true;if(index<0||index>2)return false;
        var c=PartOneState.readCampaign();return c!=null&&(c.completed()&(1<<(index-1)))!=0;
    }

    /** Native launch eligibility is separate from earned campaign knowledge. Never reset an orphan record. */
    public static String entryProblem(int index){
        if(index!=0||missions[0]==null)return null;
        var campaign=PartOneState.readCampaign();
        if(campaign==null&&java.nio.file.Files.exists(PartOneState.file()))return "entry-record";
        return PartOneTravel.hasBase(0)||PartOneTravel.canBeginFirst()?null:"entry-base-missing";
    }
    public static boolean nativeEntryUnlocked(int index){return canEnter(index)&&entryProblem(index)==null;}

    @SuppressWarnings({"rawtypes","unchecked"})
    private static void register(){
        if(missions[0]!=null||planet==null||planet.sectors.isEmpty())return;
        // These are the IDs shipped in 0.65. Do not derive save paths from neighbor iteration order.
        Sector[] sectors={planet.sectors.get(0),planet.sectors.get(92),planet.sectors.get(93)};
        for(int i=0;i<missions.length;i++){
            Sector original=sectors[i];sectors[i]=new PartOneSector(planet,original.tile,i);planet.sectors.set(original.id,sectors[i]);
            // The (name, planet, id) constructor immediately loads an internal map.
            // Mod-owned maps are attached explicitly after content registration.
            final int stage=i;
            SectorPreset p=new SectorPreset(IDS[i],(mindustry.mod.Mods.LoadedMod)null){
                @Override public boolean unlocked(){return PartOneCampaign.nativeEntryUnlocked(stage);}
                @Override public boolean unlockedNow(){return PartOneCampaign.nativeEntryUnlocked(stage);}
            };
            p.planet=planet;p.sector=sectors[i];p.originalPosition=sectors[i].id;
            if(p.description==null)p.description="Early industry mission "+(i+1);
            p.captureWave=0;p.alwaysUnlocked=i==0;p.addStartingItems=i==0;
            p.overrideLaunchDefaults=true;p.allowLaunchSchematics=false;p.allowLaunchLoadout=i>0;
            p.rules=r->{r.infiniteResources=false;r.canGameOver=true;r.winWave=0;};
            missions[i]=p;planet.preset(sectors[i].id,p);
            p.generator=new PartOneMaps.Generator(p,i);
        }
        mindustry.io.JsonIO.json.setSerializer((Class)PartOneSector.class,mindustry.io.JsonIO.json.getSerializer(Sector.class));
        planet.techTree=PartOneTechnologyTree.build();
        tagTree(planet.techTree);
        archiveLegacy();
    }
    private static void tagTree(TechTree.TechNode node){node.planet=planet;for(var child:node.children)tagTree(child);}
    private static void removeTree(TechTree.TechNode node){
        for(var child:node.children.copy())removeTree(child);
        TechTree.roots.remove(node);node.content.techNodes.remove(node);
        if(node.content.techNode==node)node.content.techNode=node.content.techNodes.firstOpt();
        node.remove();
    }
    private static void archiveLegacy(){
        var legacy=blackstart.campaign.BlackstartPlanet.planet;
        if(legacy==null)return;
        legacy.visible=false;legacy.accessible=false;legacy.removed=true;
        // Native PlanetDialog.selectable ignores visible/accesssible, but honors removed.
        // Content IDs, sectors, presets and the generator remain registered for save readability.
        // Keep legacy content and preset identity: Saves.load may otherwise MOVE the user's files.
        if(legacy.techTree!=null)removeTree(legacy.techTree);
        legacy.techTree=null;
    }
}
