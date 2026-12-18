package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;

import java.util.function.Consumer;
import java.util.function.Function;

/** R311 revised, from play: "have the wolves or any hunting animal have the raw meat in its mouth and eating it". THE
 *  PIECE IN THE MOUTH, drawn.
 *
 *  A scavenger that picks a piece of meat up off the ground holds it in its main hand (ScavengeGoal), which the server sends
 *  every client through vanilla's equipment sync. Vanilla's fox draws its main hand in its mouth with a layer of its own;
 *  this draws it for the rest -- a vanilla WOLF (its
 *  renderer's state is filled by {@code WolfMeatMixin}, and this layer is added to it through Fabric's layer callback,
 *  R335: nothing of vanilla's is replaced) and this mod's BROWN BEAR.
 *
 *  The stack rides the model's own parts: the layer walks the chain from the body to the jaw the model has posed this
 *  frame, so the piece moves with every tug of the head, and is laid across the jaws the way a dog carries a stick. */
public final class HeldMeat {
    private HeldMeat() {}

    /** The piece in the mouth, on a render state, or absent. */
    public static final RenderStateDataKey<ItemStackRenderState> KEY=RenderStateDataKey.create(()->"realistic_worldgen:held_meat");

    /** Fills {@code state} from the animal's main hand: called from a renderer's own extraction. */
    public static void extract(LivingEntity animal,EntityRenderState state) {
        var stack=animal.getMainHandItem();
        ItemStackRenderState item=null;
        if(!stack.isEmpty()) {
            item=new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForLiving(item,stack,ItemDisplayContext.GROUND,animal);
        }
        ((FabricRenderState)state).setData(KEY,item);
    }
    static ItemStackRenderState of(EntityRenderState state) {return ((FabricRenderState)state).getData(KEY);}

    /** Where the mouth is: the chain of parts from the root to the part the jaws hang from, and the point of the jaws in
     *  that last part, in model units. */
    public record Mouth(float x,float y,float z,float size,Consumer<PoseStack> turn) {
        /** The default turn, {@link HeldMeat#turn}: wolf and bear use it. */
        public Mouth(float x,float y,float z,float size) {this(x,y,z,size,HeldMeat::turn);}
    }

    /** Where each jaw that carries a piece is, and the chain to walk to it. ONE set of numbers, because the offline
     *  sheets (MeatStudioMain) draw the piece from these too: a picture made from other numbers would prove nothing
     *  about what the game draws. The chains are named as paths from the model's root so the studio, which has a baked
     *  root and no model object, can walk the same ones. */
    public static final Mouth WOLF=new Mouth(0,3F,-3.6F,.58F),BEAR=new Mouth(0,2.75F,-4.5F,.8F),BEAR_CUB=new Mouth(0,1.9F,-2.8F,.8F),
    /** OT-5. The river otter's: the centre of the muzzle box (x -1.5..1.5, y -1..1, z -2..0) pushed to its tip, which is
     *  where the old fish prop was drawn. The pup is the same point (the layer scales a baby by .6). It carries its own
     *  turn, {@link #otterTurn}. */
            OTTER=new Mouth(0,.7F,-2.4F,.88F,HeldMeat::otterTurn),OTTER_PUP=new Mouth(0,1.38F,-2.6F,1.08F,HeldMeat::otterTurn),
    /** MF-I4. The raccoon's: the tip of the muzzle box (x -1.5..1.5, y .5..1.5, z -3..-2, in the head), where it carries a piece while it
     *  walks; the kit's muzzle is the same point (the layer scales a baby by .6). */
            RACCOON=new Mouth(0,1F,-3F,.42F),
    /** MF-I4. The raccoon's hands (DOUSE and EAT): the left fore leg's paw end moved to the midline between the two paws. */
            RACCOON_HANDS=new Mouth(-1.25F,3F,-1.5F,.42F),
    /** Kit anchors include the half-scale root, so the item size here is in double-density units. */
            RACCOON_KIT=new Mouth(0,.75F,-2F,.84F),
            RACCOON_KIT_HANDS=new Mouth(-2.5F,4F,-1F,.84F);
    public static final String WOLF_CHAIN="head/real_head",BEAR_CHAIN="body/head/snout",
            OTTER_CHAIN="body/neck/head/muzzle",RACCOON_CHAIN="head/muzzle",RACCOON_HANDS_CHAIN="fore_l";

    /** HOW THE PIECE IS TURNED in the jaws, for every carrier. A model's own space has y DOWN (the entity renderer
     *  flips it), so an item put in it unturned hangs upside down and facing the animal's back.
     *
     *  Chosen by looking (MeatStudioMain --orient wrote the four candidates side by side): laid FLAT across the jaws --
     *  the first try -- is a plate, and a plate seen from a player's own height is a red LINE under the chin that reads
     *  as a collar, not as meat. This stands the piece up, broadside along the animal's length, so it hangs out of the
     *  mouth the way a dog carries a steak and reads as meat from the side, from three-quarters and from above; from
     *  dead in front it is edge on, which is the one angle a carried thing genuinely is. */
    public static void turn(PoseStack pose) {
        pose.rotateDegrees(Axis.ZP,180);
        pose.rotateDegrees(Axis.YP,90);
    }

    /** The river otter's turn: the item's long axis ACROSS the jaws, broadside forward and tilted so it is not edge on from
     *  the side. Vanilla's fish sprites lie on the diagonal, so the diagonal is brought level (Z 180 for the model's y down,
     *  then Z -45) and the whole piece is turned 35 degrees about the vertical. Chosen by looking:
     *  {@code MeatStudioMain --orient river_otter}. */
    public static void otterTurn(PoseStack pose) {
        pose.rotateDegrees(Axis.ZP,180);
        pose.rotateDegrees(Axis.ZP,-45);
        pose.rotateDegrees(Axis.YP,35);
    }

    /** THE LAYER: the piece walked down {@code chain} to the {@code mouth}, laid across the jaws. */
    public static final class Layer<S extends LivingEntityRenderState,M extends EntityModel<? super S>> extends RenderLayer<S,M> {
        private final Function<M,ModelPart[]> chain;
        private final Mouth mouth,babyMouth;
        public Layer(RenderLayerParent<S,M> parent,Function<M,ModelPart[]> chain,Mouth mouth) {this(parent,chain,mouth,mouth);}
        /** For an animal whose young has a muzzle of its own proportions: the mouth a baby's piece is laid at. */
        public Layer(RenderLayerParent<S,M> parent,Function<M,ModelPart[]> chain,Mouth mouth,Mouth babyMouth) {
            super(parent);
            this.chain=chain;this.mouth=mouth;this.babyMouth=babyMouth;
        }
        @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,S state,float yaw,float pitch) {
            var meat=of(state);
            if(meat==null||meat.isEmpty()) return;
            pose.pushPose();
            for(var part:chain.apply(getParentModel())) part.translateAndRotate(pose);
            var at=state.isBaby?babyMouth:mouth;
            pose.translate(at.x()/16F,at.y()/16F,at.z()/16F);
            at.turn().accept(pose);
            float s=at.size()*(state.isBaby?.6F:1);
            pose.scale(s,s,s);
            meat.submit(pose,collector,light,OverlayTexture.NO_OVERLAY,state.outlineColor);
            pose.popPose();
        }
    }
}
