package blackstart.campaign;

import arc.Core;
import arc.Events;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.ctype.ContentType;
import mindustry.ctype.UnlockableContent;

import java.util.*;

/** Sector-capture progress and its durable settings key. No sprite or block behavior changes. */
public final class CampaignDirector {
    public static final String KEY="blackstart.campaign.progress.v1";
    private static CampaignProgress progress;
    private static boolean installed;

    public static synchronized void install(){
        if(installed)return;installed=true;
        FoundryChapter.install();
        InitialChapter.install();
        Events.on(EventType.SectorCaptureEvent.class,event->{
            if(event.sector==null||event.sector.planet!=BlackstartPlanet.planet)return;
            String preset=event.sector.preset==null?null:event.sector.preset.name;
            if(preset==null)return;
            String prefix="blackstart-";
            if(preset.startsWith(prefix))preset=preset.substring(prefix.length());
            completeSector(preset);
        });
        Events.on(EventType.WorldLoadEvent.class,event->{CampaignTechLock.apply(Vars.state.rules);applyResearched();});
        Events.run(EventType.Trigger.update,()->{
            if(Vars.state!=null&&Vars.state.tick%60==0)checkObjectives();
        });
    }
    public static synchronized CampaignProgress progress(){
        if(progress==null)progress=load();
        return progress;
    }
    /** Test/support hook; deliberately not wired to a player-facing reset yet. */
    public static synchronized void reset(){
        progress=new CampaignProgress(BlackstartCampaign.graph());
        if(Core.settings!=null)Core.settings.put(KEY,"");
    }
    public static synchronized boolean completeSector(String sectorId){
        CampaignSector sector=null;
        for(var candidate:BlackstartCampaign.sectors())if(candidate.id.equals(sectorId)){sector=candidate;break;}
        if(sector==null)return false;
        boolean changed=false;
        for(String nodeId:sector.nodeIds)changed|=progress().complete(nodeId);
        if(changed){persist();applyResearched();}
        return changed;
    }
    /** Foundry-01 completes when the player actually has 10 steel in the sharded core. */
    public static synchronized boolean checkObjectives(){
        if(Vars.state==null||Vars.state.rules==null||Vars.state.rules.sector==null)return false;
        if(Vars.state.rules.sector.planet!=BlackstartPlanet.planet)return false;
        String preset=Vars.state.rules.sector.preset==null?null:Vars.state.rules.sector.preset.name;
        if(preset==null||!preset.endsWith("foundry-01"))return false;
        var core=mindustry.game.Team.sharded.core();
        if(core==null||core.items.get(blackstart.industry.IndustrialContent.steel)<10)return false;
        return completeSector("foundry-01");
    }
    private static CampaignProgress load(){
        String raw=Core.settings==null?null:Core.settings.getString(KEY,"");
        try{return CampaignProgress.parse(BlackstartCampaign.graph(),raw);}
        catch(IllegalArgumentException invalid){return new CampaignProgress(BlackstartCampaign.graph());}
    }
    private static void persist(){
        if(Core.settings!=null)Core.settings.put(KEY,progress().serialize());
    }
    private static void applyResearched(){
        if(Vars.state==null||Vars.state.rules==null)return;
        for(CampaignNode node:progress().completed().stream().map(id->BlackstartCampaign.graph().node(id)).toList()){
            for(String id:node.contentIds){
                UnlockableContent content=Vars.content.getByName(ContentType.block,id);
                if(content==null)content=Vars.content.getByName(ContentType.item,id);
                if(content!=null)Vars.state.rules.researched.add(content);
            }
        }
    }
    private CampaignDirector(){}
}
