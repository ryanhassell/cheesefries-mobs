package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.SeaOtter;
import org.realisticworldgen.fabric.fauna.ExtraCoats;

/** R296. Draws a sea otter with its model ({@link SeaOtterModel}) and its authored skin -- a pup with its own. Nothing is
 *  rotated on the pose stack: the roll onto its back and every pitch are the body's own, about its own long axis. */
public final class SeaOtterRenderer extends AgeableMobRenderer<SeaOtter,SeaOtterRenderState,SeaOtterModel> {
    private static final String SPECIES="sea_otter";
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,SPECIES),"main");
    /** The pup uses its own skin and the same UV layout as the adult. */
    public static final ModelLayerLocation PUP_LAYER=new ModelLayerLocation(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,SPECIES+"_pup"),"main");
    private static final ExtraCoatTextures COATS=new ExtraCoatTextures(SPECIES,"_pup");
    /** Scale the model here. MobRenderer already scales the shadow by the pup's ageScale. */
    public static final float PUP_SCALE=.5F;

    public SeaOtterRenderer(EntityRendererProvider.Context context) {
        super(context,new SeaOtterModel(context.bakeLayer(LAYER)),new SeaOtterModel(context.bakeLayer(PUP_LAYER)),.5F);
    }
    @Override public Identifier getTextureLocation(SeaOtterRenderState state) {return COATS.get(state.coat,state.isBaby);}
    @Override public SeaOtterRenderState createRenderState() {return new SeaOtterRenderState();}
    @Override public void extractRenderState(SeaOtter entity,SeaOtterRenderState state,float partialTicks) {
        super.extractRenderState(entity,state,partialTicks);
        state.coat=ExtraCoats.variant(SPECIES,entity.getUUID());
        var look=entity.look();
        float p=partialTicks;
        state.back=look.back(p);state.land=look.land(p);
        state.effort=look.swim.effort(p);state.stroke=look.swim.stroke(p);
        state.pitch=look.swim.pitch(p);state.turn=look.swim.turn(p);
        state.forage=look.forage(p);
        state.groom=look.groom(p);state.groomPhase=look.rollPhase(p);
        state.crack=look.crack(p);state.strike=look.strike(p);state.blows=entity.blows();
        state.eat=look.eat(p);
        state.wrapping=look.wrapping(p);state.sleep=look.sleep(p);state.wrap=look.wrap(p);
        state.alarm=look.alarm(p);state.haul=look.haul(p);state.shake=look.shake(p);
        state.prey=entity.prey().drawn();
        state.stone=entity.hasStone();state.stoneOut=look.stoneOut(p);
        state.riding=entity.getVehicle() instanceof SeaOtter;
        state.carrying=entity.getFirstPassenger() instanceof SeaOtter;
        state.pupCare=state.carePhase=0;
        if(state.riding||state.carrying) {
            var carrier=entity.getVehicle() instanceof SeaOtter parent?parent:entity;
            var action=carrier.act();
            if((action==SeaOtter.Act.GROOM||action==SeaOtter.Act.FLOAT)&&carrier.isInWater()&&carrier.isAlive()
                    &&carrier.getFirstPassenger() instanceof SeaOtter pup&&pup.isBaby()&&pup.act()==SeaOtter.Act.FLOAT) {
                state.pupCare=carrier.look().pupCare(p);
                state.carePhase=carrier.look().phase(p);
            }
        }
        state.raftSide=entity.act()==SeaOtter.Act.FLOAT&&!entity.isPassenger()&&entity.getFirstPassenger()==null
                ?look.raftSide(p):0F;
        state.individual=(entity.getUUID().getMostSignificantBits()>>>40)/(float)(1<<24);
        state.rollSide=(entity.getUUID().getLeastSignificantBits()&1)==0?1:-1;
    }
    @Override protected void scale(SeaOtterRenderState state,PoseStack poseStack) {
        super.scale(state,poseStack);
        if(state.isBaby) poseStack.scale(PUP_SCALE,PUP_SCALE,PUP_SCALE);
    }
}
