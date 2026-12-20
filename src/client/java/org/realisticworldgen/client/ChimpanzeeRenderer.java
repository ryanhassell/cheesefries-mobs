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
import org.realisticworldgen.fabric.fauna.Chimpanzee;

public final class ChimpanzeeRenderer extends MobRenderer<Chimpanzee,ChimpanzeeRenderer.State,ChimpanzeeRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"chimpanzee");
    private static final Identifier STANDARD=ID.withPath("textures/entity/chimpanzee.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,rise,beat;
        public boolean answering;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public ChimpanzeeRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.43F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(Chimpanzee e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.rise=Mth.lerp(partial,e.riseO,e.rise);
        s.beat=e.rhythm+partial;
        s.answering=e.answering();
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle PACE=new Gait.Cycle(Gait.Pattern.WALK,.63F,7.6F);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,shoulder,head;
        final ModelPart[] legs,hands;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            shoulder=body.getChild("shoulder");
            head=shoulder.getChild("head");
            legs=new ModelPart[]{shoulder.getChild("arm_r"),shoulder.getChild("arm_l"),
                    body.getChild("leg_r"),body.getChild("leg_l")};
            hands=new ModelPart[]{legs[0].getChild("hand_r"),legs[1].getChild("hand_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3.5F,-5.5F,-6.8F,7,8,10,0,0,18,3);
            var shoulder=box(body,"shoulder",34,0,-4,-4.8F,-4.5F,8,8,7,0,0,-3,-5);
            var head=box(shoulder,"head",0,18,-3.5F,-3.7F,-6.4F,7,7,7,0,0,-2.8F,-2.9F);
            box(head,"ear_r",46,46,-0.25F,-1.7F,-0.9F,2,3,2,0,3.25F,-0.2F,-3.1F);
            box(head,"ear_l",54,46,-1.75F,-1.7F,-0.9F,2,3,2,0,-3.25F,-0.2F,-3.1F);
            box(head,"muzzle",28,46,-2.5F,-0.7F,-4.1F,5,4,4,0,0,1.7F,-4.7F);
            var arm_r=box(shoulder,"arm_r",20,32,-0.6F,-1.5F,-2.8F,4,7,5,0,3.5F,-2.5F,-1.4F);
            box(arm_r,"hand_r",0,46,-1.6F,0.6F,-3,3,7,4,0,1.5F,3.9F,-0.7F);
            var arm_l=box(shoulder,"arm_l",38,32,-3.4F,-1.5F,-2.8F,4,7,5,0,-3.5F,-2.5F,-1.4F);
            box(arm_l,"hand_l",14,46,-1.4F,0.6F,-3,3,7,4,0,-1.5F,3.9F,-0.7F);
            box(body,"leg_r",28,18,-1.15F,-2,-2.82F,4,8,6,0,2.3F,0,0.4F);
            box(body,"leg_l",0,32,-2.85F,-2,-2.82F,4,8,6,0,-2.3F,0,0.4F);
            return LayerDefinition.create(mesh,64,64);
        }
        // Wind up between the uneven beats. Each peak lands on its matching sound.
        private static float beat(float t,int side) {
            float pulse=0;
            int center=Mth.floor(t);
            for(int at=center-4;at<=center+4;at++) {
                if(org.realisticworldgen.fabric.fauna.DrumPattern.stroke(at)==side)pulse=Math.max(pulse,1-Math.abs(t-at)*.24F);
            }
            return pulse*pulse*(3-2*pulse);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,breath=Mth.sin(t*.13F+s.phase),rise=s.rise;
            float walk=Gait.settle(s.walkAnimationSpeed)*(1-rise);
            float rear=rise*(s.answering?.59F:.82F);
            body.xRot=-rear;
            float shift=rise*(s.answering?0:1.167F);
            body.z+=shift;
            shoulder.y-=.09F*breath;
            head.xRot=rear+.025F*breath+(1-rise)*Math.clamp(s.xRot,-23,19)*Mth.DEG_TO_RAD;
            head.yRot=Math.clamp(s.yRot,-29,29)*Mth.DEG_TO_RAD*(1-rise);
            if(s.answering)head.xRot-=rise*(.36F+.087F*Mth.sin(t*1.45F));
            for(int i=0;i<4;i++) {
                boolean arm=i<2;
                int sign=i%2==0?1:-1;
                var limb=legs[i];
                Gait.path(step,PACE.phase(s.walkAnimationPos,i,4),PACE.duty(),PACE.reach(),0,1.46F);
                float length=arm?11.5F:6,back=step.back*walk,pitch=back/length;
                float edge=arm?(pitch>0?3.7F:.3F):(pitch>0?2.82F:3.18F);
                limb.xRot=pitch;
                limb.z+=back-length*Mth.sin(pitch);
                limb.y+=length*(1-Mth.cos(pitch))-walk*step.clearance-edge*Math.abs(Mth.sin(pitch));
                if(arm) {
                    limb.y+=.09F*breath;
                    float tap=beat(s.beat,sign);
                    if(s.answering) {
                        limb.xRot+=.22F*rise;
                        limb.zRot=-sign*.42F*rise;
                        hands[i].xRot-=.66F*rise;
                    } else {
                        limb.xRot+=(.32F-.74F*tap)*rise;
                        hands[i].xRot-=(.27F-.06F*tap)*rise;
                        limb.zRot=-sign*.09F*rise*(1-tap);
                    }
                } else {
                    limb.xRot+=rear;
                    float stance=.4F-shift;
                    limb.y-=Mth.sin(rear)*stance;
                    limb.z+=Mth.cos(rear)*stance-.4F;
                }
            }
        }
    }
}
