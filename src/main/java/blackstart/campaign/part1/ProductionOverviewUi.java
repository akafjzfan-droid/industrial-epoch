package blackstart.campaign.part1;

import arc.Core;
import arc.scene.ui.TextButton;
import arc.scene.ui.layout.Table;
import blackstart.campaign.part1.ProductionOverview.Page;
import blackstart.campaign.part1.ProductionOverview.Row;
import blackstart.campaign.part1.ProductionOverview.Target;
import java.util.ArrayList;
import mindustry.Vars;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.ui.dialogs.BaseDialog;

/** The task panel opens a manual-read page; only an open detail checks its one target each frame. */
public final class ProductionOverviewUi {
 private ProductionOverviewUi(){}
 private static String tr(String key,Object...args){return Core.bundle.format("part1.overview."+key,args);}
 public static String title(){return tr("title");}
 private static Team viewer(){return Vars.player==null?null:Vars.player.team();}
 public static boolean canShow(){return !Vars.headless&&Vars.ui!=null&&Vars.state!=null&&Vars.state.isGame()&&viewer()!=null;}
 public static boolean unavailable(TextButton ignored){return !canShow();}
 public static String rowText(Row row){
  var parts=new ArrayList<String>();
  if(!row.valid())return tr("invalid");
  if("disabled".equals(row.stateCode()))parts.add(tr("disabled"));
  if(row.paused())parts.add(tr("paused"));
  if(!row.applicable()){parts.add(tr("not-required"));return String.join(" · ",parts);}
  parts.add(tr(row.completionConsumption()?"completion":row.paid()?"paid":"unpaid"));
  parts.add(tr("counts",row.inputShortages(),row.outputShortages()));
  return String.join(" · ",parts);
 }
 public static void show(){if(canShow())new OverviewDialog().show();}
 private static final class OverviewDialog extends BaseDialog {
  private final Table rows=new Table();
  private Page page;
  private boolean stale;
  OverviewDialog(){
   super(title());name="production-overview";
   cont.add(tr("note")).width(850).wrap().left().pad(8).row();
   cont.label(()->page==null||stale?tr("unavailable"):tr("page",page.index()+1,page.pageCount(),page.total(),(long)page.simulationTick())).name("overview-page-info").width(850).wrap().left().pad(8).row();
   cont.pane(rows).width(870).maxHeight(470).row();
   buttons.button(tr("previous"),()->refresh(page==null?0:page.index()-1)).width(170).height(54).disabled(b->stale||page==null||page.index()==0).name("overview-prev");
   buttons.button(tr("refresh"),()->refresh(page==null?0:page.index())).width(170).height(54).disabled(b->!canShow()).name("overview-refresh");
   buttons.button(tr("next"),()->refresh(page==null?0:page.index()+1)).width(170).height(54).disabled(b->stale||page==null||page.index()+1>=page.pageCount()).name("overview-next");
   addCloseButton();refresh(0);
   update(()->{if(!stale&&!ProductionOverview.current(page,viewer())){stale=true;rows.clearChildren();rows.add(tr("unavailable")).width(820).wrap().pad(15);}});
  }
  private void refresh(int index){
   rows.clearChildren();page=ProductionOverview.capture(viewer(),index);stale=!page.valid();
   if(stale){rows.add(tr("unavailable")).width(820).wrap().pad(15);return;}
   if(page.rows().isEmpty()){rows.add(tr("empty")).width(820).wrap().pad(15);return;}
   final Page captured=page;
   for(Row row:captured.rows()){
    rows.table(t->{
     t.add(row.localizedName()+"  ("+row.x()+", "+row.y()+")\n"+rowText(row)).width(650).wrap().left().pad(8);
     t.button(tr("details"),()->showDetail(captured,row.target())).width(140).height(52).name("overview-detail-"+row.target().position());
    }).row();
   }
  }
 }
 public static void showDetail(Page page,Target target){
  if(!canShow())return;Building b=ProductionOverview.resolve(page,target,viewer());
  if(b==null){Vars.ui.showInfo(tr("target-unavailable"));return;}
  BaseDialog detail=new BaseDialog(tr("detail-title",b.block.localizedName,b.tileX(),b.tileY()));detail.name="production-overview-detail";
  Table body=new Table();body.defaults().left();
  b.display(body);body.marginBottom(18);detail.cont.pane(body).width(500).maxHeight(600).row();detail.addCloseButton();
  boolean[] expired={false};
  detail.update(()->{
   if(!expired[0]&&ProductionOverview.resolve(page,target,viewer())==null){expired[0]=true;body.clearChildren();body.add(tr("target-unavailable")).name("overview-detail-unavailable").width(440).wrap().pad(16);}
  });
  detail.show();
 }
}
