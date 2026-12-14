package blackstart.campaign.part1;

import mindustry.Vars;
import mindustry.content.Blocks;

/** The warning reflects the world's saved native roster, not a version label or a second roster table. */
public final class PartOneEnemyHints {
    private PartOneEnemyHints(){}

    public static boolean hasFinalAir(){
        if(Vars.state==null||!Vars.state.isGame()||Vars.state.gameOver
            ||!PartOneState.valid()||!PartOnePolicy.valid())return false;
        var mission=PartOneState.readMission();
        var campaign=PartOneState.readCampaign();
        if(mission==null||campaign==null||(campaign.completed()&(1<<mission.index()))!=0)return false;
        for(var group:Vars.state.rules.spawns){
            if(group.type==null||!group.type.flying)continue;
            for(int wave=3;wave<6;wave++)if(group.getSpawned(wave)>0)return true;
        }
        return false;
    }

    public static String airWarning(){
        return hasFinalAir()?PartOneUi.tr("air-warning",Blocks.duo.localizedName,Blocks.scatter.localizedName):"";
    }
}
