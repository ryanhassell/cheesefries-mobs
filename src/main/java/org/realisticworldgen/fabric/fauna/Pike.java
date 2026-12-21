package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.BulrushBlock;
import org.realisticworldgen.fabric.DuckweedBlock;
import org.realisticworldgen.fabric.FloweringLilyPadBlock;
import org.realisticworldgen.fabric.mob.Concealed;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.LurkGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.PreyFright;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

/** MORE FAUNA MF-B18 (design/more-fauna/pike.md 5 to 9). THE NORTHERN PIKE: a long olive ambush fish of lakes, ponds and slow river
 *  banks, .75 by .3 at SCALE 1 and rolled .70 to 1.30. It never attacks a player.
 *
 *  <ul>
 *  <li><b>LURK.</b> {@link LurkGoal} (the claim kind {@link LooseSpots#LURK}, one to a cell) takes it to a cover cell (a bulrush in it
 *      or beside it, a lily pad or duckweed above it, seagrass or kelp), faces it down the open side and holds 400 to 1200
 *      ticks. With no cover in reach a second {@link LurkGoal} holds it over the bed. At night it rests low over the bed.</li>
 *  <li><b>STRIKE.</b> {@link PikeStrike} is {@link SnapPreyGoal} as the catfish's ambush is, with four changes: it starts only from a
 *      hold; the ONE scan box is 2.5 wider, so it sees prey to 5 blocks while it takes at 2.5; a prey seen beyond 2.5 is
 *      CREPT toward (up to 80 ticks at a quarter of cruise); and every strike COILS 10 ticks still, the tell, before the
 *      6-tick lunge in three dimensions. A take is swallowed 30 ticks. After ANY strike, hit or miss, no scan for 1800 to 3600
 *      ticks (the goal's own cooldown). Not at night.</li>
 *  <li><b>HIDDEN.</b> {@link Concealed}: lurking, creeping and coiling it is no threat to a minnow past 1 block; from the first
 *      lunge tick it is seen, and the strike's other prey fish are kicked away from it ({@link PreyFright}).</li>
 *  <li><b>FLIGHT.</b> A river otter or a heron (or a hand within 3) sends it off in the catfish's burst: 30 ticks at 2.5 times cruise.</li>
 *  </ul>
 *
 *  No vanilla goal is added (the Mind answers a hit), and no entity query runs but the strike's, every 20 ticks, in one box.
 *
 *  <h2>Render contract (pike.md 9)</h2> {@link #mode()}, {@link #coilSide()}, {@link #individual()} and the SCALE attribute. */
public final class Pike extends AbstractFish implements Mind.Holder,SmallFauna,Concealed {
    /** What it is doing (pike.md 9): the synced byte the install card animates. */
    public enum Mode {SWIM,HOVER,LURK,CREEP,COIL,STRIKE,SWALLOW,FLEE,REST,FLOP}
    static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Pike.class,EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Byte> COIL_SIDE=SynchedEntityData.defineId(Pike.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=8D;
    /** The lurk (pike.md 5): the claim kind and its capacity are {@link LooseSpots}', the rest is the pike's. */
    public static final LurkGoal.Spec LURK=new LurkGoal.Spec(LooseSpots.LURK,LooseSpots.LURK_CAPACITY,6,2,400,1200,6,40,1.0D);

    private boolean stocked;
    private Mind mind;
    // Assigned in registerGoals(), which the Mob constructor calls BEFORE this class's field initializers run: no initializer here.
    private PikeStrike strike;
    private LurkGoal lurkCover,lurkBed;
    /** True from the first lunge tick to the end of the lunge: nothing else moves it. */
    private boolean lunging;
    private int fleeing,swallowLeft;
    private double fleeX=1,fleeZ;

    public Pike(EntityType<? extends Pike> type,Level level) {
        super(type,level);
        double angle=random.nextDouble()*Math.PI*2;
        fleeX=Math.cos(angle);fleeZ=Math.sin(angle);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return AbstractFish.createAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.PIKE,random);return mind;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64. */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked pike is never written to a chunk (it despawns behind the player like a fish); a bucketed or named one is. */
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    // ---------------------------------------------------------------- the goals

    /** What a block read says about a cell (see {@link PikeRules#cover}): one read per cell. */
    static int bits(LevelReader level,BlockPos pos) {
        if(!level.hasChunkAt(pos)) return 0;
        var state=level.getBlockState(pos);
        int b=0;
        var fluid=state.getFluidState();
        boolean water=(fluid.is(net.minecraft.world.level.material.Fluids.WATER)||fluid.is(FluidTags.WATER))
                &&state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,pos).isEmpty();
        if(water) b|=PikeRules.WATER;
        if(state.getBlock() instanceof BulrushBlock) b|=PikeRules.BULRUSH;
        if(state.is(net.minecraft.world.level.block.Blocks.LILY_PAD)||state.getBlock() instanceof FloweringLilyPadBlock
                ||state.getBlock() instanceof DuckweedBlock) b|=PikeRules.FLOATING;
        if(state.is(net.minecraft.world.level.block.Blocks.SEAGRASS)||state.is(net.minecraft.world.level.block.Blocks.TALL_SEAGRASS)
                ||state.is(net.minecraft.world.level.block.Blocks.KELP)||state.is(net.minecraft.world.level.block.Blocks.KELP_PLANT)) b|=PikeRules.SEA_PLANT;
        if(!water&&state.isFaceSturdy(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,pos,Direction.UP)) b|=PikeRules.SOLID;
        return b;
    }
    private boolean night() {return PikeRules.night(level().getDefaultClockTime());}
    private boolean calm() {return fleeing==0&&swallowLeft==0;}

