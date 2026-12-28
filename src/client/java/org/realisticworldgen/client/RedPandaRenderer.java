package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.Minecraft;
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
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.RedPanda;

public final class RedPandaRenderer extends MobRenderer<RedPanda,RedPandaRenderer.State,RedPandaRenderer.Model> {
    private static final Identifier ID=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"red_panda");
    private static final Identifier SKIN=ID.withPath("textures/entity/red_panda.png");
    private static final ModelLayerLocation MAIN=new ModelLayerLocation(ID,"main");

    public static final class State extends LivingEntityRenderState {
        final CompanionMotion companion=new CompanionMotion();
        public float climb,down,meal,rest,phase;
        boolean groundedMeal;
    }
    static void registerLayers() {ModelLayerRegistry.registerModelLayer(MAIN,Model::layer);}
    public RedPandaRenderer(EntityRendererProvider.Context context) {
        super(context,new Model(context.bakeLayer(MAIN)),.35F);
        addLayer(new HeldMeat.Layer<>(this,Model::snout,new HeldMeat.Mouth(0,1.6F,-2.8F,.95F,HeldMeat::otterTurn)));
    }
    @Override public State createRenderState() {return new State();}
    @Override public Identifier getTextureLocation(State state) {return SKIN;}
    @Override public void extractRenderState(RedPanda e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.companion.read(e,partial);
        s.climb=Mth.lerp(partial,e.climbO,e.climb);
        s.down=Mth.lerp(partial,e.downO,e.down);
        s.rest=Mth.lerp(partial,e.restO,e.rest);
        s.meal=Mth.lerp(partial,e.mealO,e.meal);
        s.groundedMeal=s.meal>0&&e.onGround()&&!e.isInWater();
        s.phase=(e.getUUID().getLeastSignificantBits()&255)*Mth.TWO_PI/256;
        ItemStackRenderState item=null;
        if(s.meal>.52F) {
            item=new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForLiving(item,Items.BAMBOO.getDefaultInstance(),ItemDisplayContext.GROUND,e);
        }
        ((FabricRenderState)s).setData(HeldMeat.KEY,item);
    }

    static final class Model extends EntityModel<State> {
        private final CanopyRenderer contact=new CanopyRenderer();
        final ModelPart body,head,muzzle,right,left,frontR,frontL,rearR,rearL,tail,tip;
        Model(ModelPart root) {
            super(root);
            body=root.getChild("body");
            head=body.getChild("head");
            muzzle=head.getChild("muzzle");
            right=head.getChild("ear_r");left=head.getChild("ear_l");
            tail=body.getChild("tail");tip=tail.getChild("tip");
            frontR=body.getChild("front_r");frontL=body.getChild("front_l");
            rearR=body.getChild("rear_r");rearL=body.getChild("rear_l");
        }
        ModelPart[] snout() {return new ModelPart[]{body,head,muzzle};}
        private static PartDefinition box(PartDefinition parent,String name,int u,int v,float x,float y,float z,
                int width,int height,int depth,float inflate,float px,float py,float pz) {
            return parent.addOrReplaceChild(name,CubeListBuilder.create().texOffs(u,v)
                    .addBox(x,y,z,width,height,depth,new CubeDeformation(inflate)),PartPose.offset(px,py,pz));
        }
        static LayerDefinition layer() {
            var mesh=new MeshDefinition();
            var body=box(mesh.getRoot(),"body",0,0,-3.5F,-3.5F,-6.5F,7,7,13,0,0,17,0);
            var head=box(body,"head",0,20,-4,-3,-6,8,6,7,.13F,0,-1,-5);
            box(head,"muzzle",12,46,-2,-1.65F,-3.25F,4,3,4,0,0,1.3F,-4.4F);
            box(head,"ear_r",28,46,-.64F,-2.8F,-1,2,3,2,0,3,-2,-2.4F);
            box(head,"ear_l",36,46,-1.36F,-2.8F,-1,2,3,2,0,-3,-2,-2.4F);
            box(body,"front_r",26,33,-1.5F,-1.2F,-1.5F,3,6,3,0,1.8F,2.2F,-4);
            box(body,"front_l",38,33,-1.5F,-1.2F,-1.5F,3,6,3,0,-1.8F,2.2F,-4);
            box(body,"rear_r",50,33,-1.5F,-1.1F,-1.5F,3,6,3,0,1.8F,2.1F,4.25F);
            box(body,"rear_l",0,46,-1.5F,-1.1F,-1.5F,3,6,3,0,-1.8F,2.1F,4.25F);
            var tail=box(body,"tail",30,20,-2,-2,-.5F,4,4,9,.14F,0,-.5F,5);
            box(tail,"tip",0,33,-2,-2,-.4F,4,4,9,0,0,0,6.9F);
            return LayerDefinition.create(mesh,64,64);
        }
        @Override public void setupAnim(State s) {
            super.setupAnim(s);
            float t=s.ageInTicks,m=s.meal,r=s.rest,c=s.climb,d=s.down;
            var pet=s.companion;
            float treat=pet.meal()*(1-c),nap=pet.rest*(1-c)*(1-treat);
            float quiet=1-nap-treat;
            r=r*quiet+nap;
            m=m*quiet+treat;
            float idle=Math.max(0,1-c-r-m),breath=Mth.sin(t*.095F+s.phase);
            float gait=s.walkAnimationPos*1.14F,walk=idle*Math.min(1,s.walkAnimationSpeed*1.6F);
            float stride=walk*.64F*Mth.cos(gait)+c*.5F*Mth.sin(t*.64F);
            float chew=m*Mth.cos(t*.74F);
            body.xRot=-1.571F*c-.59F*m;
            body.zRot=Mth.PI*d;
            body.y+=2.8F*r+.1F*breath-.38F*walk*Math.abs(Mth.sin(gait));
            head.xRot=idle*s.xRot*Mth.DEG_TO_RAD+.19F*r+.88F*m+.07F*chew-.15F*c;
            head.yRot=idle*Math.clamp(s.yRot,-42,42)*Mth.DEG_TO_RAD+.17F*r;
            muzzle.y+=.14F*chew;
            right.zRot=.095F+.24F*Math.max(0,Mth.sin(t*.28F)-.84F)*5;
            left.zRot=-.12F-.14F*Math.max(0,Mth.cos(t*.25F)-.86F)*6;
            frontR.xRot=stride-1.12F*r-1.24F*m+.075F*chew;
            frontL.xRot=-stride-1.12F*r-1.24F*m+.075F*chew;
            rearR.y=rearL.y=2.1F-.38F*m;
            rearR.xRot=-stride+1.16F*r-.42F*m;
            rearL.xRot=stride+1.16F*r-.42F*m;
            tail.xRot=-.3665F+.34F*r+.59F*m+.42F*c+.06F*breath;
            tail.yRot=.17F*breath+.19F*walk*Mth.sin(gait*.5F)+.46F*r;
            tip.xRot=.2793F-.15F*r+.08F*Mth.sin(.095F*t+s.phase-.8F);
            tip.yRot=.19F*Mth.sin(.095F*t+s.phase-.65F)+.31F*r;
            if(treat>0||nap>0) {
                // Swivel the muzzle towards the leading paw, then swap paws before swallowing.
                float swap=treat*(pet.beat(.30F,.17F)-pet.beat(.57F,.17F));
                float gulp=treat*pet.beat(.79F,.12F);
                frontR.xRot+=.14F*swap;
                frontL.xRot-=.14F*swap;
                frontR.y-=.62F*Math.max(0,swap);
                frontL.y+=.62F*Math.min(0,swap);
                head.yRot-=.15F*swap;
                head.zRot+=.12F*swap+.11F*nap;
                head.xRot-=.26F*gulp;
                muzzle.xRot+=.15F*gulp;
                left.xRot-=.43F*gulp+.20F*nap;
                right.xRot-=.36F*gulp+.26F*nap;
                // Let the ringed tail fold around the resting flank.
                tail.yRot+=.84F*nap;
                tip.yRot+=.68F*nap+.31F*treat*pet.beat(.85F,.14F);
                tail.xRot+=.12F*m;
                rearR.y-=.1F*breath*m;
                rearL.y=rearR.y;
                contact.settle(body);
            } else if(s.groundedMeal&&m>0&&r==0&&c==0&&d==0) {
                // Lift the tail clear of the ground. Flex the hips so the chest can still rise and fall.
                tail.xRot+=.12F*m;
                rearR.y-=.1F*breath*m;
                rearL.y=rearR.y;
                contact.settle(body);
            }
        }
    }
}
