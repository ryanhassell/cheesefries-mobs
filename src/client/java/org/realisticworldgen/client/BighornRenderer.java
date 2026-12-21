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
import net.minecraft.world.level.block.SnowLayerBlock;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Bighorn;

import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.CliffGrazer;

public final class BighornRenderer extends MobRenderer<Bighorn,BighornRenderer.State,BighornRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"bighorn_sheep");
    private static final Identifier TEXTURE=ID.withPath("textures/entity/bighorn_sheep.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");

    public static final class State extends LivingEntityRenderState {
        public float phase,lick,rear,struck;
        public float crop=-1;
        public boolean ram,layered;
        public CliffGrazer.Work work=CliffGrazer.Work.STAND;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public BighornRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.45F);
    }
    @Override protected void scale(State state,com.mojang.blaze3d.vertex.PoseStack stack) {
        stack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return TEXTURE;}
    @Override public void extractRenderState(Bighorn e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.phase=MobAnimations.individual(e.getUUID());
        s.work=e.working();
        s.crop=e.cropTicks(partial);
        s.ram=e.male()&&!e.isBaby();
        s.lick=Mth.lerp(partial,e.lickO,e.lick);
        s.layered=s.lick>0&&e.getInBlockState().getBlock() instanceof SnowLayerBlock;
        s.rear=Mth.lerp(partial,e.rearO,e.rear);
        s.struck=Math.max(e.struck,e.struckO);
    }
    static final class Model extends EntityModel<State> {
        final ModelPart body,neck,head,muzzle,crest_l,crest_r,bend_l,bend_r,tip_l,tip_r,front_l,front_r,back_l,back_r,tail,ear_l,ear_r;
        Model(ModelPart root) {
            super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            body=root.getChild("body");
            neck=body.getChild("neck");
            head=neck.getChild("head");
            muzzle=head.getChild("muzzle");
            crest_l=head.getChild("crest_l");
            crest_r=head.getChild("crest_r");
            bend_l=crest_l.getChild("bend_l");
            bend_r=crest_r.getChild("bend_r");
            tip_l=bend_l.getChild("tip_l");
            tip_r=bend_r.getChild("tip_r");
            front_l=body.getChild("front_l");
            front_r=body.getChild("front_r");
            back_l=body.getChild("back_l");
            back_r=body.getChild("back_r");
            tail=body.getChild("tail");
            ear_l=head.getChild("ear_l");
            ear_r=head.getChild("ear_r");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-4,-4,-7,8,8,15,0,0,13,0);
            var neck=box(body,"neck",0,23,-3.5F,-5,-5,7,7,6,0,0,-1,-5);
            var head=box(neck,"head",26,23,-3,-4.8F,-5,6,6,6,0.08F,0,-3,-3);
            box(head,"muzzle",14,57,-2,-1.36F,-3.1F,4,3,3,0,0,-0.5F,-4.6F);
            var crest_l=box(head,"crest_l",32,36,-2.3F,-2.7F,-1.4F,3,3,6,0,-2.7F,-3.6F,-3);
            var crest_r=box(head,"crest_r",0,48,-0.7F,-2.7F,-1.4F,3,3,6,0,2.7F,-3.6F,-3);
            var bend_l=box(crest_l,"bend_l",18,48,-1.4F,-1.6F,-0.75F,2,6,3,0,-1.3F,-0.4F,4);
            var bend_r=box(crest_r,"bend_r",28,48,-0.6F,-1.6F,-0.75F,2,6,3,0,1.3F,-0.4F,4);
            box(bend_l,"tip_l",38,48,-1.7F,-0.5F,-4.4F,2,2,5,0,-0.4F,4,1);
            box(bend_r,"tip_r",0,57,-0.3F,-0.5F,-4.4F,2,2,5,0,0.4F,4,1);
            box(body,"front_l",12,36,-1,-0.4F,-1.5F,2,9,3,0,-2.44F,2.4F,-5);
            box(body,"front_r",22,36,-1,-0.4F,-1.5F,2,9,3,0,2.44F,2.4F,-5);
            box(body,"back_l",50,23,-1.5F,-0.4F,-1.5F,3,9,3,0,-2.34F,2.4F,5.85F);
            box(body,"back_r",0,36,-1.5F,-0.4F,-1.5F,3,9,3,0,2.34F,2.4F,5.85F);
            box(body,"tail",28,57,-1,0,-0.3F,2,3,2,0,0,-3.7F,7.1F);
            box(head,"ear_l",26,29,-3,0,-.5F,3,2,1,0,-2.5F,-3,-1);
            box(head,"ear_r",26,29,0,0,-.5F,3,2,1,0,2.5F,-3,-1);
            return LayerDefinition.create(mesh,64,64);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+41*s.phase;
            float step=Mth.sin(.68F*s.walkAnimationPos)*Math.min(1,s.walkAnimationSpeed*1.55F);
            float lick=s.lick, rear=s.rear;
            boolean cropping=s.crop>=0&&s.crop<Bighorn.CROP_TICKS&&s.work==CliffGrazer.Work.STAND
                    &&lick==0&&rear==0&&s.struck==0;
            step*=cropping?0:1-lick;
            float brace=s.work==CliffGrazer.Work.CHARGE?1:0;
            float climb=s.work==CliffGrazer.Work.CLIMB?1:0;
            float breath=Mth.sin(.106F*t);
            float flick=Math.max(0,Mth.sin(.12F*t)-.78F)*4.5F;
            crest_l.visible=crest_r.visible=!s.isBaby;
            bend_l.visible=bend_r.visible=s.ram;
            ear_l.visible=ear_r.visible=!s.ram;
            if(s.isBaby) {
                head.xScale=head.yScale=head.zScale=1.16F;
                head.y-=.45F;
                muzzle.zScale=.75F;
            }
            if(!s.ram) {
                crest_l.xScale=crest_r.xScale=.5F;
                crest_l.yScale=crest_r.yScale=.48F;
                crest_l.zScale=crest_r.zScale=.72F;
            }
            angle(crest_l,s.ram?0:-27,0,0);
            angle(crest_r,s.ram?0:-27,0,0);
            angle(tip_l,22,0,0);
            angle(tip_r,22,0,0);
            angle(ear_l,0,14,19+12*flick);
            angle(ear_r,0,-14,-19);
            angle(body,11*rear-4*brace+1.25F*step,0,1.5F*step);
            // A salt pile uses snow's shape. Its visible top is one eighth above the collision plane.
            float dip=(s.layered?.45F:2.45F)*lick;
            body.y+=dip-1.05F*rear;
            angle(neck,-2-64*lick+10*rear-23*brace+breath+4*climb,0,0);
            angle(head,-9-18*lick-19*brace+16*s.struck+2*step+lick*2*Mth.sin(.39F*t),
                    Math.clamp(s.yRot,-25,25)*(1-lick)*(1-brace),3*s.struck);
            angle(muzzle,lick*3*Mth.sin(.54F*t),0,0);
            angle(front_l,(24+7*climb)*step-30*rear+13*lick,0,0);
            angle(front_r,-(24+7*climb)*step-26*rear-13*lick,0,0);
            angle(back_l,-22*step-11*rear+8*lick,0,0);
            angle(back_r,22*step-11*rear-8*lick,0,0);
            if(lick>0) {
                // The shoulders sink between the legs. Keep the braced hooves on the ledge.
                float front=dip+braceDrop(13*lick),back=dip+braceDrop(8*lick);
                front_l.y-=front;
                front_r.y-=front;
                back_l.y-=back;
                back_r.y-=back;
            }
            angle(tail,-16-32*flick,7*step,0);
            if(cropping)crop(s.crop);
        }
        private void crop(float t) {
            // Reach between the blades, tug three times, then finish chewing with the head lifted.
            float down=ease(t/11)*ease((46-t)/10);
            float pluck=t>11&&t<35?Mth.sin((t-11)*Mth.PI/8):0;
            float tug=pluck*pluck;
            float chew=ease((t-12)/4)*ease((Bighorn.CROP_TICKS-t)/5)*Mth.sin(t*1.08F);
            float dip=down*(1.65F-.28F*tug);
            body.y+=dip;
            front_l.y-=dip;
            front_r.y-=dip;
            back_l.y-=dip;
            back_r.y-=dip;
            neck.y+=down*(.95F-.45F*tug);
            neck.z-=down*(1.35F-.5F*tug);
            neck.xRot=Mth.lerp(down,neck.xRot,(50-5*tug)*Mth.DEG_TO_RAD);
            head.xRot=Mth.lerp(down,head.xRot,(19-4*tug)*Mth.DEG_TO_RAD);
            head.yRot=Mth.lerp(down,head.yRot,6*Mth.sin(.26F*t)*Mth.DEG_TO_RAD);
            muzzle.xRot+=chew*6*Mth.DEG_TO_RAD;
            muzzle.y+=chew*.16F;
        }
        private static float ease(float time) {
            float t=Math.clamp(time,0,1);
            return t*t*(3-2*t);
        }
        private static float braceDrop(float degrees) {
            float a=degrees*Mth.DEG_TO_RAD;
            return 8.6F*(Mth.cos(a)-1)+1.5F*Mth.sin(a);
        }
    }
}