    private LurkGoal post(boolean plants) {
        var shelter=new PikeRules.Shelter(plants);
        ToIntFunction<BlockPos> read=p->bits(level(),p);
        return new LurkGoal(this,LURK,(level,cell)->shelter.accepts(read,cell,night()),this::calm) {
            @Override public boolean canUse() {
                if(!super.canUse())return false;
                shelter.chosen(tickCount,night());
                return true;
            }
            @Override protected boolean keepSite(BlockPos cell) {
                return isInWater()&&shelter.keep(read,cell,tickCount,night(),holding(),position());
            }
        };
    }

    /** The strike, the lurk in cover and the lurk over the bed when there is no cover. No wander, no panic, no avoid goal. */
    @Override protected void registerGoals() {
        strike=new PikeStrike(this);
        goalSelector.addGoal(1,strike);
        lurkCover=post(true);
        goalSelector.addGoal(3,lurkCover);
        // Reached only when the cover goal found no cell in reach (it is the lower priority).
        lurkBed=post(false);
        goalSelector.addGoal(4,lurkBed);
    }
    /** Its goals (a test counts them and finds the strike). */
    Set<WrappedGoal> goals() {return goalSelector.getAvailableGoals();}
    PikeStrike strike() {return strike;}
    /** Whether it is lying in a cell right now. */
    boolean holding() {return lurkCover!=null&&lurkCover.holding()||lurkBed!=null&&lurkBed.holding();}

    /** THE STRIKE: {@link SnapPreyGoal} untouched, with the pike's four changes (class comment). Package-private so a test drives it. */
    final class PikeStrike extends SnapPreyGoal {
        final PikeRules.Hunt hunt=new PikeRules.Hunt();
        /** The prey of this strike (the nearest the scan accepted: the same one the base goal chose) and the scan's whole list. */
        LivingEntity target;
        private double nearest;
        private List<LivingEntity> scanned=List.of();

        PikeStrike(Pike mob) {
            super(mob,WildPrey::ok,PikeRules.REACH,PikeRules.COOLDOWN_MIN,PikeRules.COOLDOWN_MAX,true);
        }

        // (a) a strike starts only from a hold
        @Override protected boolean onBed() {return PikeRules.holdingStill(getDeltaMovement().lengthSqr());}
        // (b) the ONE scan box is wider than the take reach
        @Override protected List<LivingEntity> candidates(AABB box) {
            nearest=Double.MAX_VALUE;target=null;
            scanned=super.candidates(box.inflate(PikeRules.WIDEN));
            return scanned;
        }
        /** The base goal picks the nearest accepted candidate by this distance, strictly less, first wins: so is the last "new
         *  nearest" seen here the very prey it chose. */
        @Override protected double distanceTo(LivingEntity t) {
            double d=super.distanceTo(t);
            if(d<nearest) {nearest=d;target=t;}
            return d;
        }
        // (e) the lunge is in three dimensions
        @Override protected void steer(LivingEntity t) {
            if(!lunging) {lunging=true;flinch(t);}
            face(t.position());
            setDeltaMovement(lungeVelocity(center(Pike.this),center(t),false));
        }
        // (f) a take is swallowed
        @Override protected void eat(LivingEntity t) {
            super.eat(t);
            if(!alive(t)||t.isRemoved()) swallowLeft=PikeRules.SWALLOW_TICKS;
        }

