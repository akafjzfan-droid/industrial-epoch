package blackstart;

import arc.Events;
import arc.util.Log;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import mindustry.Vars;
import mindustry.core.GameState;
import mindustry.core.World;
import mindustry.game.EventType;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Locale;

/** One world-owned industrial profile; native power adaptation is its first consumer. */
public final class IndustrialDifficultyPolicy {
    public static final String KEY="blackstart.industrial.profile";
    public static final String UNIFIED="blackstart.industrial.unified";
    public static boolean unifiedFusion(){
        if(Vars.state==null||Vars.state.rules==null)return false;var r=Vars.state.rules;
        if(r.sector!=null?r.sector.planet==mindustry.content.Planets.erekir:r.planet==mindustry.content.Planets.erekir)return false;
        return "true".equals(BlackstartParams.get(UNIFIED,"false"));
    }
    public enum Preset { EASY,STANDARD,ENGINEERING,REALISTIC,CUSTOM }
    public enum ConfigState { LEGACY,VALID,INVALID }
    public enum ApplyResult { APPLIED,NO_CHANGE,READ_ONLY,STALE_WORLD,STALE_REVISION,INVALID,UNAVAILABLE,NOT_ACTIVE }
    public record Config(int schema,Preset preset,double startupScale,long revision){}
    public record Parsed(Config config,ConfigState state,String reason,long rawRevision){}
    public record Snapshot(long worldEpoch,Config config,ConfigState state,String reason,String rawFingerprint){}
    private static boolean installed;
    private static long worldEpoch,lastRevision;
    private static GameState worldState;
    private static World world;
    private static Object tiles;
    private static String observedRaw;
    private static boolean observed;
    private static Snapshot cached;
    private static Config lastValid;
    private static Parsed clientAuthority;
    private static long clientRevision=-1;
    private IndustrialDifficultyPolicy(){}

