package blackstart.industry.e1;

import arc.Core;
import arc.scene.ui.layout.Table;
import arc.util.io.Reads;
import arc.util.io.Writes;
import java.io.*;
import java.util.Locale;
import java.util.List;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Unit;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.meta.BuildVisibility;
import static blackstart.industry.e1.E1Thermal.*;

/** A closed, metered parcel cycle. Only the adjoining native battery's actual stored charge is spendable. */
public final class E1ThermalStore extends Block {
    private static final int REV = 2, BYTES = 4 + 2 + 11 * Double.BYTES;
    // Explicit revision-2 indices, shared by native full-world and periodic building snapshots.
    private static final List<String> SNAPSHOT_STATES = List.of("protected","profile","disabled","fill","empty",
        "full","terminal","battery-full","battery-empty","release","charge","await-sync");
    private static final double CHARGE_GE_S = 1200, RETURN_GE_S = 60;
    public E1ThermalStore(String name) {
        super(name);
        size = 2;
        update = solid = destructible = sync = configurable = hasLiquids = alwaysUnlocked = true;
        canOverdrive = outputsLiquid = canPickup = allowedInPayloads = false;
        noUpdateDisabled = false;
        liquidCapacity = 1;
        buildType = StoreBuild::new;
        config(Boolean.class, (StoreBuild b, Boolean release) -> b.release = release);
        requirements(Category.power, new BuildVisibility(E1Profiles::thermalModel), ItemStack.with(Items.copper,45,Items.lead,35));
    }
    @Override public boolean canPlaceOn(Tile tile, Team team, int rotation) {
        return E1Profiles.thermalModel() && super.canPlaceOn(tile,team,rotation);
    }
    @Override public void load() {
        super.load();
        if (!region.found()) region = Core.atlas.find("steam-generator");
    }
    @Override public void loadIcon() {
        super.loadIcon();
        if (!fullIcon.found()) fullIcon = Core.atlas.find("steam-generator-full", "steam-generator");
        if (!uiIcon.found()) uiIcon = fullIcon;
    }
    private static boolean client() { return Vars.net != null && Vars.net.client(); }
    private static String text(String key, Object... args) { return Core.bundle.format("e1.thermal." + key,args); }
    private static String fmt(double n) { return String.format(Locale.ROOT,"%.5f",n); }

