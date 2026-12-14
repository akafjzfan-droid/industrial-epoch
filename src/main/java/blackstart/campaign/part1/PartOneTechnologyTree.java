package blackstart.campaign.part1;

import arc.struct.ObjectMap;
import blackstart.electric.ElectricContent;
import blackstart.industry.IndustrialContent;
import blackstart.process.ProcessContent;
import blackstart.steam.SteamContent;
import mindustry.content.Blocks;
import mindustry.content.TechTree;
import mindustry.ctype.UnlockableContent;
import mindustry.type.ItemStack;
import mindustry.world.Block;

/** Display topology only. Research, goals and native build admission retain their existing authorities. */
public final class PartOneTechnologyTree{
    private static final ObjectMap<UnlockableContent,TechTree.TechNode> entries=new ObjectMap<>();
    private static final TechTree.TechNode[] paid=new TechTree.TechNode[6];
    private PartOneTechnologyTree(){}

    private static TechTree.TechNode add(TechTree.TechNode parent,UnlockableContent content){
        if(entries.containsKey(content))return entries.get(content);
        var canonical=content.techNode;
        int research=content instanceof Block block?PartOnePolicy.researchIndex(block):-1;
        var node=new TechTree.TechNode(parent,content,research<0?new ItemStack[0]:PartOneResearch.cost(research));
        node.planet=PartOneCampaign.planet;
        // Native material Research objectives and partial receipts are not campaign requirements.
        node.objectives.clear();
        entries.put(content,node);
        if(canonical!=null)content.techNode=canonical;
        return node;
    }
    public static TechTree.TechNode build(){
        entries.clear();
        var root=TechTree.nodeRoot("iron-wall-early",PartOneCampaign.planet,()->{});
        root.planet=PartOneCampaign.planet;entries.put(PartOneCampaign.planet,root);
        var mission=add(root,PartOneCampaign.missions[0]);
        add(add(mission,PartOneCampaign.missions[1]),PartOneCampaign.missions[2]);
        var start=add(root,Blocks.coreShard);
        add(add(start,Blocks.mechanicalDrill),Blocks.pneumaticDrill);
        add(start,Blocks.graphitePress);
        var logistics=add(start,Blocks.conveyor);
        for(var block:new Block[]{Blocks.junction,Blocks.router,Blocks.distributor,Blocks.sorter,Blocks.invertedSorter,Blocks.overflowGate,Blocks.underflowGate,Blocks.itemBridge})add(logistics,block);
        var liquid=add(add(start,Blocks.mechanicalPump),Blocks.conduit);
        for(var block:new Block[]{Blocks.liquidJunction,Blocks.liquidRouter,Blocks.bridgeConduit,Blocks.liquidContainer,Blocks.liquidTank})add(liquid,block);
        add(add(start,Blocks.duo),Blocks.scatter);add(add(start,Blocks.copperWall),Blocks.copperWallLarge);
        var groups=PartOnePolicy.researchBlocks();
        paid[0]=add(root,groups[0][0]);paid[1]=add(paid[0],groups[1][0]);paid[2]=add(paid[0],groups[2][0]);
        paid[3]=add(paid[1],groups[3][0]);paid[4]=add(paid[2],groups[4][0]);paid[5]=add(paid[4],groups[5][0]);
        for(int i=1;i<groups[5].length;i++)add(paid[5],groups[5][i]);
        var water=add(mission,SteamContent.conditioner);var boiler=add(water,SteamContent.boiler);
        var workshop=add(boiler,SteamContent.workshop);var assembly=add(workshop,SteamContent.assembly);
        var frame=add(assembly,SteamContent.generatorFrame);var dynamo=add(frame,ElectricContent.dynamo);
        var bench=add(dynamo,ElectricContent.bench);add(bench,ElectricContent.drill);
        if(ProcessContent.winder!=null)add(bench,ProcessContent.winder);
        add(add(mission,Blocks.powerNode),Blocks.powerNodeLarge);
        for(var block:new Block[]{Blocks.combustionGenerator,Blocks.battery,Blocks.kiln,Blocks.siliconSmelter,Blocks.incinerator})add(dynamo,block);
        // The catalog is the coverage authority; future admitted blocks cannot silently disappear.
        for(var block:PartOnePolicy.catalog())if(!entries.containsKey(block))add(root,block);
        return root;
    }
    public static TechTree.TechNode paid(int index){return paid[index];}
    public static int research(TechTree.TechNode node){return node.content instanceof Block b?PartOnePolicy.researchIndex(b):-1;}
    public static boolean complete(TechTree.TechNode node){
        int research=research(node);if(research>=0)return PartOneResearch.known(research);
        if(node.content instanceof Block b)return PartOnePolicy.access(b).allowed();
        for(int i=0;i<PartOneCampaign.missions.length;i++)if(node.content==PartOneCampaign.missions[i])return PartOneCampaign.canEnter(i);
        return true;
    }
    public static String reason(TechTree.TechNode node){
        int research=research(node);if(research>=0){
            var access=PartOnePolicy.access((Block)node.content);
            if(access.reason().equals("record"))return PartOneUi.tr("tree.access.record");
            String reason=PartOneGuidance.researchReason(research);
            return access.reason().equals("map-ban")?reason+"\n"+PartOneUi.tr("tree.access.map-ban"):reason;
        }
        if(node.content instanceof Block b)return PartOneUi.tr("tree.access."+PartOnePolicy.access(b).reason());
        for(int i=0;i<PartOneCampaign.missions.length;i++)if(node.content==PartOneCampaign.missions[i])return PartOneUi.tr(PartOneCampaign.canEnter(i)?"tree.mission-open":"tree.mission-locked",i);
        return PartOneUi.tr("tree.root");
    }
    public static String condition(TechTree.TechNode node){
        int research=research(node);
        if(research>=0){
            java.util.StringJoiner out=new java.util.StringJoiner(" · ");
            int parents=PartOneResearch.prerequisites(research);for(int i=0;i<6;i++)if((parents&(1<<i))!=0)out.add(PartOneGuidance.technology(i));
            return PartOneUi.tr("tree.parents",parents==0?PartOneUi.tr("tree.no-parents"):out.toString());
        }
        if(node.content instanceof Block block){
            if(block==Blocks.incinerator)return PartOneUi.tr("tree.condition.waste");
            if(block==ProcessContent.winder)return PartOneUi.tr("tree.condition.winding");
            for(var b:ElectricContent.blocks())if(b==block)return PartOneUi.tr("tree.condition.electric");
            for(var b:SteamContent.blocks())if(b==block)return PartOneUi.tr("tree.condition.steam");
            if(block==Blocks.powerNode||block==Blocks.powerNodeLarge)return PartOneUi.tr("tree.condition.steam");
            for(var b:new Block[]{Blocks.combustionGenerator,Blocks.battery,Blocks.kiln,Blocks.siliconSmelter})if(b==block)return PartOneUi.tr("tree.condition.first-power");
            return PartOneUi.tr("tree.condition.start");
        }
        return reason(node);
    }
}
