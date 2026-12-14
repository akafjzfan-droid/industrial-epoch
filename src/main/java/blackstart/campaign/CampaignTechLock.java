package blackstart.campaign;

import mindustry.Vars;
import mindustry.game.Rules;
import mindustry.world.Block;
import blackstart.industry.IndustrialContent;

import java.util.List;

/**
 * World-scoped unlock policy. Blocks are global, so we switch their flags when a world
 * loads: only 铁垣 sectors lock the industrial chain; every other world stays fully open.
 */
public final class CampaignTechLock {
    private static List<Block> industrial(){
        return List.of(IndustrialContent.reductionFurnace,IndustrialContent.brickKiln,
            IndustrialContent.castingTable,IndustrialContent.industrialDepot,IndustrialContent.steelFurnace);
    }

    public static void apply(Rules rules){
        boolean campaign=rules!=null&&rules.sector!=null&&rules.sector.planet==BlackstartPlanet.planet;
        for(Block block:industrial())block.alwaysUnlocked=!campaign;
        if(campaign){
            // The first furnace is the landing bootstrap; everything else is researched.
            rules.researched.add(IndustrialContent.reductionFurnace);
            for(CampaignNode node:CampaignDirector.progress().completed().stream()
                .map(id->BlackstartCampaign.graph().node(id)).toList()){
                for(String id:node.contentIds){
                    var content=Vars.content.getByName(mindustry.ctype.ContentType.block,id);
                    if(content instanceof Block block)rules.researched.add(block);
                }
            }
        }
    }
    private CampaignTechLock(){}
}
