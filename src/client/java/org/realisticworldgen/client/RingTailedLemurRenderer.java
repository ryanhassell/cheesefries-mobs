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
import org.realisticworldgen.fabric.fauna.RingTailedLemur;

public final class RingTailedLemurRenderer extends MobRenderer<RingTailedLemur,RingTailedLemurRenderer.State,RingTailedLemurRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"ring_tailed_lemur");
    private static final Identifier STANDARD=ID.withPath("textures/entity/ring_tailed_lemur.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,sit,signal;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public RingTailedLemurRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.34F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return STANDARD;}
    @Override public void extractRenderState(RingTailedLemur e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.sit=Mth.lerp(partial,e.sitO,e.sit);
        s.signal=Mth.lerp(partial,e.signalO,e.signal);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle PACE=new Gait.Cycle(Gait.Pattern.TROT,.56F,5.8F);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,head,earR,earL,flag,tail,tip;
        final ModelPart[] legs;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");head=body.getChild("head");
            earR=head.getChild("ear_r");earL=head.getChild("ear_l");
            flag=body.getChild("flag");tail=flag.getChild("tail");tip=tail.getChild("tip");
            legs=new ModelPart[]{body.getChild("arm_r"),body.getChild("arm_l"),
                    body.getChild("leg_r"),body.getChild("leg_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3.5F,-4,-9.5F,7,7,12,0,0,14,3.5F);
            var head=box(body,"head",14,19,-3.5F,-3.2F,-5.4F,7,6,7,0.14F,0,-2,-8);
            box(head,"muzzle",34,48,-1.5F,-0.58F,-3.45F,3,2,4,0,0,1.35F,-3.9F);
            box(head,"ear_r",48,48,-0.75F,-2.52F,-0.5F,2,3,1,0,2.9F,-2.38F,-1.4F);
            box(head,"ear_l",54,48,-1.25F,-2.52F,-0.5F,2,3,1,0,-2.9F,-2.38F,-1.4F);
            box(body,"arm_r",52,35,-1.15F,-1,-1.58F,2,10,3,0,2.45F,1,-7.5F);
            box(body,"arm_l",0,48,-0.85F,-1,-1.58F,2,10,3,0,-2.45F,1,-7.5F);
            box(body,"leg_r",38,0,-1.5F,-2,-2.4F,3,12,4,0,2.5F,0,-0.1F);
            box(body,"leg_l",0,19,-1.5F,-2,-2.4F,3,12,4,0,-2.5F,0,-0.1F);
            var flag=box(body,"flag",0,35,-1.5F,-1.5F,-0.85F,3,3,10,0.14F,0,-2,1);
            var tail=box(flag,"tail",26,35,-1.5F,-1.5F,-0.3F,3,3,10,0,0,0,8.5F);
            box(tail,"tip",10,48,-1,-1,-0.65F,2,2,10,0,0,0,9);
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,seat=s.sit*s.sit*(3-2*s.sit),stand=1-seat;
            float walk=Gait.settle(s.walkAnimationSpeed)*stand;
            float wave=Mth.sin(t*.126F+s.phase);
            body.xRot=-62*seat*Mth.DEG_TO_RAD;
            head.xRot=(39*seat+stand*Math.clamp(s.xRot,-23,20))*Mth.DEG_TO_RAD+.023F*wave;
            head.yRot=stand*Math.clamp(s.yRot,-32,32)*Mth.DEG_TO_RAD+.06F*seat*wave;
            earR.zRot=30*Mth.DEG_TO_RAD+.1F*Math.max(0,Mth.sin(t*.21F+s.phase));
            earL.zRot=-24*Mth.DEG_TO_RAD-.09F*Math.max(0,Mth.cos(t*.14F+s.phase));
            // Bring the flag down behind the rump before settling, then curl it sideways.
            flag.xRot=(58-9*seat)*Mth.DEG_TO_RAD+stand*(.06F*wave-.13F*walk);
            tail.xRot=(25-12*seat)*Mth.DEG_TO_RAD+stand*.105F*Mth.sin(t*.126F+s.phase-.65F);
            tip.xRot=(-19+16*seat)*Mth.DEG_TO_RAD+.11F*stand*Mth.sin(t*.126F+s.phase-1.1F);
            tail.yRot=.33F*seat+.12F*stand*wave;
            tip.yRot=.4F*seat+.17F*Mth.sin(t*.126F+s.phase-.8F);
            // Raise the flag as the hands come down. The striped tip trails the sweep of the base.
            float alert=stand*stand*s.signal*s.signal*(3-2*s.signal);
            if(alert>0) {
                float beat=t*.42F+s.phase;
                head.xRot-=.16F*alert;
                earR.zRot-=.23F*alert;
                earL.zRot+=.23F*alert;
                flag.xRot=Mth.lerp(alert,flag.xRot,1.22F);
                flag.zRot=.25F*alert*Mth.sin(beat);
                tail.xRot=Mth.lerp(alert,tail.xRot,.28F);
                tail.yRot+=.19F*alert*Mth.sin(beat-.75F);
                tip.yRot+=.29F*alert*Mth.sin(beat-1.41F);
                tip.xRot-=.19F*alert;
            }
            // Pivot on the hind feet as the chest rises. The rump takes the weight near full extension.
            float lower=80*seat*Mth.DEG_TO_RAD;
            body.y=24-Math.max(3.75F,10*Mth.cos(lower)+1.6F*Mth.sin(lower)+.12F*Mth.sin(seat*Mth.PI));
            for(int i=0;i<4;i++) {
                var foot=legs[i];
                boolean arm=i<2;
                Gait.path(step,PACE.phase(s.walkAnimationPos,i,4),PACE.duty(),PACE.reach(),0,1.55F);
                float height=arm?9:10,back=Math.clamp(step.back,-1.65F,1.65F)*walk;
                float pitch=back/height;
                foot.xRot=pitch+(arm?24:-18)*seat*Mth.DEG_TO_RAD;
                foot.zRot=(i%2==0?-1:1)*(arm?75:10)*seat*Mth.DEG_TO_RAD;
                foot.z+=back-height*Mth.sin(pitch);
                float edge=arm?(pitch>0?1.58F:1.42F):(pitch>0?2.4F:1.6F);
                foot.y+=height*(1-Mth.cos(pitch))-walk*step.clearance-Math.abs(Mth.sin(pitch))*edge;
            }
        }
    }
}