    public class StoreBuild extends Building {
        public boolean release, filled, invalid;
        public double coldKg, vaporKg, expandedKg, paidGE, returnedGE, chargeLoss, returnLoss;
        private double lowP = LOW.pKPaAbs(), lowT = LOW.tC(), highP = HIGH.pKPaAbs(), highT = HIGH.tC();
        private long lastUpdate = -1;
        private byte[] opaque;
        private byte opaqueRev;
        private String hostState;
        public double returnKg() { return filled ? Math.max(0,1 - coldKg - vaporKg) : 0; }
        public double pumpKJ() { return (expandedKg + vaporKg) * PUMP; }
        public double heatKJ() { return (expandedKg + vaporKg) * BOILER + (filled ? 1 - coldKg : 0) * PRIME; }
        public double shaftKJ() { return expandedKg * SHAFT; }
        public double condenserKJ() { return expandedKg * CONDENSER; }
        public double generatorLossKJ() { return expandedKg * (SHAFT - ELECTRIC); }
        public double storedKJ() { return returnKg() * PRIME + vaporKg * HOT_FROM_COLD; }
        private boolean domain() {
            return lowP == LOW.pKPaAbs() && lowT == LOW.tC() && highP == HIGH.pKPaAbs() && highT == HIGH.tC();
        }
        @Override public boolean acceptLiquid(Building source, Liquid l) {
            return !invalid && !filled && enabled && E1Profiles.thermalModel()
                && E1ThermalFuel.classify(l) == E1ThermalFuel.NativeAdmission.METERED_WATER
                && source != null && source.team == team && proximity.contains(source) && liquids.get(l) < 1;
        }
        @Override public void handleLiquid(Building source, Liquid l, float amount) {
            if (!client() && Float.isFinite(amount) && amount > 0 && acceptLiquid(source,l))
                super.handleLiquid(source,l,Math.min(amount,1 - liquids.get(l)));
        }
        @Override public void configured(Unit unit,Object setting) {
            if (!client() && !invalid && (unit == null || unit.team == team) && E1Profiles.thermalModel()
                    && setting instanceof Boolean) super.configured(unit,setting);
        }
        @Override public Object config() { return release; }
        private Building terminal() {
            Building result = null;
            for (Building b : proximity) {
                if (b.team != team || !b.enabled || b.dead || Vars.world.build(b.pos()) != b
                    || b.block != Blocks.battery && b.block != Blocks.batteryLarge || b.power == null
                    || !(b.power.status >= 0 && b.power.status <= 1)) continue;
                if (result == null || b.pos() < result.pos()) result = b;
            }
            return result;
        }
        private double stored(Building b) { return (double)b.power.status * b.block.consPower.capacity; }
        private double available(Building b) { return release ? b.block.consPower.capacity - stored(b) : stored(b); }
        private void charge(Building b,double seconds) {
            double required = coldKg * HOT_FROM_COLD + returnKg() * HOT_FROM_RETURN;
            double before = stored(b), requested = Math.min(required,Math.min(before,CHARGE_GE_S * seconds));
            if (!(requested > 0)) return;
            // Round the debit up to the next representable native state. Any overpayment is metered as heat.
            double cap = b.block.consPower.capacity, target = (before - requested) / cap;
            float next = (float)target;
            if (next > target) next = Math.nextDown(next);
            b.power.status = next;
            double paid = before - stored(b), usable = Math.min(paid,requested);
            double fromCold = Math.min(coldKg,usable / HOT_FROM_COLD);
            double fromReturn = Math.min(returnKg(),Math.max(0,usable - fromCold * HOT_FROM_COLD) / HOT_FROM_RETURN);
            coldKg -= fromCold;
            vaporKg = Math.min(1 - coldKg,vaporKg + fromCold + fromReturn);
            paidGE += paid;
            chargeLoss += Math.max(0,paid - fromCold * HOT_FROM_COLD - fromReturn * HOT_FROM_RETURN);
        }
        private void discharge(Building b,double seconds) {
            double cap = b.block.consPower.capacity, before = stored(b);
            double mass = Math.min(vaporKg,Math.min(cap - before, RETURN_GE_S * seconds) / ELECTRIC);
            if (!(mass > 0)) return;
            double credit = mass * ELECTRIC, target = Math.min(1,(before + credit) / cap);
            float next = (float)target;
            if (next > target) next = Math.nextDown(next);
            b.power.status = next;
            double delivered = stored(b) - before;
            vaporKg -= mass;
            expandedKg += mass;
            returnedGE += delivered;
            returnLoss += Math.max(0,credit - delivered);
        }
        @Override public void updateTile() {
            if (client() || Vars.state.isPaused() || lastUpdate == Vars.state.updateId) return;
            lastUpdate = Vars.state.updateId;
            if (!domain()) invalid = true;
            if (invalid || !enabled || !E1Profiles.thermalModel()) return;
            if (!filled && liquids.get(Liquids.water) >= 1) {
                liquids.remove(Liquids.water,1); filled = true; coldKg = 1;
            }
            double seconds = delta() / 60d;
            if (!filled || !Double.isFinite(seconds) || seconds <= 0) return;
            Building b = terminal();
            if (b == null) return;
            if (release) discharge(b,seconds);
            else charge(b,seconds);
        }
        private boolean validLedger() {
            for (double value : new double[]{coldKg,vaporKg,expandedKg,paidGE,returnedGE,chargeLoss,returnLoss})
                if (!Double.isFinite(value) || value < 0) return false;
            if (!domain() || coldKg + vaporKg > 1 + 1e-12 || !filled && (coldKg != 0 || vaporKg != 0 || expandedKg != 0
                || paidGE != 0 || returnedGE != 0 || chargeLoss != 0 || returnLoss != 0)) return false;
            double inputExpected = heatKJ() + pumpKJ() + chargeLoss;
            double outputExpected = expandedKg * ELECTRIC;
            return Double.isFinite(inputExpected) && Double.isFinite(outputExpected)
                && Math.abs(paidGE-inputExpected) <= 1e-7 + 1e-10 * inputExpected
                && Math.abs(returnedGE+returnLoss-outputExpected) <= 1e-7 + 1e-10 * outputExpected;
        }
        public String stateCode() {
            if (invalid) return "protected";
            // Native batteries do not publish periodic snapshots. Only the host can observe this terminal.
            if (client()) return hostState == null ? "await-sync" : hostState;
            if (!E1Profiles.thermalModel()) return "profile";
            if (!enabled) return "disabled";
            if (!filled) return "fill";
            if (release && vaporKg <= 1e-12) return "empty";
            if (!release && coldKg + returnKg() <= 1e-12) return "full";
            Building b = terminal();
            if (b == null) return "terminal";
            if (available(b) <= 0) return release ? "battery-full" : "battery-empty";
            return release ? "release" : "charge";
        }
        public String description() {
            String state = stateCode();
            if (state.equals("await-sync")) return Core.bundle.get("waiting") + "[] · " + Core.bundle.get("instruction.sync");
            if (state.equals("protected")) return text(state);
            return text(state) + "\n" + text("mass",fmt(coldKg),fmt(returnKg()),fmt(vaporKg))
                + "\n" + text("energy",fmt(paidGE),fmt(returnedGE),fmt(storedKJ()))
                + "\n" + text("heat",fmt(pumpKJ()),fmt(heatKJ()),fmt(shaftKJ()))
                + "\n" + text("reject",fmt(condenserKJ()),fmt(generatorLossKJ()),fmt(chargeLoss+returnLoss));
        }
        @Override public void display(Table table) {
            super.display(table);
            table.row();table.label(this::description).width(340).wrap().left();
        }
        @Override public void buildConfiguration(Table table) {
            table.button(text("charge"),() -> configure(false)).disabled(x -> !release).growX();
            table.button(text("release"),() -> configure(true)).disabled(x -> release).growX();
        }
        @Override public byte version() { return invalid && opaque != null ? opaqueRev : REV; }
        @Override public void write(Writes w) {
            super.write(w);
            if (invalid && opaque != null) { w.i(opaque.length); w.b(opaque); return; }
            w.i(BYTES+1);w.i(REV);w.bool(release);w.bool(filled);
            for(double v : new double[]{lowP,lowT,highP,highT,coldKg,vaporKg,expandedKg,paidGE,returnedGE,chargeLoss,returnLoss}) w.d(v);
            w.b(SNAPSHOT_STATES.indexOf(stateCode()));
        }
        @Override public void read(Reads r,byte rev) {
            super.read(r,rev);int length=r.i();
            if(length<0 || length>4096) throw new IllegalArgumentException("thermal frame length " + length);
            invalid=true;opaque=r.b(length);opaqueRev=rev;
            hostState=null;
            boolean legacy=rev==1 && length==BYTES;
            if(!legacy && (rev!=REV || length!=BYTES+1)) return;
            try(var in=new DataInputStream(new ByteArrayInputStream(opaque))) {
                if(in.readInt()!=rev) return;
                int a=in.readUnsignedByte(),b=in.readUnsignedByte();if(a>1 || b>1) return;
                release=a==1;filled=b==1;
                lowP=in.readDouble();lowT=in.readDouble();highP=in.readDouble();highT=in.readDouble();
                coldKg=in.readDouble();vaporKg=in.readDouble();expandedKg=in.readDouble();
                paidGE=in.readDouble();returnedGE=in.readDouble();chargeLoss=in.readDouble();returnLoss=in.readDouble();
                if (!legacy) {
                    int code=in.readUnsignedByte();
                    if (code>=SNAPSHOT_STATES.size()) return;
                    hostState=SNAPSHOT_STATES.get(code);
                }
                if(validLedger()) { invalid=false;opaque=null; }
            } catch(IOException e) { invalid=true; }
        }
    }
}
