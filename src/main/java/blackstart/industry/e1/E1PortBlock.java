package blackstart.industry.e1;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.geom.Geometry;
import arc.scene.ui.layout.Table;
import arc.util.Strings;
import blackstart.industry.IndustrialPowerPort;
import java.util.List;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.world.modules.LiquidModule;
import mindustry.world.blocks.liquid.Conduit;
import mindustry.world.blocks.liquid.LiquidJunction;
import mindustry.world.blocks.liquid.LiquidRouter;

/** A liquid's native module amount is its inventory. Ports only decide which edge may transfer it. */
public abstract class E1PortBlock extends IndustrialPowerPort {
    private static final float SLOT_CAPACITY = 240f;
    private static final int FIRST_OUT = 3;
    private static final int DRAIN_OUTLETS = 4;
    // Four 2-bit indices, from first outlet in the low bits to fourth in the high bits.
    // XOR with identity keeps zero the default. Bits 0/1 and command 4 retain their old meanings.
    private static final int IDENTITY_ORDER = 0xe4, OUTLET_SHIFT = 3;
    private final Aperture[][] layout = new Aperture[4][7];

    /** Offsets point to the neighboring tile, relative to Mindustry's anchor tile. */
    private record Aperture(int dx, int dy, int side, int edgeIndex) {}

    protected E1PortBlock(String name, double nominalPower, int size) {
        super(name, nominalPower);
        if (size < 3) throw new IllegalArgumentException("Distinct industrial edge apertures require size >= 3");
        this.size = size;
        rotate = true;
        rotateDraw = true;
        configurable = true;
        hasLiquids = true;
        outputsLiquid = true;
        liquidCapacity = SLOT_CAPACITY;
        // Native unloaders pull without identifying their contact tile. Plants actively export on belts.
        unloadable = false;
        sync = true;
        int m = (size - 1) / 2;
        int last = size - 1;
        define(0, -1, m, 2);
        define(1, -1, 0, 2);
        define(2, -1, last, 2);
        define(3, size, m, 0);
        define(4, m, size, 1);
        define(5, m, -1, 3);
        define(6, size, 0, 0);
        config(Integer.class, (PortBuildBase b, Integer target) -> b.selectPorts(target));
    }

    private void define(int slot, int x, int y, int side) {
        int m = (size - 1) / 2;
        for (int r = 0; r < 4; r++) {
            layout[r][slot] = new Aperture(x - m, y - m, side, (side & 1) == 0 ? y : x);
            int oldX = x;
            x = size - 1 - y;
            y = oldX;
            side = (side + 1) & 3;
        }
    }

    public abstract class PortBuildBase extends IndustrialPowerPort.PortBuild {
        private int portMap;
        protected abstract List<Liquid> inputMedia();
        protected abstract List<Liquid> outputMedia();
        protected abstract boolean portIdle();
        protected abstract boolean transferAllowed();
        protected abstract boolean acceptsInputItem(Item item);

        protected LiquidModule outletTank(Liquid liquid) { return liquids; }
        protected boolean meterOutletTransfers() { return false; }

