package blackstart.campaign.part1;
import mindustry.type.*;
import mindustry.graphics.g3d.PlanetGrid.Ptile;
import mindustry.game.SectorInfo;
import mindustry.io.JsonIO;

/** Only this route replaces the native 'no scheduled waves means captured' shortcut. */
public final class PartOneSector extends Sector {
    public final int mission;
    public PartOneSector(Planet planet,Ptile tile,int mission){super(planet,tile);this.mission=mission;info=new LocalInfo();}
    public static final class LocalInfo extends SectorInfo {
        @Override public void write(){
            // This route has no offline simulation. SaveIO's world, inventory and wave are authoritative.
            // Native SectorInfo.write would replace them with a separately persisted estimate, including
            // zero/stale stock after a process interruption between the world save and settings save.
        }
    }
    @Override public boolean hasBase(){return super.hasBase()&&(mission!=0||PartOneCampaign.entryProblem(0)==null);}
    @Override public boolean isCaptured(){var c=PartOneState.readCampaign();return c!=null&&(c.completed()&(1<<mission))!=0;}
    private void pauseOffline(){
        if(info==null)return;
        // These rates only feed native unloaded-sector estimation; actual loaded inventory remains untouched.
        info.production.clear();info.rawProduction.clear();info.export.clear();info.imports.clear();info.lastImported.clear();
        info.waves=false;
    }
    @Override public void saveInfo(){
        pauseOffline();SectorInfo live=info;info=JsonIO.copy(live,new SectorInfo());
        try{super.saveInfo();}finally{info=live;}
    }
    @Override public void loadInfo(){super.loadInfo();info=JsonIO.copy(info,new LocalInfo());pauseOffline();PartOneTravel.refreshNativeBase(mission);}
    @Override public void clearInfo(){super.clearInfo();info=new LocalInfo();}
}
