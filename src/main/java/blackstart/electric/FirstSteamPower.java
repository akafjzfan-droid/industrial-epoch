package blackstart.electric;

import arc.Events;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.gen.PowerGraphUpdater;
import mindustry.world.blocks.power.PowerGraph;
import blackstart.industry.IndustrialPowerPort.Observation;
import blackstart.EngineeringGrid;
import blackstart.IndustrialDifficultyPolicy;
import java.util.*;

/** Read-only settlement witness. No generation, work, inventory, UI or build-rule ownership here. */
public final class FirstSteamPower {
 public static final String MARK="blackstart.mainline.power-gate", DATA="blackstart.mainline.power-gate.progress";
 public record Status(String state,String reason){}
 private static String markKey(){return blackstart.campaign.part1.PartOneState.mode()?"blackstart.part1.steam-witness":MARK;}
 private static String dataKey(){return blackstart.campaign.part1.PartOneState.mode()?"blackstart.part1.steam-witness.progress":DATA;}
 private static final StackWalker WALKER=StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
 private static final IdentityHashMap<SteamDynamo.DynamoBuild,Payment> payments=new IdentityHashMap<>();
 private static final IdentityHashMap<PowerGraph,Query> queries=new IdentityHashMap<>();
 private static final ArrayList<Witness> witnesses=new ArrayList<>();
 private static boolean installed;
 private static long epoch=-1;
 private static Object worldRules;
 private static String reason="awaiting_productive_steam_receipt";
 private record Payment(long epoch,double steam,double energy,Signature topology){}
 private static final class Query {
  final Signature topology;final IdentityHashMap<SteamDynamo.DynamoBuild,Float> samples=new IdentityHashMap<>();
  boolean invalid;
  Query(Signature s){topology=s;}
 }
 private record Witness(MotorBench.MotorBuild bench,Observation receipt,double worked,Query query,double steam,double generated){}
 private static final class Member {
  final Building building;final int position,team,rotation;final boolean enabled;final int[] links;
  Member(Building b){building=b;position=b.pos();team=b.team.id;rotation=b.rotation;enabled=b.enabled;links=b.power.links.toArray();Arrays.sort(links);}
  boolean same(){return building.tile!=null&&Vars.world.build(position)==building&&building.pos()==position&&building.team.id==team&&building.rotation==rotation&&building.enabled==enabled&&Arrays.equals(links,sortedLinks(building));}
 }
 private static int[] sortedLinks(Building b){if(b.power==null)return null;int[] a=b.power.links.toArray();Arrays.sort(a);return a;}
 private static final class Signature {
  final PowerGraph graph;final IdentityHashMap<Building,Member> members=new IdentityHashMap<>();
  final String difficultyFingerprint;final boolean engineering;
  final Set<Building> producers=Collections.newSetFromMap(new IdentityHashMap<>());
  Signature(PowerGraph g){
   graph=g;
   if(g==null||(g.getClass()!=PowerGraph.class&&!EngineeringGrid.isEngineeringGraph(g))||g.batteries.size!=0||g.producers.isEmpty())throw new IllegalArgumentException("not_pure_steam_graph");
   difficultyFingerprint=IndustrialDifficultyPolicy.snapshot().rawFingerprint();engineering=EngineeringGrid.finiteSettlement(g);
   for(Building b:g.producers){if(b.getClass()!=SteamDynamo.DynamoBuild.class||b.block!=ElectricContent.dynamo)throw new IllegalArgumentException("mixed_or_unknown_source");producers.add(b);}
   for(Building b:g.all){
    if(b.power==null||b.power.graph!=g||b.team!=Vars.state.rules.defaultTeam||b.tile==null||Vars.world.build(b.pos())!=b||b.cheating())throw new IllegalArgumentException("invalid_graph_member");
    if(b.block.consPower!=null&&b.block.consPower.buffered)throw new IllegalArgumentException("stored_energy_member");
    if(engineering&&b instanceof blackstart.GatewayNode.GatewayNodeBuild)throw new IllegalArgumentException("external_transfer_member");
    members.put(b,new Member(b));
   }
   if(!members.keySet().containsAll(producers))throw new IllegalArgumentException("incomplete_graph");
  }
  boolean same(){
   if(!difficultyFingerprint.equals(IndustrialDifficultyPolicy.snapshot().rawFingerprint())||engineering!=EngineeringGrid.finiteSettlement(graph))return false;
   if(graph.all.size!=members.size()||graph.producers.size!=producers.size()||graph.batteries.size!=0)return false;
   for(Building b:graph.all){Member m=members.get(b);if(m==null||b.power==null||b.power.graph!=graph||!m.same())return false;}
   for(Building b:graph.producers)if(!producers.contains(b))return false;
   return true;
  }
  boolean sameAs(Signature s){return s!=null&&s.graph==graph&&same()&&s.same()&&members.keySet().equals(s.members.keySet())&&producers.equals(s.producers);}
 }
 public static void install(){
  if(installed)return;installed=true;
  Events.on(EventType.ResetEvent.class,e->clear());
  Events.on(EventType.WorldLoadEvent.class,e->clear());
  Events.run(EventType.Trigger.beforeGameUpdate,FirstSteamPower::beginInterval);
  Events.run(EventType.Trigger.afterGameUpdate,FirstSteamPower::finishInterval);
 }
 private static void clear(){epoch=-1;worldRules=null;payments.clear();queries.clear();witnesses.clear();reason="awaiting_productive_steam_receipt";}
 private static boolean environment(){return Vars.state!=null&&Vars.state.rules!=null&&!Vars.state.rules.infiniteResources&&!Vars.state.rules.editor&&(Vars.net==null||!Vars.net.active());}
 private static JsonValue record(){
  return record(Vars.state.rules.tags.get(dataKey()),Vars.state.rules.defaultTeam.id);
 }
 /** The same proof parser validates retained campaign knowledge without borrowing the current world's state. */
 public static boolean validCompletedRecord(String raw,int ownerTeam){
  try{return "completed".equals(record(raw,ownerTeam).getString("state"));}catch(RuntimeException e){return false;}
 }
 private static JsonValue record(String raw,int ownerTeam){
  if(raw==null)throw new IllegalArgumentException("missing_record");
  JsonValue v=new JsonReader().parse(raw);
  if(!v.isObject())throw new IllegalArgumentException("invalid_record");
  uniqueFields(v);
  if(!v.has("schemaVersion")||!v.get("schemaVersion").isLong()||v.getLong("schemaVersion")!=1L)throw new IllegalArgumentException("unsupported_schema");
  if(!v.has("ownerTeamId")||!v.get("ownerTeamId").isLong()||v.getLong("ownerTeamId")!=ownerTeam)throw new IllegalArgumentException("owner_mismatch");
  if(!v.has("state")||!v.get("state").isString()||!Set.of("pending","completed").contains(v.getString("state")))throw new IllegalArgumentException("invalid_state");
  for(String name:new String[]{"baseBans","gateOwnedBans"}){JsonValue a=v.get(name);if(a==null||!a.isArray())throw new IllegalArgumentException("missing_ban_ownership");for(JsonValue x:a)if(!x.isString())throw new IllegalArgumentException("invalid_ban_ownership");}
  if(v.getString("state").equals("completed")){
   JsonValue p=v.get("proof");if(p==null||!p.isObject())throw new IllegalArgumentException("missing_completion_proof");
   uniqueFields(p);
   for(String name:new String[]{"updateId","receiptFrame"})if(!p.has(name)||!p.get(name).isLong()||p.getLong(name)<0)throw new IllegalArgumentException("invalid_completion_interval");
   if(!p.has("simulationTick")||!p.get("simulationTick").isNumber()||!Double.isFinite(p.getDouble("simulationTick"))||p.getDouble("simulationTick")<0)throw new IllegalArgumentException("invalid_completion_interval");
   if(!position(p.get("benchPosition")))throw new IllegalArgumentException("invalid_completion_bench");
   JsonValue sources=p.get("sourcePositions");if(sources==null||!sources.isArray()||sources.size==0)throw new IllegalArgumentException("missing_completion_sources");
   Set<Long> positions=new HashSet<>();for(JsonValue pos:sources)if(!position(pos)||!positions.add(pos.asLong())||pos.asLong()==p.getLong("benchPosition"))throw new IllegalArgumentException("invalid_completion_sources");
   for(String name:new String[]{"steamPaid","generatedEnergy","receivedEnergy","workedEnergy"})if(!p.has(name)||!p.get(name).isNumber()||!positive(p.getDouble(name)))throw new IllegalArgumentException("invalid_completion_proof");
   double generated=p.getDouble("generatedEnergy"),received=p.getDouble("receivedEnergy");
   if(p.getDouble("workedEnergy")>received+1e-8||received>generated&&!close(received,generated)||!close(p.getDouble("steamPaid")*20d,generated))throw new IllegalArgumentException("invalid_completion_budget");
  }else if(v.has("proof"))throw new IllegalArgumentException("unexpected_pending_proof");
  return v;
 }
 private static void uniqueFields(JsonValue v){Set<String> keys=new HashSet<>();for(JsonValue child:v)if(!keys.add(child.name))throw new IllegalArgumentException("duplicate_record_field");}
 private static boolean position(JsonValue v){return v!=null&&v.isLong()&&v.asLong()>=Integer.MIN_VALUE&&v.asLong()<=Integer.MAX_VALUE;}
 public static Status status(){
  if(Vars.state==null||Vars.state.rules==null||!Vars.state.rules.tags.containsKey(markKey()))return new Status("out_of_scope","unmarked_world");
  if(!"1".equals(Vars.state.rules.tags.get(markKey())))return new Status("unsupported","unknown_marker");
  if(!environment())return new Status("unsupported","unsupported_mode");
  try{JsonValue v=record();String s=v.getString("state");return new Status(s,s.equals("completed")?"historical_steam_use":reason);}
  catch(RuntimeException e){return new Status("unsupported",e.getMessage()==null?"invalid_record":e.getMessage());}
 }
 /** Only an explicit new-world authoring call initializes state. Existing or malformed state is never overwritten. */
 public static boolean initializeForNewWorld(){
  if(!environment()||Vars.state.rules.tags.containsKey(markKey())||Vars.state.rules.tags.containsKey(dataKey()))return false;
  JsonValue v=new JsonValue(JsonValue.ValueType.object);v.addChild("schemaVersion",new JsonValue(1L));v.addChild("ownerTeamId",new JsonValue((long)Vars.state.rules.defaultTeam.id));v.addChild("state",new JsonValue("pending"));
  JsonValue bans=new JsonValue(JsonValue.ValueType.array);ArrayList<String> names=new ArrayList<>();for(var block:Vars.state.rules.bannedBlocks)names.add(block.name);Collections.sort(names);for(String s:names)bans.addChild(new JsonValue(s));
  v.addChild("baseBans",bans);v.addChild("gateOwnedBans",new JsonValue(JsonValue.ValueType.array));
  Vars.state.rules.tags.put(markKey(),"1");Vars.state.rules.tags.put(dataKey(),v.toJson(arc.util.serialization.JsonWriter.OutputType.json));clear();return true;
 }
 private static boolean pending(){return status().state().equals("pending");}
 private static boolean chapter(){return blackstart.campaign.part1.PartOneState.mode()?blackstart.campaign.part1.PartOneCampaign.powerWitnessEnabled():"1".equals(Vars.state.rules.tags.get(ElectricChapter.MARK))&&ElectricChapter.progress()!=null;}
 private static boolean active(){return epoch>=0&&Vars.state!=null&&Vars.state.rules==worldRules&&Vars.state.isPlaying()&&!Vars.state.isPaused()&&pending()&&chapter();}
 private static void beginInterval(){
  payments.clear();queries.clear();witnesses.clear();epoch=-1;worldRules=null;
  if(Vars.state==null||!Vars.state.isPlaying()||Vars.state.isPaused()||!pending())return;
  if(!chapter()){reason="awaiting_electric_chapter";return;}
  epoch=Vars.state.updateId+1;worldRules=Vars.state.rules;reason="awaiting_productive_steam_receipt";
 }
 static void steamPaid(SteamDynamo.DynamoBuild b,double steam,double energy){
  if(!active()||Vars.state.updateId+1!=epoch||!positive(steam)||!positive(energy))return;
  try{Signature s=new Signature(b.power.graph);payments.put(b,new Payment(epoch,steam,energy,s));}
  catch(RuntimeException e){reason="unconfirmed_source_graph";}
 }
 private static boolean nativeQuery(PowerGraph graph){
  return WALKER.walk(stream->{var frames=stream.limit(12).toList();for(int i=0;i+1<frames.size();i++){
   if(EngineeringGrid.finiteSettlement(graph)&&EngineeringGrid.isEngineeringUpdate(frames.get(i))&&frames.get(i+1).getDeclaringClass()==PowerGraphUpdater.class&&frames.get(i+1).getMethodName().equals("update"))return true;
   if(i+2>=frames.size())continue;
   var a=frames.get(i);var b=frames.get(i+1);var c=frames.get(i+2);
   if(a.getDeclaringClass()==PowerGraph.class&&a.getMethodName().equals("getPowerProduced")&&b.getDeclaringClass()==PowerGraph.class&&b.getMethodName().equals("update")&&c.getDeclaringClass()==PowerGraphUpdater.class&&c.getMethodName().equals("update"))return true;
   if(EngineeringGrid.isEngineeringGraph(graph)&&!EngineeringGrid.finiteSettlement(graph)&&a.getDeclaringClass()==PowerGraph.class&&a.getMethodName().equals("getPowerProduced")&&b.getDeclaringClass()==PowerGraph.class&&b.getMethodName().equals("update")&&EngineeringGrid.isEngineeringUpdate(c)&&i+3<frames.size()&&frames.get(i+3).getDeclaringClass()==PowerGraphUpdater.class&&frames.get(i+3).getMethodName().equals("update"))return true;
  }return false;});
 }
 /** Called after computing the original getter return. Only a genuine native settlement call is evidence. */
 static void sampled(SteamDynamo.DynamoBuild b,float power){
  if(!active()||Vars.state.updateId!=epoch||b.power==null||!nativeQuery(b.power.graph))return;
  try{
   PowerGraph g=b.power.graph;Query q=queries.get(g);if(q==null){q=new Query(new Signature(g));queries.put(g,q);}
   Payment p=payments.get(b);
   float energy=power*b.delta();
   if(!Float.isFinite(energy)||energy<0||q.samples.containsKey(b)||!q.topology.same())q.invalid=true;
   // An idle steam generator is not a different energy source. Zero contributes no payment proof.
   if(energy>0&&(p==null||p.epoch()!=epoch||!q.topology.sameAs(p.topology())||!close(energy,p.energy())))q.invalid=true;
   if(energy==0&&p!=null)q.invalid=true;
   q.samples.put(b,energy);
  }catch(RuntimeException e){reason="unconfirmed_native_query";}
 }
 static void worked(MotorBench.MotorBuild b,Observation receipt,double effectiveWork){
  if(!active()||Vars.state.updateId!=epoch||b.team!=Vars.state.rules.defaultTeam||!positive(effectiveWork)||!positive(receipt.receivedEnergy())||effectiveWork>receipt.receivedEnergy()+1e-8)return;
  try{
   Query q=queries.get(b.power.graph);
   if(q==null||q.invalid||!q.topology.same()||!q.topology.members.containsKey(b)||q.samples.size()!=q.topology.producers.size()){reason="unconfirmed_settlement_graph";return;}
   double steam=0;float generated=0;
   for(Building source:b.power.graph.producers){Payment p=payments.get(source);Float energy=q.samples.get(source);if(energy==null)return;if(energy==0)continue;if(p==null||!q.topology.sameAs(p.topology()))return;steam+=p.steam();generated+=energy;}
   PowerGraph g=q.topology.graph;
   if(!positive(g.getLastPowerNeeded())||!positive(generated)||!close(g.getLastPowerProduced(),generated)||!close(g.getLastScaledPowerIn()*arc.util.Time.delta,generated)){reason="settlement_values_mismatch";return;}
   if(q.topology.engineering){
    double delivered=EngineeringGrid.settledLoadEnergy(b);
    if(!positive(delivered)||receipt.receivedEnergy()>delivered&&!close(receipt.receivedEnergy(),delivered)||!close(receipt.satisfaction(),b.power.status)){reason="engineering_delivery_mismatch";return;}
   }else if(!close(receipt.satisfaction(),g.getSatisfaction())){reason="settlement_values_mismatch";return;}
   witnesses.add(new Witness(b,receipt,effectiveWork,q,steam,generated));
  }catch(RuntimeException e){reason="unconfirmed_work_receipt";}
 }
 private static void finishInterval(){
  if(!active()||Vars.state.updateId!=epoch)return;
  for(Witness w:witnesses){
   if(w.query().invalid||!w.query().topology.same()||w.bench().power.graph!=w.query().topology.graph)continue;
   try{
    JsonValue v=record();if(!v.getString("state").equals("pending"))return;
    v.get("state").set("completed");JsonValue p=new JsonValue(JsonValue.ValueType.object);
    p.addChild("updateId",new JsonValue(epoch));p.addChild("receiptFrame",new JsonValue(w.receipt().frame()));p.addChild("simulationTick",new JsonValue(Vars.state.tick));p.addChild("benchPosition",new JsonValue((long)w.bench().pos()));
    p.addChild("steamPaid",new JsonValue(w.steam()));p.addChild("generatedEnergy",new JsonValue(w.generated()));p.addChild("receivedEnergy",new JsonValue(w.receipt().receivedEnergy()));p.addChild("workedEnergy",new JsonValue(w.worked()));
    JsonValue sources=new JsonValue(JsonValue.ValueType.array);ArrayList<Integer> positions=new ArrayList<>();for(Building b:w.query().topology.producers)positions.add(b.pos());Collections.sort(positions);for(int pos:positions)sources.addChild(new JsonValue((long)pos));p.addChild("sourcePositions",sources);v.addChild("proof",p);
    Vars.state.rules.tags.put(dataKey(),v.toJson(arc.util.serialization.JsonWriter.OutputType.json));reason="historical_steam_use";return;
   }catch(RuntimeException e){reason="invalid_record_at_commit";return;}
  }
 }
 private static boolean positive(double value){return Double.isFinite(value)&&value>0;}
 private static boolean close(double a,double b){return Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<=1e-5*Math.max(1,Math.max(Math.abs(a),Math.abs(b)));}
}
