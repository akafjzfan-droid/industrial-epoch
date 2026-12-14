package blackstart.industry.e1;

/** Dry binary solids. The integer masses track mineral phases, not elemental iron units. */
public record E1MaterialLot(long magnetiteMg, long quartzMg) {
    public static final long MAX_MASS_MG = 1_000_000_000L;

    public E1MaterialLot {
        if (magnetiteMg < 0 || quartzMg < 0 || magnetiteMg > MAX_MASS_MG
                || quartzMg > MAX_MASS_MG - magnetiteMg || magnetiteMg + quartzMg == 0)
            throw new IllegalArgumentException("out of material lot domain");
    }
    public long massMg() { return magnetiteMg + quartzMg; }
    public E1MaterialLot merge(E1MaterialLot other) {
        return new E1MaterialLot(magnetiteMg + other.magnetiteMg, quartzMg + other.quartzMg);
    }
    public record Split(E1MaterialLot taken, E1MaterialLot remaining) {}
    public Split split(long takeMg) {
        long total = massMg();
        if (takeMg <= 0 || takeMg >= total) throw new IllegalArgumentException("two nonempty parts required");
        long numerator = magnetiteMg * takeMg;
        if (numerator % total != 0) throw new IllegalArgumentException("unrepresentable homogeneous aliquot");
        long magnetic = numerator / total;
        long quartz = takeMg - magnetic;
        return new Split(new E1MaterialLot(magnetic, quartz), new E1MaterialLot(magnetiteMg-magnetic, quartzMg-quartz));
    }

    public record Products(int concentrate, int tailings) {}
    /** Solve both independent mass balances for whole, fixed-assay product packages. */
    public Products separate(E1MaterialLot concentrate, E1MaterialLot tailings) {
        long packet = concentrate.massMg();
        if (packet != tailings.massMg() || massMg() % packet != 0)
            throw new IllegalArgumentException("nonintegral product mass");
        long count = massMg() / packet;
        long difference = concentrate.magnetiteMg - tailings.magnetiteMg;
        long numerator = magnetiteMg - count*tailings.magnetiteMg;
        if (difference <= 0 || numerator < 0 || numerator % difference != 0 || numerator / difference > count)
            throw new IllegalArgumentException("outside two-product specification");
        int rich = Math.toIntExact(numerator / difference);
        return new Products(rich, Math.toIntExact(count-rich));
    }
}
