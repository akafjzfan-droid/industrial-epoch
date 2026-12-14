package blackstart.arsenal;

import arc.math.Angles;
import arc.math.geom.Vec2;
import arc.struct.IntIntMap;
import arc.struct.IntSeq;
import arc.struct.ObjectSet;
import arc.util.Time;
import mindustry.Vars;
import mindustry.ai.UnitCommand;
import mindustry.entities.units.AIController;
import mindustry.gen.Building;
import mindustry.gen.Call;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.world.Tile;
import mindustry.world.blocks.storage.CoreBlock.CoreBuild;
import mindustry.world.blocks.storage.StorageBlock.StorageBuild;
import mindustry.world.blocks.units.Reconstructor;
import mindustry.world.blocks.units.UnitFactory;
import mindustry.world.meta.BlockFlag;

/** One ordered destination and one finite native unit stack. Only the route is transient. */
public final class ServiceFreight {
    private ServiceFreight() {}

    public static void load() {
        var command = new UnitCommand("freight", "box", unit -> new FreightAI());
        command.switchToMove = false;
        command.snapToBuilding = true;
        command.drawTarget = true;
        for (int tier = 2; tier <= 5; tier++) {
            var type = Vars.content.unit("blackstart-service-" + tier);
            type.commands.add(command);
        }
    }

    private static final class FreightAI extends AIController {
        private Building destination, stop;
        private final IntSeq path = new IntSeq();
        private final Vec2 speed = new Vec2();
        private Search search;
        private float retry, stalled, bestDistance = Float.MAX_VALUE;
        private boolean hauling;

        @Override public void updateUnit() {
            if (Vars.net.client()) return;
            var order = unit.command();
            var target = order.targetPos == null || order.attackTarget != null ? null : Vars.world.buildWorld(order.targetPos);
            boolean loaded = unit.stack.amount > 0;
            if (target != destination || loaded != hauling) {
                destination = target;
                hauling = loaded;
                resetRoute(0);
            }
            if (!isFactory(target) || unit.tileOn() == null) return;
            if (retry > 0) {
                retry -= Time.delta;
                return;
            }
            if (stop == null) {
                if (search == null) {
                    search = new Search();
                    if (!search.start()) {
                        resetRoute(60);
                        return;
                    }
                }
                search.advance();
                if (stop == null) return;
            }
            if (!stop.isValid() || stop.team != unit.team || (stop != target && !isStore(stop))) {
                resetRoute(0);
                return;
            }
            if (atEdge(stop)) {
                exchange();
            } else {
                followPath();
            }
        }

        private boolean isFactory(Building b) {
            return b != null && b.isValid() && b.team == unit.team && b.items != null
                && (b.block.category == Category.crafting || b.block instanceof UnitFactory || b.block instanceof Reconstructor);
        }

        private boolean isStore(Building b) {
            return b != null && b.isValid() && b.team == unit.team && b.items != null
                && (b instanceof CoreBuild || b instanceof StorageBuild s && s.linkedCore == null);
        }

        private Item ingredient(Building source) {
            Item chosen = null;
            float lowestFill = Float.MAX_VALUE;
            for (var item : Vars.content.items()) {
                if (!source.items.has(item) || destination.acceptStack(item,unit.itemCapacity(),unit) <= 0) continue;
                float fill = (float)destination.items.get(item) / Math.max(1,destination.getMaximumAccepted(item));
                if (fill < lowestFill) {
                    lowestFill = fill;
                    chosen = item;
                }
            }
            return chosen;
        }

        private void exchange() {
            if (hauling) {
                var item = unit.stack.item;
                int amount = destination.acceptStack(item,unit.stack.amount,unit);
                if (amount > 0) Call.transferItemTo(unit,item,amount,unit.x,unit.y,destination);
                resetRoute(amount > 0 ? 1 : 60);
            } else {
                var item = ingredient(stop);
                if (item != null) {
                    int amount = destination.acceptStack(item,unit.maxAccepted(item),unit);
                    Call.takeItems(stop,item,Math.min(amount,stop.items.get(item)),unit);
                }
                resetRoute(1);
            }
        }