        protected final int portMapCode() { return portMap; }
        private int permittedBits() {
            int outputBits = switch (outputMedia().size()) {
                case 2 -> 2;
                case 3 -> 0x3f << OUTLET_SHIFT;
                case 4 -> 0xff << OUTLET_SHIFT;
                default -> 0;
            };
            return (inputMedia().size() == 2 ? 1 : 0) | outputBits;
        }
        private int outletIndex(int code, int slot) {
            return (((code >>> OUTLET_SHIFT) ^ IDENTITY_ORDER) >>> (2 * slot)) & 3;
        }
        private boolean validMap(int code) {
            if ((code & ~permittedBits()) != 0) return false;
            if (outputMedia().size() < 3) return true;
            int seen = 0;
            for (int i = 0; i < outputMedia().size(); i++) seen |= 1 << outletIndex(code, i);
            return seen == (1 << outputMedia().size()) - 1;
        }
        protected final boolean restorePortMap(int code) {
            if (!validMap(code)) return false;
            portMap = code;
            return true;
        }
        private boolean emptyPair(List<Liquid> media, boolean output) {
            if (media.size() != 2) return false;
            for (Liquid liquid : media)
                if ((output ? outletTank(liquid) : liquids).get(liquid) != 0f) return false;
            return true;
        }
        private boolean canSelect(int target) {
            int difference = target ^ portMap;
            if (difference == 0 || !validMap(target) || !portIdle()) return false;
            if ((difference & 1) != 0 && !emptyPair(inputMedia(), false)) return false;
            List<Liquid> outputs = outputMedia();
            if (outputs.size() < 3) return (difference & 2) == 0 || emptyPair(outputs, true);
            for (int i = 0; i < outputMedia().size(); i++) {
                int before = outletIndex(portMap, i);
                if (before != outletIndex(target, i) && outletTank(outputs.get(before)).get(outputs.get(before)) != 0f) return false;
            }
            return true;
        }
        private int exchangeMedia(int first, int second) {
            int target = portMap;
            for (int i = 0; i < outputMedia().size(); i++) {
                int current = outletIndex(portMap, i);
                if (current == first || current == second) target ^= (first ^ second) << (OUTLET_SHIFT + 2 * i);
            }
            return target;
        }
        private void selectPorts(int target) {
            if ((Vars.net != null && Vars.net.client()) || !transferAllowed()) return;
            if (target == DRAIN_OUTLETS && canDrain()) flushPorts(true);
            else if (canSelect(target)) portMap = target;
        }
        @Override public void configured(Unit actor, Object value) {
            if (actor == null || actor.team == team) super.configured(actor, value);
        }
        @Override public Object config() { return portMap; }

