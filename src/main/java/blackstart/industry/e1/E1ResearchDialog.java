package blackstart.industry.e1;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.input.KeyCode;
import arc.math.Mathf;
import arc.math.geom.Rect;
import arc.scene.Action;
import arc.scene.Scene;
import arc.scene.event.ElementGestureListener;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.scene.ui.Dialog;
import arc.scene.ui.ImageButton;
import arc.scene.ui.TextButton;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import arc.scene.ui.layout.WidgetGroup;
import arc.struct.Seq;
import arc.util.Align;
import arc.util.Scaling;
import mindustry.Vars;
import mindustry.content.TechTree.TechNode;
import mindustry.game.Team;
import mindustry.graphics.Pal;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.ui.layout.BranchTreeLayout;
import mindustry.ui.layout.TreeLayout.TreeNode;

/** Native branch layout and research gestures; research authority belongs to this world. */
public final class E1ResearchDialog extends BaseDialog {
    private final Seq<DisplayNode> nodes = new Seq<>();
    private final E1View view = new E1View();
    private final Table details = new Table(Styles.black6);
    private Rect bounds = new Rect();
    private TechNode selected;
    private Team displayedTeam;
    private Object displayedRules;
    private E1WorldState.ResearchCheck selectedCheck;
    private final java.util.Map<String,E1WorldState.ResearchCheck> checks=new java.util.HashMap<>();
    private long nextRefresh;
    private long requestNoticeUntil;

    public E1ResearchDialog() {
        super(E1WorldState.text("ui.title"));
        name = "e1-research-dialog";
        shouldPause = false;
        addCloseButton();
        buttons.button(E1WorldState.text("profile.scope-button"),E1ProfileDialog::show);
        details.name = "e1-research-details";
        details.margin(16f);
        Table overlay = new Table();
        overlay.touchable = Touchable.childrenOnly;
        overlay.bottom().right();
        overlay.add(details).width(330f).pad(12f);
        cont.label(()->{
            var state=E1Context.current();
            return state.valid() && E1Profiles.supported(state.preset()) ? E1WorldState.text("profile.summary."+state.preset()) : E1WorldState.text("profile.invalid");
        }).growX().wrap().left().row();
        cont.stack(view, overlay).grow();
        shown(this::rebuildTree);
        onResize(this::rebuildTree);
        update(() -> {
            if (!isShown()) return;
            if (Vars.state == null || Vars.state.isMenu() || !E1Context.current().enabled()) {
                hide();
                return;
            }
            if (displayedTeam != team() || displayedRules != Vars.state.rules || System.nanoTime() >= nextRefresh) refresh();
        });
    }

    @Override public Dialog show(Scene scene, Action action) {
        if (!E1Context.current().enabled() || Vars.state == null || Vars.state.isMenu()) return this;
        return super.show(scene, action);
    }

    private void rebuildTree() {
        TechNode tree = E1TechTree.root();
        if (tree == null) return;
        nodes.clear();
        DisplayNode root = new DisplayNode(tree, null);
        BranchTreeLayout layout = new BranchTreeLayout();
        layout.rootLocation = BranchTreeLayout.TreeLocation.top;
        layout.gapBetweenLevels = 80f;
        layout.gapBetweenNodes = 80f;
        layout.layout(root);
        bounds.set(layout.getBounds());
        view.rebuild();
        view.setScale(1f);
        view.panX = -(bounds.x + bounds.width / 2f);
        view.panY = -(bounds.y + bounds.height / 2f) + Scl.scl(65f);
        view.lastZoom = 1f;
        view.moved = false;
        if (selected == null) selected = tree;
        refresh();
        rebuildDetails();
    }

    private Team team() { return Vars.player == null ? null : Vars.player.team(); }

    private E1WorldState.ResearchCheck check(TechNode node) {
        String key = E1TechTree.key(node);
        return checks.get(key);
    }

    private void refresh() {
        nextRefresh = System.nanoTime() + 200_000_000L;
        Team team = team();
        boolean changedTeam = displayedTeam != team;
        displayedTeam = team;
        displayedRules = Vars.state == null ? null : Vars.state.rules;
        checks.clear();if(team!=null)for(DisplayNode n:nodes){String key=E1TechTree.key(n.node);if(key!=null)checks.put(key,E1WorldState.checkResearch(team,key));}
        selectedCheck = selected == null ? null : check(selected);
        if (changedTeam) requestNoticeUntil = 0L;
    }

    public void select(TechNode node) {
        selected = node;
        requestNoticeUntil = 0L;
        refresh();
        rebuildDetails();
    }

    private String status() {
        if (!E1Context.current().valid()) return E1WorldState.text("ui.unavailable");
        if (selectedCheck == null) return E1WorldState.text("ui.overview");
        if (selectedCheck.known()) return E1WorldState.text("ui.complete");
        if (System.nanoTime() < requestNoticeUntil) return E1WorldState.text("ui.requested");
        return E1WorldState.text("research." + selectedCheck.reason());
    }

