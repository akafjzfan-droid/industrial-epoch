package blackstart.campaign;

import java.util.*;

/** Immutable campaign/tech node. Pure data: no engine content lookup or sprite dependency. */
public final class CampaignNode {
    public final String id;
    public final String titleKey;
    public final String era;
    public final String sectorId;
    public final List<String> prerequisites;
    public final List<String> contentIds;
    public final Map<String,Integer> researchCosts;

    public CampaignNode(String id,String titleKey,String era,String sectorId,
                        List<String> prerequisites,List<String> contentIds,Map<String,Integer> researchCosts){
        this.id=Objects.requireNonNull(id);
        this.titleKey=Objects.requireNonNull(titleKey);
        this.era=Objects.requireNonNull(era);
        this.sectorId=Objects.requireNonNull(sectorId);
        this.prerequisites=List.copyOf(prerequisites);
        this.contentIds=List.copyOf(contentIds);
        this.researchCosts=Map.copyOf(researchCosts);
    }
}
