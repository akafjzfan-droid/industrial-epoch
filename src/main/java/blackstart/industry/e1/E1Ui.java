package blackstart.industry.e1;

import arc.Core;
import arc.Events;
import arc.math.geom.Vec2;
import arc.scene.Element;
import arc.scene.event.Touchable;
import arc.scene.ui.TextButton;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.WidgetGroup;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;

/** In-world entry only. Does not replace the global campaign research dialog. */
public final class E1Ui {
    private static boolean installed;
    private static E1ResearchDialog dialog;

    private E1Ui() {}

    public static void install() {
        E1MapTitles.install();
        if (installed || Vars.headless) return;
        installed = true;
        Events.on(ClientLoadEvent.class, event -> Core.app.post(E1Ui::attach));
    }

    private static void attach() {
        if (Vars.ui == null || Vars.ui.hudGroup == null || Vars.ui.hudGroup.find("e1-research-hud") != null) return;
        WidgetGroup entry = new WidgetGroup();
        entry.name = "e1-research-hud";
        entry.setFillParent(true);
        entry.touchable = Touchable.childrenOnly;
        TextButton button = new TextButton(E1WorldState.text("ui.title"));
        button.setSize(Scl.scl(180f), Scl.scl(46f));
        button.clicked(E1Ui::show);
        entry.addChild(button);
        button.name = "e1-research-open";
        Element minimap = Vars.ui.hudGroup.find(element -> element instanceof mindustry.ui.Minimap);
        Vec2 position = new Vec2();
        button.update(() -> {
            var state=E1Context.current();
            String title=E1WorldState.text(state.valid() && E1Profiles.bounded(state.preset())?"profile.models":E1Context.outsideCampaign()?"profile.scope-button":"ui.title");
            if(!title.contentEquals(button.getText())) button.setText(title);
            float gap = Scl.scl(8f);
            // The right edge is owned by the native placement/inspection card. The existing
            // electrical controls use the upper-left strip on the industrial yards.
            float top = entry.getHeight() - Scl.scl(96f);
            if (minimap != null && visible(minimap)) {
                minimap.localToStageCoordinates(position.setZero());
                entry.stageToLocalCoordinates(position);
                top = Math.min(top, position.y - gap);
            }
            button.setPosition(gap, Math.max(gap,top - button.getHeight()));
        });
        entry.visible(() -> Vars.state != null && Vars.state.isGame() && E1Context.current().enabled()
            && Vars.ui.hudfrag.shown);
        Vars.ui.hudGroup.addChild(entry);
    }

    private static boolean visible(Element element) {
        for (Element current = element; current != null; current = current.parent) {
            if (!current.visible) return false;
        }
        return true;
    }

    public static void show() {
        if (Vars.headless || Vars.state == null || !Vars.state.isGame() || !E1Context.current().enabled()) return;
        if(E1Profiles.materialModel() || (E1Context.outsideCampaign() && E1Context.current().valid())){
            E1ProfileDialog.show();
            return;
        }
        if (dialog == null) dialog = new E1ResearchDialog();
        dialog.show();
    }
}
