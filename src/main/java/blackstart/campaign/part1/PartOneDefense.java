package blackstart.campaign.part1;
import mindustry.Vars;
import mindustry.gen.Groups;

/** Finite native waves; industrial readiness and actual surviving enemies jointly control capture. */
public final class PartOneDefense {
    private PartOneDefense(){}
    public static int enemies(){int n=0;for(var u:Groups.unit)if(u.team==Vars.state.rules.waveTeam&&!u.dead)n++;return n;}
    public static String startReason(){
        if(!PartOneState.valid()||!PartOnePolicy.valid()||Vars.state.gameOver||Vars.state.rules.defaultTeam.core()==null)return "base";
        if((PartOneState.readCampaign().completed()&(1<<PartOneState.readMission().index()))!=0)return "complete";
        if(PartOneProgress.amount("defenseStarted")!=0)return "started";
        if(!PartOneProgress.industrialReady())return "goals";
        if(!PartOneProgress.armed())return "ammo";
        if(enemies()!=0||Vars.spawner.isSpawning())return "enemies";
        if(Vars.spawner.countSpawns()<=0)return "spawn";
        if(!Vars.state.isPlaying())return "paused";
        return "ready";
    }
    public static boolean canStart(){return startReason().equals("ready");}
    public static boolean startFinal(){
        if(!canStart())return false;
        PartOneProgress.add("defenseStarted",1);PartOneProgress.set("nextWaveAt",(int)Math.ceil(Vars.state.tick)+1800);PartOneState.saveWorld();return true;
    }
    public static void update(){
        if(!PartOneProgress.active()||Vars.state.rules.defaultTeam.core()==null)return;
        if((PartOneState.readCampaign().completed()&(1<<PartOneState.readMission().index()))!=0)return;
        boolean finalDefense=PartOneProgress.amount("defenseStarted")==1;
        int sent=PartOneProgress.amount(finalDefense?"finalWaves":"raids");
        int next=PartOneProgress.amount("nextWaveAt");if(next==0)next=21600;
        if(sent<3&&Vars.state.tick>=next&&enemies()==0&&!Vars.spawner.isSpawning()&&Vars.spawner.countSpawns()>0){
            Vars.state.wave=(finalDefense?4:1)+sent;Vars.logic.runWave();
            PartOneProgress.add(finalDefense?"finalWaves":"raids",1);
            PartOneProgress.set("nextWaveAt",(int)Math.ceil(Vars.state.tick)+(finalDefense?1800:7200));
        }
        if(finalDefense&&sent==3&&enemies()==0&&!Vars.spawner.isSpawning()){
            PartOneProgress.add("defenseWon",1);PartOneCampaign.capture();
        }
    }
}
