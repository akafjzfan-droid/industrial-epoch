package blackstart.industry.e1;

import arc.Events;
import arc.Core;
import arc.func.Prov;
import arc.scene.ui.layout.Table;
import arc.struct.ObjectMap;
import blackstart.industry.IndustrialContent;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.EventType;
import mindustry.gen.Call;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.OverlayFloor;
import mindustry.world.blocks.production.Drill;

/** Finite overlays contain literal authored inventory in native MSAV tile data. */
public final class E1Deposits {
    private E1Deposits() {}
    private static final String STOCK_PACKET = "blackstart-e1-seam-stock-v1";
    private static final ObjectMap<Block, Prov<Building>> adapted = new ObjectMap<>();
    private static mindustry.core.NetClient registeredClient;

    private static final class Seam extends OverlayFloor {
        final Item mineral;
        Seam(String name, Item mineral) {
            super("e1-deposit-" + name);
            this.mineral = mineral;
            variants = 0;
            saveData = true;
            // The unmetered unit and generic drill APIs see only the existing substrate.
            itemDrop = null;
        }
    }

    private static final java.util.Set<Item> qualified = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    static Block qualifiedSeam(String name, Item item){
        qualified.add(item);
        return new Seam(name,item);
    }
    static void loadCryolite() { new Seam("cryolite", E1Aluminium.cryolite); }

    static void loadSalt() { new Seam("salt", E1Alkali.salt); }

    public static void load() {
        new Seam("limestone", E1Materials.limestone);
        new Seam("gypsum", E1Materials.gypsum);
        new Seam("soda-ash", E1Materials.sodaAsh);
        new Seam("bauxite", E1Materials.bauxite);
        Events.on(EventType.ContentInitEvent.class, event -> {
            adaptVanilla((Drill)Blocks.mechanicalDrill);
            adaptVanilla((Drill)Blocks.pneumaticDrill);
        });
        Events.on(EventType.ClientLoadEvent.class, event -> {
            installNetwork();
            if (!Vars.headless) Core.app.post(E1DepositPreview::attach);
        });
        installNetwork();
        Events.on(EventType.TileOverlayChangeEvent.class, change -> {
            if ((change.previous instanceof Seam || change.overlay instanceof Seam)
                && change.tile.build instanceof DepositDrillBuild drill) drill.sourceChanged = true;
        });
    }

    public static void installNetwork() {
        if (Vars.netClient == null || registeredClient == Vars.netClient) return;
        registeredClient = Vars.netClient;
        registeredClient.addPacketHandler(STOCK_PACKET, E1Deposits::receiveStock);
    }

    private static void adaptVanilla(Drill drill) {
        // On the pinned engine both providers are constructed by Block.initBuilding.
        // A custom provider retains ownership, including one that returns a vanilla instance.
        var provider = drill.buildType;
        if (provider != null && provider.getClass().getNestHost() == Block.class
            && provider.get().getClass() == Drill.DrillBuild.class) {
            drill.buildType = () -> new DepositDrillBuild(drill);
            adapted.put(drill, drill.buildType);
        }
    }

    private static boolean active() {
        var context = E1Context.industrial();
        return context.enabled() && context.valid();
    }

    private static boolean finite(Item item) {
        return item != null && (item == E1Materials.limestone || item == E1Materials.gypsum
            || item == E1Materials.sodaAsh || item == E1Materials.bauxite || item == E1Alkali.salt || item == E1Aluminium.cryolite || qualified.contains(item));
    }

    private static boolean allowedOre(Item mineral) {
        return active() && (!qualified.contains(mineral) || E1Profiles.materialModel());
    }
    private static int stock(Tile tile) {
        return tile.overlayData >= 1 && tile.overlayData <= 125 ? tile.overlayData : 0;
    }

    private static final String CUSTOM_SYNC_KEY = "blackstart-custom-seam-world";
    // A custom world needs a stable packet identity only when a host sends a partial seam update.
    private static String stockWorld(boolean sending) {
        var world=E1Context.current();
        if(world.enabled())return world.valid()?world.worldId():null;
        if(!E1Context.outsideCampaign())return null;
        var rules=Vars.state.rules;
        String id=rules.tags.get(CUSTOM_SYNC_KEY);
        if(id==null && sending && Vars.net!=null && Vars.net.server()){
            id=java.util.UUID.randomUUID().toString();
            rules.tags.put(CUSTOM_SYNC_KEY,id);
            Call.setRules(rules);
        }
        return id;
    }
    private static void receiveStock(String message) {
        if (Vars.net == null || !Vars.net.client() || message == null || message.length() > 90) return;
        String[] parts = message.split("\\|", -1);
        if (parts.length != 4 || !parts[0].equals(stockWorld(false))) return;
        try {
            Tile tile = Vars.world.tile(Integer.parseInt(parts[1]));
            int id = Integer.parseInt(parts[2]), remaining = Integer.parseInt(parts[3]);
            if (tile != null && tile.overlay() instanceof Seam seam && seam.mineral.id == id
                && remaining > 0 && remaining < stock(tile)) tile.overlayData = (byte)remaining;
        } catch (NumberFormatException ignored) {
            // Invalid or outdated network input cannot create a new deposit.
        }
    }

    public static Item ore(Tile tile) {
        if (tile == null) return null;
        if (tile.overlay() instanceof Seam seam) return allowedOre(seam.mineral) && stock(tile) > 0 ? seam.mineral : null;
        return tile.drop();
    }

