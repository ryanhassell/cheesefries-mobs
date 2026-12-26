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
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Gorilla;

public final class GorillaRenderer extends AgeableMobRenderer<Gorilla,GorillaRenderer.State,GorillaRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"gorilla");
    private static final Identifier STANDARD=ID.withPath("textures/entity/gorilla.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,rise,rest,feed,hit,beats,reach,cup;
        public boolean riding,silver;

        void drumPose(int tick,float from,float to,float partial) {
            rise=Mth.lerp(partial,from,to);
            // Lower the arms from the preceding tick's endpoint without starting another stroke.
            beats=tick+(to<from?1F:partial);
        }
    }
    private static final ModelLayerLocation INFANT=new ModelLayerLocation(ID,"infant");
    private static final Identifier YOUNG=ID.withPath("textures/entity/gorilla_infant.png");
    private static final Identifier MALE=ID.withPath("textures/entity/gorilla_silverback.png");
    static void registerLayers() {
        ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);
        ModelLayerRegistry.registerModelLayer(INFANT,Model::infant);
    }
    public GorillaRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN),false),new Model(context.bakeLayer(INFANT),true),.62F);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State s) {return s.isBaby?YOUNG:s.silver?MALE:STANDARD;}
    @Override public void extractRenderState(Gorilla e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.riding=e.isPassenger();
        s.silver=e.silverback();
        s.drumPose(e.drumming,e.riseO,e.rise,partial);
        s.rest=Mth.lerp(partial,e.foldO,e.fold);
        s.feed=Mth.lerp(partial,e.feedingO,e.feeding);
        s.reach=Mth.lerp(partial,e.reachO,e.reach);
        s.cup=Mth.lerp(partial,e.cupO,e.cup);
        s.hit=Mth.lerp(partial,e.hitO,e.hit);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }

    static final class Model extends EntityModel<State> {
        private static final Gait.Cycle STRIDE=new Gait.Cycle(Gait.Pattern.WALK,.66F,8.4F);
        private static final Gait.Cycle SMALL=new Gait.Cycle(Gait.Pattern.WALK,.7F,3.1F);
        private final Gait.Foot step=new Gait.Foot();
        final ModelPart body,chest,head;
        final ModelPart[] limbs,hands;
        final boolean young;
        Model(ModelPart root,boolean young) {
            super(root);
            this.young=young;
            body=root.getChild("body");chest=young?body:body.getChild("chest");
            head=chest.getChild("head");
            limbs=new ModelPart[]{chest.getChild("arm_r"),chest.getChild("arm_l"),
                    body.getChild("leg_r"),body.getChild("leg_l")};
            hands=young?new ModelPart[0]:new ModelPart[]{limbs[0].getChild("hand_r"),limbs[1].getChild("hand_l")};
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-5,-6.2F,-9,10,10,13,0,0,16,4);
            var chest=box(body,"chest",46,0,-6,-6.3F,-7,12,11,10,0,0,-2,-6);
            var head=box(chest,"head",90,0,-4.5F,-5,-6.6F,9,10,9,0,0,-3.2F,-5.4F);
            box(head,"brow",46,41,-4.5F,-2.5F,-1.1F,9,2,3,0.14F,0,-0.8F,-6.1F);
            box(head,"muzzle",22,41,-3.5F,-1.45F,-4.1F,7,4,5,0,0,2.2F,-5.1F);
            var arm_r=box(chest,"arm_r",48,23,-1.2F,-3,-3.5F,5,10,7,0,5,-3,-3);
            box(arm_r,"hand_r",96,23,-2.18F,-1.2F,-4.3F,5,9,6,0,1.2F,5.2F,0);
            var arm_l=box(chest,"arm_l",72,23,-3.8F,-3,-3.5F,5,10,7,0,-5,-3,-3);
            box(arm_l,"hand_l",0,41,-2.82F,-1.2F,-4.3F,5,9,6,0,-1.2F,5.2F,0);
            box(body,"leg_r",0,23,-2.25F,-3,-3.7F,5,11,7,0,3.65F,0,0.4F);
            box(body,"leg_l",24,23,-2.75F,-3,-3.7F,5,11,7,0,-3.65F,0,0.4F);
            return LayerDefinition.create(mesh,128,64);
        }
        static LayerDefinition infant() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-2.5F,-2.8F,-3,5,5,6,0,0,20,0);
            var head=box(body,"head",22,0,-2.5F,-2.55F,-3.95F,5,5,5,0.16F,0,-1,-1.45F);
            box(head,"muzzle",20,11,-1.5F,-0.5F,-2.8F,3,2,3,0,0,0.85F,-2.45F);
            box(body,"arm_r",42,0,-0.3F,-1.2F,-2.05F,2,6,3,0,2.1F,-0.8F,-1.45F);
            box(body,"arm_l",52,0,-1.7F,-1.2F,-2.05F,2,6,3,0,-2.1F,-0.8F,-1.45F);
            box(body,"leg_r",0,11,-0.7F,-0.45F,-1.2F,2,4,3,0,1.65F,0.45F,1.65F);
            box(body,"leg_l",10,11,-1.3F,-0.45F,-1.2F,2,4,3,0,-1.65F,0.45F,1.65F);
            return LayerDefinition.create(mesh,64,32);
        }
        // Project the rolled foot onto world down. Only tuck a penetrating heel, so the
        // other foot can keep swinging if the gorilla starts walking before it stands.
        private void clearHeel(ModelPart leg) {
            float c=Mth.cos(body.xRot),s=Mth.sin(body.xRot),roll=c*Mth.cos(leg.zRot);
            float sin=Mth.sin(leg.xRot),cos=Mth.cos(leg.xRot);
            float down=roll*cos-s*sin,back=-roll*sin-s*cos;
            // Both leg boxes reach 2.25 inward, 8 down, 3.7 forward and 3.3 back.
            float sole=body.y+c*leg.y-s*leg.z+2.25F*c*Math.abs(Mth.sin(leg.zRot))
                    +8*down+Math.max(-3.7F*back,3.3F*back);
            float lift=Math.max(0,sole-Gait.GROUND);
            leg.y-=c*lift;
            leg.z+=s*lift;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,breath=Mth.sin(t*.104F+s.phase);
            float rear=s.rise,rest=s.rest*(1-rear);
            float eating=s.feed*(.5F+.5F*Mth.cos(t*.24F+s.phase));
            float free=young?0:1-Math.max(Math.max(rest,rear),s.hit);
            float reach=s.reach*free,cupToMouth=s.cup*free;
            float holding=Math.min(1,reach+cupToMouth);
            float walk=Gait.settle(s.walkAnimationSpeed)*(1-Math.max(rest,rear))*(1-holding);
            head.yRot=Math.clamp(s.yRot,-22,22)*Mth.DEG_TO_RAD*(1-rear);
            head.xRot=Math.clamp(s.xRot,-18,16)*Mth.DEG_TO_RAD+.02F*breath;
            if(young&&s.riding) {
                body.y+=1.6F;
                body.xRot=-.122F+.02F*breath;
                limbs[0].xRot=-.73F;limbs[1].xRot=-.80F;
                limbs[0].zRot=-.30F;limbs[1].zRot=.30F;
                limbs[2].xRot=limbs[3].xRot=.66F;
                limbs[2].zRot=-.45F;limbs[3].zRot=.45F;
                return;
            }
            if(!young) {
                body.y+=2.42F*rest-.4F*rear;
                body.xRot=-1.274F*rear-.16F*rest;
                head.xRot=head.xRot*(1-rear)+1.117F*rear+.32F*rest+.15F*eating;
                head.xRot=head.xRot*(1-holding)+.26F*reach+(.12F+.045F*Mth.sin(t*1.05F))*cupToMouth;
                head.yRot=head.yRot*(1-holding)-.16F*reach-.09F*cupToMouth;
                chest.y-=.085F*breath;
                chest.zRot=.025F*rear*Mth.sin(s.beats*.7854F);
            }
            var cycle=young?SMALL:STRIDE;
            for(int i=0;i<4;i++) {
                var limb=limbs[i];
                boolean arm=i<2;
                float sign=(i%2==0?1:-1);
                Gait.path(step,cycle.phase(s.walkAnimationPos,i,4),cycle.duty(),cycle.reach(),0,young?.7F:1.75F);
                float back=step.back*walk;
                float length=young?(arm?4.8F:3.55F):(arm?13:8);
                float pitch=back/length;
                float edge=young?(arm?(pitch>0?2.05F:.95F):(pitch>0?1.2F:1.8F))
                        :(arm?(pitch>0?4.3F:1.7F):(pitch>0?3.7F:3.3F));
                limb.xRot=pitch;
                limb.z+=back-length*Mth.sin(pitch);
                limb.y+=length*(1-Mth.cos(pitch))-walk*step.clearance-edge*Math.abs(Mth.sin(pitch));
                if(young)continue;
                if(arm) {
                    var hand=hands[i];
                    // The knuckle corner rolls .52 units below the ground at half fold.
                    limb.y-=.52F*4*rest*(1-rest);
                    float cup=.5F+.5F*sign*Mth.cos((s.beats-6)*Mth.PI*.25F);
                    limb.y+=.085F*breath;
                    limb.xRot+=(.195F+.273F*cup)*rear+.44F*rest-(i==0?.52F*eating:s.hit*.82F);
                    limb.zRot=-sign*((.267F+.138F*cup)*rear+.39F*rest);
                    hand.xRot=(.16F-.344F*cup)*rear-.97F*rest-(i==0?1.4F*eating:.34F*s.hit);
                    hand.yRot=sign*((.577F+.301F*cup)*rear+.47F*rest+(i==0?.55F*eating:0));
                    hand.zRot=sign*(.516F+.408F*cup)*rear;
                    if(i==0&&holding>0) {
                        // One hand leaves the ground, closes over the shoot, then cups beside the muzzle.
                        // Lift the back edge of the knuckles clear as the hand rolls off the ground.
                        limb.y-=3.2F*holding*(1-holding);
                        limb.x+=.25F*cupToMouth;
                        limb.xRot-=.76F*reach+.44F*cupToMouth;
                        hand.xRot-=.25F*reach+1.23F*cupToMouth;
                        hand.yRot+=.245F*reach+.046F*cupToMouth;
                    }
                } else {
                    limb.xRot+=1.274F*rear-1.18F*rest;
                    limb.zRot=-sign*.20F*rest;
                    if(rest>0&&rest<1)clearHeel(limb);
                }
            }
        }
    }
}