        private Aperture port(boolean output, int index) {
            return layout[rotation & 3][(output ? FIRST_OUT : 0) + index];
        }
        private Liquid medium(boolean output, List<Liquid> media, int index) {
            if (output && media.size() >= 3) return media.get(outletIndex(portMap, index));
            boolean swapped = (portMap & (output ? 2 : 1)) != 0;
            return media.get(swapped && index < 2 ? 1 - index : index);
        }
        private Building contact(Aperture p) {
            return Vars.world.build(tile.x + p.dx, tile.y + p.dy);
        }
        private boolean touches(Aperture p, Building other, boolean throughJunction) {
            Building b = contact(p);
            if (throughJunction) {
                int x = tile.x + p.dx, y = tile.y + p.dy;
                // A native junction forwards the original source to handleLiquid. Verify its entire straight path.
                while (b != other && b != null && b.team == team && b.enabled && b.block instanceof LiquidJunction) {
                    x += Geometry.d4x(p.side);
                    y += Geometry.d4y(p.side);
                    b = Vars.world.build(x, y);
                }
            }
            return b == other;
        }
        private boolean alignedWith(Aperture here, PortBuildBase other, Liquid liquid, boolean output) {
            List<Liquid> theirs = output ? other.inputMedia() : other.outputMedia();
            for (int i = 0; i < theirs.size(); i++) {
                if (other.medium(!output, theirs, i) != liquid) continue;
                Aperture there = other.port(!output, i);
                if (there.side != ((here.side + 2) & 3)) continue;
                boolean sameLine = (here.side & 1) == 0
                    ? tile.y + here.dy == other.tile.y + there.dy
                    : tile.x + here.dx == other.tile.x + there.dx;
                if (sameLine && other.touches(there, this, true)) return true;
            }
            return false;
        }
        private boolean uniquePort(Building other, Liquid liquid, boolean output) {
            if (other == null || other == this || other.team != team || tile == null || !transferAllowed()) return false;
            List<Liquid> media = output ? outputMedia() : inputMedia();
            int matches = 0;
            for (int i = 0; i < media.size(); i++) {
                if (medium(output, media, i) != liquid) continue;
                Aperture aperture = port(output, i);
                if (touches(aperture, other, true)
                    && (!(other instanceof PortBuildBase plant) || alignedWith(aperture, plant, liquid, output))) matches++;
            }
            return matches == 1;
        }
        @Override public boolean acceptLiquid(Building from, Liquid liquid) {
            if (!uniquePort(from, liquid, false)) return false;
            float amount = liquids.get(liquid);
            return amount >= 0 && amount < SLOT_CAPACITY;
        }
        @Override public void handleLiquid(Building from, Liquid liquid, float amount) {
            if (Float.isFinite(amount) && amount > 0 && acceptLiquid(from, liquid))
                liquids.add(liquid, Math.min(amount, SLOT_CAPACITY - liquids.get(liquid)));
        }
        @Override public boolean canDumpLiquid(Building other, Liquid liquid) {
            return uniquePort(other, liquid, true);
        }
        protected final void flushPorts() {
            flushPorts(!enabled && canDrain());
        }
        private boolean canDrain() {
            List<Liquid> media = outputMedia();
            if (media.size() < 2 || !portIdle()) return false;
            for (Liquid liquid : media) if (outletTank(liquid).get(liquid) > 0) return true;
            return false;
        }
        private void flushPorts(boolean drain) {
            if (!transferAllowed()) return;
            List<Liquid> media = outputMedia();
            for (int i = 0; i < media.size(); i++) {
                Liquid liquid = medium(true, media, i);
                float amount = outletTank(liquid).get(liquid);
                if (!(amount > 0 && amount <= SLOT_CAPACITY)) continue;
                Building contact = contact(port(true, i));
                if (contact == null || contact.team != team) continue;
                Building to = contact.getLiquidDestination(this, liquid);
                if (to == null || to.team != team || to.liquids == null || !canDumpLiquid(to, liquid)) continue;
                boolean nativePipeOrTank = to.block.minfo.mod == null && (to.block instanceof Conduit || to.block instanceof LiquidRouter);
                if (media.size() >= 3 && nativePipeOrTank && !unambiguousReceiver(to, liquid, media)) continue;
                if (drain) {
                    if (contact == to && nativePipeOrTank)
                        drainExact(to, liquid, amount);
                    continue;
                }
                // Two aligned industrial terminals hand over their metered output directly.
                // Half-pressure steps would leave an unusable trace in the shared treatment inlet.
                if (meterOutletTransfers() && contact == to && to instanceof PortBuildBase) {
                    sendFromOutlet(to, amount, liquid);
                    continue;
                }
                // Same pressure equalization as native dumpLiquid, applied once to this one physical aperture.
                float fraction = to.liquids.get(liquid) / to.block.liquidCapacity;
                float ourFraction = amount / SLOT_CAPACITY;
                if (fraction >= 0 && fraction < ourFraction)
                    sendFromOutlet(to, (ourFraction - fraction) * SLOT_CAPACITY / 2f, liquid);
            }
        }
        private void sendFromOutlet(Building to, float requested, Liquid liquid) {
            LiquidModule tank = outletTank(liquid);
            if (!meterOutletTransfers()) {
                transferLiquid(to, requested, liquid);
                return;
            }
            if (!to.acceptLiquid(this, liquid)) return;
            float source = tank.get(liquid), before = to.liquids.get(liquid);
            float limit = Math.min(requested, Math.min(to.block.liquidCapacity - before, source));
            if (!(limit > 0f)) return;
            // Choose a transfer representable as exactly the same debit and credit in the
            // native float tanks. Rounding native additions separately can strand a paid batch.
            double step = Math.max(Math.ulp(source), Math.ulp(before + limit));
            float amount = (float)(Math.floor(limit / step) * step);
            float left = source - amount, after = before + amount;
            if (amount > 0f && (double)source - left == amount && (double)after - before == amount) {
                to.handleLiquid(this, liquid, amount);
                tank.set(liquid, left);
            }
        }
        private boolean onlyMedium(Building to, Liquid liquid) {
            for (Liquid other : Vars.content.liquids()) {
                if (other != liquid && to.liquids.get(other) != 0) return false;
            }
            return true;
        }
        private boolean unambiguousReceiver(Building to, Liquid liquid, List<Liquid> media) {
            if (!onlyMedium(to, liquid)) return false;
            if (to.block.size == 1 || to.liquids.get(liquid) > 0f) return true;
            // Two stocked apertures can touch one empty native tank. It has no requested liquid yet.
            for (int i = 0; i < media.size(); i++) {
                Liquid other = medium(true, media, i);
                if (other != liquid && outletTank(other).get(other) > 0 && touches(port(true, i), to, true)) return false;
            }
            return true;
        }
        private void drainExact(Building to, Liquid liquid, float amount) {
            if (!to.acceptLiquid(this, liquid)) return;
            // Native conduits can admit another liquid on top of a trace. Keep a maintenance drain single-medium.
            if (!onlyMedium(to, liquid)) return;
            float before = to.liquids.get(liquid);
            if (!(before >= 0 && before < to.block.liquidCapacity)) return;
            float transfer = Math.min(amount, to.block.liquidCapacity - before);
            float left = amount - transfer, after = before + transfer;
            // Both differences must represent exactly the same quantity, even for subnormal source tails.
            if (!(transfer > 0) || after > to.block.liquidCapacity
                || (double)after - before != transfer || (double)amount - left != transfer) return;
            to.handleLiquid(this, liquid, transfer);
            if (to.liquids.get(liquid) == after) outletTank(liquid).set(liquid, left);
        }