        @Override public boolean canUse() {
            if(fleeing>0||swallowLeft>0||night()||!isInWater()) return false;
            if(!super.canUse()||target==null) return false;
            hunt.begin(inReach(hunterBox(),boxOf(target),PikeRules.REACH));
            setCoilSide(sideOf(target));
            return true;
        }
        @Override public boolean canContinueToUse() {
            return fleeing==0&&hunt.phase()!=PikeRules.Hunt.Phase.NONE&&target!=null&&super.canContinueToUse();
        }
        @Override public void start() {
            lunging=false;
            super.start();
        }
        @Override public void stop() {
            lunging=false;
            hunt.reset();
            target=null;
            super.stop();
        }
        @Override public void tick() {
            if(target==null) return;
            var phase=hunt.tick(inReach(hunterBox(),boxOf(target),PikeRules.REACH));
            switch(phase) {
                case CREEP -> {
                    var to=center(target).subtract(center(Pike.this));
                    double len=to.length();
                    if(len>1e-6) setDeltaMovement(to.scale(PikeRules.CREEP_SPEED/len));
                    face(target.position());
                }
                case COIL -> {
                    var v=getDeltaMovement();
                    setDeltaMovement(v.x*.5,v.y*.5,v.z*.5);
                    face(target.position());
                }
                case LUNGE -> super.tick();
                default -> {}
            }
        }

        /** (g) the FLINCH: on the first lunge tick, every OTHER prey fish the scan accepted within 4 blocks is kicked straight away
         *  (the strike's own list, at most 8; no new query). */
        private void flinch(LivingEntity taken) {
            var others=new java.util.ArrayList<LivingEntity>();
            for(var c:scanned) {
                if(c==taken||c==Pike.this||!accepts(c)) continue;
                if(Pike.this.distanceToSqr(c)<=PikeRules.FLINCH_RANGE*PikeRules.FLINCH_RANGE) others.add(c);
            }
            PreyFright.list(Pike.this,others,PikeRules.FLINCH);
        }
    }

    private static Vec3 center(LivingEntity e) {return e.position().add(0,e.getBbHeight()*.5,0);}
    /** Turns it to look at a point (a pike swims where it looks). */
    private void face(Vec3 at) {
        float yaw=(float)(Mth.atan2(at.z-getZ(),at.x-getX())*Mth.RAD_TO_DEG)-90;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }
    /** Which side the prey lies on: 1 to its right, 0 to its left (before it turns to face it). */
    private int sideOf(LivingEntity t) {
        double yaw=Math.toRadians(getYRot());
        double fx=-Math.sin(yaw),fz=Math.cos(yaw),dx=t.getX()-getX(),dz=t.getZ()-getZ();
        return fx*dz-fz*dx>0?0:1;
    }

    // ---------------------------------------------------------------- size

