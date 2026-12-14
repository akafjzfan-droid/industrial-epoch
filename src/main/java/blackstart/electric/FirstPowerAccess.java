package blackstart.electric;

import arc.Events;
import arc.util.serialization.*;
import java.util.*;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.*;
import mindustry.gen.Groups;
import mindustry.world.Tile;
import mindustry.world.blocks.ConstructBlock.ConstructBuild;

/** B-only, explicit-new-world native admission policy. Never a final canPlace oracle.
 * ObjectSet cannot observe a second writer adding an already-present element. This
 * version requires an audited single-product scenario, with no dynamic ban writers.
 * Marker removal/uninstall is not a migration or an automatic-release operation.
 */
public final class FirstPowerAccess {
 private static final String MARK="blackstart.mainline.power-gate", DATA=MARK+".progress", POLICY=MARK+".policy", KEY="mainline.powergate.";
 private static final Set<String> FIELDS=Set.of("schemaVersion","ownerTeamId","target","initiallyBanned","ownsBan","released","conflictDetected");
 private static boolean installed;
 public record View(String factState,String policyState,String promptKey,String reasonKey,boolean phaseRestrictionActive){}
 private record Policy(boolean initiallyBanned,boolean ownsBan,boolean released,boolean conflictDetected){}
 private FirstPowerAccess(){}
 public static void install(){
  if(installed)return;installed=true;
  // Ensures A's same-interval fact commit is registered before B's release, even
  // when this public installer is called directly. A's installer is idempotent.
  FirstSteamPower.install();
  Events.on(EventType.WorldLoadEvent.class,e->reconcile());
  Events.on(EventType.SaveLoadEvent.class,e->reconcile());
  Events.on(EventType.RulesLoadEvent.class,e->reconcile());
  Events.run(EventType.Trigger.beforeGameUpdate,FirstPowerAccess::reconcile);
  Events.run(EventType.Trigger.afterGameUpdate,FirstPowerAccess::reconcile);
 }
 private static boolean marked(){return Vars.state!=null&&Vars.state.rules!=null&&Vars.state.rules.tags.containsKey(MARK);}
 private static boolean mode(){return Vars.state!=null&&Vars.state.rules!=null&&!Vars.state.rules.infiniteResources&&!Vars.state.rules.editor&&!Vars.state.rules.pvp&&!Vars.state.rules.blockWhitelist&&Vars.state.rules.defaultTeam==Team.sharded&&(Vars.net==null||!Vars.net.active());}
 /** Authoring API only; caller must supply an audited NEW scenario. Runtime guards
  * reject observable power/construction/queued-build dirt and any existing record.
  * No load hook calls this method and no existing world is silently adopted. */
 public static boolean initializeNewWorld(){
  if(!mode()||Vars.world==null||Vars.world.isGenerating()||Vars.world.width()==0||Vars.state.tick!=0d||Vars.state.rules.tags.containsKey(MARK)||Vars.state.rules.tags.containsKey(DATA)||Vars.state.rules.tags.containsKey(POLICY))return false;
  if(Vars.state.rules.defaultTeam.core()==null)return false;
  for(Tile t:Vars.world.tiles)if(t.build!=null&&(t.build instanceof ConstructBuild||t.build.power!=null||t.block().hasPower))return false;
  for(var u:Groups.unit)if(u.team!=Vars.state.rules.defaultTeam||u.plans().size>0)return false;
  boolean initial=Vars.state.rules.bannedBlocks.contains(Blocks.combustionGenerator);
  if(!FirstSteamPower.initializeForNewWorld())return false;
  Vars.state.rules.bannedBlocks.add(Blocks.combustionGenerator);
  write(new Policy(initial,!initial,false,false));
  return true;
 }
 private static void fail(String key){throw new IllegalArgumentException(key);}
 private static JsonValue object(String raw){
  if(raw==null)throw new IllegalArgumentException("reason.policy");
  JsonValue v=new JsonReader().parse(raw);if(!v.isObject())fail("reason.record");
  Set<String> names=new HashSet<>();for(JsonValue x:v)if(!names.add(x.name))fail("reason.record");return v;
 }
 private static boolean bool(JsonValue v,String key){if(!v.has(key)||!v.get(key).isBoolean())fail("reason.record");return v.getBoolean(key);}
 private static Policy policy(String fact){
  JsonValue v=object(Vars.state.rules.tags.get(POLICY));Set<String> names=new HashSet<>();for(JsonValue x:v)names.add(x.name);if(!names.equals(FIELDS))fail("reason.record");
  if(!v.get("schemaVersion").isLong()||v.getLong("schemaVersion")!=1L)fail("reason.record");
  if(!v.get("ownerTeamId").isLong()||v.getLong("ownerTeamId")!=Vars.state.rules.defaultTeam.id)fail("reason.owner");
  if(!v.get("target").isString()||!v.getString("target").equals(Blocks.combustionGenerator.name))fail("reason.owner");
  Policy p=new Policy(bool(v,"initiallyBanned"),bool(v,"ownsBan"),bool(v,"released"),bool(v,"conflictDetected"));
  if(p.released()&&p.conflictDetected())fail("reason.policy");
  if(p.initiallyBanned()?(p.ownsBan()||p.released()):(p.ownsBan()==p.released()))fail("reason.owner");
  if(fact.equals("pending")&&p.released())fail("reason.record");
  JsonValue a=object(Vars.state.rules.tags.get(DATA));boolean initial=false;Set<String> bans=new HashSet<>();
  for(JsonValue x:a.get("baseBans")){if(!bans.add(x.asString()))fail("reason.owner");if(x.asString().equals(Blocks.combustionGenerator.name))initial=true;}
  if(initial!=p.initiallyBanned()||a.get("gateOwnedBans").size!=0)fail("reason.owner");
  return p;
 }
 private static void write(Policy p){
  JsonValue v=new JsonValue(JsonValue.ValueType.object);v.addChild("schemaVersion",new JsonValue(1L));v.addChild("ownerTeamId",new JsonValue((long)Vars.state.rules.defaultTeam.id));v.addChild("target",new JsonValue(Blocks.combustionGenerator.name));
  v.addChild("initiallyBanned",new JsonValue(p.initiallyBanned()));v.addChild("ownsBan",new JsonValue(p.ownsBan()));v.addChild("released",new JsonValue(p.released()));v.addChild("conflictDetected",new JsonValue(p.conflictDetected()));
  Vars.state.rules.tags.put(POLICY,v.toJson(JsonWriter.OutputType.json));
 }
 /** Native Rules.isBanned inverts membership in whitelist mode. This unsupported
  * mode must not accidentally grant admission when conservatively restricting.
  * Editor/native privileged bypasses remain outside the support contract. */
 private static void restrict(){
  if(Vars.state.rules.blockWhitelist)Vars.state.rules.bannedBlocks.remove(Blocks.combustionGenerator);
  else Vars.state.rules.bannedBlocks.add(Blocks.combustionGenerator);
 }
 /** Synchronous ban enforcement/release. Never changes A tags or existing machines. */
 public static void reconcile(){
  if(!marked())return;
  FirstSteamPower.Status a=FirstSteamPower.status();
  if(!mode()||!(a.state().equals("pending")||a.state().equals("completed"))){restrict();return;}
  try{
   Policy p=policy(a.state());
   if(p.released())return;
   // An observable removal is a KNOWN conflict. Persist uncertainty, restore the
   // conservative restriction, and never automatically release it thereafter.
   if(!Vars.state.rules.bannedBlocks.contains(Blocks.combustionGenerator)&&!p.conflictDetected()){
    p=new Policy(p.initiallyBanned(),p.ownsBan(),false,true);write(p);
   }
   if(a.state().equals("completed")&&p.ownsBan()&&!p.conflictDetected()){
    Vars.state.rules.bannedBlocks.remove(Blocks.combustionGenerator);
    write(new Policy(false,false,true,false));
   }else restrict();
  }catch(RuntimeException e){restrict();}
 }
 private static View unsupported(String fact,String reason){return new View(fact,"unsupported",KEY+"unsupported",KEY+reason,true);}
 /** Read-only fact/policy semantics; phaseRestrictionActive is NOT native canPlace. */
 public static View view(){
  if(!marked())return new View("out_of_scope","out_of_scope","","",false);
  FirstSteamPower.Status a=FirstSteamPower.status();
  if(!mode())return unsupported(a.state(),"reason.mode");
  if(!(a.state().equals("pending")||a.state().equals("completed")))return unsupported(a.state(),a.reason().contains("owner")?"reason.owner":"reason.record");
  try{
   Policy p=policy(a.state());
   if(p.conflictDetected()||(!p.released()&&!Vars.state.rules.bannedBlocks.contains(Blocks.combustionGenerator)))return unsupported(a.state(),"reason.policy");
   if(a.state().equals("pending"))return new View("pending",p.initiallyBanned()?"pending_map_ban":"pending",KEY+"pending","",true);
   if(p.initiallyBanned())return new View("completed","map_ban",KEY+"mapban","",false);
   if(p.released())return new View("completed","released",KEY+"released","",false);
   return new View("completed","awaiting_release",KEY+"unsupported",KEY+"reason.policy",true);
  }catch(RuntimeException e){String reason=e.getMessage();if(!Set.of("reason.owner","reason.policy","reason.record").contains(reason==null?"":reason))reason="reason.record";return unsupported(a.state(),reason);}
 }
}
