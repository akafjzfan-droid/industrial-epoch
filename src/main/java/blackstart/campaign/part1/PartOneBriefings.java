package blackstart.campaign.part1;

import arc.Core;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import blackstart.IndustrialDifficultyPolicy.Preset;
import blackstart.process.ProcessRecipes;
import mindustry.Vars;
import mindustry.io.MapIO;
import mindustry.io.SaveIO;
import mindustry.type.Planet;

/** Learning, capability and terrain hints share the actual recipe and saved-map identities. */
public final class PartOneBriefings {
 public static final String LAYOUT_KEY="blackstart.part1.layout",LAYOUT_VERSION="part1-layout-2";
 private PartOneBriefings(){}
 /** Bind first-map instructions to the saved/generated layout, retaining the legacy guide otherwise. */
 public static String guide(int index,String layout){
  if(index<0||index>2)return "";
  return tr(index==0&&"part1-riverbend-r2-1".equals(layout)?"guide.0.riverbend":"guide."+index);
 }
 private static String tr(String key,Object... values){return PartOneUi.tr(key,values);}
 private static final String NATIVE_LAYOUT="part1-native-075";
 private static JsonValue legacyLayout,nativeLayout;
 private static JsonValue readLayout(String name){
  var mod=Vars.mods.getMod("blackstart");
  if(mod==null)return null;
  try{return new JsonReader().parse(mod.root.child("campaign").child("part1").child(name).readString("UTF-8"));}
  catch(Exception e){return null;}
 }
 private static JsonValue layout(String version){
  if(LAYOUT_VERSION.equals(version)){
   if(legacyLayout==null)legacyLayout=readLayout("map-guidance.json");
   return legacyLayout;
  }
  if(NATIVE_LAYOUT.equals(version)){
   if(nativeLayout==null)nativeLayout=readLayout("map-guidance-native.json");
   return nativeLayout;
  }
  return null;
 }
 private static String point(JsonValue a){return "("+a.getInt(0)+","+a.getInt(1)+")";}
 private static String bounds(JsonValue a){return "("+a.getInt(0)+","+a.getInt(1)+")–("+a.getInt(2)+","+a.getInt(3)+")";}
 public static String terrain(int index,String version){
  if(index<=0||index>2)return "";
  JsonValue data=layout(version);
  if(data==null||!version.equals(data.getString("layoutVersion",null)))return tr("briefing.terrain.saved");
  JsonValue map=data.get("maps").get(PartOneCampaign.IDS[index]),factory=map.get("factory");
  String pad=bounds(factory.get("bounds")),pump=point(factory.get("bankPump"));
  if(LAYOUT_VERSION.equals(version))return tr("briefing.terrain."+index,pad,pump);
  if(index==1){
   JsonValue resources=map.get("resources");
   return tr("briefing.terrain.native.1",pad,pump,
     point(resources.get("coal").get("nearestNativeDrill")),point(resources.get("blackstart-iron-ore").get("nearestNativeDrill")));
  }
  JsonValue areas=map.get("remoteAreas");
  return tr("briefing.terrain.native.2",pad,pump,point(areas.get(0)),point(areas.get(1)));
 }
 /** No missing or unreadable saved-base metadata is treated as a freshly generated layout. */
 private static String previewLayout(int index){
  if(PartOneState.mode()&&PartOneCampaign.missionIndex(Vars.state.rules)==index)return Vars.state.rules.tags.get(LAYOUT_KEY);
  var sector=PartOneCampaign.missions[index].sector;
  var file=Vars.control==null?Vars.dataDirectory.child("blackstart-early-campaign/checkpoints/mission-"+index+".msav"):Vars.control.saves.getSectorFile(sector);
  try{
   if(file.exists())return SaveIO.getMeta(file).rules.tags.get(LAYOUT_KEY);
   if(SaveIO.backupFileFor(file).exists())return null;
   var c=PartOneState.readCampaign();
   if(c==null&&!java.nio.file.Files.notExists(PartOneState.file()))return null;
   if(c!=null&&c.attempts()[index]>0)return null;
   var mod=Vars.mods.getMod("blackstart");return mod==null?null:MapIO.createMap(mod.root.child("maps").child("part1").child(PartOneCampaign.IDS[index]+".msav"),true).tags.get(LAYOUT_KEY);
  }catch(Exception e){return null;}
 }
 public static String preview(int index){
  if(index<0||index>2)return "";
  return tr("briefing.learn."+index)+"\n"+tr("briefing.unlock."+index)+(index==0?"":"\n"+terrain(index,previewLayout(index)));
 }
 public static String current(){
  if(!PartOneState.valid())return "";
  int index=PartOneState.readMission().index();String out=tr("briefing.learn."+index)+"\n"+tr("briefing.unlock."+index);
  if(index>0){
   out+="\n"+terrain(index,Vars.state.rules.tags.get(LAYOUT_KEY));var p=ProcessRecipes.current();
   if(p==null)return out+"\n"+Core.bundle.get("process.recipe.invalid");
   out+="\n"+ProcessRecipes.describe(p.workshop())+"\n"+ProcessRecipes.describe(p.motor());
   if(p.windingRequired())out+="\n"+ProcessRecipes.describe(ProcessRecipes.Recipe.WINDING);
   out+="\n"+Core.bundle.get("process.recipe.locked");
   if(index==1)out+="\n"+tr("briefing.motor-witness");
  }
  return out;
 }
 public static boolean processPlanet(Planet planet){return planet!=null&&planet==PartOneCampaign.planet;}
 public static String difficultyScope(Planet planet){return Core.bundle.get(processPlanet(planet)?"blackstart.industrial.implemented-process-scope":"blackstart.industrial.implemented-scope");}
 public static String processPreview(Planet planet,Preset preset){
  if(!processPlanet(planet))return "";var p=ProcessRecipes.forPreset(preset);
  String out="\n"+ProcessRecipes.describe(p.workshop())+"\n"+ProcessRecipes.describe(p.motor());
  return out+(p.windingRequired()?"\n"+ProcessRecipes.describe(ProcessRecipes.Recipe.WINDING):"");
 }
}