        /** A building cannot identify which of several covered edge tiles carried a solid. */
        protected final boolean itemPort(Building other) {
            if (other == this) return true; // Native acceptStack queries acceptItem(this, item) for carried items.
            if (other == null || other.team != team || !proximity.contains(other, true)) return false;
            for (int i = 0; i < inputMedia().size(); i++) if (contact(port(false, i)) == other) return false;
            for (int i = 0; i < outputMedia().size(); i++) if (contact(port(true, i)) == other) return false;
            return true;
        }
        @Override public boolean canDump(Building to, Item item) {
            return to != this && transferAllowed() && itemPort(to) && super.canDump(to, item);
        }
        @Override public void handleItem(Building from, Item item) {
            if (acceptItem(from, item)) super.handleItem(from, item);
        }
        @Override public int acceptStack(Item item, int amount, Teamc from) {
            // tryDropItems queries this on the remote client before sending a request. The host checks it again.
            if (amount <= 0 || (from != null && from.team() != team) || (from instanceof Building b && !itemPort(b))
                || !acceptsInputItem(item)) return 0;
            return Math.min(amount, getMaximumAccepted(item) - items.get(item));
        }
        @Override public void handleStack(Item item, int amount, Teamc from) {
            // Engine TransferItemToCallPacket replays a host-approved unit delivery on client inventory.
            int accepted = acceptStack(item, amount, from);
            if (accepted > 0) super.handleStack(item, accepted, from);
        }

        protected final String portAmount(Liquid liquid) {
            return formatPortAmount(liquids.get(liquid));
        }
        private String formatPortAmount(float amount) {
            if (!(amount >= 0 && amount <= SLOT_CAPACITY)) return E1WorldState.text("port.invalid-amount");
            if (amount > 0 && amount < 0.01f || amount > SLOT_CAPACITY - 0.01f && amount < SLOT_CAPACITY)
                return Float.toString(amount);
            return Strings.autoFixed(amount, 2);
        }
        private String describe(boolean output, List<Liquid> media, int i) {
            Aperture p = port(output, i);
            Liquid liquid = medium(output, media, i);
            return E1WorldState.text(output ? "port.output" : "port.input", E1WorldState.text("port.side." + p.side), p.edgeIndex, liquid.localizedName, output ? formatPortAmount(outletTank(liquid).get(liquid)) : portAmount(liquid));
        }
        public final String portDescription() {
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < inputMedia().size(); i++) text.append(describe(false, inputMedia(), i)).append('\n');
            for (int i = 0; i < outputMedia().size(); i++) text.append(describe(true, outputMedia(), i)).append('\n');
            return text.append(E1WorldState.text("port.legend")).toString();
        }
        @Override public void buildConfiguration(Table table) {
            super.buildConfiguration(table);
            if (outputMedia().size()>=3) {
                var opener=table.button(E1WorldState.text(outputMedia().size()==3?"port.configure-three":"port.configure-four"),this::openPortDialog).get();
                opener.name="e1-refinery-port-open";
                return;
            }
            addPortControls(table,324f);
        }