    public static void install(){
        if(installed)return;installed=true;
        Events.on(EventType.ResetEvent.class,e->resetWorld());
        Events.on(EventType.WorldLoadBeginEvent.class,e->resetWorld());
    }
    private static void resetWorld(){
        worldState=null;world=null;tiles=null;observed=false;cached=null;lastValid=null;lastRevision=0;clientAuthority=null;clientRevision=-1;
        worldEpoch++;
    }
    private static void lifetime(){
        Object currentTiles=Vars.world==null?null:Vars.world.tiles;
        if(worldState!=Vars.state||world!=Vars.world||tiles!=currentTiles){
            resetWorld();worldState=Vars.state;world=Vars.world;tiles=currentTiles;
        }
    }
    public static boolean available(Preset preset){return preset==Preset.EASY||preset==Preset.STANDARD||preset==Preset.CUSTOM||preset==Preset.ENGINEERING||preset==Preset.REALISTIC;}
    public static boolean engineeringPreset(){var p=snapshot().config().preset();return p==Preset.ENGINEERING||p==Preset.REALISTIC;}
    public static float effectiveStartupTicks(NativeGenerationProfile profile){
        return (float)(profile.startupTicks()*snapshot().config.startupScale);
    }
    private static boolean wellFormed(Config config){
        if(config==null||config.schema!=1||config.preset==null||config.revision<0)return false;
        double scale=config.startupScale;
        if(!Double.isFinite(scale)||scale<.5||scale>1||Math.abs(scale*100-Math.rint(scale*100))>1e-9)return false;
        if((config.preset==Preset.ENGINEERING||config.preset==Preset.REALISTIC)&&scale!=1)return false;
        return config.preset!=Preset.EASY&&config.preset!=Preset.STANDARD
            || config.preset==Preset.EASY&&scale==.5 || config.preset==Preset.STANDARD&&scale==1;
    }
    public static boolean validate(Config config){return wellFormed(config)&&available(config.preset);}
    public static String encode(Config config){
        if(!validate(config))throw new IllegalArgumentException("Invalid or unavailable industrial profile");
        return String.format(Locale.ROOT,"{\"schema\":1,\"preset\":\"%s\",\"startupScale\":%.2f,\"revision\":%d}",
            config.preset.name().toLowerCase(Locale.ROOT),Math.rint(config.startupScale*100)/100,config.revision);
    }
    public static Parsed parse(String raw){
        Config baseline=new Config(1,Preset.STANDARD,1,0);
        if(raw==null)return new Parsed(baseline,ConfigState.LEGACY,"legacy",0);
        long rawRevision=0;boolean revisionReadable=false;
        try{
            if(raw.getBytes(StandardCharsets.UTF_8).length>4096)throw new IllegalArgumentException("record-size");
            JsonValue object=new JsonReader().parse(raw);
            if(object==null||!object.isObject())throw new IllegalArgumentException("object-required");
            JsonValue revision=object.get("revision");
            if(revision!=null&&revision.isLong()&&revision.asLong()>=0){rawRevision=revision.asLong();revisionReadable=true;}
            if(object.size!=4)throw new IllegalArgumentException("field-count");
            var keys=new HashSet<String>();
            for(JsonValue entry:object){
                if(!keys.add(entry.name)||!java.util.Set.of("schema","preset","startupScale","revision").contains(entry.name))
                    throw new IllegalArgumentException("fields");
            }
            JsonValue schema=object.get("schema"),preset=object.get("preset"),scale=object.get("startupScale");
            if(schema==null||!schema.isLong()||schema.asLong()!=1||preset==null||!preset.isString()
                ||scale==null||!scale.isNumber()||revision==null||!revision.isLong()||revision.asLong()<0)
                throw new IllegalArgumentException("field-type");
            String name=preset.asString();
            Preset p=Preset.valueOf(name.toUpperCase(Locale.ROOT));
            if(!name.equals(p.name().toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("preset");
            Config config=new Config(1,p,scale.asDouble(),revision.asLong());
            if(!validate(config))throw new IllegalArgumentException("invalid-or-unavailable");
            return new Parsed(config,ConfigState.VALID,"valid",rawRevision);
        }catch(RuntimeException invalid){
            return new Parsed(new Config(1,Preset.STANDARD,1,rawRevision),ConfigState.INVALID,revisionReadable?"invalid-profile":"unversionable-profile",rawRevision);
        }
    }
    public static String fingerprint(String raw){
        if(raw==null)return "missing";
        try{return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    public static Snapshot snapshot(){
        lifetime();String raw=BlackstartParams.get(KEY,null);
        if(observed&&java.util.Objects.equals(raw,observedRaw))return cached;
        Parsed parsed=parse(raw);Config config=parsed.config;
        if(Vars.net!=null&&Vars.net.client()){
            long incoming=parsed.rawRevision;
            if(parsed.state==ConfigState.INVALID&&parsed.reason.equals("unversionable-profile")){
                incoming=Math.max(0,clientRevision);
                parsed=new Parsed(new Config(1,Preset.STANDARD,1,incoming),ConfigState.INVALID,"unversionable-profile",incoming);config=parsed.config;
            }
            if(clientAuthority!=null&&incoming<clientRevision){
                observed=true;observedRaw=raw;
                return cached=new Snapshot(worldEpoch,clientAuthority.config,clientAuthority.state,"stale-rule-ignored",fingerprint(raw));
            }
            if(clientAuthority!=null&&incoming==clientRevision
                &&(parsed.state!=clientAuthority.state||!parsed.config.equals(clientAuthority.config))){
                parsed=new Parsed(new Config(1,Preset.STANDARD,1,clientRevision),ConfigState.INVALID,"conflicting-profile-revision",clientRevision);
                config=parsed.config;
            }
            clientAuthority=parsed;clientRevision=Math.max(clientRevision,incoming);
        }
        if(parsed.state==ConfigState.VALID){
            if(Vars.net!=null&&Vars.net.client()&&lastValid!=null&&config.revision<lastValid.revision){
                observed=true;observedRaw=raw;
                return cached=new Snapshot(worldEpoch,lastValid,ConfigState.VALID,"stale-rule-ignored",fingerprint(raw));
            }
            lastValid=config;lastRevision=Math.max(lastRevision,config.revision);
        }else if(parsed.state==ConfigState.INVALID){
            lastRevision=Math.max(lastRevision,parsed.rawRevision);
            config=new Config(1,Preset.STANDARD,1,lastRevision);
        }else if(Vars.net!=null&&Vars.net.client()&&lastValid!=null){
            observed=true;observedRaw=raw;
            return cached=new Snapshot(worldEpoch,lastValid,ConfigState.VALID,"stale-rule-ignored",fingerprint(raw));
        }
        observed=true;observedRaw=raw;
        return cached=new Snapshot(worldEpoch,config,parsed.state,parsed.reason,fingerprint(raw));
    }
    public static boolean canManage(){return permission()==null;}
    /** Native RulesLoadEvent hook, before Logic.play and the initial sector save. */
    public static ApplyResult initializeNewWorld(EventType.RulesLoadEvent event,Config template){
        if(Vars.net!=null&&Vars.net.client())return ApplyResult.READ_ONLY;
        if(event==null||event.fromSave||Vars.state==null||Vars.world==null||Vars.state.isEditor()
            ||event.rules==null||event.rules!=Vars.state.rules||event.rules.sector==null)return ApplyResult.NOT_ACTIVE;
        if(event.rules.tags.containsKey(KEY))return ApplyResult.NO_CHANGE;
        if(!validate(template))return ApplyResult.INVALID;
        Config initial=new Config(1,template.preset,template.startupScale,0);
        if(!BlackstartParams.set(KEY,encode(initial)))return ApplyResult.INVALID;
        observed=false;snapshot();return ApplyResult.APPLIED;
    }
    private static ApplyResult permission(){
        if(Vars.net!=null&&Vars.net.client()||PlanetIndustrialPolicy.anyCampaign())return ApplyResult.READ_ONLY;
        if(Vars.state==null||Vars.state.rules==null||Vars.world==null||!Vars.state.isGame()||Vars.state.isEditor())return ApplyResult.NOT_ACTIVE;
        return null;
    }
    private static ApplyResult check(Config proposal,long expectedEpoch,long expectedRevision,Snapshot current){
        ApplyResult denied=permission();if(denied!=null)return denied;
        if(current.worldEpoch!=expectedEpoch)return ApplyResult.STALE_WORLD;
        if(current.config.revision!=expectedRevision||proposal!=null&&proposal.revision!=expectedRevision)return ApplyResult.STALE_REVISION;
        if(!wellFormed(proposal))return ApplyResult.INVALID;
        if(!available(proposal.preset))return ApplyResult.UNAVAILABLE;
        return null;
    }
    public static ApplyResult apply(Config proposal,long expectedEpoch,long expectedRevision){
        Snapshot current=snapshot();ApplyResult denied=check(proposal,expectedEpoch,expectedRevision,current);if(denied!=null)return denied;
        if(current.state==ConfigState.INVALID)return ApplyResult.INVALID;
        if(current.state==ConfigState.VALID&&current.config.preset==proposal.preset&&current.config.startupScale==proposal.startupScale
            &&"true".equals(BlackstartParams.get(UNIFIED,"false")))return ApplyResult.NO_CHANGE;
        return write(proposal,current);
    }
    public static ApplyResult repair(Config proposal,long expectedEpoch,long expectedRevision,String expectedRawFingerprint){
        Snapshot current=snapshot();ApplyResult denied=check(proposal,expectedEpoch,expectedRevision,current);if(denied!=null)return denied;
        if(current.state!=ConfigState.INVALID)return ApplyResult.INVALID;
        if(!java.util.Objects.equals(current.rawFingerprint,expectedRawFingerprint))return ApplyResult.STALE_REVISION;
        return write(proposal,current);
    }
    private static ApplyResult write(Config proposal,Snapshot current){
        if(current.config.revision==Long.MAX_VALUE)return ApplyResult.INVALID;
        Config next=new Config(1,proposal.preset,Math.rint(proposal.startupScale*100)/100,current.config.revision+1);
        String encoded=encode(next);
        if(!BlackstartParams.setIndustrialProfile(encoded))return ApplyResult.INVALID;
        observed=false;snapshot();
        Log.info("[bs] industrial profile @ @ -> @ @ revision=@",current.config.preset,current.config.startupScale,next.preset,next.startupScale,next.revision);
        return ApplyResult.APPLIED;
    }
    static void command(String[] args){
        Snapshot current=snapshot();
        if(args.length==0||args.length==1&&args[0].equals("status")){
            Log.info("[bs] industrial profile: @ x@ state=@ revision=@ fusion=@",current.config.preset,current.config.startupScale,current.state,current.config.revision,BlackstartFusionPolicy.active()?"standard":"compat");return;
        }
        try{
            Preset p=Preset.valueOf(args[0].toUpperCase(Locale.ROOT));
            if(p==Preset.CUSTOM?args.length!=2:args.length!=1)throw new IllegalArgumentException();
            double scale=p==Preset.EASY?.5:p==Preset.CUSTOM?Double.parseDouble(args[1]):1;
            ApplyResult result=apply(new Config(1,p,scale,current.config.revision),current.worldEpoch,current.config.revision);
            Log.info("[bs] industrial profile command: @",result);
        }catch(RuntimeException invalid){Log.info("[bs] bs-power-level [status|easy|standard|custom] [0.50..1.00 step 0.01]");}
    }
}
