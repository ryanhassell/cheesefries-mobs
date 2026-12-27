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
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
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
    private static final Identifier[][][] COATS={
            {{TEXTURE,SLEEPING,CUB_TEXTURE,CUB_SLEEPING},skins("brown_bear","_1"),skins("brown_bear","_2"),skins("brown_bear","_shiny")},
            {skins("black_bear",""),skins("black_bear","_1"),skins("black_bear","_2"),skins("black_bear","_shiny")}
    };

    private static Identifier[] skins(String species,String suffix) {
        return new Identifier[]{skin(species+suffix),skin(species+suffix+"_sleep"),
                skin(species+"_cub"+suffix),skin(species+"_cub"+suffix+"_sleep")};
    }
    private static Identifier skin(String id) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/"+id+".png");
    }
    private final boolean black;
    private final java.util.WeakHashMap<BrownBear,TreeContact> visits=new java.util.WeakHashMap<>();

    public BrownBearRenderer(EntityRendererProvider.Context context) {this(context,false);}
    public BrownBearRenderer(EntityRendererProvider.Context context,boolean black) {
        super(context,new BrownBearModel(context.bakeLayer(black?BLACK:LAYER),false),
                new BrownBearModel(context.bakeLayer(black?BLACK_CUB:CUB_LAYER),true),.9F);
        this.black=black;
        addLayer(new HoneyLayer(this));
        // R311: a piece of meat picked up off the ground, carried across the jaws at the snout (the cub's snout is its own).
        addLayer(new HeldMeat.Layer<>(this,BrownBearModel::toMouth,HeldMeat.BEAR,HeldMeat.BEAR_CUB));
    }

    /** Separate cutouts follow the snout and the two forelegs. The berry shell sits
     *  just beyond the honey where their drips cross. Both use two texels per unit. */
    static final class HoneyLayer extends RenderLayer<BrownBearRenderState,BrownBearModel> {
        static final Identifier TEXTURE=skin("bear_honey"),BERRIES=skin("bear_berry_face"),
                HONEY_PAWS=skin("bear_honey_paws"),BERRY_PAWS=skin("bear_berry_paws");
        private final ModelPart[] honey={decal(false),decal(true)};
        private final ModelPart[] berries={muzzle(false,.18F),muzzle(true,.18F)};
        private final ModelPart[][] paws={{paw(false,0),paw(false,1)},{paw(true,0),paw(true,1)}};

        HoneyLayer(RenderLayerParent<BrownBearRenderState,BrownBearModel> parent) {super(parent);}

        static ModelPart decal(boolean cub) {return muzzle(cub,.12F);}

        static ModelPart muzzle(boolean cub,float gap) {
            var mesh=new MeshDefinition();
            var box=CubeListBuilder.create();
            if(cub) box.texOffs(36,4).addBox(-3,-2,-7.5F,6,6,6,new CubeDeformation(gap));
            else box.texOffs(0,0).addBox(-5,-3,-12,10,8,8,new CubeDeformation(gap));
            mesh.getRoot().addOrReplaceChild("honey",box,PartPose.ZERO);
            return LayerDefinition.create(mesh,64,16).bakeRoot();
        }

        static ModelPart paw(boolean cub,int side) {
            var mesh=new MeshDefinition();
            var gap=new CubeDeformation(.12F);
            var box=CubeListBuilder.create();
            if(cub) box.texOffs(96,16*side).addBox(-4,6,-4,8,8,8,gap);
            else box.texOffs(48*side,0).addBox(-6,16,-6,12,10,12,gap);
            mesh.getRoot().addOrReplaceChild("paw",box,PartPose.ZERO);
            return LayerDefinition.create(mesh,128,32).bakeRoot();
        }

        private static void draw(PoseStack pose,SubmitNodeCollector nodes,int light,int overlay,
                                 ModelPart part,Identifier texture) {
            nodes.order(1).submitModelPart(part,pose,RenderTypes.entityCutout(texture),light,overlay,null);
        }

        @Override public void submit(PoseStack pose,SubmitNodeCollector nodes,int light,
                                     BrownBearRenderState state,float yaw,float pitch) {
            if(state.isInvisible) return;
            int age=state.isBaby?1:0;
            var model=getParentModel();
            if(state.honeyed||state.berryFace) {
                pose.pushPose();
                for(var part:model.toMouth()) part.translateAndRotate(pose);
                pose.scale(.5F,.5F,.5F);
                int overlay=LivingEntityRenderer.getOverlayCoords(state,0);
                if(state.honeyed) draw(pose,nodes,light,overlay,honey[age],TEXTURE);
                if(state.berryFace) draw(pose,nodes,light,overlay,berries[age],BERRIES);
                pose.popPose();
            }
            if(state.honeyPaws||state.berryPaws) {
                int overlay=LivingEntityRenderer.getOverlayCoords(state,0);
                for(int i=0;i<2;i++) {
                    pose.pushPose();
                    model.toForepaw(pose,i);
                    pose.scale(.5F,.5F,.5F);
                    if(state.honeyPaws) draw(pose,nodes,light,overlay,paws[age][i],HONEY_PAWS);
                    if(state.berryPaws) draw(pose,nodes,light,overlay,paws[age][i],BERRY_PAWS);
                    pose.popPose();
                }
            }
            if(state.comb!=null&&!state.comb.isEmpty()) {
                pose.pushPose();
                model.toComb(pose,state.combProgress);
                state.comb.submit(pose,nodes,light,OverlayTexture.NO_OVERLAY,state.outlineColor);
                pose.popPose();
            }
        }
    }

    @Override public Identifier getTextureLocation(BrownBearRenderState state) {
        return coat(black,state.isBaby,state.sleep,state.coatVariant);
    }

    static Identifier coat(boolean cub,float sleep) {return coat(false,cub,sleep,0);}

    static Identifier coat(boolean black,boolean cub,float sleep,int variant) {
        int index=variant>=0&&variant<COATS[0].length?variant:0;
        return COATS[black?1:0][index][(cub?2:0)+(sleep>.82F?1:0)];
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

    /** RubTreeGoal stands in a horizontally adjacent cell, facing the trunk for a rake and away for a rub.
     * Resolve the face of that cell without a client-side search or a second target. */
    static void alignToTree(BrownBearRenderState state,float yaw) {
        int side=Math.round(yaw/90F);
        int dx=switch(Math.floorMod(side,4)) {case 1->-1;case 3->1;default->0;};
        int dz=switch(Math.floorMod(side,4)) {case 0->1;case 2->-1;default->0;};
        float x=(float)(Math.floor(state.x)+.5-state.x),z=(float)(Math.floor(state.z)+.5-state.z);
        float units=16F/Math.max(.01F,state.scale);
        state.treeDistance=(.5F+(state.rub>0?-1:1)*(x*dx+z*dz))*units;
        state.treeSide=(x*dz-z*dx)*units;
        state.bodyRot=Mth.rotLerp(Math.max(state.mark,state.rub),state.bodyRot,side*90F);
    }

    /** The activity flag clears before the ten-tick work blend. Retain just the last
     * contact per visible bear so walking away cannot snap the model back to its origin. */
    static final class TreeContact {
        private float age,phase,side,distance,heading,alignment;
        private boolean rake;

        void remember(BrownBearRenderState s) {
            age=s.ageInTicks;
            phase=s.phase;
            side=s.treeSide;
            distance=s.treeDistance;
            heading=s.bodyRot;
            alignment=Math.max(s.mark,s.rub);
            rake=s.mark>0;
        }

        void release(BrownBearRenderState s,float weight) {
            if(s.ageInTicks<age||s.ageInTicks>age+11) return;
            s.mark=rake?weight:0;
            s.rub=rake?0:weight;
            s.phase=phase;
            s.treeDistance=distance;
            s.treeSide=side;
            // The remembered heading already includes the approach blend. An interrupted
            // approach must unwind from that angle without applying its weight twice.
            if(alignment>0) s.bodyRot=Mth.rotLerp(Math.min(1F,weight/alignment),s.bodyRot,heading);
        }
    }

    /** STUNG is also the feeding stage at an empty colony. Only react to a real sting.
     * Vanilla's damage event supplies both the damage type and the client's hurt clock. */
    static float raidSting(BrownBear bear,MobBehaviour.Doing doing,float partialTicks) {
        if(bear.hurtTime<=0||bear.hurtDuration<=0||(doing!=MobBehaviour.Doing.RAID&&doing!=MobBehaviour.Doing.STUNG)
                ||!bear.isAlive()||bear.isBaby()||bear.isInSittingPose()||bear.isVehicle()||bear.isPassenger()) return 0;
        var cause=bear.getLastDamageSource();
        if(cause==null||!cause.is(DamageTypes.STING)) return 0;
        return Math.clamp((bear.hurtDuration-bear.hurtTime+partialTicks)/bear.hurtDuration,0F,1F);
    }

    static float cubBawl(BrownBear bear,float partialTicks) {
        if(bear.hurtTime<=0||bear.hurtDuration<=0||!bear.isBaby()||!bear.isAlive()||bear.onShoulder()
                ||bear.asleep()||bear.resting()||bear.isInSittingPose()||bear.isPassenger()||bear.isVehicle()
                ||bear.isTreeClimbing()||bear.isEatingComb())return 0;
        return Math.clamp((bear.hurtDuration-bear.hurtTime+partialTicks)/bear.hurtDuration,0F,1F);
    }

    /** A cub noses the low berries on all fours. Only an adult pulls a cane with its paw. */
    static void forage(BrownBearRenderState state,MobBehaviour.Doing doing,float work) {
        boolean browsing=doing==MobBehaviour.Doing.BROWSE;
        state.graze=doing==MobBehaviour.Doing.GRAZE?work:browsing&&state.isBaby?work*state.phase:0;
        state.browse=browsing&&!state.isBaby?work:0;
    }

    static void meal(BrownBearRenderState state,MobBehaviour.Doing doing,float work,float bite,boolean heldSalmon) {
        boolean handFed=doing==MobBehaviour.Doing.IDLE&&!state.onShoulder&&!state.climbing&&!state.eatingComb;
        state.feed=doing==MobBehaviour.Doing.SCAVENGE||doing==MobBehaviour.Doing.STUNG?work:handFed?bite:0;
        state.salmon=!state.eatingComb&&!state.climbing&&!state.onShoulder&&state.feed>.3F
                &&(handFed||heldSalmon);
    }

    @Override public void extractRenderState(BrownBear bear,BrownBearRenderState state,float partialTicks) {
        super.extractRenderState(bear,state,partialTicks);
        state.honeyed=bear.honeyed();
        state.onShoulder=state.isBaby&&bear.onShoulder();
        state.berryFace=bear.hasBerryFace();
        state.berryPaws=bear.hasBerryPaws();
        state.honeyPaws=bear.hasHoneyPaws();
        // The collar is drawn on the chocolate adult, cub and sleep sheets.
        state.coatVariant=org.realisticworldgen.fabric.fauna.RareCoat.present(bear)?2:bear.coatVariant();
        state.climbing=!state.onShoulder&&bear.isTreeClimbing();
        state.eatingComb=!state.onShoulder&&!state.climbing&&bear.isEatingComb();
        state.combProgress=state.eatingComb?Math.clamp(bear.combProgress(partialTicks),0,1):0;
        state.comb=null;
        if(state.eatingComb&&BrownBearModel.combSize(state.combProgress)>0) {
            state.comb=new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForLiving(state.comb,
                    bear.seatedFood(),ItemDisplayContext.FIXED,bear);
        }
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
        state.shoreShake=bear.shoreShake(partialTicks);
        state.raiding=doing==MobBehaviour.Doing.RAID;
        state.raidSting=raidSting(bear,doing,partialTicks);
        // Every piece of work has its own number, so the model poses each one differently rather than drawing one
        // behaviour several times.
        float work=Mth.lerp(partialTicks,bear.workO,bear.work);
        state.fish=doing==MobBehaviour.Doing.FISH?work:0;
        forage(state,doing,work);
        state.mark=doing==MobBehaviour.Doing.MARK?work:0;
        state.rub=doing==MobBehaviour.Doing.RUB?work:0;
        state.black=black;
        if(state.mark>0||state.rub>0) {
            alignToTree(state,bear.getYRot());
            visits.computeIfAbsent(bear,key->new TreeContact()).remember(state);
        } else if(doing==MobBehaviour.Doing.IDLE&&work>0) {
            var contact=visits.get(bear);
            if(contact!=null) contact.release(state,work);
        } else if(!visits.isEmpty()) visits.remove(bear);
        state.play=doing==MobBehaviour.Doing.PLAY?work:0;
        state.stickPlay=doing==MobBehaviour.Doing.PLAY&&bear.isBaby()&&bear.isTame();
        state.bawl=cubBawl(bear,partialTicks);
        state.individual=MobAnimations.individual(bear.getUUID());
        // The salmon prop is drawn only while it is a salmon being eaten: then the model holds it, and the meat layer
        // (which would draw the same stack in the jaws) is cleared.
        var held=bear.getMainHandItem();
        float bite=held.isEmpty()&&!bear.isInSittingPose()&&!bear.isVehicle()&&!bear.isPassenger()
                ?bear.salmonBite(partialTicks):0;
        meal(state,doing,work,bite,held.is(Items.SALMON)||held.is(Items.COOKED_SALMON));
        if(state.salmon||state.eatingComb) ((FabricRenderState)state).setData(HeldMeat.KEY,null);
        else HeldMeat.extract(bear,state);
    }
}
