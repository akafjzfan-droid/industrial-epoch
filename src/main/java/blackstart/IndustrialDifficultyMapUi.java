package blackstart;

import arc.Events;
import arc.util.Log;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.game.Rules;
import mindustry.ui.dialogs.CustomRulesDialog;
import java.lang.reflect.Field;
import java.util.*;
import static blackstart.IndustrialDifficultyPolicy.*;

/** Only named/type-checked reads of native dialog fields; no native callbacks are replaced. */
public final class IndustrialDifficultyMapUi {
    private static boolean installed;
    private static final Set<CustomRulesDialog> attached=Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<CustomRulesDialog,PauseBinding> pauses=new WeakHashMap<>();
    private static final Map<CustomRulesDialog,List<Rules>> pauseCopies=new WeakHashMap<>();
    private static final Map<CustomRulesDialog,Long> editors=new WeakHashMap<>();
    private record PauseBinding(Rules root,long epoch){}
    private IndustrialDifficultyMapUi(){}
    private static <T> T field(Object host,Class<?> declaring,String name,Class<T> expected){
        if(host==null)return null;
        try{
            Field f=declaring.getDeclaredField(name);if(f.getType()!=expected)throw new IllegalStateException("field type: "+name);
            f.setAccessible(true);return expected.cast(f.get(host));
        }catch(ReflectiveOperationException invalid){throw new IllegalStateException("Native UI field unavailable: "+declaring.getName()+"."+name,invalid);}
    }
    private static Rules rules(CustomRulesDialog dialog){return field(dialog,CustomRulesDialog.class,"rules",Rules.class);}
    public static void install(){
        if(Vars.headless||installed)return;installed=true;
        Events.on(EventType.ClientLoadEvent.class,e->discover());
        Events.on(EventType.WorldLoadEvent.class,e->discover());
        discover();
    }
    private static void discover(){
        if(Vars.headless||Vars.ui==null)return;
        try{
            var play=field(Vars.ui.custom,mindustry.ui.dialogs.CustomGameDialog.class,"dialog",mindustry.ui.dialogs.MapPlayDialog.class);
            attach(field(play,mindustry.ui.dialogs.MapPlayDialog.class,"dialog",CustomRulesDialog.class));
            var info=field(Vars.ui.editor,mindustry.editor.MapEditorDialog.class,"infoDialog",mindustry.editor.MapInfoDialog.class);
            attachEditor(field(info,mindustry.editor.MapInfoDialog.class,"ruleInfo",CustomRulesDialog.class));
            attachPaused(field(Vars.ui.paused,mindustry.ui.dialogs.PausedDialog.class,"rulesDialog",CustomRulesDialog.class));
        }catch(IllegalStateException incompatible){Log.err("[bs] Industrial map rules UI disabled: @",incompatible.getMessage());}
    }
    public static void attach(CustomRulesDialog dialog){
        if(dialog==null||!attached.add(dialog))return;
        dialog.additionalSetup.add(()->{
            dialog.category(IndustrialDifficultyUi.text("title","Industrial Epoch · Industrial realism"));
            dialog.current.add(IndustrialDifficultyUi.text("map-scope","This page's rules. Apply explicitly; exporting the map is a separate native action.")).wrap().growX().minWidth(0).left().row();
            var entry=dialog.current.button(IndustrialDifficultyUi.text("entry","Industrial realism"),()->{
                Session session=session(dialog);if(session!=null)IndustrialDifficultyUi.show(session);
            }).growX().minWidth(0).minHeight(44).wrapLabel(true).get();entry.name="industrial-map-entry";
        });
    }
    public static void attachPaused(CustomRulesDialog dialog){
        if(dialog==null)return;attach(dialog);
        if(pauses.containsKey(dialog))return;pauses.put(dialog,new PauseBinding(null,-1));pauseCopies.put(dialog,new ArrayList<>());
        dialog.shown(()->{
            Rules root=rules(dialog);pauses.put(dialog,new PauseBinding(root,snapshot().worldEpoch()));
            var copies=pauseCopies.get(dialog);if(root!=null&&copies.stream().noneMatch(r->r==root))copies.add(root);
        });
        // Registered before the native PausedDialog appends its captured-copy hidden callback.
        dialog.hidden(()->{
            PauseBinding binding=pauses.get(dialog);
            if(binding!=null&&binding.root!=null){
                Session session=new Session(dialog,rules(dialog),binding);
                for(Rules copy:pauseCopies.getOrDefault(dialog,List.of()))BlackstartParams.mirrorIndustrialProfile(session,copy);
            }
        });
    }
    public static void attachEditor(CustomRulesDialog dialog){
        if(dialog==null)return;attach(dialog);if(editors.containsKey(dialog))return;editors.put(dialog,-1L);
        dialog.shown(()->editors.put(dialog,Vars.state!=null&&(Vars.state.isEditor()||Vars.state.isMenu()||Vars.ui!=null&&Vars.ui.editor!=null&&Vars.ui.editor.isShown())?snapshot().worldEpoch():-1L));
        dialog.hidden(()->editors.put(dialog,-1L));
    }
    public static Session session(CustomRulesDialog dialog){
        if(dialog==null||!attached.contains(dialog)||!dialog.isShown()||rules(dialog)==null)return null;
        return new Session(dialog,rules(dialog),pauses.get(dialog));
    }
    static Session liveSession(){return new Session(null,Vars.state==null?null:Vars.state.rules,null);}
    public static final class Session {
        private final CustomRulesDialog dialog;
        private final Rules rules;
        private final PauseBinding pause;
        private final Snapshot initial;
        private final boolean live;
        private final boolean editor;
        private final String raw;
        private final Parsed draft;
        private Session(CustomRulesDialog dialog,Rules rules,PauseBinding pause){
            this.dialog=dialog;this.rules=rules;this.pause=pause;initial=snapshot();
            editor=dialog!=null&&editors.containsKey(dialog);
            live=!editor&&(dialog==null||pause!=null||Vars.state!=null&&rules==Vars.state.rules&&!Vars.state.isEditor());
            raw=rules==null?null:rules.tags.get(KEY);draft=parse(raw);
        }
        public Config configuration(){
            Config c=live?initial.config():draft.config();return live?c:new Config(1,c.preset(),c.startupScale(),0);
        }
        public ConfigState configurationState(){return live?initial.state():draft.state();}
        public boolean live(){return live;}
        public boolean current(){
            return initial.worldEpoch()==snapshot().worldEpoch()&&(dialog==null||attached.contains(dialog)&&dialog.isShown()&&IndustrialDifficultyMapUi.rules(dialog)==rules);
        }
        public boolean versionCurrent(){return current()&&(live?initial.config().revision()==snapshot().config().revision()&&initial.rawFingerprint().equals(snapshot().rawFingerprint()):Objects.equals(raw,rules.tags.get(KEY)));}
        public Session refreshed(){return dialog==null?liveSession():session(dialog);}
        public boolean fusionActive(){return live?BlackstartFusionPolicy.active():rules!=null&&("true".equals(rules.tags.get(IndustrialDifficultyPolicy.UNIFIED))||!"compat".equals(rules.tags.get(BlackstartFusionPolicy.MODE_KEY,"standard")));}
        public boolean canEdit(){return current()&&(Vars.net==null||!Vars.net.client())
            &&versionCurrent()&&(live?canManage():rules!=null&&Vars.state!=null&&(rules!=Vars.state.rules||editor&&editors.getOrDefault(dialog,-1L)==initial.worldEpoch()));}
        boolean allowsDraft(){return !live&&canEdit()&&Objects.equals(raw,rules.tags.get(KEY));}
        Rules draftRules(){return rules;}
        boolean allowsMirror(Rules target){
            return live&&pause!=null&&pause.root!=null&&pause.epoch==snapshot().worldEpoch()
                &&(Vars.net==null||!Vars.net.client())&&(target==rules||pauseCopies.getOrDefault(dialog,List.of()).stream().anyMatch(r->r==target));
        }
        public ApplyResult commit(Config proposal,boolean repair){
            if(Vars.net!=null&&Vars.net.client())return ApplyResult.READ_ONLY;
            if(!current())return ApplyResult.STALE_WORLD;
            if(!versionCurrent())return ApplyResult.STALE_REVISION;
            if(!canEdit())return ApplyResult.NOT_ACTIVE;
            if(!validate(proposal))return proposal!=null&&!available(proposal.preset())?ApplyResult.UNAVAILABLE:ApplyResult.INVALID;
            if(live){
                if(pause!=null){
                    if(initial.config().revision()==Long.MAX_VALUE)return ApplyResult.INVALID;
                    String next=encode(new Config(1,proposal.preset(),proposal.startupScale(),initial.config().revision()+1));
                    if(!BlackstartParams.fitsRules(rules,KEY,next)||!BlackstartParams.fitsRules(pause.root,KEY,next))return ApplyResult.INVALID;
                }
                ApplyResult result=repair?IndustrialDifficultyPolicy.repair(proposal,initial.worldEpoch(),initial.config().revision(),initial.rawFingerprint())
                    :apply(proposal,initial.worldEpoch(),initial.config().revision());
                if(result==ApplyResult.APPLIED||result==ApplyResult.NO_CHANGE){
                    if(pause!=null){BlackstartParams.mirrorIndustrialProfile(this,pause.root);BlackstartParams.mirrorIndustrialProfile(this,rules);}
                }
                return result;
            }
            if(!Objects.equals(raw,rules.tags.get(KEY)))return ApplyResult.STALE_REVISION;
            if(proposal.revision()!=0||draft.state()==ConfigState.INVALID&&!repair||repair&&draft.state()!=ConfigState.INVALID)return ApplyResult.INVALID;
            if(draft.state()==ConfigState.VALID&&draft.config().preset()==proposal.preset()&&draft.config().startupScale()==proposal.startupScale()&&draft.config().revision()==0
                &&"true".equals(rules.tags.get(UNIFIED)))return ApplyResult.NO_CHANGE;
            return BlackstartParams.setIndustrialDraft(this,proposal)?ApplyResult.APPLIED:ApplyResult.INVALID;
        }
    }
}
