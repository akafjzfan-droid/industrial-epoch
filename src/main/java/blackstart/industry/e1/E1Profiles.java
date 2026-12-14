package blackstart.industry.e1;

import java.util.ArrayList;
import java.util.List;
import mindustry.Vars;
import mindustry.game.Rules;
import mindustry.world.Block;
import mindustry.world.blocks.environment.Floor;

/** World-scoped industrial capability gates. The independent legacy electrical policy keeps its own scope. */
public final class E1Profiles {
    private E1Profiles() {}
    private static final List<Block> modeled = new ArrayList<>();

    public static boolean scaled(String id){ return "standard".equals(id)||"easy".equals(id); }
    public static boolean bounded(String id){ return "engineering".equals(id)||"realistic".equals(id); }
    public static boolean supported(String id){ return scaled(id)||bounded(id); }

    public static boolean materialModel(){
        var world=E1Context.current();
        return world.enabled() && world.valid() && bounded(world.preset());
    }
    public static boolean thermalModel(){ return materialModel(); }

    static void loadModels(Runnable load){
        int first=Vars.content.blocks().size;
        load.run();
        for(int i=first;i<Vars.content.blocks().size;i++){
            Block block=Vars.content.blocks().get(i);
            if(!(block instanceof Floor)) modeled.add(block);
        }
    }
    static List<Block> modeledBlocks(){ return List.copyOf(modeled); }

    static void restrict(Rules rules,String profile){
        if(bounded(profile)){
            for(Block block:Vars.content.blocks()){
                if(block.minfo.mod!=null && "blackstart".equals(block.minfo.mod.name)
                    && !(block instanceof Floor) && !modeled.contains(block)){
                    rules.bannedBlocks.add(block);
                }
            }
        }else{
            for(Block block:modeled) rules.bannedBlocks.add(block);
        }
    }
}
