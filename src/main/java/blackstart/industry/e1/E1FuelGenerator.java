package blackstart.industry.e1;

import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.scene.ui.layout.Table;
import arc.util.Strings;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.game.Team;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.ui.Bar;
import mindustry.world.Tile;
import mindustry.world.meta.Stat;

/** The graph receives only fuel-paid net generation. The normal industrial consumer pays the starter. */
public final class E1FuelGenerator extends E1PortBlock {
    public final String researchKey = "fuelgen";
    private static final double START_ENERGY = 20, START_POWER = 20;
    private static final double GROSS_POWER = 300, AUX_POWER = 15, NET_POWER = GROSS_POWER - AUX_POWER;
    private static final double LIGHT_RATE = 1, HEAVY_RATE = 1.25;
    private static final byte VERSION = 1;
    private static final Set<FuelBuild> machines = Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean installed;
    private final List<Liquid> fuels;

    public E1FuelGenerator(String name) {
        super(name, START_POWER, 5);
        fuels = List.of(E1Oil.lightOil, E1Oil.heavyOil);
        hasItems = false;
        outputsLiquid = false;
        outputsPower = true;
        canOverdrive = false;
        alwaysUnlocked = true;
        showPowerObservation = false;
        buildType = FuelBuild::new;
        // Replaces only this block's inherited consumer. PowerGraph multiplies both rates by
        // the local delta when it actually dispatches, after beforeGameUpdate listeners.
        consumePowerDynamic((float)(START_POWER / 60), (FuelBuild b) -> b.nativeStarterRate());
        config(Boolean.class, (FuelBuild b, Boolean on) -> b.command(on));
    }

    public static void install() {
        if (installed) return;
        installed = true;
        Events.on(EventType.ResetEvent.class, event -> machines.clear());
        Events.on(EventType.WorldLoadEvent.class, event -> {
            machines.clear();
            for (Tile tile : Vars.world.tiles)
                if (tile.isCenter() && tile.build instanceof FuelBuild b) machines.add(b);
        });
        Events.run(EventType.Trigger.beforeGameUpdate, () -> {
            if (Vars.state == null || !Vars.state.isPlaying() || Vars.state.isPaused() || client()) return;
            machines.removeIf(b -> b.dead || b.tile == null || Vars.world.build(b.pos()) != b);
            for (FuelBuild b : machines) b.prepareFuel();
        });
    }

