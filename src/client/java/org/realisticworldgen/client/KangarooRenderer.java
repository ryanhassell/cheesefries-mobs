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
import org.realisticworldgen.fabric.fauna.Kangaroo;

public final class KangarooRenderer extends MobRenderer<Kangaroo,KangarooRenderer.State,KangarooRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"red_kangaroo");
    private static final Identifier STANDARD=ID.withPath("textures/entity/red_kangaroo.png");
    private static final Identifier BLUE=ID.withPath("textures/entity/red_kangaroo_blue.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");
    public static final class State extends LivingEntityRenderState {
        public float phase,graze,rest,hop,box,brace,kick,dive,thump;
        public float bank,dip,pouchNod;
        public float rise;
        public boolean grounded,blue,pouched,carry,fast,sleeping;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public KangarooRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),0.34F);
    }
    @Override protected void scale(State state,com.mojang.blaze3d.vertex.PoseStack stack) {
        stack.scale(state.ageScale,state.ageScale,state.ageScale);
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return state.blue?BLUE:STANDARD;}
    @Override public void extractRenderState(Kangaroo e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.grounded=e.onGround();
        s.graze=Mth.lerp(partial,e.grazeO,e.graze);
        s.bank=e.bank(partial);
        s.dip=e.dip(partial);
        s.pouchNod=e.pouchNod(partial);
        s.rest=Mth.lerp(partial,e.restO,e.rest);
        s.hop=Mth.lerp(partial,e.hopO,e.hop);
        s.box=Mth.lerp(partial,e.boxO,e.box);
        s.brace=Mth.lerp(partial,e.braceO,e.brace);
        s.kick=Mth.lerp(partial,e.kickO,e.kick);
        s.dive=Mth.lerp(partial,e.diveO,e.dive);
        s.thump=Mth.lerp(partial,e.thumpO,e.thump);
        s.blue=!e.male()||e.isBaby();
        s.pouched=e.getVehicle() instanceof Kangaroo;
        s.carry=e.isVehicle();
        s.fast=e.action()==Kangaroo.Action.BOUND;
        s.sleeping=e.action()==Kangaroo.Action.SLEEP;
        s.rise=Math.clamp((float)e.getDeltaMovement().y*2.6F,-1,1);
        s.phase=(e.getUUID().getMostSignificantBits()>>>40)*Mth.TWO_PI/(1<<24);
    }
    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,chest,head,muzzle,ear_r,ear_l,arm_r,arm_l,thigh_r,thigh_l,shin_r,shin_l,foot_r,foot_l,tail,tip;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            chest=body.getChild("chest");
            head=chest.getChild("head");
            muzzle=head.getChild("muzzle");
            ear_r=head.getChild("ear_r");
            ear_l=head.getChild("ear_l");
            arm_r=chest.getChild("arm_r");
            arm_l=chest.getChild("arm_l");
            thigh_r=body.getChild("thigh_r");
            thigh_l=body.getChild("thigh_l");
            shin_r=thigh_r.getChild("shin_r");
            shin_l=thigh_l.getChild("shin_l");
            foot_r=shin_r.getChild("foot_r");
            foot_l=shin_l.getChild("foot_l");
            tail=body.getChild("tail");
            tip=tail.getChild("tip");
        }
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-4,-7.8F,-4.5F,8,11,9,0,0,14,0);
            var chest=box(body,"chest",0,20,-3,-6.75F,-3.45F,6,8,6,0,0,-6,-1);
            var head=box(chest,"head",50,20,-3,-4.8F,-4.1F,6,6,6,0.16F,0,-5.85F,-0.85F);
            box(head,"muzzle",36,34,-2,-1,-3.5F,4,3,4,0,0,-1,-3.25F);
            box(head,"ear_r",52,34,-1,-4.53F,-0.49F,2,5,1,0,1.8F,-4.15F,0.3F);
            box(head,"ear_l",58,34,-1,-4.53F,-0.49F,2,5,1,0,-1.8F,-4.15F,0.3F);
            box(chest,"arm_r",20,34,-0.85F,-0.66F,-0.99F,2,7,2,0,2.97F,-2.87F,-1.8F);
            box(chest,"arm_l",28,34,-1.15F,-0.66F,-0.99F,2,7,2,0,-2.97F,-2.87F,-1.8F);
            var thigh_r=box(body,"thigh_r",34,0,-1.76F,-3.19F,-3.55F,4,10,7,0,3.26F,-0.51F,0.92F);
            var thigh_l=box(body,"thigh_l",56,0,-2.24F,-3.19F,-3.55F,4,10,7,0,-3.26F,-0.51F,0.92F);
            var shin_r=box(thigh_r,"shin_r",0,34,-1,-1.47F,-1.52F,2,8,3,0,0.24F,5.26F,0);
            var shin_l=box(thigh_l,"shin_l",10,34,-1,-1.47F,-1.52F,2,8,3,0,-0.24F,5.26F,0);
            box(shin_r,"foot_r",74,20,-1.5F,-0.915F,-7.45F,3,2,9,0,0,6.2F,0);
            box(shin_l,"foot_l",98,20,-1.5F,-0.915F,-7.45F,3,2,9,0,0,6.2F,0);
            var tail=box(body,"tail",78,0,-2,-2,-0.85F,4,4,11,0,0,0.7F,3.3F);
            box(tail,"tip",24,20,-1,-1,-0.69F,2,2,11,0,0,0,9.55F);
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
            float sniff=Mth.sin(.16F*t);
            float look=Math.clamp(s.yRot,-25,25);
            float twitch=Math.clamp(5*Mth.sin(.117F*t)-4,0,1);
            body.skipDraw=chest.skipDraw=s.pouched;
            thigh_l.visible=thigh_r.visible=tail.visible=arm_l.visible=arm_r.visible=!s.pouched;
            if(s.isBaby)head.xScale=head.yScale=head.zScale=1.3F;
            angle(ear_r,19+16*twitch,11,19+4*twitch);
            angle(ear_l,12+3*sniff,-18,-17-5*sniff);
            angle(muzzle,-7+2*sniff,0,0);
            if(s.pouched) {
                body.y=24;
                body.z=0;
                chest.y=chest.z=head.y=head.z=0;
                angle(head,9+3*sniff,look*.48F,2*sniff);
                if(s.isBaby&&s.pouchNod>0) {
                    head.xRot-=.42F*s.pouchNod;
                    ear_l.zRot+=.20F*s.pouchNod;
                    ear_r.zRot-=.20F*s.pouchNod;
                }
                return;
            }
            float flight=s.hop*(1-s.rest);
            float feed=s.graze*(1-flight)*(1-s.rest);
            float lean=s.carry?9:s.fast?38:27;
            float beat=s.box*Mth.sin(t*.78F);
            float pitch=-lean*flight-62*feed+17*s.brace+9*s.box-17*s.dive-11*s.rest;
            float reach=s.rise*flight;
            float walk=Mth.sin(.81F*s.walkAnimationPos)*speed*(1-flight)*feed;
            float foot=s.thump*Mth.sin(t*1.3F);
            angle(body,pitch,0,82*s.rest);
            angle(chest,-22-29*feed-5*reach+10*s.brace+3*beat+(s.carry?9:0),0,0);
            angle(head,17+lean*.82F*flight+9*feed-18*s.brace+2*sniff+6*s.rest-15*s.dive,
                    look*(1-s.rest),s.sleeping?12*s.rest:2*sniff);
            if(s.pouchNod>0&&s.carry&&s.grounded&&!s.fast) {
                head.xRot+=.82F*s.pouchNod;
                head.yRot*=1-s.pouchNod;
                ear_l.xRot-=.24F*s.pouchNod;
                ear_r.xRot-=.24F*s.pouchNod;
            }
            float hold=39+59*s.box+33*s.brace+41*feed+9*flight+7*s.rest;
            angle(arm_l,hold+18*beat+4*walk,0,-4-5*s.box);
            angle(arm_r,hold-18*beat-4*walk,0,4+5*s.box);
            float thigh=36+12*flight+14*reach+33*s.kick+23*s.rest-pitch*(1-flight);
            float shin=-70-9*flight+18*reach+58*s.kick-26*s.rest;
            float ankle=34-12*flight-26*reach-10*s.kick+12*s.rest;
            angle(thigh_l,thigh+foot*6,0,0);
            angle(thigh_r,thigh+foot*6,0,0);
            angle(shin_l,shin,0,0);
            angle(shin_r,shin,0,0);
            angle(foot_r,ankle+8*foot,0,0);
            angle(foot_l,ankle+8*foot,0,0);
            float drive=47.89F*(1-flight)-pitch-23*feed+2*walk-33*s.rest;
            angle(tail,drive,0,0);
            angle(tip,-41.18F*(1-flight)+19*feed+32*s.rest,-11*s.rest,0);
            body.y-=1.4F*(1-Math.abs(s.rise))*flight;
            float bank=s.grounded&&!s.isBaby&&!s.carry&&!s.fast?s.bank:0;
            if(bank>0) {
                // Fold the shins under the hips, counterbalance with the tail, then brace on both wrists.
                body.z-=3.8F*bank;
                bend(body,-70,bank);
                bend(thigh_l,92,bank);
                bend(thigh_r,92,bank);
                bend(shin_l,-93,bank);
                bend(shin_r,-93,bank);
                bend(foot_l,71,bank);
                bend(foot_r,71,bank);
                // Roll the feet around the folded ankle so the soles stay below the shins.
                foot_l.z-=.49F*bank;
                foot_r.z-=.49F*bank;
                bend(tail,110.89F,bank);
                bend(tip,-24,bank);
                bend(chest,-29+3*sniff,bank);
                bend(arm_l,73.5F,bank);
                bend(arm_r,73.5F,bank);
                bend(head,46,bank);
                head.yRot*=1-bank;
                head.zRot*=1-bank;
                bend(muzzle,-4,bank);
            }
            if(s.grounded)contact.settle(body);
            // Settle the feet first. Only the face crosses the rim, with a brief lift between sips.
            if(bank>0&&s.dip>0) {
                float lift=Math.max(0,Mth.sin(t*.34F));
                float depth=bank*s.dip;
                float bow=depth*((s.blue?31:22)+3*sniff-15*lift*lift);
                chest.xRot+=bow*Mth.DEG_TO_RAD;
                float brace=bow*bow*.010F*Mth.DEG_TO_RAD;
                arm_l.xRot-=brace;
                arm_r.xRot-=brace;
                ear_l.zRot-=.12F*depth*lift;
                ear_r.zRot+=.12F*depth*lift;
            }
        }
        private static void bend(ModelPart part,float pitch,float weight) {
            part.xRot=Mth.lerp(weight,part.xRot,-pitch*Mth.DEG_TO_RAD);
        }
    }
}