    /** The size, which is the attribute: the renderer and the hitbox both read it. */
    public float scale() {return getScale();}
    void setSize(float scale) {
        var attribute=getAttribute(Attributes.SCALE);
        if(attribute!=null) attribute.setBaseValue(scale);
        refreshDimensions();
    }
    /** The size roll of a new pike (the stock's and an egg's); a bucket or a saved one keeps what it has. */
    void rollSize(RandomSource random) {setSize(PikeRules.rollScale(random));}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData data) {
        var result=super.finalizeSpawn(level,difficulty,reason,data);
        if(reason!=EntitySpawnReason.BUCKET&&reason!=EntitySpawnReason.LOAD&&reason!=EntitySpawnReason.CONVERSION) rollSize(getRandom());
        return result;
    }

    // ---------------------------------------------------------------- bucket, sounds

    /** The bucket remembers the size, so a poured-out pike is as big as the one picked up. */
    @Override public void saveToBucketTag(ItemStack stack) {
        super.saveToBucketTag(stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->tag.putFloat("PikeScale",getScale()));
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        float scale=tag.getFloatOr("PikeScale",1F);
        if(PikeRules.validScale(scale)) setSize(scale);
    }
    @Override public ItemStack getBucketItemStack() {return new ItemStack(PikeContent.BUCKET_OF_PIKE);}

    // A fish has no voice (pike.md 8): vanilla's cod sounds, as the perch does.
    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.PIKE_FLOP;}
    @Override protected SoundEvent getSwimSound() {return WildlifeSounds.PIKE_SWIM;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.PIKE_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.PIKE_DEATH;}
    @Override public int getMaxSpawnClusterSize() {return 1;}

    /** Where a pike may be PLACED outside the stock: an egg, a command, a bucket anywhere in water. */
    public static boolean checkSpawnRules(EntityType<Pike> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- state (synchronised) and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(MODE,(byte)Mode.HOVER.ordinal());
        data.define(COIL_SIDE,(byte)0);
    }
    public Mode mode() {return Mode.values()[Math.clamp(entityData.get(MODE),(byte)0,(byte)(Mode.values().length-1))];}
    private void setMode(Mode mode) {if(mode()!=mode) entityData.set(MODE,(byte)mode.ordinal());}
    /** 0 when the prey lies to its left, 1 to its right: the side the S bends toward. */
    public int coilSide() {return entityData.get(COIL_SIDE);}
    private void setCoilSide(int side) {if(coilSide()!=side) entityData.set(COIL_SIDE,(byte)side);}
    /** 0..1 from the UUID, for asymmetry (the rest's tail curl, the fins out of step). */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFFL)/65535F;}
    public boolean inWater() {return isInWater();}

    // ---------------------------------------------------------------- Concealed (MF-G0)

    /** Lying in cover, creeping or coiled: no threat to a minnow past {@link #seenWithin()}. */
    @Override public boolean concealed() {return PikeRules.concealed(mode());}
    @Override public double seenWithin() {return 1;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        serverStep();
    }
    /** What a pike does each server tick after vanilla's own step (package-private: a test drives it on the plain test level, which
     *  is no {@code ServerLevel} and so cannot run {@code Mob.serverAiStep}). */
    void serverStep() {
        if(!isInWater()) {setMode(Mode.FLOP);return;}
        mind().tick(this);
        if(!lunging) {
            if(fleeing==0&&mind().fear()>=.8F&&mind().threatAt() instanceof Vec3 at) {
                double dx=getX()-at.x,dz=getZ()-at.z,d=Math.sqrt(dx*dx+dz*dz);
                if(d<mind().flightFrom(this,mind().threat())*1.2) {
                    if(d<1e-3) {dx=fleeX;dz=fleeZ;d=1;}
                    fleeX=dx/d;fleeZ=dz/d;
                    fleeing=PikeRules.FLEE_FOR;
                    getNavigation().stop();
                }
            }
            if(fleeing>0) fleeStep();
            else if(swallowLeft>0) swallowStep();
        }
        boolean dark=night();
        boolean settled=dark?holding():lurkCover!=null&&lurkCover.holding();
        setMode(PikeRules.mode(true,fleeing>0,strike==null?PikeRules.Hunt.Phase.NONE:strike.hunt.phase(),swallowLeft,dark,settled,
                getDeltaMovement().lengthSqr()));
    }
    /** The catfish's burst: 30 ticks at 2.5 times cruise, easing, the claim dropped (the lurk goals' {@code calm} turns false). */
    private void fleeStep() {
        fleeing--;
        double ease=Math.max(.3,fleeing/(double)PikeRules.FLEE_FOR);
        var v=getDeltaMovement();
        setDeltaMovement(fleeX*PikeRules.FLEE_SPEED*ease,v.y*.5,fleeZ*PikeRules.FLEE_SPEED*ease);
        float yaw=(float)(Mth.atan2(fleeZ,fleeX)*Mth.RAD_TO_DEG)-90;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }
    /** The swallow: still, two head shakes (the model's), 30 ticks. */
    private void swallowStep() {
        swallowLeft--;
        var v=getDeltaMovement();
        setDeltaMovement(v.x*.5,v.y*.5,v.z*.5);
    }

    /** Ticks of flight left and of swallow left (a test reads them). */
    int fleeing() {return fleeing;}
    int swallowLeft() {return swallowLeft;}
    /** Hands it a swallow (a test). */
    void swallow(int ticks) {swallowLeft=ticks;}
}
