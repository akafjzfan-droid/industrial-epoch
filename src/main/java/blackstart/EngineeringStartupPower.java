package blackstart;

import mindustry.gen.Building;
import mindustry.world.Block;
import mindustry.world.blocks.power.PowerGenerator;
import mindustry.world.consumers.ConsumePower;

/** Real startup auxiliary demand; native item/liquid consumers still execute exactly once. */
public final class EngineeringStartupPower {
    private EngineeringStartupPower(){}
    public static double fraction(String device){
        return switch(device){case "steam"->.10;case "differential"->.12;case "thermal"->.02;case "thorium"->.15;default->0;};
    }
    static void install(){
        for(var profile:NativeGeneratorRetrofit.profiles()){
            Block block=profile.block();
            if(fraction(profile.device())==0||block==null||block.minfo.mod!=null||block.consPower instanceof Auxiliary)continue;
            if(block.buildType==null||!NativeGeneratorRetrofit.adapted(block.buildType.get()))continue;
            ConsumePower original=block.consPower;if(original!=null&&original.buffered)continue;
            if(original!=null)block.removeConsumer(original);
            Auxiliary next=new Auxiliary(original);block.consume(next);block.reinitializeConsumers();
            block.consumesPower=true;block.hasPower=true;
        }
    }
    public static double extraPower(Building b){
        if(!EngineeringGrid.active()||b==null||!b.enabled||b.dead)return 0;
        var profile=NativeGeneratorRetrofit.profile(b);
        if(profile==null||!BlackstartFusionPolicy.nativeEnabled(profile.device())||NativeGeneratorRetrofit.rampFraction(b)>=1)return 0;
        return fraction(profile.device())*((PowerGenerator)b.block).powerProduction*60d;
    }
    static boolean waiting(Building b){return extraPower(b)>0&&(b.power==null||b.power.status<.9999f);}
    private static final class Auxiliary extends ConsumePower {
        private final ConsumePower original;
        Auxiliary(ConsumePower original){super(original==null?0:original.usage,0,false);this.original=original;}
        @Override public float requestedPower(Building b){return (original==null?0:original.requestedPower(b))+(float)(extraPower(b)/60d);}
        @Override public float efficiency(Building b){
            float nativeEfficiency=original==null?1:original.efficiency(b);
            return extraPower(b)>0?(b.power!=null&&b.power.status>=.9999f?nativeEfficiency:0):nativeEfficiency;
        }
    }
}
