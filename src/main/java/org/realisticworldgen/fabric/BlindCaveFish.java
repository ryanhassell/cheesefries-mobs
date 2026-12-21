package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** R291. The blind cave fish of the subterranean rivers, the cave pools and the anchialine caves.
 *
 *  A pale eyeless animal the length of a hand, with no pigment to speak of and nothing that could be called a face. It
 *  does three things, and each of them is what a real cave fish does instead of seeing:
 *
 *  <ul>
 *  <li><b>It drifts.</b> Slowly, on no errand, nose a little down, because a fish in a cave has nowhere to be and
 *      nothing to save its energy for but the next time the water brings something past. In still water it angles along a nearby wall of rock. This is the resting state and
 *      it is most of the animal's life.</li>
 *  <li><b>It holds against the current.</b> In the running channel of a cave river it turns to face UPSTREAM and swims
 *      exactly hard enough to stay where it is -- rheotaxis, which is how a blind animal in moving water knows which
 *      way is which without a landmark. It is also the one thing in this mod that tells a player which way water runs
 *      underground: a cave river's passage looks the same in both directions, and a shoal of these all pointing one way
 *      points AT the head of the system and away from the resurgence. A player who works that out can walk out of a
 *      cave river he is lost in, which is a use (R302) made of nothing but the animal's own behaviour.</li>
 *  <li><b>It flinches from light.</b> Not from a player: from LIGHT. A torch in the hand, a lantern set down, a
 *      campfire on the bank -- anything that raises the block light at its head past {@link #LIGHT} sends it backing
 *      away, hard, for a couple of seconds. Which means the way to get near one, or to catch one, is to come in the
 *      dark; and the way to clear a pool of them is to light it. That is the interaction, and it is the opposite of
 *      every other animal in the game.</li>
 *  </ul>
 *
 *  <h2>It reads the water it is in</h2>
 *  R291's last clause. An anchialine cave (R275) has fresh rain water floating on sea water that came in under the
 *  rock, with a halocline between them, and the animal that lives there is a SALT-water animal: it belongs under the
 *  layer. So the fish asks {@link org.realisticworldgen.planet.AnchialineCaves}' column for its halocline and will not
 *  cross it -- rising into the lens costs it a push back down every tick until it is under again. In a cave river,
 *  where there is one water, the same code does nothing at all. A player who swims down through a halocline into a
 *  cloud of them has learned where the salt water is by looking at the animals in it.
 *
 *  <h2>Cheap by construction</h2>
 *  No goals. Three states, each a few lines of arithmetic on its own velocity, as R348's flying fish is. The light is
 *  read at the fish's own head once every {@link #LOOK} ticks and the four samples round it only if that one is lit at
 *  all; the halocline is read from the model once every {@link #READ} ticks and cached; the current is one fluid-state
 *  read of the block it is already standing in. A drifting fish feels ahead every eight ticks and checks clearance only at a rock face. */
public final class BlindCaveFish extends AbstractFish implements Mind.Holder {
    /** What it is doing. */
    public enum Action {DRIFT,HOLD,FLINCH}
    private static final EntityDataAccessor<Byte> ACTION=SynchedEntityData.defineId(BlindCaveFish.class,EntityDataSerializers.BYTE);

    /** Block light at its own head that it will not sit in, and the blocks out it samples to find which way the light is. */
    public static final int LIGHT=3;
    public static final double LIGHT_STEP=3;
    /** Ticks between one look at the light and the next, and between one reading of the water and the next. */
    public static final int LOOK=10,READ=20;
    /** Ticks a flinch lasts, and the blocks a tick it puts into getting away. */
    public static final int FLINCH_FOR=34;
    public static final double FLINCH_SPEED=.11;
    /** The drift: blocks a tick it puts into going nowhere, and the ticks one heading lasts. */
    public static final double DRIFT_SPEED=.008;
    public static final int WANDER_MIN=60,WANDER_MAX=160;
    /** Horizontal flow, squared, over which the water counts as RUNNING and the fish turns to face it. */
    public static final double RUNNING=1e-6;
    /** What a holding fish gives back against the flow, as a share of the flow's own push: over 1, so it creeps
     *  upstream a little rather than merely not losing ground, which is what a real one does. */
    public static final double HOLD_BACK=1.15;
    /** The most of a block a tick it adds to get itself back under a halocline, and the blocks under one it aims for. */
    public static final double SINK=.018,UNDER=1.2;

    private int flinch,wander,read;
    private final CaveFishWall wall=new CaveFishWall();
    private double headingX=1,headingZ;
    /** The halocline this fish is under, or NaN where the water it is in has none. Read from the model, not every tick. */
    private double halocline=Double.NaN;
    /** Client only: how far into the hold and the flinch, 0 to 1, now and last tick. */
    public float hold,holdO,startle,startleO;

    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.BLIND_CAVE_FISH,random);return mind;}
    public BlindCaveFish(EntityType<? extends BlindCaveFish> type,Level level) {
        super(type,level);
        double angle=random.nextDouble()*Math.PI*2;
        headingX=Math.cos(angle);headingZ=Math.sin(angle);
        wander=random.nextInt(WANDER_MAX);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,2.0).add(Attributes.MOVEMENT_SPEED,.5);
    }
    /** No goals at all. Everything this animal does is arithmetic in {@link #aiStep}, and a random-swim goal on top of
     *  it would fight the current-hold for the same velocity every tick. */
    @Override protected void registerGoals() {}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACTION,(byte)Action.DRIFT.ordinal());
    }
    public Action action() {return Action.values()[Math.clamp(entityData.get(ACTION),(byte)0,(byte)(Action.values().length-1))];}
    private void setAction(Action action) {if(action()!=action) entityData.set(ACTION,(byte)action.ordinal());}

    @Override public ItemStack getBucketItemStack() {return new ItemStack(CaveWaterLife.BUCKET_OF_BLIND_CAVE_FISH);}
    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.BLIND_CAVE_FISH_FLOP;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getSwimSound() {return WildlifeSounds.BLIND_CAVE_FISH_SWIM;}
    /** It is a cave animal and it never goes home: one that has swum out of the cave a player carried it to should
     *  still be there tomorrow, which is what makes a bucket of them a thing worth carrying. */
    @Override public boolean removeWhenFarAway(double distance) {return !fromBucket()&&super.removeWhenFarAway(distance);}

    /** The coarse gate is the {@code underground_water_creature} list of the subterranean river and anchialine cave
     *  biomes; the fine one is here, and it is the model's own hydrology. The water must be water the chunk agrees is
     *  water, in one of the two systems R291 names, in the DARK -- a cave fish in a lit pool is a cave fish that has
     *  already fled -- and, where there is a halocline, in the salt under it and not in the lens over it.
     *
     *  Off a planet of this mod (a vanilla world, another mod's dimension) the model is absent and the rule cannot be
     *  answered, so nothing spawns, which is the right way round: R202's cause is the whole point of the animal. */
    public static boolean checkSpawnRules(EntityType<BlindCaveFish> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.BUCKET) return true;
        if(level.getBrightness(LightLayer.BLOCK,pos)>LIGHT) return false;
        return MobSpawns.inCaveWater(level,pos,false,true);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()||!isInWater()) {wall.stop();return;}
        if(--read<=0) {read=READ;readTheWater();}
        // R433: a fish that feels something coming through the water -- a swimmer, a hand, the olm that eats it --
        // flinches away from where it felt it, the same straight bolt the light gives it.
        mind().tick(this);
        if(flinch==0&&mind().fear()>=.8F&&mind().threatAt() instanceof net.minecraft.world.phys.Vec3 at) {
            double dx=getX()-at.x,dz=getZ()-at.z,d=Math.sqrt(dx*dx+dz*dz);
            if(d<mind().flightFrom(this,mind().threat())*1.2) {
                if(d<1e-3) {dx=headingX;dz=headingZ;d=1;}
                headingX=dx/d;headingZ=dz/d;
                flinch=FLINCH_FOR;setAction(Action.FLINCH);
            }
        }
        if(flinch>0) {wall.stop();flinching();return;}
        if((tickCount+getId())%LOOK==0&&fromTheLight()) {wall.stop();return;}
        swim();
    }
    /** The client eases the two shows rather than switching them, so the body stiffens into its hold and shivers out of
     *  its flinch instead of snapping between poses. */
    private void ease() {
        holdO=hold;startleO=startle;
        float wantHold=action()==Action.HOLD?1:0,wantStartle=action()==Action.FLINCH?1:0;
        hold=Math.clamp(hold+Math.clamp(wantHold-hold,-.09F,.09F),0,1);
        startle=Math.clamp(startle+Math.clamp(wantStartle-startle,-.30F,.30F),0,1);
    }

    /** WHICH WATER THIS IS. One model read every {@link #READ} ticks: where the halocline is here, or NaN where the
     *  system has none. Cached, because an animal that asks a planet model a question every tick is an animal that
     *  costs more than it is worth. */
    private void readTheWater() {
        halocline=Double.NaN;
        var planet=MobSpawns.planet(level());
        if(planet==null) return;
        var column=MobSpawns.anchialine(planet,getBlockX(),getBlockZ());
        if(column!=null) halocline=column.haloclineY;
    }
    /** How far above the halocline the fish is, or 0 where there is none to be above. */
    public double aboveHalocline() {return Double.isNaN(halocline)?0:getY()-halocline;}

    /** The current at the fish's own block. One fluid-state read; the flow of running water is a vector vanilla already
     *  computes for its own physics, so this is the water telling the fish which way it is going rather than the fish
     *  working it out. */
    private Vec3 current() {
        var fluid=level().getFluidState(blockPosition());
        if(!fluid.is(FluidTags.WATER)) return Vec3.ZERO;
        return fluid.getFlow(level(),blockPosition());
    }

    /** Drifting, or holding: the same method, because whether it holds is a fact about the water and not a decision. */
    private void swim() {
        boolean known=CaveFishWall.flowReady(level(),blockPosition());
        var flow=known?current():Vec3.ZERO;
        boolean running=flow.x*flow.x+flow.z*flow.z>RUNNING;
        var v=getDeltaMovement();
        double up=sinkUnderTheLayer();
        if(running) {
            wall.stop();
            setAction(Action.HOLD);
            // Facing INTO it, and giving back a little more than it takes: the fish holds station and creeps upstream.
            double length=Math.sqrt(flow.x*flow.x+flow.z*flow.z);
            headingX=-flow.x/length;headingZ=-flow.z/length;
            setDeltaMovement((v.x-flow.x*HOLD_BACK)*.86,(v.y+up)*.82,(v.z-flow.z*HOLD_BACK)*.86);
            faceHeading();
            return;
        }
        setAction(Action.DRIFT);
        var stroke=wall.step(level(),position(),headingX,headingZ,tickCount,getId(),
                known&&hurtTime==0&&!isNoAi()&&isAlive()&&mind().fear()<.45F
                        &&getScale()<=1&&CaveFishWall.steady(v,up));
        if(stroke!=null) {
            headingX=stroke.x();headingZ=stroke.z();
            setDeltaMovement(stroke.velocity());
            faceHeading();
            return;
        }
        if(--wander<=0) {
            wander=WANDER_MIN+random.nextInt(WANDER_MAX-WANDER_MIN);
            double angle=Mth.atan2(headingZ,headingX)+(random.nextDouble()-.5)*1.9;
            headingX=Math.cos(angle);headingZ=Math.sin(angle);
        }
        setDeltaMovement((v.x+headingX*DRIFT_SPEED)*.88,(v.y+up)*.84,(v.z+headingZ*DRIFT_SPEED)*.88);
        faceHeading();
    }
    /** R291's last clause, as one number. In an anchialine cave the fish is pushed DOWN whenever it is over the
     *  halocline and held a little under it; where there is no halocline this is zero and the fish swims level. */
    private double sinkUnderTheLayer() {
        return layerPush(getY(),halocline);
    }
    static double layerPush(double y,double boundary) {
        if(Double.isNaN(boundary)) return 0;
        double above=y-boundary;
        if(above<=-UNDER) return 0;
        return -Math.clamp((above+UNDER)*.02,0,SINK);
    }

    /** A light it will not sit in. The block light at its own head, and -- only if that is lit at all -- four samples
     *  round it, so it backs away from the brightest rather than in a random direction. Five lookups, once a second at
     *  most, and in an unlit cave the first one ends it. */
    private boolean fromTheLight() {
        int lit=level().getBrightness(LightLayer.BLOCK,blockPosition());
        if(lit<=LIGHT) return false;
        double awayX=0,awayZ=0;int worst=lit;
        for(int k=0;k<4;k++) {
            double dx=k==0?LIGHT_STEP:k==1?-LIGHT_STEP:0,dz=k==2?LIGHT_STEP:k==3?-LIGHT_STEP:0;
            int light=CaveFishWall.light(level(),BlockPos.containing(getX()+dx,getY(),getZ()+dz));
            if(light>worst) {worst=light;awayX=-dx;awayZ=-dz;}
        }
        if(awayX==0&&awayZ==0) {
            // Lit all round: it cannot tell where from, so it bolts on the heading it already had, which is what a
            // blind animal in a lit pool actually does.
            awayX=headingX;awayZ=headingZ;
        }
        double length=Math.sqrt(awayX*awayX+awayZ*awayZ);
        headingX=awayX/length;headingZ=awayZ/length;
        flinch=FLINCH_FOR;
        setAction(Action.FLINCH);
        return true;
    }
    /** Away, fast, and then it settles. The flinch does not steer: a frightened cave fish goes in a straight line until
     *  it has run out of fright, which is why a lit pool empties into the passage next to it. */
    private void flinching() {
        flinch--;
        var v=getDeltaMovement();
        double ease=flinch/(double)FLINCH_FOR;
        double up=sinkUnderTheLayer();
        setDeltaMovement((v.x+headingX*FLINCH_SPEED*ease)*.90,(v.y+up)*.86,(v.z+headingZ*FLINCH_SPEED*ease)*.90);
        faceHeading();
        if(flinch<=0) setAction(Action.DRIFT);
    }

    private void faceHeading() {
        float yaw=(float)(Mth.atan2(headingZ,headingX)*(180/Math.PI))-90;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return WildlifeSounds.BLIND_CAVE_FISH_HURT;
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return WildlifeSounds.BLIND_CAVE_FISH_DEATH;}
}
