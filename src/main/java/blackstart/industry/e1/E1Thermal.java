package blackstart.industry.e1;

/** NISTIR 5078, tables 2 and 3. The inlet mass and electricity mappings apply only at this block. */
public final class E1Thermal {
    private E1Thermal() {}
    public record Saturation(double pKPaAbs, double tC, double hf, double hg, double sf, double sg, double vf) {}
    public static final Saturation LOW = new Saturation(100,99.606,417.50,2674.9,1.3028,7.3588,.00104315);
    public static final Saturation HIGH = new Saturation(200,120.210,504.70,2706.2,1.5302,7.1269,.00106052);
    public static final double COLD_H = 84.01;
    public static final double PRIME = LOW.hf - COLD_H;
    public static final double PUMP = LOW.vf * (HIGH.pKPaAbs - LOW.pKPaAbs) / .75;
    public static final double BOILER = HIGH.hg - (LOW.hf + PUMP);
    private static final double X_IS = (HIGH.sg - LOW.sf) / (LOW.sg - LOW.sf);
    public static final double SHAFT = .80 * (HIGH.hg - enthalpy(LOW.pKPaAbs, LOW.tC, X_IS));
    public static final double ELECTRIC = .90 * SHAFT;
    public static final double CONDENSER = HIGH.hg - SHAFT - LOW.hf;
    public static final double HOT_FROM_RETURN = BOILER + PUMP;
    public static final double HOT_FROM_COLD = HOT_FROM_RETURN + PRIME;
    public static E1ThermalStore store;
    public static void load() { store = new E1ThermalStore("e1-thermal-store"); }

    /** Equilibrium mixtures at two *discrete* pressure sections only. */
    public static double enthalpy(double pKPaAbs, double temperatureC, double quality) {
        Saturation cut = pKPaAbs == LOW.pKPaAbs ? LOW : pKPaAbs == HIGH.pKPaAbs ? HIGH : null;
        if (cut == null || temperatureC != cut.tC || !(quality >= 0 && quality <= 1))
            throw new IllegalArgumentException("unsupported saturation state");
        return cut.hf + quality * (cut.hg - cut.hf);
    }
}
