package blackstart.industry.e1;

import arc.scene.ui.layout.Table;
import arc.util.io.Reads;
import arc.util.io.Writes;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Call;
import mindustry.gen.Teamc;
import mindustry.io.JsonIO;
import mindustry.type.Item;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.production.Incinerator;
import mindustry.world.blocks.storage.CoreBlock;

/** Finite terminal for treatment residue, with losses recorded in the native world Rules. */
public final class E1ResidueCell extends Block {
    public static final String RESEARCH = "residue_cell";

    public E1ResidueCell(String name){
        super(name);
        size=4;
        solid=true;
        destructible=true;
        hasItems=true;
        itemCapacity=2000;
        unloadable=true;
        replaceable=false;
        sync=true;
        alwaysUnlocked=true;
        buildType=ResidueBuild::new;
    }

    @Override public void init(){
        super.init();
        // Only the engine's own default provider can be adapted. Leave custom
        // providers on vanilla blocks and all third-party content alone.
        if(Blocks.incinerator instanceof Incinerator burner && nativeProvider(burner)){
            burner.buildType=()->burner.new IncineratorBuild(){
                @Override public boolean acceptItem(Building source,Item item){
                    return !protectedResidue(item) && super.acceptItem(source,item);
                }
            };
        }
        for(Block block:new Block[]{Blocks.coreShard,Blocks.coreFoundation,Blocks.coreNucleus,
                                     Blocks.coreBastion,Blocks.coreCitadel,Blocks.coreAcropolis}){
            if(block instanceof CoreBlock core && nativeProvider(core)){
                core.buildType=()->core.new CoreBuild(){
                    @Override public int getMaximumAccepted(Item item){
                        if(!protectedResidue(item)) return super.getMaximumAccepted(item);
                        return core.incinerateNonBuildable && !item.buildable ? 0 : storageCapacity;
                    }
                    @Override public boolean acceptItem(Building source,Item item){
                        if(!protectedResidue(item)) return super.acceptItem(source,item);
                        return items.get(item)<getMaximumAccepted(item);
                    }
                };
            }
        }
    }

    private static boolean nativeProvider(Block block){
        return block.buildType!=null && block.buildType.getClass().getNestHost()==Block.class;
    }

    private static boolean protectedResidue(Item item){
        return item==E1Materials.treatmentResidue && E1Context.industrial().enabled();
    }

    @Override public boolean canPlaceOn(Tile tile,Team team,int rotation){
        if(tile.build instanceof ResidueBuild cell && cell.items.any()) return false;
        return (Vars.state.isEditor() || E1WorldState.canUse(RESEARCH,team)) && super.canPlaceOn(tile,team,rotation);
    }

    @Override public boolean canBreak(Tile tile){
        return tile.build instanceof ResidueBuild cell && cell.items.empty() && super.canBreak(tile);
    }

    private static String ledgerKey(String worldId,Team team){
        return "blackstart-e1-residue-v1-"+worldId+"-"+team.id;
    }

    /** Null means the world or ledger is invalid. An absent entry in a valid world starts at zero. */
    public static BigInteger disposed(Team team){
        var context=E1Context.industrial();
        if(!context.enabled() || !context.valid() || team==null) return null;
        String record=Vars.state.rules.tags.get(ledgerKey(context.worldId(),team));
        if(record==null) return BigInteger.ZERO;
        if(record.isEmpty() || record.length()>1 && record.charAt(0)=='0') return null;
        for(int i=0;i<record.length();i++) if(record.charAt(i)<'0' || record.charAt(i)>'9') return null;
        return new BigInteger(record);
    }

    public class ResidueBuild extends Building {
        private boolean lastLossBlocked;

        @Override public int getMaximumAccepted(Item item){
            return item==E1Materials.treatmentResidue ? itemCapacity : 0;
        }

        @Override public boolean acceptItem(Building source,Item item){
            return item==E1Materials.treatmentResidue && (source==null || source.team==team)
                && E1WorldState.canUse(RESEARCH,team) && items.total()<itemCapacity;
        }

        @Override public void handleItem(Building source,Item item){
            if(acceptItem(source,item)) super.handleItem(source,item);
        }

        @Override public void handleStack(Item item,int amount,Teamc source){
            int accepted=Math.max(0,Math.min(acceptStack(item,amount,source),itemCapacity-items.total()));
            if(accepted>0) super.handleStack(item,accepted,source);
        }

        @Override public boolean canPickup(){
            return items.empty() && super.canPickup();
        }

        @Override public boolean canBeReplaced(Block other){
            return items.empty() && super.canBeReplaced(other);
        }

        private record Entry(String key,String total){}

        private Entry nextEntry(){
            int count=items.get(E1Materials.treatmentResidue);
            if(count<=0 || items.total()!=count) return null;
            BigInteger previous=disposed(team);
            if(previous==null) return null;
            String key=ledgerKey(E1Context.industrial().worldId(),team);
            String total=previous.add(BigInteger.valueOf(count)).toString();
            // SaveVersion.writeMeta stores JsonIO.write(rules) in one writeUTF
            // field. Check the complete proposed row, including unrelated tags.
            try(var utf=new DataOutputStream(OutputStream.nullOutputStream())){
                var proposed=Vars.state.rules.copy();
                proposed.tags.put(key,total);
                utf.writeUTF(JsonIO.write(proposed));
            }catch(IOException | RuntimeException invalid){
                return null;
            }
            return new Entry(key,total);
        }

        private boolean bookAvailable(){
            lastLossBlocked=items.any() && nextEntry()==null;
            return !lastLossBlocked;
        }

        // Damage dispatches the destruction RPC after handleDamage. Refuse to
        // discard opaque inventory or a damaged ledger on the authority.
        @Override public float handleDamage(float amount){
            if(amount>=health && !bookAvailable()) return 0f;
            return super.handleDamage(amount);
        }

        @Override public void kill(){
            if(bookAvailable()) super.kill();
        }

        @Override public void killed(){
            if(dead || tile==null || tile.build!=this) return;
            boolean host=Vars.net==null || !Vars.net.client();
            boolean changed=host && items.any();
            if(changed){
                Entry next=nextEntry();
                if(next==null){lastLossBlocked=true;return;}
                int count=items.get(E1Materials.treatmentResidue);
                Vars.state.rules.tags.put(next.key(),next.total());
                items.remove(E1Materials.treatmentResidue,count);
            }
            super.killed();
            if(changed && Vars.net!=null && Vars.net.server()) Call.setRules(Vars.state.rules);
        }

        public String description(){
            BigInteger loss=disposed(team);
            String inventory=E1WorldState.text("residue.stock",items.get(E1Materials.treatmentResidue),itemCapacity);
            String book=loss==null ? E1WorldState.text("residue.unknown") : E1WorldState.text("residue.loss",loss.toString());
            return inventory+"\n"+book+(items.any()?"\n"+E1WorldState.text("residue.unload"):"")
                +(lastLossBlocked && items.any()?"\n"+E1WorldState.text("residue.blocked"):"");
        }

        @Override public void display(Table table){
            super.display(table);
            table.row();
            table.label(this::description).width(340f).wrap().left();
        }

        @Override public void writeSync(Writes stream){
            super.writeSync(stream);
            stream.bool(lastLossBlocked);
        }

        @Override public void readSync(Reads stream,byte revision){
            super.readSync(stream,revision);
            lastLossBlocked=stream.bool();
        }
    }
}
