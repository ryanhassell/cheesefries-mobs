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
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.Yak;

public final class YakRenderer extends MobRenderer<Yak,YakRenderer.State,YakRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"yak");
    private static final Identifier STANDARD=ID.withPath("textures/entity/yak.png");
    private static final Identifier GOLDEN=ID.withPath("textures/entity/yak_golden.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,graze,rest,close,shake,shelterSide;
        public boolean grounded,golden,packed,shorn;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public YakRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.72F);
    }
    @Override protected void scale(State state,com.mojang.blaze3d.vertex.PoseStack stack) {
        stack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.golden?GOLDEN:STANDARD;}
    @Override public void extractRenderState(Yak e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.graze=Mth.lerp(partial,e.grazeO,e.graze);
        s.rest=Mth.lerp(partial,e.restO,e.rest);
        s.close=Mth.lerp(partial,e.closeO,e.close);
        s.shake=Mth.lerp(partial,e.shakeO,e.shake);
        s.shelterSide=Mth.lerp(partial,e.shelterSideO,e.shelterSide);
        s.golden=e.golden();
        s.shorn=e.shorn();
        s.packed=e.hasChest();
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,rump,head,muzzle,base_l,tip_l,base_r,tip_r,near,far,haunch,hind,fringe_l,fringe_r,brush,pad,bag_l,bag_r;
        Model(ModelPart root) {
            super(root,net.minecraft.client.renderer.rendertype.RenderTypes::entityCutoutCull);
            body=root.getChild("body");
            rump=body.getChild("rump");
            head=body.getChild("head");
            muzzle=head.getChild("muzzle");
            base_l=head.getChild("base_l");
            tip_l=base_l.getChild("tip_l");
            base_r=head.getChild("base_r");
            tip_r=base_r.getChild("tip_r");
            near=body.getChild("near");
            far=body.getChild("far");
            haunch=rump.getChild("haunch");
            hind=rump.getChild("hind");
            fringe_l=body.getChild("fringe_l");
            fringe_r=body.getChild("fringe_r");
            brush=rump.getChild("brush");
            pad=rump.getChild("pad");
            bag_l=rump.getChild("bag_l");
            bag_r=rump.getChild("bag_r");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,35,-7.5F,-9,-10,15,16,16,0,0,9,-4);
            var rump=box(body,"rump",62,35,-7,-6.15F,-0.3F,14,12,15,0,0,1,5);
            var head=box(body,"head",0,67,-5,-5.5F,-8.9F,10,12,10,0,0,-0.5F,-8.9F);
            box(head,"muzzle",0,89,-3.5F,-1.5F,-4.7F,7,4,5,0,0,3.5F,-7.8F);
            var base_l=box(head,"base_l",24,89,-5.82F,-1.5F,-1.5F,6,3,3,0,-4.12F,-2.5F,-5.7F);
            box(base_l,"tip_l",60,89,-5.51F,-1.05F,-1.01F,6,2,2,0,-4.97F,0,0);
            var base_r=box(head,"base_r",42,89,-0.18F,-1.5F,-1.5F,6,3,3,0,4.12F,-2.5F,-5.7F);
            box(base_r,"tip_r",76,89,-0.49F,-1.05F,-1.01F,6,2,2,0,4.97F,0,0);
            box(body,"near",56,67,-2,-2,-2.5F,4,11,5,0,-4.45F,6,-4.5F);
            box(body,"far",74,67,-2,-2,-2.5F,4,11,5,0,4.45F,6,-4.5F);
            box(rump,"haunch",92,67,-2,-2,-2.5F,4,11,5,0,-4.45F,5,9);
            box(rump,"hind",110,67,-2,-2,-2.5F,4,11,5,0,4.45F,5,9);
            box(body,"fringe_l",0,0,0,-1,-13,0,7,28,0,-6.71F,6,4);
            box(body,"fringe_r",56,0,0,-1,-13,0,7,28,0,6.71F,6,4);
            box(rump,"brush",40,67,-2,-0.75F,-1,4,17,4,0,0,-4.5F,13.9F);
            box(rump,"pad",0,99,-8,-1.5F,-5.65F,16,2,12,0,0,-6,7);
            box(rump,"bag_l",56,99,-4.7F,-1,-4.75F,5,9,10,0,-7,-5.7F,7);
            box(rump,"bag_r",86,99,-0.3F,-1,-4.75F,5,9,10,0,7,-5.7F,7);
            return LayerDefinition.create(mesh,128,128);
        }
        private static void angle(ModelPart part,float pitch,float yaw,float roll) {
            part.xRot=-pitch*Mth.DEG_TO_RAD;
            part.yRot=yaw*Mth.DEG_TO_RAD;
            part.zRot=roll*Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks+s.phase*9;
            float speed=Math.min(1,s.walkAnimationSpeed*1.7F);
            float active=1-s.rest;
            float graze=s.graze*active;
            float step=Mth.sin(.57F*s.walkAnimationPos)*speed*active;
            float sway=s.shake*Mth.sin(.81F*t);
            float inward=s.shelterSide*(1-speed)*active*(1-s.graze)*(1-s.shake);
            float shelter=Math.abs(inward);
            float fold=s.rest+(s.isBaby?shelter:0);
            float close=s.close*(1-shelter);
            float settle=1-.8F*close-shelter;
            float glance=Math.clamp(s.yRot,-24,24)*settle*active*(1-graze);
            float chew=Mth.sin(.48F*t)*graze;
            float breath=Mth.sin(.093F*t);
            base_l.visible=base_r.visible=!s.isBaby;
            fringe_l.visible=fringe_r.visible=!s.isBaby&&!s.shorn;
            pad.visible=bag_l.visible=bag_r.visible=!s.isBaby&&s.packed;
            if(s.isBaby) {
                head.xScale=head.yScale=1.12F;
                head.y-=.65F;
                brush.yScale=.77F;
            }
            angle(body,.72F*step,0,1.44F*step+4*sway);
            angle(rump,0,-1.8F*step,-1.3F*sway);
            head.y+=1.1F*graze;
            // The cow watches over the calf. Only the calf folds down, nose turned toward her coat.
            angle(head,-12-37*graze+chew-7*close+7*s.rest+breath+step*2-(s.isBaby?5:18)*shelter,
                    glance+15*close+19*s.rest+8*sway-(s.isBaby?31:26)*inward,
                    4*close+9*sway-(s.isBaby?8:-6)*inward);
            angle(muzzle,-6*graze+4*chew,0,0);
            angle(base_l,0,8,14);
            angle(tip_l,0,3,46);
            angle(base_r,0,-8,-14);
            angle(tip_r,0,-3,-46);
            angle(near,21*step+87*fold,0,0);
            angle(far,-21*step+87*fold,0,0);
            angle(haunch,-17*step-85*fold,0,0);
            angle(hind,17*step-85*fold,0,0);
            float hem=3+2*speed+65*fold;
            angle(fringe_l,0,0,hem+4*sway);
            angle(fringe_r,0,0,-hem+4*sway);
            angle(brush,-9-14*speed*active-7*graze+3*close-60*fold,
                    0,settle*active*(6+13*graze)*Mth.sin(.16F*t)+14*sway+29*fold);
            angle(bag_l,0,0,1.1F+step);
            angle(bag_r,0,0,-1.1F+step);
            if(s.grounded)contact.settle(body);
        }
    }
}
