package blackstart;

import arc.Core;
import arc.Events;
import arc.Settings;
import mindustry.Vars;
import mindustry.content.Planets;
import mindustry.game.EventType;
import mindustry.type.Planet;
import java.util.Objects;
import static blackstart.IndustrialDifficultyPolicy.*;

/** Host-local planet authority; active world snapshots travel through native Rules. */
public final class PlanetIndustrialPolicy {
    public static final String WORLD_MARKER="blackstart.industrial.planet.source";
    public enum Result { SAVED,NO_CHANGE,READ_ONLY,STALE,INVALID,FAILED }
    private static boolean installed,synchronizing;
    private static Object cachedSettings;private static Planet cachedPlanet;private static String cachedRaw;private static Parsed cached;
    private PlanetIndustrialPolicy(){}
    public static String key(Planet p){return "blackstart.industrial.planet.v1."+p.name;}
    public static String raw(Planet p){return Core.settings==null||p==null?null:Core.settings.getString(key(p),null);}
    public static Parsed read(Planet p){
        String value=raw(p);if(cached!=null&&cachedSettings==Core.settings&&cachedPlanet==p&&Objects.equals(cachedRaw,value))return cached;
        cachedSettings=Core.settings;cachedPlanet=p;cachedRaw=value;return cached=parse(value);
    }
    public static boolean supportedPlanet(Planet p){return p!=null&&(p==Planets.serpulo
        ||blackstart.campaign.part1.PartOneCampaign.planet!=null&&p==blackstart.campaign.part1.PartOneCampaign.planet);}
    public static boolean campaign(){return Vars.state!=null&&Vars.state.rules!=null&&!Vars.state.isEditor()
        &&!Vars.state.rules.editor&&Vars.state.rules.sector!=null&&supportedPlanet(Vars.state.rules.sector.planet);}
    public static boolean anyCampaign(){return Vars.state!=null&&Vars.state.rules!=null&&!Vars.state.isEditor()&&!Vars.state.rules.editor&&Vars.state.rules.sector!=null;}
    public static boolean enforced(){return campaign()&&Vars.state.rules.sector.planet.name.equals(BlackstartParams.get(WORLD_MARKER,null));}
    public static void install(){
        if(installed)return;installed=true;
        Events.on(EventType.RulesLoadEvent.class,e->{if(e.rules==Vars.state.rules)synchronize();});
        Events.on(EventType.SaveLoadEvent.class,e->{if(!e.isMap)synchronize();});
        Events.run(EventType.Trigger.beforeGameUpdate,PlanetIndustrialPolicy::synchronize);
    }
    public static Result save(Planet p,Config proposal,String expectedRaw,boolean repair){
        if(Vars.net!=null&&Vars.net.client())return Result.READ_ONLY;
        if(!supportedPlanet(p)||Core.settings==null||!validate(proposal))return Result.INVALID;
        String old=raw(p);if(!Objects.equals(old,expectedRaw))return Result.STALE;
        Parsed previous=parse(old);if(previous.state()==ConfigState.INVALID&&!repair||repair&&previous.state()!=ConfigState.INVALID)return Result.INVALID;
        if(previous.state()==ConfigState.VALID&&previous.config().preset()==proposal.preset()&&previous.config().startupScale()==proposal.startupScale()){
            if(campaign()&&Vars.state.rules.sector.planet==p&&!matches(p,previous.config(),IndustrialDifficultyPolicy.snapshot())&&!fitsActive(previous.config()))return Result.INVALID;
            synchronize();return Result.NO_CHANGE;
        }
        long rev=previous.rawRevision();if(rev==Long.MAX_VALUE)return Result.INVALID;
        Config next=new Config(1,proposal.preset(),proposal.startupScale(),rev+1);
        String encoded=encode(next);
        if(campaign()&&Vars.state.rules.sector.planet==p&&!fitsActive(next))return Result.INVALID;
        if(!persist(p,old,encoded))return Result.FAILED;
        synchronize();return Result.SAVED;
    }
    private static boolean persist(Planet p,String previous,String encoded){
        String k=key(p);boolean existed=Core.settings.has(k);Object old=Core.settings.get(k,null);
        Core.settings.put(k,encoded);
        try{
            Core.settings.saveValues();Settings independent=new Settings();independent.loadValues(Core.settings.getSettingsFile());
            if(!encoded.equals(independent.getString(k,null)))throw new IllegalStateException("Planet policy disk readback mismatch");
            return true;
        }catch(Exception failure){
            if(existed)Core.settings.put(k,old);else Core.settings.remove(k);
            // A save may write before failing: attempt to restore disk as well, never claim success.
            try{Core.settings.saveValues();}catch(Exception ignored){}
            arc.util.Log.warn("[bs] planet industrial policy save failed: @",failure.getClass().getSimpleName());return false;
        }
    }
    private static boolean matches(Planet p,Config desired,Snapshot local){
        return local.state()==ConfigState.VALID&&local.config().preset()==desired.preset()&&local.config().startupScale()==desired.startupScale()
            &&p.name.equals(BlackstartParams.get(WORLD_MARKER,null));
    }
    private static boolean fitsActive(Config c){
        Snapshot local=IndustrialDifficultyPolicy.snapshot();long rev=Math.max(local.config().revision(),c.revision());
        if(rev==Long.MAX_VALUE)return false;
        var candidate=Vars.state.rules.copy();candidate.tags.put(WORLD_MARKER,Vars.state.rules.sector.planet.name);
        return BlackstartParams.fitsRules(candidate,KEY,encode(new Config(1,c.preset(),c.startupScale(),rev+1)));
    }
    public static void synchronize(){
        if(synchronizing||!campaign()||Core.settings==null||Vars.net!=null&&Vars.net.client())return;
        synchronizing=true;
        try{
            Planet p=Vars.state.rules.sector.planet;String value=raw(p);
            if(value==null){
                String oldTemplate=Core.settings.getString(IndustrialDifficultyDefaults.key(p),null);
                var template=IndustrialDifficultyDefaults.parseTemplate(oldTemplate);
                if(oldTemplate==null||!template.valid())return;
                var c=template.config();value=encode(new Config(1,c.preset(),c.startupScale(),1));
                if(!persist(p,null,value))return;
            }
            var authority=read(p);if(authority.state()!=ConfigState.VALID)return;
            var desired=authority.config();var local=IndustrialDifficultyPolicy.snapshot();
            if(matches(p,desired,local))return;
            long rev=Math.max(local.config().revision(),desired.revision());if(rev==Long.MAX_VALUE)return;
            BlackstartParams.setPlanetProfile(p.name,encode(new Config(1,desired.preset(),desired.startupScale(),rev+1)));
            // A paused Apply must update the native construction gate along with the recipe snapshot.
            if(blackstart.campaign.part1.PartOneState.mode()&&!blackstart.campaign.part1.PartOneMaps.initializingFreshMission())blackstart.campaign.part1.PartOnePolicy.apply();
        }finally{synchronizing=false;}
    }
}
