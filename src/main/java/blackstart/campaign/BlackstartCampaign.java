package blackstart.campaign;

import java.util.*;

/**
 * Foundation only: sector order and tech DAG are data, not a registered Planet/TechTree yet.
 * The campaign/planet visuals and final costs remain a separate pass; no sprites are touched.
 */
public final class BlackstartCampaign {
    public static final String PLANET_ID="blackstart";
    public static final String START_SECTOR="foundry-01";
    public static final List<CampaignSector> SECTOR_SPECS=List.of(
        new CampaignSector("foundry-01","campaign.foundry01.name",192,160,"core-shard",
            List.of("C01_FURNACE","C02_BRICK","C02_CASTING","C02_DEPOT","B02_STEEL"),
            Map.of("copper",400,"lead",300,"silicon",150,"graphite",150)),
        new CampaignSector("foundry-02","campaign.foundry02.name",160,128,"core-foundation",
            List.of("B02_STEEL"),Map.of("copper",200,"lead",150,"silicon",80,"graphite",80)),
        new CampaignSector("basin-01","campaign.basin01.name",160,128,"core-foundation",List.of(),Map.of("copper",160,"lead",120)),
        new CampaignSector("power-01","campaign.power01.name",192,160,"core-foundation",List.of(),Map.of("copper",180,"lead",140,"graphite",60)),
        new CampaignSector("chemical-01","campaign.chemical01.name",192,160,"core-foundation",List.of(),Map.of("copper",180,"lead",140,"graphite",60)),
        new CampaignSector("alloy-01","campaign.alloy01.name",192,160,"core-foundation",List.of(),Map.of("copper",180,"lead",140,"graphite",80)),
        new CampaignSector("control-01","campaign.control01.name",160,128,"core-foundation",List.of(),Map.of("copper",160,"lead",120,"silicon",80)),
        new CampaignSector("network-01","campaign.network01.name",192,160,"core-foundation",List.of(),Map.of("copper",180,"lead",140)),
        new CampaignSector("nuclear-01","campaign.nuclear01.name",192,160,"core-foundation",List.of(),Map.of("copper",180,"lead",140,"graphite",80))
    );
    public static final List<String> SECTORS=SECTOR_SPECS.stream().map(s->s.id).toList();
    public static final PlanetSpec PLANET_SPEC=new PlanetSpec(PLANET_ID,"campaign.planet.ironwall.name",
        "serpulo","serpulo-placeholder",START_SECTOR,SECTORS.size(),SECTORS);

    private static CampaignGraph graph;

    public static synchronized CampaignGraph graph(){
        if(graph==null)graph=build();
        return graph;
    }
    public static List<CampaignSector> sectors(){return SECTOR_SPECS;}
    public static void install(){
        var g=graph().validate();
        for(var sector:SECTOR_SPECS){
            for(String nodeId:sector.nodeIds)if(g.node(nodeId)==null)throw new IllegalStateException("sector references missing node "+nodeId);
        }
        for(var node:g.nodes())if(!SECTORS.contains(node.sectorId))throw new IllegalStateException("node references missing sector "+node.sectorId);
        BlackstartPlanet.install();
        CampaignDirector.install();
    }

    private static CampaignGraph build(){
        return new CampaignGraph()
            .add(node("C01_FURNACE","C01","foundry-01",List.of(),
                List.of("blackstart-reduction-furnace"),Map.of("copper",50,"lead",30)))
            .add(node("C02_BRICK","C02","foundry-01",List.of("C01_FURNACE"),
                List.of("blackstart-brick-kiln","blackstart-brick"),Map.of("copper",40,"lead",20)))
            .add(node("C02_CASTING","C02","foundry-01",List.of("C01_FURNACE"),
                List.of("blackstart-casting-table","blackstart-castings"),Map.of("copper",40,"lead",20,"graphite",10)))
            .add(node("C02_DEPOT","C02","foundry-01",List.of("C02_BRICK","C02_CASTING"),
                List.of("blackstart-industrial-depot"),Map.of("copper",60,"lead",30,"blackstart-brick",20)))
            .add(node("B02_STEEL","B02","foundry-01",List.of("C02_DEPOT"),
                List.of("blackstart-steel-furnace","blackstart-steel"),Map.of("copper",120,"lead",80,"graphite",60,"blackstart-castings",20)))
            .validate();
    }
    private static CampaignNode node(String id,String era,String sector,List<String> prerequisites,
                                     List<String> contentIds,Map<String,Integer> costs){
        return new CampaignNode(id,"campaign."+id.toLowerCase(Locale.ROOT)+".name",era,sector,prerequisites,contentIds,costs);
    }
    private BlackstartCampaign(){}
}
