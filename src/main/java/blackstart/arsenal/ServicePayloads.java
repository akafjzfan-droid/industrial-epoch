package blackstart.arsenal;

import arc.Core;
import arc.Events;
import arc.graphics.g2d.Draw;
import arc.input.KeyBind;
import arc.input.KeyCode;
import arc.math.Mathf;
import arc.math.geom.Geometry;
import arc.math.geom.Vec2;
import mindustry.Vars;
import mindustry.ai.UnitCommand;
import mindustry.content.Fx;
import mindustry.core.World;
import mindustry.entities.EntityCollisions;
import mindustry.entities.Units;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.gen.Call;
import mindustry.gen.EntityMapping;
import mindustry.gen.PayloadUnit;
import mindustry.gen.Payloadc;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.world.Build;
import mindustry.world.Tile;
import mindustry.world.blocks.payloads.BuildPayload;
import mindustry.world.blocks.payloads.UnitPayload;
import mindustry.world.blocks.units.Reconstructor;
import mindustry.world.meta.BuildVisibility;

/** Ground carriers use the engine's serialized payload stack and normal pickup/drop packets. */
public final class ServicePayloads {
    private static int classId;

    private ServicePayloads() {}

    public static void load() {
        classId = EntityMapping.register("blackstart-service-ground-carrier", GroundCarrier::new);
        for (int tier = 3; tier <= 5; tier++) {
            var type = Vars.content.unit("blackstart-service-" + tier);
            type.constructor = GroundCarrier::new;
            int side = (tier - 1) * Vars.tilesize;
            type.payloadCapacity = side * side;
            type.pickupUnits = true;
            type.commands.add(UnitCommand.loadUnitsCommand, UnitCommand.loadBlocksCommand, UnitCommand.unloadPayloadCommand);
        }
        for (int tier = 2; tier <= 5; tier++) {
            var station = (Reconstructor)Vars.content.block(tier == 2 ? "blackstart-vehicle-refit" : "blackstart-refit-" + tier);
            var inputType = Vars.content.unit("blackstart-service-" + (tier - 1));
            var outputType = Vars.content.unit("blackstart-service-" + tier);
            String convoyInput = "blackstart-convoy-" + (tier - 1);
            String convoyOutput = "blackstart-convoy-" + tier;
            station.buildType = () -> station.new ReconstructorBuild() {
                @Override public void updateTile() {
                    var original = payload == null ? null : payload.unit;
                    super.updateTile();
                    // The engine replaces the unit inside the same UnitPayload when it pays for the upgrade.
                    if (original == null || payload == null || payload.unit == original) return;
                    var upgraded = payload.unit;
                    boolean serviceUpgrade = original.type == inputType && upgraded.type == outputType;
                    boolean convoyUpgrade = original.type.name.equals(convoyInput) && upgraded.type.name.equals(convoyOutput);
                    if (!serviceUpgrade && !convoyUpgrade) return;
                    upgraded.stack.set(original.stack.item, original.stack.amount);
                    original.stack.amount = 0;
                    if (original instanceof Payloadc previous && upgraded instanceof Payloadc next) {
                        next.payloads().addAll(previous.payloads());
                        previous.payloads().clear();
                    }
                }
            };
        }
        if (!Vars.headless) {
            var crane = KeyBind.add("blackstart-crane", KeyCode.k, "general");
            Events.run(EventType.Trigger.update, () -> {
                if (!Vars.state.isPlaying() || Vars.player == null || !(Vars.player.unit() instanceof GroundCarrier vehicle)
                    || Core.scene.hasDialog() || Core.scene.hasField() || Core.scene.hasMouse() || Vars.ui.chatfrag.shown()
                    || !Core.input.keyTap(crane)) return;
                var target = Vars.world.buildWorld(Core.input.mouseWorldX(), Core.input.mouseWorldY());
                if (vehicle.inCraneRange(target)) Call.requestBuildPayload(Vars.player, target);
            });
        }
    }

    public static final class GroundCarrier extends PayloadUnit {
        private final Vec2 approachTarget = new Vec2();
        @Override public int classId() { return ServicePayloads.classId; }

        @Override public void remove() {
            // Native pickup and factory entry detach a living unit from the world before wrapping it.
            // Let the engine remove each payload from its groups, then retain that same detached inventory.
            var contents = isAdded() && !dead && hasPayload() ? payloads.copy() : null;
            super.remove();
            if (contents != null) payloads.addAll(contents);
        }

        @Override public boolean canPickup(Unit passenger) {
            return !(passenger instanceof Payloadc nested && nested.hasPayload()) && super.canPickup(passenger);
        }

