package blackstart;

import mindustry.gen.Building;

/** Continuous ratings and short-time transport ceilings are distinct; manual limits use the ceiling. */
final class LineLimits {
    static final double OVERLOAD_FACTOR=1.25;
    static double nativeRating(Building a,Building b){return Math.min(EngineeringGrid.rating(a),EngineeringGrid.rating(b));}
    static double nativeCeiling(Building a,Building b){return nativeRating(a,b)*OVERLOAD_FACTOR;}
    static double managedCeiling(Building owner){return ((GatewayNode)owner.block).linkRating*60d*(EngineeringGrid.active()?OVERLOAD_FACTOR:1);}
    static double managedLimit(Building owner,Building peer){return managedCeiling(owner)*EngineeringFlowLimits.fraction(owner,peer);}
    private LineLimits(){}
}
