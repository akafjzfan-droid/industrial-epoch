package blackstart.arsenal;

import mindustry.Vars;
import mindustry.ai.UnitCommand;
import mindustry.gen.TankUnit;
import mindustry.type.UnitType;

/** Road freight carriers. Speed is in world units per tick and freight is loose items per trip. */
public final class ConvoyModels {
    private ConvoyModels() {}

    public static void load() {
        var service = Vars.content.unit("blackstart-service-2");
        var freight = service.commands.find(command -> command.name.equals("blackstart-freight"));
        if (freight == null) throw new IllegalStateException("Missing service freight command");
        truck(1, 120, 0, 1.24f, 9, 50, freight);
        truck(2, 255, 1, 1.08f, 12, 90, freight);
        truck(3, 520, 3, 0.86f, 16, 135, freight);
        truck(4, 1850, 6, 0.60f, 20, 220, freight);
        truck(5, 4300, 9, 0.41f, 25, 300, freight);
    }

    private static void truck(int tier, int health, int armor, float speed,
                              float hitSize, int capacity, UnitCommand freight) {
        var type = new UnitType("convoy-" + tier);
        type.constructor = TankUnit::create;
        type.omniMovement = false;
        type.rotateMoveFirst = true;
        type.squareShape = true;
        type.canAttack = false;
        type.targetAir = type.targetGround = false;
        type.alwaysUnlocked = true;
        type.health = health;
        type.armor = armor;
        type.speed = speed;
        type.rotateSpeed = 3.2f;
        type.hitSize = hitSize;
        type.itemCapacity = capacity;
        type.buildSpeed = 0;
        type.defaultCommand = UnitCommand.moveCommand;
        type.commands.add(UnitCommand.moveCommand, freight);
    }
}
