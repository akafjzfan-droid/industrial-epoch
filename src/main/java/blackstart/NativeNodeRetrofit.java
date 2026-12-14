package blackstart;

import arc.func.Prov;
import arc.scene.ui.layout.Table;
import arc.util.Log;
import mindustry.content.Blocks;
import mindustry.gen.Building;
import mindustry.world.Block;
import mindustry.world.blocks.power.PowerNode;

/** Adds a configuration panel without changing native wires, config types or save bytes. */
public final class NativeNodeRetrofit {
    private NativeNodeRetrofit(){}
    public static void install(){
        for(Block block:new Block[]{Blocks.powerNode,Blocks.powerNodeLarge,Blocks.surgeTower}){
            if(!(block instanceof PowerNode node) || block.minfo.mod!=null)continue;
            Prov<Building> original=block.buildType;
            if(original instanceof Factory f && f.node==node)continue;
            if(original==null || original.getClass().getNestHost()!=Block.class
                || original.get().getClass()!=PowerNode.PowerNodeBuild.class){
                Log.warn("[bs] native zone adapter skipped foreign factory: @",block.name);continue;
            }
            block.buildType=new Factory(node);
        }
    }
    public static boolean adapted(Building b){return b instanceof NodeBuild;}
    private static final class Factory implements Prov<Building>{
        final PowerNode node;Factory(PowerNode node){this.node=node;}
        public Building get(){return new NodeBuild(node);}
    }
    private static final class NodeBuild extends PowerNode.PowerNodeBuild{
        NodeBuild(PowerNode node){node.super();}
        @Override public void configured(mindustry.gen.Unit player,Object value){
            if(value instanceof Integer position){
                Building peer=mindustry.Vars.world==null?null:mindustry.Vars.world.build(position);
                if(peer!=null&&!power.links.contains(position)&&RealisticLineDamage.blocked(this,peer,false))return;
            }else if(value instanceof arc.math.geom.Point2[] points){
                var kept=new java.util.ArrayList<arc.math.geom.Point2>();
                for(var point:points){Building peer=mindustry.Vars.world==null?null:mindustry.Vars.world.build(tileX()+point.x,tileY()+point.y);
                    if(peer==null||!RealisticLineDamage.blocked(this,peer,false))kept.add(point);}
                value=kept.toArray(arc.math.geom.Point2[]::new);
            }
            super.configured(player,value);
        }
        @Override public void buildConfiguration(Table table){super.buildConfiguration(table);NativeZoneUi.addEntry(table,this);EngineeringUi.addEntry(table,this);}
    }
}
