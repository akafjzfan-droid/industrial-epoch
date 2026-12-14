package blackstart;

import java.util.Arrays;

/** Orients physical lines around the existing paid, lossy path allocator. Never cancels paid flows. */
final class BidirectionalFlowSolver {
    private final DirectedFlowSolver solver=new DirectedFlowSolver();
    private int nodes,edges;
    private int[] from=new int[0],to=new int[0],color=new int[0],parent=new int[0],cursor=new int[0],stack=new int[0];
    private double[] caps=new double[0];
    private boolean[] automatic=new boolean[0];
    void begin(int n,int m){
        nodes=n;edges=m;solver.begin(n,2*m);
        if(caps.length<2*m){caps=new double[2*m];from=new int[2*m];to=new int[2*m];automatic=new boolean[m];}
        if(color.length<n){color=new int[n];parent=new int[n];cursor=new int[n];stack=new int[n];}
        Arrays.fill(caps,0,2*m,0);Arrays.fill(automatic,0,m,false);
    }
    void node(int i,double supply,double demand){solver.node(i,supply,demand);}
    void edge(int i,int a,int b,double cap,double efficiency,int tier,boolean auto){
        automatic[i]=auto;from[2*i]=a;to[2*i]=b;from[2*i+1]=b;to[2*i+1]=a;
        solver.edge(2*i,a,b,cap,efficiency,tier);solver.edge(2*i+1,b,a,auto?cap:0,efficiency,tier);
        capacity(i,cap);
    }
    void capacity(int i,double cap){directionalCapacity(i,cap,automatic[i]?cap:0);}
    void blockDirection(int i,boolean reverse){int e=2*i+(reverse?1:0);caps[e]=0;solver.capacity(e,0);}
    void directionalCapacity(int i,double forward,double reverse){
        caps[2*i]=Math.max(0,forward);caps[2*i+1]=automatic[i]?Math.max(0,reverse):0;
        solver.capacity(2*i,caps[2*i]);solver.capacity(2*i+1,caps[2*i+1]);
    }
    void prepare(){solver.prepare();}
    double request(int i){return solver.request(i);}
    double flow(int i){return solver.flow(2*i)-solver.flow(2*i+1);}
    void solve(){
        for(int i=0;i<2*edges;i++)solver.capacity(i,caps[i]);
        // A removed direction stays removed for this solve. At most 2E removals, then a DAG.
        for(int pass=0;pass<=2*edges;pass++){
            solver.solve();int remove=-1;
            for(int i=0;i<edges;i++)if(automatic[i]&&solver.flow(2*i)>1e-8&&solver.flow(2*i+1)>1e-8){
                remove=solver.flow(2*i)>=solver.flow(2*i+1)?2*i+1:2*i;break;
            }
            if(remove<0)remove=cycleEdge();
            if(remove<0)return;
            solver.capacity(remove,0);
        }
        throw new IllegalStateException("direction resolution exceeded physical edge bound");
    }
    private int cycleEdge(){
        Arrays.fill(color,0,nodes,0);Arrays.fill(parent,0,nodes,-1);Arrays.fill(cursor,0,nodes,0);
        for(int root=0;root<nodes;root++)if(color[root]==0){
            int depth=0;stack[0]=root;color[root]=1;
            while(depth>=0){
                int v=stack[depth],e=cursor[v];
                while(e<2*edges&&(from[e]!=v||solver.flow(e)<=1e-8))e++;
                cursor[v]=e+1;if(e==2*edges){color[v]=2;depth--;continue;}
                int w=to[e];if(color[w]==0){parent[w]=e;color[w]=1;stack[++depth]=w;}
                else if(color[w]==1){
                    int best=automatic[e/2]?e:-1;
                    for(int x=v;x!=w;){int pe=parent[x];if(pe<0)break;
                        if(automatic[pe/2]&&(best<0||solver.flow(pe)<solver.flow(best)))best=pe;x=from[pe];
                    }
                    if(best>=0)return best;
                }
            }
        }
        return -1;
    }
}
