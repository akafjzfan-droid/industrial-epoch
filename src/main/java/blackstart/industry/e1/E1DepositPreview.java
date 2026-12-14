package blackstart.industry.e1;

import arc.Core;
import arc.scene.event.Touchable;
import arc.scene.ui.Label;
import arc.scene.ui.layout.Table;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.ui.Styles;

/** Extra HUD line for the native drill placement cursor on finite seams. */
final class E1DepositPreview {
    private E1DepositPreview() {}
    static void attach() {
        if (Vars.ui == null || Vars.ui.hudGroup == null || Vars.ui.hudGroup.find("e1-deposit-preview") != null) return;
        var hud = Vars.ui.hudGroup;
        Table panel = new Table(Styles.black6);
        panel.name = "e1-deposit-preview";
        panel.touchable = Touchable.disabled;
        Label label = new Label("");
        label.name = "e1-deposit-preview-label";
        panel.add(label).pad(5f, 10f, 5f, 10f);
        hud.addChild(panel);
        panel.visible(() -> {
            String text = currentText();
            if (text.isEmpty()) return false;
            if (!text.contentEquals(label.getText())) {
                label.setText(text);
                panel.pack();
            }
            panel.setPosition((hud.getWidth() - panel.getWidth()) / 2f, hud.getHeight() * .27f);
            return true;
        });
    }

    private static String currentText() {
        if (Vars.control == null || Vars.state == null || !Vars.state.isGame() || Vars.ui == null
            || !Vars.ui.hudfrag.shown || Core.scene.hasDialog()) return "";
        var input = Vars.control.input;
        if (input == null || !input.isPlacing()) return "";
        var block = input.block;
        if (block != Blocks.mechanicalDrill && block != Blocks.pneumaticDrill) return "";
        var point = Core.input.mouseWorld(input.getMouseX(), input.getMouseY());
        return E1Deposits.previewText(Vars.world.tileWorld(point.x - block.offset, point.y - block.offset), block);
    }
}
