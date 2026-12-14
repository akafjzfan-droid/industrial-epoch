package blackstart.industry.e1;

import mindustry.content.TechTree.TechNode;
import mindustry.type.ItemStack;

/** Display-only nodes: research costs and completion live in the current world's authority. */
public final class E1TechTree {
    private static TechNode root;
    private static TechNode wireworks;
    private static TechNode ceramicKiln;
    private static final java.util.Map<TechNode,String> keys=new java.util.IdentityHashMap<>();

    private E1TechTree() {}

    public static void install() {
        if (root != null) return;
        if (E1Content.wire == null || E1Content.wireworks == null || E1Content.ceramicKiln == null) {
            throw new IllegalStateException("E1 content must be loaded before its display tree");
        }
        // Empty native requirements avoid TechNode's global finishedRequirements persistence.
        // These nodes are deliberately not added to TechTree.roots or any existing campaign tree.
        root = new TechNode(null, E1Content.wire, new ItemStack[0]);
        wireworks = new TechNode(root, E1Content.wireworks, new ItemStack[0]);
        ceramicKiln = new TechNode(root, E1Content.ceramicKiln, new ItemStack[0]);
        keys.put(wireworks,"wireworks");keys.put(ceramicKiln,"ceramic_kiln");
        TechNode roller=new TechNode(wireworks,E1Content.roller,new ItemStack[0]);keys.put(roller,"roller");
        TechNode gears=new TechNode(wireworks,E1Content.gearworks,new ItemStack[0]);keys.put(gears,"gearworks");
        keys.put(new TechNode(gears,E1Content.remelter,new ItemStack[0]),"remelter");
        keys.put(new TechNode(roller,E1Content.pump,new ItemStack[0]),"pump");
        keys.put(new TechNode(roller,E1Content.drill,new ItemStack[0]),"drill");
        var parents=new java.util.HashMap<String,TechNode>();
        keys.forEach((node,key)->parents.put(key,node));
        for (var spec : E1Materials.allNodes()) {
            TechNode parent=parents.getOrDefault(spec.parents().get(0),root);
            TechNode display=new TechNode(parent,spec.block(),new ItemStack[0]);
            keys.put(display,spec.key());
            parents.put(spec.key(),display);
        }
    }

    public static TechNode root() { return root; }

    static String key(TechNode node) {
        return keys.get(node);
    }
    static String parentText(String key){
        var names=new java.util.ArrayList<String>();for(String p:E1WorldState.researchParents(key)){
            if(p.equals("motor_existing"))names.add(blackstart.electric.ElectricContent.bench.localizedName);
            else if(p.equals("legacy-brick-kiln"))names.add(blackstart.industry.IndustrialContent.brickKiln.localizedName);
            else for(var e:keys.entrySet())if(e.getValue().equals(p))names.add(e.getKey().content.localizedName);
        }return String.join(" + ",names);
    }
}
