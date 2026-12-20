package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.BrownBear;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** R304, R334. Draws a brown bear with its model ({@link BrownBearModel}) and its authored skin.
 *
 *  An {@link AgeableMobRenderer} rather than a plain one, because a cub is HALF A BEAR and R304's widest danger is a
 *  sow with a cub -- a player has to be able to see the cub from far enough away to give the pair room.
 *
 *  The one thing done here rather than on the entity is the read of {@link BrownBear#phase()}: the server's own clock
 *  through the current piece of work. A swipe running on the client's timer would land a frame or two off the tick the
 *  fish is actually taken on, every single time. */
public final class BrownBearRenderer extends AgeableMobRenderer<BrownBear,BrownBearRenderState,BrownBearModel> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"brown_bear"),"main");
    public static final ModelLayerLocation CUB_LAYER=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"brown_bear"),"cub");
    static final Identifier CUB_SLEEPING=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/brown_bear_cub_sleep.png");
    static final Identifier SLEEPING=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/brown_bear_sleep.png");
    static final Identifier TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/brown_bear.png"),
            CUB_TEXTURE=Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/brown_bear_cub.png");

    public static final ModelLayerLocation BLACK=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"black_bear"),"main");
    public static final ModelLayerLocation BLACK_CUB=new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"black_bear"),"cub");
    private static final Identifier BLACK_SKIN=skin("black_bear"),BLACK_SLEEP=skin("black_bear_sleep"),
            YOUNG=skin("black_bear_cub"),YOUNG_SLEEP=skin("black_bear_cub_sleep");
    private static Identifier skin(String id) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/"+id+".png");
    }
    private final boolean black;

    public BrownBearRenderer(EntityRendererProvider.Context context) {this(context,false);}
    public BrownBearRenderer(EntityRendererProvider.Context context,boolean black) {
        super(context,new BrownBearModel(context.bakeLayer(black?BLACK:LAYER),false),
                new BrownBearModel(context.bakeLayer(black?BLACK_CUB:CUB_LAYER),true),.9F);
        this.black=black;
        addLayer(new HoneyLayer(this));
        // R311: a piece of meat picked up off the ground, carried across the jaws at the snout (the cub's snout is its own).
        addLayer(new HeldMeat.Layer<>(this,BrownBearModel::toMouth,HeldMeat.BEAR,HeldMeat.BEAR_CUB));
    }

    /** A cutout shell over just the exposed end of the muzzle. The decal uses
     *  two texels per model unit so even the cub's dark nose shows between drips. */
    static final class HoneyLayer extends RenderLayer<BrownBearRenderState,BrownBearModel> {
        static final Identifier TEXTURE=skin("bear_honey");
        private final ModelPart adult=decal(false),cub=decal(true);

        HoneyLayer(BrownBearRenderer parent) {super(parent);}

        static ModelPart decal(boolean cub) {
            var mesh=new MeshDefinition();
            var gap=new CubeDeformation(.12F);
            var box=CubeListBuilder.create();
            if(cub) box.texOffs(36,4).addBox(-3,-2,-7.5F,6,6,6,gap);
            else box.texOffs(0,0).addBox(-5,-3,-12,10,8,8,gap);
            mesh.getRoot().addOrReplaceChild("honey",box,PartPose.ZERO);
            return LayerDefinition.create(mesh,64,16).bakeRoot();
        }

        @Override public void submit(PoseStack pose,SubmitNodeCollector nodes,int light,
                                     BrownBearRenderState state,float yaw,float pitch) {
            if(!state.honeyed||state.isInvisible) return;
            pose.pushPose();
            for(var part:getParentModel().toMouth()) part.translateAndRotate(pose);
            pose.scale(.5F,.5F,.5F);
            nodes.order(1).submitModelPart(state.isBaby?cub:adult,pose,RenderTypes.entityCutout(TEXTURE),
                    light,LivingEntityRenderer.getOverlayCoords(state,0),null);
            pose.popPose();
        }
    }
    /** The cub has a skin of its own, laid on its own sheet: the cub's model is its own build, drawn at scale 1. */
    @Override public Identifier getTextureLocation(BrownBearRenderState state) {
        if(black) return state.isBaby?(state.sleep>.82F?YOUNG_SLEEP:YOUNG):(state.sleep>.82F?BLACK_SLEEP:BLACK_SKIN);
        return coat(state.isBaby,state.sleep);
    }
    static Identifier coat(boolean cub,float sleep) {
        if(cub) return sleep>.82F?CUB_SLEEPING:CUB_TEXTURE;
        return sleep>.82F?SLEEPING:TEXTURE;
    }
    /** The head clears the collision box when rearing. The folded paws and nose
     *  also extend past the sides when the bear sleeps or steps into a charge. */
    static AABB visibleBounds(boolean cub,double x,double y,double z) {
        double radius=cub?1.15:1.85;
        return new AABB(x-radius,y-.35,z-radius,x+radius,y+(cub?1.65:2.80),z+radius);
    }
    @Override public boolean shouldRender(BrownBear bear,Frustum frustum,double x,double y,double z,float partialTicks) {
        // Like a shoulder parrot, keep the cub clear of its wearer's first-person camera.
        if(bear.onShoulder()) {
            var client=Minecraft.getInstance();
            if(client.options.getCameraType().isFirstPerson()&&bear.getOwner() instanceof Player owner
                    &&client.getCameraEntity()==owner) return false;
        }
        return super.shouldRender(bear,frustum,x,y,z,partialTicks);
    }

    @Override protected AABB getBoundingBoxForCulling(BrownBear bear,float partialTicks) {
        return super.getBoundingBoxForCulling(bear,partialTicks)
                .minmax(visibleBounds(bear.isBaby(),bear.getX(),bear.getY(),bear.getZ()));
    }

    @Override public BrownBearRenderState createRenderState() {return new BrownBearRenderState();}

    @Override protected float getShadowRadius(BrownBearRenderState state) {
        return state.onShoulder?0:super.getShadowRadius(state);
    }

    @Override public void extractRenderState(BrownBear bear,BrownBearRenderState state,float partialTicks) {
        super.extractRenderState(bear,state,partialTicks);
        state.honeyed=bear.honeyed();
        state.onShoulder=state.isBaby&&bear.onShoulder();
        if(state.onShoulder) {
            state.scale*=.5F;
            // Interpolate the wearer locally. Waiting for the cub's next move packet
            // leaves it trailing behind on fast turns and while sprinting.
            if(bear.getOwner() instanceof Player owner) {
                var seat=BrownBear.shoulderOf(owner,partialTicks);
                state.x=seat.x;state.y=seat.y;state.z=seat.z;
                state.bodyRot=Mth.rotLerp(partialTicks,owner.yBodyRotO,owner.yBodyRot);
                state.yRot=state.xRot=0;
            }
        }
        state.fat=Mth.lerp(partialTicks,bear.fatO,bear.fat);
        var doing=bear.doing();
        float reared=Mth.lerp(partialTicks,bear.rearedO,bear.reared);
        // Up on the hind legs is one eased number; WHY it is up decides the pose: nose in the air to scent, or the
        // threat and the reach for a nest.
        boolean scenting=doing==MobBehaviour.Doing.SNIFF;
        state.sniff=scenting?reared:0;
        state.rear=scenting?0:reared;
        state.sleep=state.onShoulder?0:Mth.lerp(partialTicks,bear.sleepO,bear.sleep);
        state.rest=Mth.lerp(partialTicks,bear.restO,bear.rest);
        state.denWalk=Mth.lerp(partialTicks,bear.denStepO,bear.denStep);
        int wake=bear.wakeTicks();
        state.groggy=wake<0?1F-(-wake-partialTicks)/BrownBear.GROGGY_TICKS:0;
        state.denCharge=wake>0?1F-(wake-partialTicks)/BrownBear.DEN_CHARGE_TICKS:0;
        if(wake<0) state.rear=0;
        // The server's own phase through the stroke, NOT lerped: the paw lands as the fish is taken.
        state.swipe=doing==MobBehaviour.Doing.SWIPE?bear.phase():0;
        state.phase=bear.phase();
        // Every piece of work has its own number, so the model poses each one differently rather than drawing one
        // behaviour several times.
        float work=Mth.lerp(partialTicks,bear.workO,bear.work);
        state.fish=doing==MobBehaviour.Doing.FISH?work:0;
        state.graze=doing==MobBehaviour.Doing.GRAZE?work:0;
        state.browse=doing==MobBehaviour.Doing.BROWSE?work:0;
        state.feed=doing==MobBehaviour.Doing.SCAVENGE||doing==MobBehaviour.Doing.STUNG?work:0;
        state.mark=doing==MobBehaviour.Doing.MARK?work:0;
        state.rub=doing==MobBehaviour.Doing.RUB?work:0;
        state.play=doing==MobBehaviour.Doing.PLAY?work:0;
        state.individual=MobAnimations.individual(bear.getUUID());
        HeldMeat.extract(bear,state);
        // The salmon prop is drawn only while it is a salmon being eaten: then the model holds it, and the meat layer
        // (which would draw the same stack in the jaws) is cleared.
        var held=bear.getMainHandItem();
        state.salmon=state.feed>.3F&&(held.is(Items.SALMON)||held.is(Items.COOKED_SALMON));
        if(state.salmon) ((FabricRenderState)state).setData(HeldMeat.KEY,null);
    }
}
