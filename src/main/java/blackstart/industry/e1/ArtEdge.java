package blackstart.industry.e1;

import mindustry.gen.Building;

/** The skin uses the steel plants' actual item-port geometry, including their reserved liquid edges. */
public final class ArtEdge {
    private ArtEdge() {}
    public static boolean permitsItemContact(Building host, Building neighbour) {
        return !(host instanceof E1PortBlock.PortBuildBase plant) || plant.itemPort(neighbour);
    }
}
