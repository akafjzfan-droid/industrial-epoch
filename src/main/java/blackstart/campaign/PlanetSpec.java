package blackstart.campaign;

import java.util.*;

/** Data contract for the future 铁垣 planet. Registration waits for its own mesh/icon pass. */
public final class PlanetSpec {
    public final String id;
    public final String nameKey;
    public final String parentId;
    public final String generatorId;
    public final String startSector;
    public final int sectorCount;
    public final List<String> sectorIds;

    public PlanetSpec(String id,String nameKey,String parentId,String generatorId,String startSector,
                      int sectorCount,List<String> sectorIds){
        this.id=Objects.requireNonNull(id);
        this.nameKey=Objects.requireNonNull(nameKey);
        this.parentId=Objects.requireNonNull(parentId);
        this.generatorId=Objects.requireNonNull(generatorId);
        this.startSector=Objects.requireNonNull(startSector);
        this.sectorCount=sectorCount;
        this.sectorIds=List.copyOf(sectorIds);
        if(sectorCount<1||sectorIds.size()!=sectorCount)throw new IllegalArgumentException("planet sector count mismatch");
        if(!sectorIds.contains(startSector))throw new IllegalArgumentException("start sector not in sector list");
    }
}
