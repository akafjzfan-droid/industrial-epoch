package blackstart.industry;

import arc.math.Mathf;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.gen.EntityMapping;
import mindustry.gen.TankUnit;

/** Per-unit track phase + stable custom save entity id. */
public class EnemyTankEntity extends TankUnit {
    public static final String MAPPING_NAME="blackstart-light-track-enemy-entity";
    private static int mappedId=-1;
    public static synchronized int ensureRegistered(){
        if(mappedId<0)mappedId=EntityMapping.register(MAPPING_NAME,EnemyTankEntity::create);
        return mappedId;
    }
    public static EnemyTankEntity create(){return new EnemyTankEntity();}

    public float trackPhase;
    @Override public int classId(){return ensureRegistered();}

    @Override public void update(){
        super.update();
        float forward=vel.x*Mathf.cosDeg(rotation)+vel.y*Mathf.sinDeg(rotation);
        if(Math.abs(forward)>.01f)trackPhase+=forward*Time.delta*.12f;
    }

    private static final byte FORMAT=1;
    @Override public void write(Writes writes){
        super.write(writes);
        writes.b(FORMAT);
        writes.f(trackPhase);
    }
    @Override public void read(Reads reads){
        super.read(reads);
        reads.b(); // format version; future tolerant read lives here
        trackPhase=reads.f();
    }
}
