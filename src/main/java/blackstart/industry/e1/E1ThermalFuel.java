package blackstart.industry.e1;

import java.util.Map;
import java.util.OptionalDouble;
import mindustry.content.Liquids;
import mindustry.type.Liquid;

/** Read-only lower heating values of fully specified reference lots. This interface cannot issue GE. */
public final class E1ThermalFuel {
    private E1ThermalFuel() {}
    public enum NativeAdmission { METERED_WATER, GAS_NEEDS_MASS_AND_COMPOSITION,
        HYDROGEN_NEEDS_MASS_AND_PURITY, OIL_NEEDS_MASS_AND_COMPOSITION, OTHER_MEDIUM }

    public static NativeAdmission classify(Liquid liquid) {
        if (liquid == null) return NativeAdmission.OTHER_MEDIUM;
        if (liquid == Liquids.water) return NativeAdmission.METERED_WATER;
        if (liquid == E1Steel.fuelGas) return NativeAdmission.GAS_NEEDS_MASS_AND_COMPOSITION;
        if (liquid == E1Alkali.hydrogen) return NativeAdmission.HYDROGEN_NEEDS_MASS_AND_PURITY;
        if (liquid == E1Oil.lightOil || liquid == E1Oil.heavyOil) return NativeAdmission.OIL_NEEDS_MASS_AND_COMPOSITION;
        return NativeAdmission.OTHER_MEDIUM;
    }
    // NIST SRD 69, kJ/kg, standard state. Product water remains vapor. Phase-specific reference components.
    private static final Map<String,Double> GAS = Map.of("H2",119960.513523,"CH4",50010.409849,
        "CO",10102.784353,"N2",0d,"CO2",0d);
    private static final Map<String,Double> OIL = Map.of("n-octane(l)",44421.611069,"n-hexadecane(l)",43944.750337);

    /** A reference sample uses independently specified kg and mass ppm; neither can be inferred from native LU. */
    public static OptionalDouble referenceKJ(Liquid family,double kilograms,Map<String,Integer> massPpm) {
        if (!Double.isFinite(kilograms) || kilograms < 0 || massPpm == null) return OptionalDouble.empty();
        NativeAdmission role = classify(family);
        if (role == NativeAdmission.HYDROGEN_NEEDS_MASS_AND_PURITY && !Integer.valueOf(1_000_000).equals(massPpm.get("H2")))
            return OptionalDouble.empty();
        Map<String,Double> reference = switch(role) {
            case GAS_NEEDS_MASS_AND_COMPOSITION, HYDROGEN_NEEDS_MASS_AND_PURITY -> GAS;
            case OIL_NEEDS_MASS_AND_COMPOSITION -> OIL;
            default -> Map.of();
        };
        long sum = 0;
        double perKg = 0;
        for (var item : massPpm.entrySet()) {
            String name = item.getKey();
            Integer share = item.getValue();
            Double lhv = name == null ? null : reference.get(name);
            if (lhv == null || share == null || share < 1 || share > 1_000_000) return OptionalDouble.empty();
            sum += share;
            perKg += lhv * (share / 1_000_000d);
        }
        double total = perKg * kilograms;
        return sum == 1_000_000 && Double.isFinite(total) ? OptionalDouble.of(total) : OptionalDouble.empty();
    }
}