        @Override public EntityCollisions.SolidPred solidity() {
            return isFlying() || ignoreSolids() ? null : EntityCollisions::solid;
        }

        @Override public void draw() {
            super.draw();
            if (!hasPayload() || Vars.player == null || team != Vars.player.team() || inFogTo(Vars.player.team())) return;
            var icon = payloads.peek().content().uiIcon;
            float scale = Math.min(hitSize * 0.48f, 11f) / Math.max(icon.width, icon.height);
            float previousZ = Draw.z();
            Draw.z(Layer.groundUnit + 1f);
            Draw.rect(icon, x, y + hitSize * 0.25f, icon.width * scale, icon.height * scale);
            Draw.z(previousZ);
        }

        private boolean inCraneRange(Building target) {
            return target != null && target.team == team
                && within(target, (hitSize + target.block.size * Vars.tilesize) / 2f + Vars.tilesize * 1.5f);
        }

        private boolean approach(Building target) {
            float distance = (hitSize + target.block.size * Vars.tilesize) / 2f + 3f;
            float closest = Float.POSITIVE_INFINITY;
            for (int direction = 0; direction < 4; direction++) {
                var tile = Vars.world.tileWorld(target.x + Geometry.d4x(direction) * distance,
                    target.y + Geometry.d4y(direction) * distance);
                if (tile != null && canPass(tile.x, tile.y) && dst2(tile) < closest) {
                    closest = dst2(tile);
                    approachTarget.set(tile);
                }
            }
            return closest < Float.POSITIVE_INFINITY;
        }

        @Override public void update() {
            // Vanilla loadBlocks waits directly above the anchor tile, which a ground chassis cannot enter.
            if (!Vars.net.client() && isCommandable() && command().currentCommand() == UnitCommand.loadBlocksCommand
                && command().targetPos != null) {
                var target = Vars.world.buildWorld(command().targetPos.x, command().targetPos.y);
                if (inCraneRange(target)) {
                    var cargo = target.getPayload();
                    if (cargo != null && canPickupPayload(cargo)) {
                        Call.pickedBuildPayload(this, target, false);
                    } else if (target.block.buildVisibility != BuildVisibility.hidden && canPickup(target)) {
                        Call.pickedBuildPayload(this, target, true);
                    }
                } else if (target != null && target.team == team && target.block.solid && approach(target)) {
                    // Keep the building as the player's order. Let vanilla ground pathfinding approach its edge.
                    var ai = command();
                    var original = ai.targetPos;
                    ai.targetPos = approachTarget;
                    try {
                        super.update();
                    } finally {
                        if (ai.targetPos == approachTarget) ai.targetPos = original;
                    }
                    return;
                }
            }
            super.update();
        }

        /** Snap the crane to the adjacent side nearest the chassis heading. Never place a wall under the vehicle. */
        private Tile landingTile(Building building) {
            int direction = Mathf.mod(Math.round(rotation / 90f), 4);
            float reach = (hitSize + building.block.size * Vars.tilesize) / 2f + Vars.tilesize;
            int tx = World.toTile(x + Geometry.d4x(direction) * reach - building.block.offset);
            int ty = World.toTile(y + Geometry.d4y(direction) * reach - building.block.offset);
            return Vars.world.tile(tx, ty);
        }

        private boolean placeable(Building building, Tile tile) {
            return tile != null && Build.validPlace(building.block, building.team, tile.x, tile.y, building.rotation, false);
        }

        @Override public boolean canDropPayload() {
            if (!hasPayload()) return false;
            var cargo = payloads.peek();
            var receiver = buildOn();
            if (receiver != null && receiver.team == team && receiver.acceptPayload(receiver, cargo)) return true;
            if (cargo instanceof BuildPayload block) return placeable(block.build, landingTile(block.build));
            if (cargo instanceof UnitPayload passenger) {
                // The generated 160.8 preview reads an unrelated Tmp.v1 offset.
                // Check the actual cell here; native dropUnit still validates its final jittered position.
                return passenger.unit.canPass(tileX(), tileY())
                    && Units.count(x, y, passenger.unit.physicSize(), u -> u.isGrounded() && u.hitSize > 14f) <= 1;
            }
            return super.canDropPayload();
        }

        @Override public boolean dropBlock(BuildPayload cargo) {
            var building = cargo.build;
            var tile = landingTile(building);
            if (!placeable(building, tile)) return false;
            cargo.place(tile, building.rotation);
            Events.fire(new EventType.PayloadDropEvent(this, building));
            if (getControllerName() != null) building.lastAccessed = getControllerName();
            Fx.unitDrop.at(building);
            Fx.placeBlock.at(building.x, building.y, building.block.size);
            building.block.placeSound.at(building);
            return true;
        }
    }
}
