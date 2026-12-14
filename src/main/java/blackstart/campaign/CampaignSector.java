package blackstart.campaign;

import java.util.*;

/** Data-only sector contract; no map file, planet mesh, sprite or engine registration. */
public final class CampaignSector {
    public final String id;
    public final String titleKey;
    public final int width;
    public final int height;
    public final String startCore;
    public final List<String> nodeIds;
    public final Map<String,Integer> startItems;

    public CampaignSector(String id,String titleKey,int width,int height,String startCore,
                          List<String> nodeIds,Map<String,Integer> startItems){
        this.id=Objects.requireNonNull(id);
        this.titleKey=Objects.requireNonNull(titleKey);
        this.width=width;this.height=height;
        this.startCore=Objects.requireNonNull(startCore);
        this.nodeIds=List.copyOf(nodeIds);
        this.startItems=Map.copyOf(startItems);
        if(width<64||height<64)throw new IllegalArgumentException("sector too small "+id);
    }
}
