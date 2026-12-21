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
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Cassowary;

public final class CassowaryRenderer extends AgeableMobRenderer<Cassowary,CassowaryRenderer.State,CassowaryRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"southern_cassowary");
    private static final Identifier STANDARD=ID.withPath("textures/entity/southern_cassowary.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    private static final Identifier STRIPES=ID.withPath("textures/entity/southern_cassowary_chick.png");
    private static final ModelLayerLocation YOUNG=new ModelLayerLocation(ID,"chick");
    public static final class State extends LivingEntityRenderState {
        public float phase,guard,boom;
        public float shake=-1;
    }
    static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);
        ModelLayerRegistry.registerModelLayer(YOUNG,Model::chick);
    }
    public CassowaryRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),new Model(context.bakeLayer(YOUNG)),.42F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.isBaby?STRIPES:STANDARD;}
    @Override public void extractRenderState(Cassowary e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.guard=Mth.lerp(partial,e.shieldO,e.shield);
        s.boom=Mth.sin(Math.max(0,e.callTicks-partial)*Mth.PI/25);
        s.shake=e.shakeTicks(partial);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final boolean young;
        final ModelPart body,rump,neck,head,bill,casque,wattle_r,wattle_l,hip_r,hip_l,leg_r,leg_l,toes_r,toes_l;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            young=!body.hasChild("rump");
            rump=young?null:body.getChild("rump");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            bill=head.getChild("bill");
            casque=young?null:head.getChild("casque");
            wattle_r=young?null:neck.getChild("wattle_r");
            wattle_l=young?null:neck.getChild("wattle_l");
            hip_r=body.getChild("hip_r");
            hip_l=body.getChild("hip_l");
            leg_r=hip_r.getChild("leg_r");
            leg_l=hip_l.getChild("leg_l");
            toes_r=leg_r.getChild(young?"foot_r":"toes_r");
            toes_l=leg_l.getChild(young?"foot_l":"toes_l");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-5,-5.3F,-7.25F,10,11,16,0,0,9,0);
            box(body,"rump",52,0,-4.45F,-3.2F,-1.25F,9,9,6,0,0,-1,7);
            var neck=box(body,"neck",0,27,-2,-8.55F,-3,4,10,5,0,0,-2,-6);
            var head=box(neck,"head",38,27,-2.5F,-3.3F,-3.35F,5,5,6,0,0,-7.2F,-0.65F);
            box(head,"bill",76,27,-1.5F,-1.4F,-4.9F,3,2,5,0,0,0,-2.45F);
            box(head,"casque",60,27,-1.5F,-3.35F,-2.5F,3,4,5,0,0,-2.7F,-0.7F);
            box(neck,"wattle_r",92,27,-0.63F,-0.3F,-0.99F,1,5,2,0,1,-6.25F,-2.72F);
            box(neck,"wattle_l",98,27,-0.37F,-0.3F,-0.99F,1,5,2,0,-1,-6.25F,-2.72F);
            var hip_r=box(body,"hip_r",82,0,-1.85F,-1,-2.7F,4,9,6,0,2.75F,0,0);
            var hip_l=box(body,"hip_l",102,0,-2.15F,-1,-2.7F,4,9,6,0,-2.75F,0,0);
            var leg_r=box(hip_r,"leg_r",18,27,-1.05F,-1.3F,-1.45F,2,9,3,0,0,6.8F,0);
            var leg_l=box(hip_l,"leg_l",28,27,-0.95F,-1.3F,-1.45F,2,9,3,0,0,6.8F,0);
            var toes_r=box(leg_r,"toes_r",104,27,-1.5F,-0.87F,-2.3F,3,2,4,0,0,7.5F,0);
            var toes_l=box(leg_l,"toes_l",0,42,-1.5F,-0.87F,-2.3F,3,2,4,0,0,7.5F,0);
            box(toes_r,"alpha_r",34,42,-0.5F,-0.51F,-2.6F,1,1,3,0,-1,0.6F,-1.7F);
            box(toes_r,"long_r",14,42,-0.5F,-0.51F,-3.6F,1,1,4,0,0,0.6F,-1.7F);
            box(toes_r,"omega_r",42,42,-0.5F,-0.51F,-2.6F,1,1,3,0,1,0.6F,-1.7F);
            box(toes_l,"alpha_l",50,42,-0.5F,-0.51F,-2.6F,1,1,3,0,-1,0.6F,-1.7F);
            box(toes_l,"long_l",24,42,-0.5F,-0.51F,-3.6F,1,1,4,0,0,0.6F,-1.7F);
            box(toes_l,"omega_l",58,42,-0.5F,-0.51F,-2.6F,1,1,3,0,1,0.6F,-1.7F);
            return LayerDefinition.create(mesh,128,64);
        }
        static LayerDefinition chick() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2.5F,-2.4F,-4.3F,5,5,9,0,0,15,0);
            var neck=box(body,"neck",44,0,-1,-3.8F,-1.75F,2,5,3,0,0,-1,-3.3F);
            var head=box(neck,"head",28,0,-2,-2.8F,-2.95F,4,4,4,0,0,-2.8F,-0.2F);
            box(head,"bill",18,14,-1,-0.65F,-2.8F,2,1,3,0,0,-0.3F,-2.4F);
            var hip_r=box(body,"hip_r",54,0,-0.74F,-0.5F,-1.4F,2,4,3,0,1.35F,0.2F,0);
            var hip_l=box(body,"hip_l",0,14,-1.26F,-0.5F,-1.4F,2,4,3,0,-1.35F,0.2F,0);
            var leg_r=box(hip_r,"leg_r",10,14,-0.43F,-0.5F,-0.42F,1,6,1,0,0,3,0);
            var leg_l=box(hip_l,"leg_l",14,14,-0.57F,-0.5F,-0.42F,1,6,1,0,0,3,0);
            box(leg_r,"foot_r",28,14,-1,-0.32F,-2.05F,2,1,3,0,0,5.2F,0);
            box(leg_l,"foot_l",38,14,-1,-0.32F,-2.05F,2,1,3,0,0,5.2F,0);
            return LayerDefinition.create(mesh,64,32);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=-roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*14;
            float step=s.walkAnimationPos*(young?1.57F:.88F);
            float pace=Math.min(1,s.walkAnimationSpeed*1.75F);
            float swing=Mth.sin(step)*pace,lift=Mth.cos(step)*pace;
            float watch=Math.clamp(s.yRot,-40,40);
            float breath=Mth.sin(t*.105F);
            float chirp=young?Math.max(0,9*Mth.sin(t*.16F)-4):0;
            float pitch=(young?10:12)+breath*.8F+pace*2*Mth.cos(step*2);
            angle(body,pitch,0,swing*2);
            angle(neck,(young?-40+chirp*3:-32-12*s.guard-18*s.boom)+swing*3,watch*.65F,0);
            angle(head,(young?31+chirp*3:20+10*s.guard+12*s.boom)-s.xRot*.41F-swing*2,watch*.35F,breath*2);
            angle(bill,young?-9:-7,0,0);
            if(!young) {
                angle(casque,19,0,0);
                angle(rump,21-swing*5,breath*2,0);
                float wobble=20+26*s.boom+8*s.guard+5*swing+2*breath;
                angle(wattle_r,wobble,0,-4);
                angle(wattle_l,wobble+3,0,6);
            }
            if(s.shake>0&&s.shake<Cassowary.SHAKE_TICKS&&s.guard==0&&s.boom==0)
                shakeOff(s.shake,1-pace);
            stride(hip_r,leg_r,toes_r,1,pitch,swing,lift);
            stride(hip_l,leg_l,toes_l,-1,pitch,-swing,-lift);
            contact.settle(body);
        }
        private void shakeOff(float age,float still) {
            float fade=Math.min(1,Math.min(age/4,(Cassowary.SHAKE_TICKS-age)/7));
            float weight=still*fade*fade*(3-2*fade);
            float phase=age*(young?1.08F:.91F);
            float toss=weight*Mth.sin(phase);
            float trail=weight*Mth.sin(phase-1.25F);
            // Fold the neck a little, then let the loose feathers catch up to the head.
            neck.xRot+=.12F*weight;
            neck.zRot+=.17F*toss;
            head.zRot+=.24F*toss;
            head.yRot+=.19F*weight*Mth.sin(phase+.67F);
            if(!young) {
                rump.zRot-=.16F*trail;
                rump.xRot+=.09F*weight*Mth.cos(phase*2);
                wattle_r.zRot+=.24F*trail;
                wattle_l.zRot+=.24F*trail;
            }
        }
        private void stride(ModelPart hip,ModelPart shin,ModelPart toes,int side,float pitch,float swing,float lift) {
            float bend=Math.max(0,lift);
            float thigh=(young?-19:-26)+28*swing-13*bend;
            float knee=(young?17:28)+26*bend;
            angle(hip,thigh,0,0);
            angle(shin,knee,0,0);
            angle(toes,-pitch-thigh-knee+19*bend,side*(young?-6:-5),0);
            if(!young) {
                angle(toes.getChild(side==1?"alpha_r":"alpha_l"),0,15,0);
                angle(toes.getChild(side==1?"omega_r":"omega_l"),0,-15,0);
            }
        }
    }
}
