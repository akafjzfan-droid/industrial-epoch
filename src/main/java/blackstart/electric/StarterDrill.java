package blackstart.electric;
import arc.graphics.g2d.Draw;
import arc.util.io.*;
import blackstart.steam.SteamArt;
import mindustry.type.Item;
import mindustry.world.blocks.production.Drill;
public class StarterDrill extends Drill {
 public StarterDrill(String name){super(name);size=2;tier=2;drillTime=300;hasPower=true;consumePower(1);drawMineItem=false;drawSpinSprite=false;alwaysUnlocked=true;canOverdrive=false;buildType=StarterDrillBuild::new;}
 @Override public void load(){super.load();SteamArt.bind(this);}
 public class StarterDrillBuild extends DrillBuild {
  public long mined;
  @Override public void offload(Item item){super.offload(item);mined++;ElectricChapter.mined(this,item);}
  @Override public void draw(){Draw.reset();Draw.rect(region,x,y,size*8,size*8);}
  @Override public byte version(){return 1;}
  @Override public void write(Writes w){super.write(w);w.l(mined);}
  @Override public void read(Reads r,byte rev){super.read(r,rev);mined=r.l();if(rev!=1||mined<0)throw new IllegalArgumentException("invalid starter drill state");}
 }
}
