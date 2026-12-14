package blackstart.industry.e1;

import arc.Events;
import arc.util.serialization.JsonReader;
import java.util.HashMap;
import java.util.Map;
import mindustry.Vars;
import mindustry.game.EventType;

/** SaveVersion matches a prior save by its former title before creating an unnamed-file fallback. */
final class E1MapTitles {
    private E1MapTitles() {}
    private record Alias(String basename,String currentTitle) {}
    private static final Map<String,Alias> aliases=new HashMap<>();
    private static boolean installed;

    // These archived files have no "name" header: adding one to disk would change
    // native drag/drop classification. Label only our registered top-level map.
    private static void labelFoundry(){
        if(Vars.maps==null)return;
        var alias=aliases.get("工业001 / Foundry");
        if(alias==null)return;
        for(var map:Vars.maps.moddedMaps()){
            if(map.mod!=null && "blackstart".equals(map.mod.name) && map.file.name().equals(alias.basename())
                && !map.tags.containsKey("name") && "工业001 / Foundry".equals(map.tags.get("mapname")))
                map.tags.put("name",alias.currentTitle());
        }
    }
    private static mindustry.maps.Map renamed(String oldTitle,int width,int height){
        var alias=aliases.get(oldTitle);
        if(alias==null)return null;
        for(var map:Vars.maps.moddedMaps()){
            if(map.mod!=null && "blackstart".equals(map.mod.name) && map.file.name().equals(alias.basename())
                && map.name().equals(alias.currentTitle()) && map.width==width && map.height==height)return map;
        }
        return null;
    }
    private static void repairMenu(){
        if(Vars.control==null || Vars.control.saves==null || Vars.ui==null || Vars.ui.load==null)return;
        boolean changed=false;
        for(var slot:Vars.control.saves.getSaveSlots()){
            var meta=slot.meta;
            if(meta==null || meta.map!=null || meta.tags==null)continue;
            var title=meta.tags.get("mapname");
            if(!aliases.containsKey(title))continue;
            var map=Vars.maps.byName(title);
            if(map==null)map=renamed(title,meta.tags.getInt("width",0),meta.tags.getInt("height",0));
            if(map!=null){meta.map=map;changed=true;}
        }
        if(changed && Vars.ui.load.isShown())Vars.ui.load.rebuild();
    }
    private static long lastMenuRefresh;
    static void install(){
        if(installed)return;
        var mod=Vars.mods.getMod("blackstart");
        if(mod==null)return;
        var rows=new JsonReader().parse(mod.root.child("stage1").child("map-title-aliases.json"));
        for(var row=rows.child;row!=null;row=row.next){
            String path=row.getString("path");
            aliases.put(row.getString("old"),new Alias(path.substring(path.lastIndexOf('/')+1),row.getString("new")));
        }
        installed=true;
        labelFoundry();
        Events.on(EventType.ClientLoadEvent.class,event->{
            labelFoundry();
            Vars.ui.load.shown(E1MapTitles::repairMenu);
            // Imports can add a new slot while the dialog is still open.
            Events.run(EventType.Trigger.update,()->{
                if(Vars.ui.load.isShown() && arc.util.Time.timeSinceMillis(lastMenuRefresh)>=500){
                    lastMenuRefresh=arc.util.Time.millis();
                    repairMenu();
                }
            });
        });
        Events.on(EventType.ServerLoadEvent.class,event->labelFoundry());
        Events.on(EventType.SaveLoadEvent.class,event->{
            if(event.isMap || Vars.state==null || Vars.state.map==null)return;
            labelFoundry();
            var previous=Vars.state.map;
            if(Vars.maps.all().contains(previous,true))return;
            var map=renamed(previous.name(),Vars.world.width(),Vars.world.height());
            if(map!=null)Vars.state.map=map;
        });
    }
}