    private void rebuildDetails() {
        details.clearChildren();
        details.defaults().left().padBottom(8f);
        details.add(selected == E1TechTree.root() ? E1WorldState.text("ui.title") : selected.content.localizedName)
            .color(Pal.accent).wrap().width(298f).row();
        details.label(() -> E1WorldState.text("ui.team", team() == null ? "?" : team().localized()))
            .wrap().width(298f).row();
        details.label(this::status).wrap().width(298f).row();
        String key = E1TechTree.key(selected);
        if (key == null) {
            details.add(E1WorldState.text("ui.chain")).wrap().width(298f).row();
            return;
        }
        details.add(E1WorldState.text("ui.cost")).color(Pal.lightishGray).wrap().width(298f).row();
        String parents=E1TechTree.parentText(key);if(!parents.isEmpty())details.add(E1WorldState.text("ui.parents",parents)).wrap().width(298f).row();
        if (selectedCheck != null) for (E1RecipeRegistry.ItemAmount amount : selectedCheck.cost()) {
            details.add(amount.amount() + " × " + amount.item().localizedName).wrap().width(298f).row();
        }
        TextButton pay = details.button(E1WorldState.text("ui.research"), () -> {
            // The authoritative call rechecks state; UI never changes stock or completed research.
            E1WorldState.requestFromPlayer(key);
            requestNoticeUntil = System.nanoTime() + 2_000_000_000L;
            refresh();
        }).growX().height(48f).get();
        pay.name = "e1-research-pay-" + key;
        pay.update(() -> pay.setDisabled(selectedCheck == null || !selectedCheck.ready() || selectedCheck.known()));
    }

    private final class DisplayNode extends TreeNode<DisplayNode> {
        final TechNode node;
        DisplayNode(TechNode node, DisplayNode parent) {
            this.node = node;
            this.parent = parent;
            width = height = Scl.scl(60f);
            nodes.add(this);
            children = new DisplayNode[node.children.size];
            for (int i = 0; i < children.length; i++) children[i] = new DisplayNode(node.children.get(i), this);
        }
    }

    private final class E1View extends WidgetGroup {
        float panX, panY;
        float lastZoom = 1f;
        boolean moved;

        E1View() {
            name = "e1-research-tree";
            setTransform(true);
            setOrigin(Align.center);
            // Same 160.7 native research scroll scale and pinch/pan units.
            addListener(new InputListener() {
                @Override public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                    setScale(Mathf.clamp(scaleX - amountY / 10f * scaleX, 0.25f, 1f));
                    setOrigin(Align.center);
                    return true;
                }
                @Override public boolean mouseMoved(InputEvent event, float x, float y) {
                    requestScroll();
                    return false;
                }
            });
            addCaptureListener(new ElementGestureListener() {
                @Override public void touchDown(InputEvent event, float x, float y, int pointer, KeyCode button) {
                    moved = false;
                    lastZoom = scaleX;
                }
                @Override public void zoom(InputEvent event, float initialDistance, float distance) {
                    if (initialDistance <= 0f) return;
                    moved = true;
                    setScale(Mathf.clamp(distance / initialDistance * lastZoom, 0.25f, 1f));
                    setOrigin(Align.center);
                }
                @Override public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button) {
                    lastZoom = scaleX;
                }
                @Override public void pan(InputEvent event, float x, float y, float deltaX, float deltaY) {
                    // This listener is attached to the scaled view. Arc already converts its
                    // gesture delta into this view's local units before invoking pan.
                    panX += deltaX;
                    panY += deltaY;
                    moved = true;
                }
            });
        }

        void rebuild() {
            clearChildren();
            for (DisplayNode node : nodes) {
                ImageButton button = new ImageButton(node.node.content.uiIcon, Styles.nodei);
                button.resizeImage(32f);
                button.getImage().setScaling(Scaling.fit);
                button.setSize(node.width);
                button.name = "e1-research-node-" + (E1TechTree.key(node.node) == null ? "root" : E1TechTree.key(node.node));
                button.userObject = node.node;
                button.clicked(() -> { if (!moved) select(node.node); });
                button.update(() -> {
                    button.setPosition(node.x + panX + width / 2f, node.y + panY + height / 2f, Align.center);
                    E1WorldState.ResearchCheck current = check(node.node);
                    button.getImage().setColor(current == null ? Color.white : current.known() ? Pal.accent
                        : current.ready() ? Color.white : Color.gray);
                    button.setChecked(selected == node.node);
                });
                addChild(button);
            }
        }

        @Override public void drawChildren() {
            float limitX = Math.max(width, bounds.width + Scl.scl(60f));
            float limitY = Math.max(height, bounds.height + Scl.scl(60f));
            panX = Mathf.clamp(panX, -limitX, limitX);
            panY = Mathf.clamp(panY, -limitY, limitY);
            setOrigin(Align.center);
            Draw.sort(false);
            Lines.stroke(Scl.scl(3f), Pal.gray);
            Draw.alpha(parentAlpha);
            for (DisplayNode parent : nodes) for (DisplayNode child : parent.children) {
                Lines.line(parent.x + panX + width / 2f, parent.y + panY + height / 2f,
                    child.x + panX + width / 2f, child.y + panY + height / 2f);
            }
            Draw.reset();
            super.drawChildren();
        }
    }
}