        /** Four output rows and six exchanges exceed the space below a building, especially in English. */
        private void openPortDialog() {
            var dialog=new mindustry.ui.dialogs.BaseDialog(E1WorldState.text(outputMedia().size()==3?"port.configure-three":"port.configure-four"));
            dialog.name="e1-refinery-port-dialog";
            dialog.addCloseButton();
            float width=Math.max(160f,Math.min(630f,arc.Core.scene.getWidth()-64f));
            dialog.cont.pane(body->addPortControls(body,width)).grow().scrollX(false);
            var owner=team;
            dialog.update(()->{
                if (dialog.isShown() && (Vars.state.isMenu() || !isValid() || team!=owner
                    || Vars.player==null || Vars.player.team()!=owner)) dialog.hide();
            });
            dialog.show();
        }

        private void addPortControls(Table table,float width) {
            table.label(this::portDescription).width(width).wrap().left();
            table.row();
            if (inputMedia().size() == 2) swapButton(table, 1, "port.swap-input");
            if (outputMedia().size() == 2) swapButton(table, 2, "port.swap-output");
            if (outputMedia().size() >= 3) {
                Table pairs = table.table().growX().get();
                int count = 0;
                int columns = width >= 520f ? 2 : 1;
                for (int a = 0; a < outputMedia().size(); a++) for (int b = a + 1; b < outputMedia().size(); b++) {
                    int first = a, second = b;
                    String label = E1WorldState.text("port.exchange-media", outputMedia().get(a).localizedName, outputMedia().get(b).localizedName);
                    pairs.button(label, () -> configure(exchangeMedia(first, second)))
                        .disabled(button -> !canSelect(exchangeMedia(first, second))).growX();
                    if (++count % columns == 0) pairs.row();
                }
                table.row();
            }
            if (outputMedia().size() >= 2) {
                table.button(E1WorldState.text("port.drain"), () -> configure(DRAIN_OUTLETS)).disabled(button -> !canDrain()).growX();
                table.row();
                table.add(E1WorldState.text("port.drain-media-rule")).width(width).wrap().left();
                table.row();
            }
            if (permittedBits() != 0) {
                table.add(E1WorldState.text("port.swap-rule")).width(width).wrap().left();
                table.row();
            }
        }
        private void swapButton(Table table, int bit, String label) {
            table.button(E1WorldState.text(label), () -> configure(portMap ^ bit))
                .disabled(button -> !canSelect(portMap ^ bit)).growX();
            table.row();
        }
        protected final void drawPorts() {
            drawPorts(false, inputMedia());
            drawPorts(true, outputMedia());
            Draw.reset();
        }
        private void drawPorts(boolean output, List<Liquid> media) {
            for (int i = 0; i < media.size(); i++) {
                Aperture p = port(output, i);
                int dx = Geometry.d4x(p.side), dy = Geometry.d4y(p.side);
                float x = (tile.x + p.dx) * Vars.tilesize - dx * 6f;
                float y = (tile.y + p.dy) * Vars.tilesize - dy * 6f;
                float angle = p.side * 90f;
                Draw.color(0x282e2cff);
                Fill.rect(x, y, 4.1f, 2.4f, angle);
                Fill.rect(x, y, 3.3f, 3.1f, angle);
                Draw.color(0x778071ff);
                Fill.rect(x, y, 3.7f, 2.1f, angle);
                Fill.rect(x, y, 3.0f, 2.7f, angle);

                // The steel rim separates even a dark medium from the valve housing.
                float bandX = x - dx * 1.24f, bandY = y - dy * 1.24f;
                Draw.color(0xabb19aff);
                Fill.rect(bandX, bandY, 1.25f, 2.52f, angle);
                Draw.color(medium(output, media, i).color);
                Fill.rect(bandX, bandY, 0.95f, 2.08f, angle);

                float faceX = x + dx * 0.48f, faceY = y + dy * 0.48f;
                Draw.color(0x343d39ff);
                Fill.rect(faceX, faceY, 2.22f, 2.1f, angle);
                int direction = output ? 1 : -1;
                Draw.color(0xe1e2cfff);
                Drawf.tri(faceX - dx * direction * 0.90f, faceY - dy * direction * 0.90f,
                    1.72f, 1.8f, angle + (output ? 0 : 180f));
            }
        }
    }
}