    private static boolean client() { return Vars.net != null && Vars.net.client(); }
    @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
        return (Vars.state.isEditor() || E1WorldState.canUse(researchKey, team)) && super.canPlaceOn(tile, team, rotation);
    }
    @Override public void setBars() {
        super.setBars();
        removeBar("power");
        addBar("fuelgen", (FuelBuild b) -> new Bar(b::stateText, () -> Color.valueOf("e3b563"),
            () -> b.running ? 1f : (float)(b.startupCharge / START_ENERGY)));
    }
    @Override public void setStats() {
        super.setStats();
        stats.add(Stat.output, t -> t.add(E1WorldState.text("fuelgen.rated")).width(350).wrap().left());
    }

    public class FuelBuild extends PortBuildBase {
        public boolean running, invalid;
        public double startupCharge, startupSpent, lightSpent, heavySpent, netGenerated;
        private boolean operatorEnabled = true, observed, ranDry;
        private double lightRounding, heavyRounding;
        private float netPerWorldSecond, queriedStep;
        private boolean intervalOpen;
        private double intervalSeconds, plannedStart, plannedLight, plannedHeavy, plannedNet, requestedStart, offeredNet;
        private byte[] opaque;
        private byte opaqueVersion;

        @Override public void created() { super.created(); machines.add(this); }
        @Override public void afterRead() { super.afterRead(); machines.add(this); }
        @Override protected List<Liquid> inputMedia() { return fuels; }
        @Override protected List<Liquid> outputMedia() { return List.of(); }
        @Override protected boolean portIdle() { return !running && startupCharge == 0; }
        @Override protected boolean transferAllowed() { return !client() && !invalid && E1WorldState.canUse(researchKey, team); }
        @Override protected boolean acceptsInputItem(Item item) { return false; }
        private boolean validTanks() {
            for (Liquid liquid : fuels) {
                float amount = liquids.get(liquid);
                if (!(amount >= 0 && amount <= liquidCapacity)) return false;
            }
            return true;
        }
        private boolean hasFuel() { return liquids.get(fuels.get(0)) > 0 || liquids.get(fuels.get(1)) > 0; }
        private boolean canOperate() { return enabled && operatorEnabled && transferAllowed() && validTanks(); }
        private void stop() { running = false; startupCharge = 0; }
        private void command(boolean on) {
            if (!transferAllowed()) return;
            operatorEnabled = on;
            if (!on) stop();
        }
        @Override protected double demandPower() {
            // The native cheat branch sets satisfaction to one and skips generation/battery settlement.
            if (!canOperate() || running || !hasFuel() || cheating()) return 0;
            double seconds = Time.delta / 60d;
            return seconds > 0 && Double.isFinite(seconds) ? Math.min(START_POWER, (START_ENERGY - startupCharge) / seconds) : 0;
        }
        private float nativeRate(double energy, float step) {
            if (!(step > 0) || !Float.isFinite(step)) return 0;
            float rate = (float)(energy / step);
            return Float.isFinite(rate) ? rate : 0;
        }
        private float nativeStarterRate() {
            if (!intervalOpen) return 0;
            float step = delta();
            float rate = nativeRate(canOperate() && !running && !cheating() ? plannedStart : 0, step);
            requestedStart = rate == 0 ? 0 : rate * step;
            return rate;
        }
        @Override protected Observation meterGridInterval(Observation standard) {
            double fraction = requestedStart > 0 ? standard.satisfaction() : 0;
            double requestedRate = intervalSeconds > 0 ? requestedStart / intervalSeconds : 0;
            SupplyState status = standard.state();
            if (status != SupplyState.DISABLED && status != SupplyState.UNAVAILABLE)
                status = requestedStart == 0 ? SupplyState.NO_DEMAND : fraction > 0 ? SupplyState.SUPPLIED : SupplyState.OUTAGE;
            double localSeconds = Float.isFinite(queriedStep) ? Math.max(0f, queriedStep) / 60d : 0;
            return new Observation(pos(), standard.frame(), status, requestedRate, requestedRate * fraction,
                requestedStart * fraction, localSeconds, standard.worldSeconds(), fraction);
        }
        @Override protected void settle(Observation receipt) {
            intervalOpen = false;
            // PowerGraph has finished before building updates. Repeated native readings
            // described the same offer. Only this once-per-frame callback debits the tanks.
            if (offeredNet > 0) {
                lightSpent += take(0, plannedLight);
                heavySpent += take(1, plannedHeavy);
                netGenerated += offeredNet;
            }
            netPerWorldSecond = intervalSeconds > 0 ? (float)(offeredNet / intervalSeconds) : 0;
            if ((ranDry && offeredNet > 0) || !canOperate() || !hasFuel()) { stop(); return; }
            if (running || cheating()) return;
            double received = receipt.receivedEnergy();
            if (!Double.isFinite(received) || received <= 0) return;
            double paid = Math.min(START_ENERGY - startupCharge, received);
            startupCharge += paid;
            startupSpent += paid;
            if (startupCharge >= START_ENERGY - 1e-12) {
                running = true;
                startupCharge = 0;
            }
        }

        /** Carry only the previous native float rounding residual; inventory itself stays in LiquidModule. */
        private double available(int index) {
            double stored = liquids.get(fuels.get(index));
            if (stored <= 0) return 0;
            double correction = index == 0 ? lightRounding : heavyRounding;
            return Math.max(0, Math.min(liquidCapacity, stored + correction));
        }
        private double take(int index, double requested) {
            if (requested <= 0) return 0;
            double available = available(index);
            double paid = Math.min(requested, available), left = available - paid;
            // Time.delta is a float; trim only rounding dust on an exactly sized double interval.
            if (left > 0 && left < Math.ulp(available) * 8) { paid = available; left = 0; }
            float rounded = (float)left;
            liquids.set(fuels.get(index), rounded);
            if (index == 0) lightRounding = left - rounded;
            else heavyRounding = left - rounded;
            return paid;
        }
        private void prepareFuel() {
            netPerWorldSecond = queriedStep = 0;
            observed = true;
            ranDry = false;
            intervalOpen = true;
            intervalSeconds = Time.delta / 60d;
            requestedStart = offeredNet = plannedStart = plannedLight = plannedHeavy = plannedNet = 0;
            if (!canOperate() || !hasFuel()) { stop(); return; }
            if (!(intervalSeconds > 0 && Double.isFinite(intervalSeconds))) return;
            if (!running) {
                plannedStart = demandPower() * intervalSeconds;
                return;
            }
            double light = available(0), heavy = available(1);
            plannedLight = Math.min(light, intervalSeconds * LIGHT_RATE);
            plannedHeavy = Math.min(heavy, Math.max(0, intervalSeconds - plannedLight / LIGHT_RATE) * HEAVY_RATE);
            ranDry = plannedLight == light && plannedHeavy == heavy;
            plannedNet = NET_POWER * Math.min(intervalSeconds, plannedLight / LIGHT_RATE + plannedHeavy / HEAVY_RATE);
        }
        @Override public float getPowerProduction() {
            boolean live = enabled && operatorEnabled && !invalid && Vars.state.isPlaying() && !Vars.state.isPaused();
            if (!intervalOpen) return live ? nativeRate(offeredNet, delta()) : 0;
            queriedStep = delta();
            float published = nativeRate(live && running ? plannedNet : 0, queriedStep);
            // The native graph multiplies two floats. Keep that rounded product within the funded offer.
            if (published > 0 && published * queriedStep > plannedNet) published = Math.nextDown(published);
            offeredNet = published == 0 ? 0 : published * queriedStep;
            return published;
        }
        public String stateText() {
            var context = E1Context.industrial();
            if (invalid || !validTanks() || (context.enabled() && !context.valid())) return E1WorldState.text("factory.state.invalid");
            if (!context.enabled()) return E1WorldState.text("factory.state.world");
            if (!E1WorldState.canUse(researchKey, team)) return E1WorldState.text("factory.state."+E1WorldState.unavailableState());
            if (!enabled || !operatorEnabled) return E1WorldState.text("factory.state.disabled");
            if (Vars.state.isPaused()) return E1WorldState.text("factory.state.paused");
            if (!hasFuel()) return E1WorldState.text("fuelgen.empty");
            if (running) return E1WorldState.text("fuelgen.running");
            return E1WorldState.text(cheating() ? "fuelgen.virtual" : "fuelgen.starting");
        }
        public String description() {
            String status = stateText();
            if (invalid || !validTanks()) return status;
            double auxiliaryGE = netGenerated * (AUX_POWER / NET_POWER);
            return status + "\n" + E1WorldState.text("fuelgen.rated") + "\n" +
                E1WorldState.text("fuelgen.fuels") + "\n" +
                E1WorldState.text("fuelgen.charge", Strings.autoFixed((float)startupCharge, 2)) + "\n" +
                (observed ? E1WorldState.text("fuelgen.actual", Strings.autoFixed(netPerWorldSecond, 2)) : E1WorldState.text("fuelgen.unobserved")) +
                "\n" + E1WorldState.text("fuelgen.fuel-ledger", formatTotal(lightSpent), formatTotal(heavySpent)) +
                "\n" + E1WorldState.text("fuelgen.energy-ledger", formatTotal(netGenerated + auxiliaryGE), formatTotal(auxiliaryGE), formatTotal(netGenerated)) +
                "\n" + portDescription();
        }
        private String formatTotal(double value) {
            if (value > 0 && value < 0.00001) return "<0.00001";
            return BigDecimal.valueOf(value).setScale(5, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        }
        @Override public void draw() { Draw.reset(); Draw.rect(region, x, y, size*8f, size*8f, rotation*90f); Draw.reset(); drawPorts(); }
        @Override public void display(Table table) {
            super.display(table);
            table.row(); table.label(this::description).width(350).wrap().left();
        }
        @Override public void buildConfiguration(Table table) {
            super.buildConfiguration(table);
            table.button(E1WorldState.text("fuelgen.start"), () -> configure(true)).disabled(b -> operatorEnabled).growX();
            table.row();
            table.button(E1WorldState.text("fuelgen.stop"), () -> configure(false)).disabled(b -> !operatorEnabled).growX();
            table.row();
        }

        @Override public byte version() { return opaque == null ? VERSION : opaqueVersion; }
        @Override public void write(Writes w) {
            super.write(w);
            if (opaque != null) { w.i(opaque.length); w.b(opaque); return; }
            // Size-framed so an unrecognised record can stay byte-identical without buying a new start.
            w.i(4 + 2 + 7 * Double.BYTES);
            w.i(portMapCode()); w.bool(operatorEnabled); w.bool(running);
            w.d(startupCharge); w.d(startupSpent); w.d(lightSpent); w.d(heavySpent); w.d(netGenerated);
            w.d(lightRounding); w.d(heavyRounding);
        }
        private boolean validLedger() {
            if (!(Double.isFinite(startupCharge) && startupCharge >= 0 && startupCharge < START_ENERGY
                && Double.isFinite(startupSpent) && startupSpent >= startupCharge
                && Double.isFinite(lightSpent) && lightSpent >= 0 && Double.isFinite(heavySpent) && heavySpent >= 0
                && Double.isFinite(netGenerated) && netGenerated >= 0)) return false;
            double expected = NET_POWER * (lightSpent / LIGHT_RATE + heavySpent / HEAVY_RATE);
            // PowerGraph integrates a float rate times a float delta for each native reading.
            return Double.isFinite(expected) && Math.abs(netGenerated - expected) <= Math.max(1e-7, expected * 2e-7)
                && (!running || (operatorEnabled && startupCharge == 0 && startupSpent >= START_ENERGY - 1e-10))
                && (operatorEnabled || startupCharge == 0)
                && Math.abs(lightRounding) <= Math.ulp(liquidCapacity) / 2 && Math.abs(heavyRounding) <= Math.ulp(liquidCapacity) / 2;
        }
        @Override public void read(Reads r, byte rev) {
            super.read(r, rev);
            offeredNet = requestedStart = netPerWorldSecond = queriedStep = 0;
            observed = false; intervalOpen = false; ranDry = false; invalid = true;
            int length = r.i();
            if (length < 0 || length > 4096) throw new IllegalArgumentException("fuel generator record size " + length);
            opaque = r.b(length); opaqueVersion = rev;
            if (rev != VERSION || length != 4 + 2 + 7 * Double.BYTES) return;
            try (var in = new DataInputStream(new ByteArrayInputStream(opaque))) {
                int map = in.readInt(), on = in.readUnsignedByte(), active = in.readUnsignedByte();
                if (on > 1 || active > 1) return;
                operatorEnabled = on == 1; running = active == 1;
                startupCharge = in.readDouble(); startupSpent = in.readDouble(); lightSpent = in.readDouble(); heavySpent = in.readDouble();
                netGenerated = in.readDouble(); lightRounding = in.readDouble(); heavyRounding = in.readDouble();
                if (!validLedger() || !restorePortMap(map)) return;
                invalid = false; opaque = null;
            } catch (IOException bad) { invalid = true; }
        }
        @Override public void writeSync(Writes w) {
            super.writeSync(w);
            w.bool(observed); w.f(netPerWorldSecond);
        }
        @Override public void readSync(Reads r, byte rev) {
            super.readSync(r, rev);
            observed = r.bool(); netPerWorldSecond = r.f();
            if (!(netPerWorldSecond >= 0 && netPerWorldSecond <= NET_POWER)) { invalid = true; observed = false; }
        }
    }
}
