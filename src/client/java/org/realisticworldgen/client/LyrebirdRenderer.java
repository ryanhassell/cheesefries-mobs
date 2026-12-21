package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Lyrebird;

public final class LyrebirdRenderer extends MobRenderer<Lyrebird,LyrebirdRenderer.State,LyrebirdRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"superb_lyrebird");
    private static final Identifier STANDARD=ID.withPath("textures/entity/superb_lyrebird.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,fly,show,forage;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public LyrebirdRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.26F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Lyrebird e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.fly=Mth.lerp(partial,e.spreadO,e.spread);
        s.show=Mth.lerp(partial,e.fanO,e.fan);
        s.forage=e.forageAge(partial);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final String[] SIDES={"_r","_l"};
        final ModelPart body,head,bill,tail;
        final ModelPart[] arms,hands,legs,feet;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            bill=head.getChild("bill");
            tail=body.getChild("tail");
            arms=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l")};
            hands=new ModelPart[]{arms[0].getChild("hand_r"),arms[1].getChild("hand_l")};
            legs=new ModelPart[]{body.getChild("leg_r"),body.getChild("leg_l")};
            feet=new ModelPart[]{legs[0].getChild("foot_r"),legs[1].getChild("foot_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2.5F,-2.6F,-5,5,5,10,0,0,17.5F,0);
            var head=box(body,"head",82,15,-2,-2.6F,-3.75F,4,4,5,0,0,-1.5F,-4.25F);
            box(head,"bill",44,36,-1,-0.56F,-2.89F,2,1,3,0,0,0.35F,-3.35F);
            var arm_r=box(body,"arm_r",34,15,-0.19F,-0.5F,0,4,1,8,0.11F,2.5F,-2.18F,-3.5F);
            var arm_l=box(body,"arm_l",58,15,-3.81F,-0.5F,0,4,1,8,0.11F,-2.5F,-2.18F,-3.5F);
            box(arm_r,"hand_r",52,28,-0.2F,-0.5F,0.18F,9,1,4,0,3.65F,0.9F,0);
            box(arm_l,"hand_l",78,28,-8.8F,-0.5F,0.18F,9,1,4,0,-3.65F,0.9F,0);
            var leg_r=box(body,"leg_r",44,28,-0.5F,-0.55F,-0.5F,1,5,1,0.08F,1.51F,1.5F,0.5F);
            var leg_l=box(body,"leg_l",48,28,-0.5F,-0.55F,-0.5F,1,5,1,0.08F,-1.51F,1.5F,0.5F);
            box(leg_r,"foot_r",0,36,-1,-0.37F,-2.95F,2,1,4,0,0,4.37F,0);
            box(leg_l,"foot_l",12,36,-1,-0.37F,-2.95F,2,1,4,0,0,4.37F,0);
            var tail=box(body,"tail",104,28,-1.5F,-0.5F,-0.61F,3,1,4,0,0,-0.5F,4.14F);
            box(tail,"fan",30,0,-2.5F,0,-0.57F,5,0,13,0,0,-0.22F,1.16F);
            box(tail,"fan_r",66,0,-2,0,-0.6F,4,0,13,0,0.47F,0.07F,1.1F);
            box(tail,"fan_l",0,15,-2,0,-0.6F,4,0,13,0,-0.47F,0.14F,1.1F);
            var shaft_r=box(tail,"shaft_r",100,15,-0.5F,-0.5F,-0.62F,1,1,7,0,1.12F,0.17F,0.66F);
            var shaft_l=box(tail,"shaft_l",0,28,-0.5F,-0.5F,-0.62F,1,1,7,0,-1.12F,0.17F,0.66F);
            var hook_r=box(shaft_r,"hook_r",16,28,-0.5F,-0.5F,-0.21F,1,1,6,0.04F,0,0,6.18F);
            var hook_l=box(shaft_l,"hook_l",30,28,-0.5F,-0.5F,-0.21F,1,1,6,0.04F,0,0,6.18F);
            box(hook_r,"curl_r",24,36,-0.5F,-0.5F,-0.21F,1,1,4,0,0,0,5.58F);
            box(hook_l,"curl_l",34,36,-0.5F,-0.5F,-0.21F,1,1,4,0,0,0,5.58F);
            return LayerDefinition.create(mesh,128,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,p=s.phase,fly=s.fly;
            float show=s.show*s.show*(3-2*s.show)*(1-fly);
            float step=s.walkAnimationPos*2.41F;
            float walk=Gait.settle(s.walkAnimationSpeed)*(1-fly)*(1-show);
            float flap=t*.53F+p,stroke=Mth.sin(flap);
            float quiver=Mth.sin(t*1.15F+p)*show;
            float look=Math.clamp(s.yRot,-48,48)*Mth.DEG_TO_RAD;
            float bob=walk*.13F*Mth.sin(2*step)+.041F*Mth.sin(.22F*t+p);
            float nod=Math.max(0,Mth.sin(t*.24F+p))*show;
            body.y+=Mth.lerp(fly,bob+.27F*nod,.29F*Mth.sin(flap-.6F));
            head.yRot=look+.11F*Mth.cos(.36F*t+p)*show;
            head.xRot=.157F+.12F*walk*Mth.sin(step)+Math.clamp(s.xRot,-18,18)*Mth.DEG_TO_RAD*(1-show)
                    +.55F*nod;
            bill.xRot=.157F+.085F*quiver;
            tail.xRot=Mth.lerp(show,-.01745F,2.014F)+.051F*quiver;
            tail.yRot=.08F*walk*Mth.sin(step)+.07F*quiver;
            tail.getChild("fan").xRot=.105F+.244F*show;
            for(String side:SIDES) {
                float sign=side.equals("_r")?1:-1;
                var vane=tail.getChild("fan"+side);
                vane.xRot=.06981F+.279F*show+.04F*quiver;
                vane.yRot=sign*(.06981F+.349F*show);
                var shaft=tail.getChild("shaft"+side);
                var hook=shaft.getChild("hook"+side);
                var curl=hook.getChild("curl"+side);
                shaft.xRot=.01745F+.122F*show;
                shaft.yRot=sign*(.17453F+.6283F*show+.037F*quiver);
                hook.xRot=.384F+.1396F*show;
                hook.yRot=-sign*(.244F+.384F*show);
                curl.xRot=-1.0647F+1.536F*show+.11F*quiver;
                curl.yRot=sign*(.384F+.611F*show);
            }
            for(int i=0;i<2;i++) {
                float sign=i==0?1:-1;
                float wave=sign*Mth.sin(step)*walk,lift=Math.max(0,-sign*Mth.cos(step))*walk;
                arms[i].zRot=sign*Mth.lerp(fly,1.466F-.14F*show+.13F*quiver,-.226F-.66F*stroke);
                arms[i].yRot=-sign*fly*.041F*(1+stroke);
                hands[i].y-=.9F*fly;
                hands[i].yRot=-sign*Mth.lerp(fly,1.518F-.14F*.77F*show,.155F-.048F*stroke);
                hands[i].zRot=sign*fly*(.164F+.31F*Mth.cos(flap-1.27F));
                legs[i].xRot=Mth.lerp(fly,.37F*wave,.96F+.08F*stroke);
                feet[i].xRot=-legs[i].xRot+.17F*fly;
                legs[i].y+=(1-fly)*(17.5F-body.y+4.37F*(1-Mth.cos(.37F*wave))-.66F*lift);
            }
            if(s.forage>0&&s.fly==0&&s.show==0&&s.walkAnimationSpeed<=.01F)forage(s.forage);
        }

        private static float ease(float t) {
            t=Math.clamp(t,0,1);
            return t*t*(3-2*t);
        }

        private void forage(float age) {
            // Lift and reach, rake back with the foot planted, then inspect the exposed spot.
            float reach=ease(age/6),pull=ease((age-7)/5),settle=ease((age-12)/5);
            float rake=-.46F*reach+.98F*pull-.52F*settle;
            float lift=ease(age/3)-ease((age-4)/3)+ease((age-12)/2)-ease((age-14)/3);
            float inspect=reach-ease((age-23)/(Lyrebird.FORAGE_TICKS-23));
            float peck=ease((age-17)/5)-ease((age-23)/7);
            head.yRot*=1-inspect;
            head.zRot=.24F*(reach-ease((age-12)/5));
            head.xRot=Mth.lerp(peck,Mth.lerp(inspect,head.xRot,.53F),1.31F);
            head.y+=.94F*peck;
            float drop=(18.3F-body.y)*peck;
            body.y+=drop;
            legs[0].xRot=rake;
            feet[0].xRot=-rake;
            legs[0].y=19-body.y+4.37F*(1-Mth.cos(rake))-.92F*lift;
            legs[1].y-=drop;
        }
    }
}
