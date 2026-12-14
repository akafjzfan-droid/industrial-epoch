package blackstart.industry;

import arc.math.Angles;
import arc.math.Mathf;
import mindustry.entities.Effect;

/**
 * Reuses vanilla casing Effects. Their first visible rect is offset by
 * 2 world units along the ejection side, so the event origin is compensated.
 */
public final class CasingFx {
    /** sideSign +1 ejects toward local negative side; -1 toward positive. */
    public static void spawn(Effect effect,float x,float y,float rotation,float forward,float side,float sideSign){
        float rot=rotation*sideSign;
        int i=-Mathf.sign(rot);
        float ox=Angles.trnsx(Math.abs(rot)+90f,2f*i);
        float oy=Angles.trnsy(Math.abs(rot)+90f,2f*i);
        float px=x+Angles.trnsx(rotation,forward,side);
        float py=y+Angles.trnsy(rotation,forward,side);
        effect.at(px-ox,py-oy,rot);
    }
    private CasingFx(){}
}