        private boolean atEdge(Building building) {
            var here = unit.tileOn();
            for (int i = 0; i < 4; i++) {
                var next = here.nearby(i);
                if (next != null && next.build == building) return true;
            }
            return false;
        }

        private boolean passable(Tile tile) {
            return unit.canPass(tile.x,tile.y) && !tile.floor().isDeep() && !unit.isPathImpassable(tile.x,tile.y);
        }

        private void resetRoute(float delay) {
            search = null;
            stop = null;
            path.clear();
            retry = delay;
            stalled = 0;
            bestDistance = Float.MAX_VALUE;
        }

        private void followPath() {
            if (path.isEmpty()) {
                resetRoute(0);
                return;
            }
            var next = Vars.world.tiles.geti(path.peek());
            if (!passable(next) || Math.abs(unit.tileX()-next.x) + Math.abs(unit.tileY()-next.y) > 2) {
                resetRoute(1);
                return;
            }
            float distance = unit.dst(next);
            if (distance < 0.65f) {
                path.pop();
                bestDistance = Float.MAX_VALUE;
                stalled = 0;
                return;
            }
            if (distance < bestDistance - 0.1f) {
                bestDistance = distance;
                stalled = 0;
            } else if ((stalled += Time.delta) > 150) {
                resetRoute(15);
                return;
            }
            speed.set(next).sub(unit).limit(Math.min(unit.speed(),distance * 0.55f));
            unit.lookAt(speed.angle());
            if (Angles.within(unit.rotation,speed.angle(),12f)) unit.moveAt(speed);
        }

        /** Search in walking-distance order, at most 192 terrain cells per unit per tick.
         * Require access to the receiving building before debiting any supply. */
        private final class Search {
            final ObjectSet<Building> supplies = new ObjectSet<>();
            final IntSeq pending = new IntSeq();
            final IntIntMap parent = new IntIntMap();
            int cursor, sourceEdge = -1, destinationEdge = -1;
            Building source;

            boolean start() {
                if (hauling) {
                    if (destination.acceptStack(unit.stack.item,unit.stack.amount,unit) <= 0) return false;
                } else {
                    for (Building b : unit.team.cores()) addSupply(b);
                    for (Building b : Vars.indexer.getFlagged(unit.team,BlockFlag.storage)) addSupply(b);
                    if (supplies.isEmpty()) return false;
                }
                int start = unit.tileOn().array();
                pending.add(start);
                parent.put(start,-1);
                return true;
            }

            void addSupply(Building b) {
                if (isStore(b) && ingredient(b) != null) supplies.add(b);
            }

            void advance() {
                int limit = cursor + 192;
                while (cursor < pending.size && cursor < limit) {
                    int index = pending.get(cursor++);
                    var current = Vars.world.tiles.geti(index);
                    for (int i = 0; i < 4; i++) {
                        Tile next = current.nearby(i);
                        if (next == null) continue;
                        if (next.build == destination && destinationEdge < 0) destinationEdge = index;
                        if (source == null && next.build != null && supplies.contains(next.build)) {
                            source = next.build;
                            sourceEdge = index;
                        }
                        if (destinationEdge >= 0 && (hauling || source != null)) {
                            stop = hauling ? destination : source;
                            int step = hauling ? destinationEdge : sourceEdge;
                            while (parent.get(step) != -1) {
                                path.add(step);
                                step = parent.get(step);
                            }
                            search = null;
                            return;
                        }
                        int adjacent = next.array();
                        if (!parent.containsKey(adjacent) && passable(next)) {
                            parent.put(adjacent,index);
                            pending.add(adjacent);
                        }
                    }
                }
                if (cursor >= pending.size) resetRoute(90);
            }
        }
    }
}
