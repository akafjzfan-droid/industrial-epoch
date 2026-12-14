package blackstart.campaign.part1;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.*;
import arc.math.Mathf;
import arc.scene.*;
import arc.scene.event.Touchable;
import arc.scene.style.TextureRegionDrawable;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import mindustry.Vars;
import mindustry.content.TechTree;
import mindustry.gen.*;
import mindustry.graphics.Pal;
import mindustry.type.ItemSeq;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.ResearchDialog;

/** Native window, tree layout and gestures; only Ironwall node decisions use the campaign authority. */
public final class IronWallResearchDialog extends ResearchDialog{
    private View nativeView;
    private CampaignView campaignView;
    private Table overlay,details;
    private TechTree.TechNode selected;
    private boolean campaign,fitPending;
    private TextButton stockTitle;
    private Snapshot snapshot;
    private long nextSnapshotNanos;
    private boolean stockDirty=true;
    private static final long snapshotPeriodNanos=250_000_000L;
    /** Ephemeral presentation values only. Payment never consults this cache. */
    private static final class Snapshot{
        final arc.struct.ObjectMap<TechTree.TechNode,Boolean> complete=new arc.struct.ObjectMap<>();
        final PartOneResearch.Check[] checks=new PartOneResearch.Check[6];
        final ItemSeq inventory=new ItemSeq();
        Object rules,sector,core,mode;String missionRecord,policyRecord,reason="";boolean hasBase,gameOver;
    }
    private void invalidateSnapshot(){snapshot=null;nextSnapshotNanos=0;}
    private boolean known(int id){return snapshot!=null&&snapshot.checks[id]!=null&&snapshot.checks[id].reason().equals("known");}
    private boolean ready(int id){return snapshot!=null&&snapshot.checks[id]!=null&&snapshot.checks[id].ready();}
    private boolean complete(TechTree.TechNode node){return snapshot!=null&&snapshot.complete.get(node,false);}
    private boolean hasBase(){return snapshot!=null&&snapshot.hasBase;}
    private boolean contextChanged(){
        if(snapshot==null)return true;
        var state=Vars.state;var rules=state==null?null:state.rules;
        return snapshot.rules!=rules||snapshot.mode!=(state==null?null:state.getState())||snapshot.gameOver!=(state!=null&&state.gameOver)
            ||snapshot.sector!=(rules==null?null:rules.sector)||snapshot.core!=(rules==null?null:rules.defaultTeam.core())
            ||!java.util.Objects.equals(snapshot.missionRecord,rules==null?null:rules.tags.get(PartOneState.DATA))
            ||!java.util.Objects.equals(snapshot.policyRecord,rules==null?null:rules.tags.get(PartOnePolicy.DATA));
    }
    private boolean sameInventory(ItemSeq a,ItemSeq b){
        if(a==null||a.total!=b.total)return false;
        for(var item:Vars.content.items())if(a.get(item)!=b.get(item))return false;return true;
    }
    private void refreshSnapshot(boolean force){
        if(!campaign||campaignView==null)return;
        long now=System.nanoTime();if(!force&&now<nextSnapshotNanos&&!contextChanged())return;
        Snapshot next=new Snapshot();var state=Vars.state;var rules=state==null?null:state.rules;
        next.rules=rules;next.mode=state==null?null:state.getState();next.gameOver=state!=null&&state.gameOver;
        next.sector=rules==null?null:rules.sector;next.core=rules==null?null:rules.defaultTeam.core();
        next.missionRecord=rules==null?null:rules.tags.get(PartOneState.DATA);next.policyRecord=rules==null?null:rules.tags.get(PartOnePolicy.DATA);
        for(int id=0;id<6;id++)next.checks[id]=PartOneResearch.check(id);
        for(var node:nodes){int id=PartOneTechnologyTree.research(node.node);next.complete.put(node.node,id>=0?next.checks[id].reason().equals("known"):PartOneTechnologyTree.complete(node.node));}
        next.hasBase=PartOneResearch.hasPaymentBase();if(next.hasBase)next.inventory.add(Vars.state.rules.defaultTeam.core().items);
        if(selected!=null)next.reason=PartOneTechnologyTree.reason(selected);
        snapshot=next;nextSnapshotNanos=now+snapshotPeriodNanos;
        if(stockDirty||!sameInventory(items,next.inventory)){
            items=next.inventory.copy();if(itemDisplay!=null)itemDisplay.rebuild(items);
            stockTitle=findTitle(itemDisplay);if(stockTitle!=null)stockTitle.setText(PartOneUi.tr("tree.core-items"));stockDirty=false;
        }
    }
    private void researchNow(int id){
        // A stale visible button is never authority: check and settlement remain immediate service calls.
        invalidateSnapshot();
        if(PartOneResearch.check(id).ready()&&PartOneResearch.research(id))Sounds.uiUnlock.play();
        refreshSnapshot(true);refreshNodes();
    }
    public IronWallResearchDialog(){
        super();nativeView=view;campaignView=new CampaignView();
        PartOneCampaign.planet.techTree.icon=Icon.planet;
        itemDisplay.visible(()->!Vars.net.client()&&(!campaign||hasBase()));
        overlay=new Table();overlay.setFillParent(true);overlay.touchable=Touchable.childrenOnly;overlay.bottom().right();
        details=new Table(Tex.button);details.margin(14);details.touchable=Touchable.enabled;
        overlay.add(details).width(400).padRight(18).padBottom(18);
        ((Group)nativeView.parent).addChild(overlay);
        overlay.visible(()->campaign);details.visible(()->selected!=null);
        update(()->{if(campaign&&isShown()){refreshNodes();if(fitPending)fitTree();refreshSnapshot(false);}});
    }
    private TextButton findTitle(Element element){
        if(element instanceof TextButton b)return b;
        if(element instanceof Group group)for(var child:group.getChildren()){var found=findTitle(child);if(found!=null)return found;}return null;
    }
    private TextureRegion icon(TechTree.TechNode node){return node.content==PartOneCampaign.planet?Icon.planet.getRegion():node.content.uiIcon;}
    private void fitTree(){
        if(!campaign||bounds.width<=0||bounds.height<=0)return;
        view.setOrigin(Align.center);view.setTransform(true);
        view.setScale(Mathf.clamp(Math.min((Core.graphics.getWidth()-260f)/bounds.width,(Core.graphics.getHeight()-220f)/bounds.height),0.25f,1f));
        view.panX=-(bounds.x+bounds.width/2f);view.panY=-(bounds.y-nodeSize*1.5f+bounds.height/2f);fitPending=false;
    }
    private TechTree.TechNode canonical(TechTree.TechNode node){
        return node!=null&&node.content==blackstart.campaign.BlackstartPlanet.planet?PartOneCampaign.planet.techTree:node;
    }
    @Override public TechTree.TechNode getPrefRoot(){return canonical(super.getPrefRoot());}
    @Override public Dialog show(Scene scene,Action action){invalidateSnapshot();Dialog result=super.show(scene,action);refreshNodes();refreshSnapshot(true);return result;}
    private void useView(boolean ironwall){
        if(nativeView==null||campaignView==null)return;
        View wanted=ironwall?campaignView:nativeView;if(ironwall&&!campaign)fitPending=true;campaign=ironwall;
        if(view!=wanted){
            Group parent=view.parent;
            if(parent!=null){int index=parent.getChildren().indexOf(view,true);view.remove();parent.addChildAt(index,wanted);}
            view=wanted;Core.scene.setScrollFocus(null);selected=null;invalidateSnapshot();stockDirty=true;if(details!=null)details.clear();
        }
        if(ironwall){view.hoverNode=null;view.infoTable.remove();view.infoTable.clear();}
    }
    @Override public void switchTree(TechTree.TechNode node){
        node=canonical(node);if(node==null)return;invalidateSnapshot();useView(node==PartOneCampaign.planet.techTree);super.switchTree(node);refreshNodes();refreshSnapshot(true);
    }
    @Override public void rebuildTree(TechTree.TechNode node){invalidateSnapshot();super.rebuildTree(canonical(node));refreshNodes();if(campaign)fitTree();refreshSnapshot(true);}
    @Override public void rebuildItems(){
        if(lastNode!=null&&lastNode==PartOneCampaign.planet.techTree)refreshSnapshot(true);
        else{super.rebuildItems();stockTitle=findTitle(itemDisplay);if(stockTitle!=null)stockTitle.setText(Core.bundle.get("globalitems"));}
    }
    private void refreshNodes(){
        if(!campaign||campaignView==null)return;
        campaignView.hoverNode=null;campaignView.infoTable.remove();
        float minx=0,miny=0,maxx=0,maxy=0;
        for(var node:nodes){node.visible=true;node.selectable=true;minx=Math.min(minx,node.x-node.width/2);miny=Math.min(miny,node.y-node.height/2);maxx=Math.max(maxx,node.x+node.width/2);maxy=Math.max(maxy,node.y+node.height/2);}
        bounds.set(minx,miny+nodeSize*1.5f,maxx-minx,maxy-miny);
    }
    public void select(TechTree.TechNode node){
        if(!campaign||node==null)return;selected=node;invalidateSnapshot();refreshSnapshot(true);details.clear();
        details.left().defaults().left().growX();
        details.table(header->{header.image(icon(node)).size(42).padRight(10);header.add(node.content.localizedName).wrap().growX();header.button(Icon.info,Styles.flati,()->Vars.ui.content.show(node.content)).size(40);}).row();
        details.add(PartOneUi.tr("tree.route-note")).color(Color.lightGray).wrap().padTop(8).row();
        details.add(PartOneTechnologyTree.condition(node)).wrap().padTop(10).row();
        details.label(()->snapshot==null?PartOneUi.tr("tree.access.record"):snapshot.reason).wrap().padTop(10).row();
        int id=PartOneTechnologyTree.research(node);
        if(id>=0){
            details.add(PartOneGuidance.items(PartOneResearch.cost(id))).wrap().padTop(10).row();
            if(id==5)details.add(PartOneUi.tr("tree.shared-weapons")).wrap().padTop(8).row();
            var button=details.button(PartOneUi.tr("pay-research"),()->researchNow(id)).height(48).padTop(12).disabled(b->!ready(id)).get();
            button.name="ironwall-research-"+id;button.update(()->{button.setText(PartOneUi.tr(known(id)?"known":"pay-research"));button.setDisabled(!ready(id));});details.row();
        }else details.add(PartOneUi.tr("tree.target-only")).color(Pal.accent).wrap().padTop(12).row();
        details.label(()->PartOneUi.tr(hasBase()?"payment-current-base":"payment-no-base")).color(Color.lightGray).wrap().padTop(10).row();
    }
    public class CampaignView extends View{
        private Group actors;
        @Override public void rebuildAll(){
            clear();hoverNode=null;infoTable.clear();
            if(actors==null)actors=new Group(){};else actors.clear();addChild(actors);actors.setFillParent(true);
            for(var node:nodes){
                ImageButton button=new ImageButton(icon(node.node),Styles.nodei);button.resizeImage(32);button.getImage().setScaling(Scaling.fit);button.setSize(nodeSize);
                button.name="ironwall-node-"+node.node.content.name;button.userObject=node.node;
                final int researchId=PartOneTechnologyTree.research(node.node);
                button.clicked(()->{if(!moved)select(node.node);});
                button.update(()->{
                    button.setPosition(node.x+panX+width/2,node.y+panY+height/2,Align.center);
                    boolean done=complete(node.node);int id=researchId;
                    boolean ready=id>=0&&ready(id);
                    button.getStyle().up=selected==node.node?Tex.buttonDown:done?Tex.buttonOver:ready?Tex.button:Tex.buttonRed;
                    ((TextureRegionDrawable)button.getStyle().imageUp).setRegion(icon(node.node));
                    button.getImage().setColor(done?Color.white:ready?Color.lightGray:Color.gray);
                });actors.addChild(button);
            }
            setOrigin(Align.center);setTransform(true);released(()->moved=false);
        }
        private void clampCampaign(){
            float ox=width/2,oy=height/2,pad=nodeSize;
            float rx=Mathf.clamp(bounds.x+panX+ox,-bounds.width+pad,Core.graphics.getWidth()-pad);
            float ry=Mathf.clamp(bounds.y+panY+oy,-bounds.height+pad,Core.graphics.getHeight()-pad);
            panX=rx-bounds.x-ox;panY=ry-bounds.y-oy;
        }
        private void line(TechTreeNode from,TechTreeNode to,boolean prerequisite){
            float ox=panX+width/2,oy=panY+height/2;
            boolean done=complete(from.node)&&complete(to.node);
            Lines.stroke(Scl.scl(prerequisite?2f:3f),done?Pal.accent:Pal.gray);Draw.alpha(parentAlpha);
            if(prerequisite){Lines.line(from.x+ox,from.y+oy,to.x+ox,to.y+oy);return;}
            if(Mathf.equal(Math.abs(from.y-to.y),Math.abs(from.x-to.x),1f)&&Mathf.dstm(from.x,from.y,to.x,to.y)<=from.width*3)Lines.line(from.x+ox,from.y+oy,to.x+ox,to.y+oy);
            else{Lines.line(from.x+ox,from.y+oy,to.x+ox,from.y+oy);Lines.line(to.x+ox,from.y+oy,to.x+ox,to.y+oy);}
        }
        @Override public void drawChildren(){
            if(actors==null)return;clampCampaign();refreshNodes();
            for(var node:nodes)for(var child:node.children)line(node,child,false);
            // TechTree has one layout parent; show the other genuine prerequisite as a second edge.
            for(int id:new int[]{3,4}){
                TechTreeNode target=null,extra=null;var paid=PartOneTechnologyTree.paid(id);int wanted=id==3?2:1;
                for(var n:nodes){if(n.node==paid)target=n;if(n.node==PartOneTechnologyTree.paid(wanted))extra=n;}
                if(target!=null&&extra!=null)line(extra,target,true);
            }
            Draw.reset();actors.draw();
        }
    }
}