    public static int available(Tile center, Block device, Item item) {
        if (item == null) return 0;
        if (!finite(item)) return Integer.MAX_VALUE;
        if (center == null || !allowedOre(item)) return 0;
        int total = 0, low = -(device.size - 1) / 2;
        for (int dx = low; dx < low + device.size; dx++) {
            for (int dy = low; dy < low + device.size; dy++) {
                Tile t = Vars.world.tile(center.x + dx, center.y + dy);
                if (t != null && t.overlay() instanceof Seam seam && seam.mineral == item) total += stock(t);
            }
        }
        return total;
    }

    /** Called on the authoritative simulation at the moment of output, on its single update thread. */
    public static int take(Tile center, Block device, Item item, int requested) {
        if (requested <= 0 || item == null) return 0;
        if (!finite(item)) return requested;
        if (center == null || !allowedOre(item) || Vars.net != null && Vars.net.client()) return 0;
        int taken = 0, low = -(device.size - 1) / 2;
        for (int dx = low; dx < low + device.size && taken < requested; dx++) {
            for (int dy = low; dy < low + device.size && taken < requested; dy++) {
                Tile t = Vars.world.tile(center.x + dx, center.y + dy);
                if (t == null || !(t.overlay() instanceof Seam seam) || seam.mineral != item) continue;
                int supply = stock(t);
                int count = Math.min(requested - taken, supply);
                if (count == 0) continue;
                t.overlayData = (byte)(supply - count);
                taken += count;
                if (t.overlayData == 0) {
                    if (t.floor() == IndustrialContent.clayGround) t.setFloorNet(Blocks.stone, Blocks.air);
                    else t.setOverlayNet(Blocks.air);
                } else if (Vars.net != null && Vars.net.server()) {
                    Call.clientPacketReliable(STOCK_PACKET, stockWorld(true) + "|" + t.pos() + "|"
                        + item.id + "|" + t.overlayData);
                }
            }
        }
        return taken;
    }

    private static final class Footprint {
        boolean marked, mixed;
        int count, remaining;
        Item mineral;
        void scan(Tile center, Block device) {
            marked = mixed = false; count = remaining = 0; mineral = null;
            boolean ordinary = false;
            int low = -(device.size - 1) / 2;
            for (int dx = low; dx < low + device.size; dx++) {
                for (int dy = low; dy < low + device.size; dy++) {
                    Tile t = Vars.world.tile(center.x + dx, center.y + dy);
                    if (t == null) continue;
                    if (t.overlay() instanceof Seam seam) {
                        marked = true;
                        int amount = stock(t);
                        if (amount == 0 || !allowedOre(seam.mineral)) continue;
                        if (mineral != null && mineral != seam.mineral) mixed = true;
                        mineral = seam.mineral;
                        count++;
                        remaining += amount;
                    } else if (t.drop() != null) ordinary = true;
                }
            }
            if (marked && ordinary) mixed = true;
        }
    }

    public static String previewText(Tile center, Block device) {
        if (device == null || !adapted.containsKey(device) || adapted.get(device) != device.buildType) return "";
        return stockText(center, device);
    }

    /** Empty text means this footprint contains no authored seam, or the world is outside E1. */
    public static String stockText(Tile center, Block device) {
        if (center == null || device == null || !active()) return "";
        Footprint f = new Footprint();
        f.scan(center, device);
        if (!f.marked) return "";
        if (f.mixed) return E1WorldState.text("deposit.mixed");
        if (f.mineral == null) return E1WorldState.text("deposit.empty");
        return E1WorldState.text("deposit.preview", f.mineral.localizedName, f.remaining);
    }

    /** The original two unpowered drill IDs retain the native placement, work and save format. */
    public static final class DepositDrillBuild extends Drill.DrillBuild {
        private boolean special, sourceChanged;
        private Item lastFiniteItem;
        private final Footprint source = new Footprint();
        DepositDrillBuild(Drill drill) { drill.super(); }

        @Override public void onProximityUpdate() {
            super.onProximityUpdate();
            refreshSource();
        }

        private void refreshSource() {
            sourceChanged = false;
            boolean wasSpecial = special;
            special = false;
            if (tile == null) return;
            source.scan(tile, block);
            special = source.marked;
            if (special) {
                Item next = source.mixed || !active() ? null : source.mineral;
                if (lastFiniteItem != null && lastFiniteItem != next) progress = 0;
                lastFiniteItem = next;
                dominantItem = next;
                dominantItems = next == null ? 0 : source.count;
                if (next == null) lastDrillSpeed = 0;
            } else if (wasSpecial) {
                progress = 0;
                lastFiniteItem = null;
                super.onProximityUpdate();
                if (dominantItem == null) lastDrillSpeed = 0;
            }
        }

        @Override public void updateTile() {
            if (sourceChanged || special) refreshSource();
            super.updateTile();
        }

        @Override public void display(Table table) {
            super.display(table);
            if (stockText(tile, block).isEmpty()) return;
            table.row();
            table.label(() -> stockText(tile, block)).wrap().width(300f).left();
        }

        @Override public void offload(Item output) {
            if (!finite(output)) {
                if (output != null) super.offload(output);
                return;
            }
            if (items.total() < block.itemCapacity && take(tile, block, output, 1) == 1) {
                if (Vars.net != null && Vars.net.server()) Call.setItem(this, output, items.get(output) + 1);
                else items.add(output, 1);
            }
        }
    }
}
