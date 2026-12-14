package blackstart.campaign;

import arc.Core;
import arc.Events;
import arc.util.Time;
import blackstart.industry.*;
import mindustry.Vars;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.game.MapObjectives.*;
import mindustry.gen.*;
import mindustry.type.*;
import mindustry.world.blocks.production.Drill.DrillBuild;
import java.util.*;

/** Opt-in, world-local ordinary-item chapter. Never grants items or campaign research. */
public final class FoundryChapter {
    public static final String MARK="blackstart.foundry.chapter", DATA="blackstart.foundry.progress";
    private static final String PREFIX="blackstart.foundry.step.";
    private static final int[] LIMIT={40,20,20,10};
    private static boolean installed;
    private static Rules displayedRules;
    private static float elapsed;
    private static FlagObjective[] display;
    private static String displayIssue;

    public static void install(){
        if(installed)return;installed=true;
        Events.on(EventType.WorldLoadEvent.class,e->{displayedRules=null;elapsed=0;refresh();});
        Events.on(EventType.ResetEvent.class,e->{displayedRules=null;display=null;elapsed=0;});
        Events.run(EventType.Trigger.update,()->{
            if(Vars.state==null||!Vars.state.isPlaying())return;
            elapsed+=Time.delta;
            if(elapsed>=15){elapsed=0;refresh();}
        });
    }
    private static boolean marked(){return Vars.state!=null&&Vars.state.rules!=null&&"1".equals(Vars.state.rules.tags.get(MARK));}
    private static boolean networked(){return Vars.net!=null&&Vars.net.active();}
    private static boolean authority(){return marked()&&!Vars.state.rules.editor&&!Vars.state.rules.infiniteResources&&!networked();}
    // version, capped objective counts (pig/slag/brick/casting), completed sequential stages.
    private static int[] read(){
        String raw=Vars.state.rules.tags.get(DATA);
        if(raw==null)return new int[]{1,0,0,0,0,0};
        try{
            String[] parts=raw.split(",",-1);if(parts.length!=6)return null;
            int[] p=new int[6];for(int i=0;i<6;i++)p[i]=Integer.parseInt(parts[i]);
            if(p[0]!=1||p[5]<0||p[5]>7)return null;
            for(int i=1;i<=4;i++)if(p[i]<0||p[i]>LIMIT[i-1])return null;
            if(p[5]>=3&&(p[1]<40||p[2]<20)||p[5]>=4&&p[3]<20||p[5]>=5&&p[4]<10)return null;
            return p;
        }catch(NumberFormatException bad){return null;}
    }
    private static void write(int[] p){Vars.state.rules.tags.put(DATA,p[0]+","+p[1]+","+p[2]+","+p[3]+","+p[4]+","+p[5]);}

