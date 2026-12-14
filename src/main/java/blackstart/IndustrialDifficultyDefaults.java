package blackstart;

import arc.Core;
import arc.Events;
import arc.Settings;
import arc.util.Log;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.type.Planet;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Local templates apply only to a newly generated campaign world, never old saves. */
public final class IndustrialDifficultyDefaults {
    public enum SaveResult { SAVED,READ_ONLY,INVALID,FAILED }
    public record Template(IndustrialDifficultyPolicy.Config config,boolean valid,String reason){}
    private static boolean installed;
    private IndustrialDifficultyDefaults(){}
    public static String key(Planet planet){return "blackstart.industrial.default.v1."+planet.name;}
    public static void install(){
        if(installed)return;installed=true;
        Events.on(EventType.RulesLoadEvent.class,e->{
            if(e.rules!=null&&e.rules.sector!=null)
                IndustrialDifficultyPolicy.initializeNewWorld(e,template(e.rules.sector.planet).config);
        });
    }
    public static Template parseTemplate(String raw){
        var baseline=new IndustrialDifficultyPolicy.Config(1,IndustrialDifficultyPolicy.Preset.STANDARD,1,0);
        if(raw==null)return new Template(baseline,true,"default");
        try{
            if(raw.getBytes(StandardCharsets.UTF_8).length>4096)throw new IllegalArgumentException();
            JsonValue object=new JsonReader().parse(raw);if(!object.isObject()||object.size!=3)throw new IllegalArgumentException();
            var keys=new HashSet<String>();for(JsonValue entry:object)
                if(!Set.of("schema","preset","startupScale").contains(entry.name)||!keys.add(entry.name))throw new IllegalArgumentException();
            object.addChild("revision",new JsonValue(0L));
            var parsed=IndustrialDifficultyPolicy.parse(object.toJson(arc.util.serialization.JsonWriter.OutputType.json));
            if(parsed.state()!=IndustrialDifficultyPolicy.ConfigState.VALID)throw new IllegalArgumentException();
            return new Template(parsed.config(),true,"valid");
        }catch(RuntimeException invalid){return new Template(baseline,false,"invalid-template");}
    }
    public static Template template(Planet planet){
        return parseTemplate(Core.settings==null||planet==null?null:Core.settings.getString(key(planet),null));
    }
    public static SaveResult saveTemplate(Planet planet,IndustrialDifficultyPolicy.Config config){
        if(Vars.net!=null&&Vars.net.client())return SaveResult.READ_ONLY;
        if(planet==null||Core.settings==null||!IndustrialDifficultyPolicy.validate(config))return SaveResult.INVALID;
        var value=new IndustrialDifficultyPolicy.Config(1,config.preset(),config.startupScale(),0);
        String encoded=IndustrialDifficultyPolicy.encode(value).replace(",\"revision\":0}","}");
        String key=key(planet);boolean existed=Core.settings.has(key);Object previous=Core.settings.get(key,null);
        Core.settings.put(key,encoded);
        try{
            // Native saveValues exposes errors instead of forceSave's optional swallowing handler.
            Core.settings.saveValues();
            var independent=new Settings();independent.loadValues(Core.settings.getSettingsFile());
            if(!encoded.equals(independent.getString(key,null)))throw new IllegalStateException("template readback mismatch");
            return SaveResult.SAVED;
        }catch(Exception failed){
            if(existed)Core.settings.put(key,previous);else Core.settings.remove(key);
            Log.warn("[bs] industrial template save/readback failed for @: @",planet.name,failed.getClass().getSimpleName());
            return SaveResult.FAILED;
        }
    }
}
