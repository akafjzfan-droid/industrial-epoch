package blackstart.art;

import arc.math.geom.Rect;
import mindustry.Vars;
import mindustry.type.UnitType;

/** The engine samples these authored tread strips and advances them from the native TankUnit track phase. */
public final class ArsenalTrackArt {
    private ArsenalTrackArt() {}

    public static void load() {
        if (Vars.headless) return;
        track("scout-car", 6, 0, new Rect(10, 6, 2, 12));
        track("support-tank", 8, 0, new Rect(26, -4, 2, 8));
        track("armor-3", 8, 0, new Rect(15, -23, 2, 8), new Rect(26, 9, 3, 16));
        track("armor-4", 6, 0, new Rect(38, -29, 4, 12), new Rect(28, 30, 3, 12));
        track("armor-5", 8, 0, new Rect(50, -45, 7, 16), new Rect(50, 25, 7, 16));
        track("escort-1", 6, 0, new Rect(17, 10, 2, 6));
        track("escort-2", 6, 0, new Rect(20, 12, 3, 12));
        track("escort-3", 8, 0, new Rect(19, 27, 4, 8));
        track("escort-4", 6, 0, new Rect(17, -26, 2, 6), new Rect(20, 15, 3, 12));
        track("escort-5", 8, 0, new Rect(53, -20, 4, 56));
        track("service-1", 6, 0, new Rect(-16, -9, 4, 18));
        track("service-2", 6, 0, new Rect(-22, -1, 4, 24));
        TurretWorldArt.register();
    }

    private static void track(String id, int frames, int pullOffset, Rect... rectangles) {
        UnitType unit = Vars.content.unit("blackstart-" + id);
        unit.treadRects = rectangles;
        unit.treadFrames = frames;
        unit.treadPullOffset = pullOffset;
    }
}