    /** Called only after a real product commit. Inventory transfer never calls this. */
    public static void produced(Building from,Item item,int amount){
        InitialChapter.produced(from,item,amount);
        if(!authority()||amount<=0||from==null||from.team!=Vars.state.rules.defaultTeam)return;
        int field=from.block==IndustrialContent.reductionFurnace?(item==IndustrialContent.pigIron?1:item==IndustrialContent.furnaceSlag?2:0):
            from.block==IndustrialContent.brickKiln&&item==IndustrialContent.brick?3:
            from.block==IndustrialContent.castingTable&&item==IndustrialContent.castings?4:0;
        if(field==0)return;
        int[] p=read();if(p==null)return;
        p[field]=(int)Math.min(LIMIT[field-1],(long)p[field]+amount);write(p);
    }
    private static final class View {
        boolean ironDrill,clayDrill,wetFurnace,depot;
        int reserveSlag,reserveBrick;
        Building problem;
        String problemKey;
        final List<ReductionFurnace.FurnaceBuild> furnaces=new ArrayList<>();
        View(){
            for(var tile:Vars.world.tiles){
                Building b=tile.build;
                // Static storage and sleeping machines need not be in Groups.build.
                if(b==null||b.tile!=tile||b.team!=Vars.state.rules.defaultTeam)continue;
                if(b instanceof DrillBuild d){
                    ironDrill|=d.dominantItem==IndustrialContent.ironOre;
                    clayDrill|=d.dominantItem==IndustrialContent.clay;
                }
                if(b instanceof ReductionFurnace.FurnaceBuild f){
                    furnaces.add(f);
                    wetFurnace|=f.liquids.get(Liquids.water)>0.01f||f.batch.batchActive()||f.batch.batchesCompleted()>0;
                }
                if(b.block==IndustrialContent.industrialDepot){
                    depot=true;
                    reserveSlag+=b.items.get(IndustrialContent.furnaceSlag);
                    reserveBrick+=b.items.get(IndustrialContent.brick);
                }
            }
            // Pick a real stalled furnace. No inferred global failure from a healthy peer.
            for(var f:furnaces){
                String key=null;
                if(!f.enabled)key="disabled";
                else if(f.reason()==IndustrialBatchModel.Reason.OUTPUT_BLOCKED)key=f.items.get(IndustrialContent.furnaceSlag)>=10?"slag":"iron";
                else if(!f.batch.batchActive()){
                    if(f.items.get(IndustrialContent.ironOre)<3)key="ore";
                    else if(f.items.get(Items.coal)<2)key="coal";
                    else if(f.liquids.get(Liquids.water)<6)key="water";
                }
                if(key!=null){problem=f;problemKey=key;break;}
            }
        }
    }
    private static boolean reached(int stage,int[] p,View v){return switch(stage){
        case 0->v.ironDrill&&v.clayDrill;
        case 1->v.wetFurnace;
        case 2->p[1]>=40&&p[2]>=20;
        case 3->p[3]>=20;
        case 4->p[4]>=10;
        case 5->v.depot;
        case 6->v.reserveSlag>=5&&v.reserveBrick>=2;
        default->false;
    };}
    private static String tr(String key,Object... args){return Core.bundle.format("foundry."+key,args);}
    private static void createDisplay(){
        var rules=Vars.state.rules;
        for(int i=0;i<8;i++)rules.objectiveFlags.remove(PREFIX+i);
        displayIssue=null;
        rules.objectives=new MapObjectives();display=new FlagObjective[8];
        for(int i=0;i<8;i++){
            var f=new FlagObjective(PREFIX+i,"");
            if(i>0)f.parent(display[i-1]);
            display[i]=f;rules.objectives.add(f);
        }
        // Positions are sample-specific tile coordinates, not pixels or build anchors.
        display[0].markers(new PointMarker(48,18),new PointMarker(48,48));
        display[1].markers(new PointMarker(27,34));
        displayedRules=rules;
    }
    private static String stock(){
        var core=Vars.state.rules.defaultTeam.core();if(core==null)return tr("no-core");
        StringJoiner out=new StringJoiner(" / ");
        for(ItemStack s:IndustrialContent.industrialDepot.requirements)out.add(s.item.localizedName+" "+core.items.get(s.item)+"/"+s.amount);
        return tr("stock",out.toString());
    }
    private static void refresh(){
        if(!marked())return;
        if(displayedRules!=Vars.state.rules||display==null)createDisplay();
        int[] p=read();
        if(p==null||Vars.state.rules.editor||Vars.state.rules.infiniteResources||networked()){
            // Keep invalid data intact; never turn unknown progress into zero.
            String issue=p==null?"invalid":networked()?"network":"sandbox";
            // MapObjective.reset() is a no-op in 160.7: rebuild the display on mode change.
            if(!issue.equals(displayIssue)){createDisplay();displayIssue=issue;}
            for(var f:display)f.hidden=true;
            display[0].hidden=false;display[0].markers=new ObjectiveMarker[0];display[0].text="\n\n\n"+tr(issue);return;
        }
        if(displayIssue!=null)createDisplay();
        View v=new View();
        if(authority()){
            while(p[5]<7&&reached(p[5],p,v))p[5]++;
            write(p);
        }
        for(int i=0;i<8;i++){
            var f=display[i];f.hidden=false;
            f.text=tr("step."+i);
            f.details=tr("detail."+i);
            if(i<p[5]){Vars.state.rules.objectiveFlags.add(PREFIX+i);f.done();}
        }
        display[2].text+="\n"+tr("smelt-count",p[1],p[2]);
        display[3].text+="\n"+tr("count",p[3],20);
        display[4].text+="\n"+tr("count",p[4],10);
        display[5].text+="\n"+stock();
        display[6].text+="\n"+tr("reserve",v.reserveSlag,v.reserveBrick);
        int stage=p[5];
        // Compact actionable hint on the currently visible native objective.
        if(stage<7)display[stage].text+="\n"+tr("hint."+stage);
        if(stage==2&&v.problem!=null)display[stage].text+="\n"+tr("problem."+v.problemKey,v.problem.tileX(),v.problem.tileY());
        if(stage==5&&Vars.state.rules.defaultTeam.core()!=null&&Vars.state.rules.defaultTeam.core().items.get(Items.coal)==0)
            display[stage].text+="\n"+tr("coal-mine");
        // Native wave pane shares the corner with the existing overlay controls.
        // Reserve vertical text space only in this opt-in chapter; do not move user HUD preferences.
        display[stage].text="\n\n\n"+display[stage].text;
    }
    private FoundryChapter(){}
}
