package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.CanopyLife;
import org.realisticworldgen.fabric.mob.ClimbTrunkGoal;
import org.realisticworldgen.fabric.mob.ColonyDenGoal;
import org.realisticworldgen.fabric.mob.GlideGoal;
import org.realisticworldgen.fabric.mob.GliderFlight;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.NectarGoal;
import org.realisticworldgen.fabric.mob.RideShoulderGoal;
import org.realisticworldgen.fabric.mob.Trees;
import org.realisticworldgen.planet.Year;

import java.lang.ref.WeakReference;

/** R401, R302, R334, R400. THE SUGAR GLIDER: a fist of animal with an enormous eye, a membrane, and somewhere to be.
 *
 *  <h2>A day and a night of it</h2>
 *  It is NOCTURNAL and that is the shape of everything else. Through the day it is in a den with the rest of its
 *  colony, curled in a ball with its tail over its face, and a player who only plays days will find a wood that sounds
 *  empty. At dusk ({@link #WAKES}) it wakes, stretches, grooms, and goes UP -- {@link ClimbTrunkGoal} takes it up the
 *  outside of a real trunk at a run -- and then the night is blossom and sap ({@link NectarGoal}) reached by GLIDING
 *  between crowns ({@link GlideGoal}, {@link GliderFlight}), which is the thing worth watching and the thing this
 *  animal is for. Before dawn it goes home, and the colony piles up ({@link ColonyDenGoal}).
 *
 *  <h2>Taming is a slope, not a coin</h2>
 *  R401: "over several offerings rather than one lucky feed, with the trust visible in how close it will come." So
 *  there is no taming roll at all. Every accepted offering of sap, blossom or fruit adds {@link #TRUST_PER_FEED} to a
 *  number that is saved, synced and visible: {@link #keepAway()} is derived from it, so an untrusting glider freezes
 *  and stares from six blocks and a trusting one lets a player walk up to it. At {@link #TRUST_TAME} it is tame, and
 *  what tame buys is the shoulder ({@link RideShoulderGoal}).
 *
 *  <h2>What it is wired to, and what is a seam</h2>
 *  LIVE: the colony and the shared den; R369's pollen, carried between real blossom and delivered as a real
 *  pollination; the alarm. SEAMS in {@link CanopyLife}, because the branches that own them are not on this one:
 *  R303's tree hollows (it dens in a leaf nest in a fork until they land), R307's woodpecker sap wells (it lives on
 *  blossom until they do) and R313's owls (it alarms at whatever is hunting it, which is less than the requirement
 *  asks). Each is one named method with the contract written against it. */
public final class SugarGlider extends TamableAnimal
        implements MobBehaviour.Busy,MobBehaviour.Keeps,ClimbTrunkGoal.Climber,NectarGoal.Nectars,RideShoulderGoal.Rider,
        ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(SugarGlider.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(SugarGlider.class,EntityDataSerializers.BYTE);
    /** Trust, 0 to 100, synced because the client draws it: how close it will let a player come is what trust LOOKS
     *  like, and a client that did not know it would draw a fearless animal backing away. */
    private static final EntityDataAccessor<Byte> TRUST=SynchedEntityData.defineId(SugarGlider.class,EntityDataSerializers.BYTE);
    /** Synced pose and pollen flags. */
    private static final EntityDataAccessor<Byte> FLAGS=SynchedEntityData.defineId(SugarGlider.class,EntityDataSerializers.BYTE);
    private static final int CLIMBING=1,HEAD_DOWN=2,GLIDING=4,ASLEEP=8,POLLEN=16,SHOULDER=32;
    private RideShoulderGoal ride;
    private boolean needsLanding;
    private WeakReference<Player> shoulderCarrier;
    private static final int BRUSH_PAUSE=10,GROOM_TICKS=36;
    private @Nullable Vec3 brushStart;
    private int brushTicks,brushReady;
    private boolean brushShown;
    private static final int SETTLE_TICKS=60;
    private @Nullable Vec3 restAt;
    private int stillTicks;
    private static final int POLLEN_REST=20*60;
    private long gatherAfter;
    private @Nullable BlockPos gardenAt;
    private @Nullable BlockState gardenPlant;
    private @Nullable Vec3 gardenStart;
    private int gardenTicks;

    // ---------------------------------------------------------------- the numbers the animal is

    /** THE GLIDE. A sugar glider does about two along for one down and covers fifty metres from a tall tree; the ratio
     *  is what {@link GliderFlight#wouldReach} spends and is therefore the single number that decides whether the
     *  animal ever looks like it can fly. Speed is blocks a tick along the line; the shove is the jump off the trunk. */
    public static final double GLIDE_RATIO=2.4,GLIDE_SPEED=.42,GLIDE_SHOVE=.30;
    /** Dusk and dawn, as a share of the day: awake between them. 0 is sunrise, .5 is sunset. */
    public static final float WAKES=.47F,SLEEPS=.99F;
    /** How fast it burns what it ate, and how hungry it has to be to go looking. A small warm animal burns fast. */
    public static final float BURN=.00013F,HUNGRY=.80F;
    /** Trust: what one accepted offering is worth, and what it takes to be tame. Six or seven feeds, which is R401's
     *  "several offerings rather than one lucky feed" and is deliberately not a number a player can shortcut. */
    public static final int TRUST_PER_FEED=15,TRUST_TAME=90;
    /** How far a completely wild one keeps, and how far a completely trusting one does. Blocks. */
    public static final double KEEP_AWAY_WILD=6.0,KEEP_AWAY_TAME=1.2;
    /** How long an owl keeps a whole wood on the ground, in ticks, once one has been seen. */
    public static final int ALARMED_FOR=300;

    private float fed=.6F;
    private int trustScore;
    private static final int HAND_FEED_TICKS=30;
    private WeakReference<Player> feeder;
    private Vec3 offeredAt;
    private int biteLeft;
    private BlockPos den,trunk,pollenFrom;
    private int pollinations,alarmed;
    /** Made in {@link #registerGoals}, NOT by a field initializer: the goals are registered from inside Mob's own
     *  constructor, before this class's initializers run, so an initialised field was still null when the glide goal was
     *  handed it -- and the first tick that asked the goal crashed the server ("Ticking entity", found by the world smoke).
     *  A field with no initializer is not reassigned after the super constructor returns, so what is made there stays. */
    private GliderFlight flight;

    /** Client only: the eased blends the model reads. */
    public float climb,climbO,spread,spreadO,sleep,sleepO,alarm,alarmO,steer,steerO;

    public SugarGlider(EntityType<? extends SugarGlider> type,Level level) {
        super(type,level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.LEAVES,0);
    }

    public static AttributeSupplier.Builder createAttributes() {
        // Almost nothing of it: three hearts, and quick. A glider survives by being somewhere a thing that wants it
        // cannot follow, which is up a tree and then in the air, and never by taking a hit.
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,6.0)
                .add(Attributes.MOVEMENT_SPEED,.30)
                .add(Attributes.FOLLOW_RANGE,20)
                .add(Attributes.STEP_HEIGHT,1.0)
                .add(Attributes.SAFE_FALL_DISTANCE,12.0)
                // Read every tick by the TemptGoal on 26.3; missing, it throws and crashes the world (the squirrel did).
                .add(Attributes.TEMPT_RANGE,10);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        // R313 SEAM. An owl is the thing it actually dies of, so this sits above everything including the den.
        goalSelector.addGoal(1,new AvoidEntityGoal<>(this,Mob.class,CanopyLife::isOwl,14F,1.6,2.0,mob->true));
        // Gliders don't defend their owner. A recent hit on the owner mustn't release a stay order
        // to lower-priority goals. Swimming and owl avoidance can still interrupt it.
        goalSelector.addGoal(2,new SitWhenOrderedToGoal(this) {
            @Override public boolean canUse() {
                return isTame()&&isOrderedToSit()&&isAlive()&&onGround()&&!isInWater()&&!isPassenger();
            }
            @Override public boolean canContinueToUse() {return isTame()&&super.canContinueToUse();}
        });
        ride=new RideShoulderGoal(this,this,this::getOwnerOrNull,1.2,this::willingToRide);
        goalSelector.addGoal(2,ride);
        if(flight==null) flight=new GliderFlight(this,GLIDE_RATIO,GLIDE_SPEED,GLIDE_SHOVE);
        goalSelector.addGoal(3,new GlideGoal(this,this,this,flight,this::willingToGlide));
        goalSelector.addGoal(4,new ColonyDenGoal(this,this,this,1.1,this::sleepy));
        goalSelector.addGoal(5,new ClimbTrunkGoal(this,this,this,1.2,this::wantsToBeUp));
        goalSelector.addGoal(6,new NectarGoal(this,this,this,1.1,this::feeding));
        goalSelector.addGoal(7,new TemptGoal(this,1.0,stack->freeToMove()&&isFood(stack),false));
        goalSelector.addGoal(8,new BreedGoal(this,1.0));
        goalSelector.addGoal(9,new FollowParentGoal(this,1.1));
        goalSelector.addGoal(10,new WaterAvoidingRandomStrollGoal(this,.8));
        goalSelector.addGoal(11,new LookAtPlayerGoal(this,Player.class,6F));
        goalSelector.addGoal(12,new RandomLookAroundGoal(this));
    }

    // ---------------------------------------------------------------- what it wants, hour by hour

    /** Where it is in the day, 0 at sunrise and .5 at sunset. */
    private float hour() {return Year.withinDay(level().getDefaultClockTime());}
    /** NOCTURNAL: awake from dusk to just before dawn, and asleep through the whole of the day. */
    public boolean awake() {float at=hour();return at>=WAKES&&at<SLEEPS;}
    private boolean freeToMove() {
        return isAlive()&&feeder==null&&!isOrderedToSit()&&!onShoulder()&&!needsLanding&&!isPassenger();
    }
    private boolean sleepy() {return !awake()&&freeToMove();}
    private boolean feeding() {return awake()&&fed<HUNGRY&&alarmed<=0&&freeToMove();}
    /** It goes up when it is awake and has a reason: it is hungry, or it simply is not in a tree and night has come. */
    private boolean wantsToBeUp() {return awake()&&alarmed<=0&&freeToMove()&&(fed<HUNGRY||onGround());}
    /** R313. It will not be in the air while an owl is up, which is the whole point of the alarm. */
    private boolean willingToGlide() {return awake()&&alarmed<=0&&freeToMove()&&!isBaby();}
    private boolean willingToRide() {
        return isAlive()&&isTame()&&!isOrderedToSit()&&!isBaby()&&!isPassenger()&&!isVehicle()&&!mayBeLeashed()
                &&feeder==null&&!needsLanding&&!flight.gliding()&&alarmed<=0;
    }

    /** How close it will let a body come before it freezes and stares: the visible face of trust (R401). */
    public double keepAway() {
        float t=trust();
        return Mth.lerp(t,KEEP_AWAY_WILD,KEEP_AWAY_TAME);
    }
    /** Trust, 0 to 1. */
    public float trust() {return Math.clamp(entityData.get(TRUST)/100F,0,1);}
    public boolean tamedEnoughToRide() {return isTame();}
    public int pollinations() {return pollinations;}
    /** True while an owl has a wood on the ground: what a report reads to say the alarm fired. */
    public boolean alarmedNow() {return alarmed>0;}

    private @Nullable LivingEntity getOwnerOrNull() {return getOwner();}

    // ---------------------------------------------------------------- climbing

    /** A glider on bark is ON the bark: the vanilla movement code treats it as a ladder, which is what makes a trunk
     *  a surface rather than an obstacle. The flag is set by the goal that decided to climb; the fallback is a glider
     *  that has run into a tree while frightened, which should also stick rather than bounce off it. */
    @Override public boolean onClimbable() {
        if(isPassenger()) return false;
        if(flag(CLIMBING)) return true;
        return horizontalCollision&&againstBark()||super.onClimbable();
    }
    private boolean againstBark() {
        var at=blockPosition();
        for(var way:net.minecraft.core.Direction.Plane.HORIZONTAL)
            if(Trees.barkAt(level(),at.relative(way))) return true;
        return false;
    }
    @Override public void climbing(boolean climbing) {setFlag(CLIMBING,climbing);}
    @Override public void headDown(boolean down) {setFlag(HEAD_DOWN,down);}
    @Override public void onTrunk(BlockPos on) {trunk=on;}
    @Override public BlockPos onTrunk() {return trunk;}
    public boolean climbingNow() {return flag(CLIMBING);}
    public boolean headDownNow() {return flag(HEAD_DOWN);}
    public boolean glidingNow() {return flag(GLIDING);}
    public boolean asleepNow() {return flag(ASLEEP);}
    public boolean carryingPollen() {return flag(POLLEN);}

    // ---------------------------------------------------------------- the shoulder

    public Vec3 shoulderOf(Player player,float partialTicks) {
        float yaw=Mth.rotLerp(partialTicks,player.yBodyRotO,player.yBodyRot);
        var offset=new Vec3(leftShoulder()?.32:-.32,player.isCrouching()?1.06:1.36,0);
        return player.getPosition(partialTicks).add(offset.scale(player.getScale()).yRot(-yaw*Mth.DEG_TO_RAD));
    }
    /** Which shoulder it rides, settled per animal so a colony does not all sit on the left, and read by the model, which
     *  leans the animal into the player's neck from that side. From the id, asked when it is wanted: it was worked out
     *  once in the constructor, which on a client runs before the add-entity packet gives the animal its real id, so
     *  every client picked its own side -- the animal sat on one shoulder on the server and another on each screen. */
    public boolean leftShoulder() {return (getUUID().getLeastSignificantBits()&1)==0;}
    @Override public boolean onShoulder() {return flag(SHOULDER);}
    private boolean parrotOnSide(Player owner) {
        return !(leftShoulder()?owner.getShoulderParrotLeft():owner.getShoulderParrotRight()).isEmpty();
    }
    @Override public boolean perch(Player owner) {
        if(!isOwnedBy(owner)||!willingToRide()||parrotOnSide(owner)||HedgehogShoulder.occupied(owner,leftShoulder())) return false;
        getNavigation().stop();
        setDoing(MobBehaviour.Doing.IDLE);
        clearTreePose();
        shoulderCarrier=HedgehogShoulder.claim(owner,leftShoulder());
        setFlag(SHOULDER,true);
        followShoulder(owner);
        return true;
    }
    private void clearTreePose() {
        setDoingPhase(0);
        climbing(false);
        headDown(false);
        endNap();
    }
    private void followShoulder(Player owner) {
        setPos(shoulderOf(owner,1));
        setYRot(owner.yBodyRot);
        yBodyRot=yHeadRot=owner.yBodyRot;
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }

    private boolean quietShoulder(Player owner) {
        return owner.onGround()&&!owner.isUsingItem()&&!owner.isSprinting()&&!owner.isOnFire()&&!isOnFire()
                &&owner.hurtTime==0&&hurtTime==0;
    }

    // Reuse the closed eyes and curled tail. The ride stays in charge of movement and release.
    private void endNap() {
        restAt=null;
        stillTicks=0;
        setFlag(ASLEEP,false);
    }

    private void shoulderActivity(Player owner) {
        boolean brush=owner.isHolding(Items.BRUSH);
        boolean tending=!brush&&awake()&&quietShoulder(owner)
                &&owner.isHolding(stack->stack.is(BlockItemTags.FLOWERS.item())&&!stack.is(Items.GOLDEN_DANDELION))
                &&level() instanceof ServerLevel server&&tendGarden(server,owner);
        if(!tending&&gardenAt!=null) endGarden();
        if(!brush) {
            brushShown=false;
            if(brushTicks>0) endGroom();
            if(awake()||!quietShoulder(owner)||restAt!=null&&owner.position().distanceToSqr(restAt)>.01) {
                if(restAt!=null) endNap();
                return;
            }
            if(restAt==null) restAt=owner.position();
            if(stillTicks<SETTLE_TICKS&&++stillTicks==SETTLE_TICKS) setFlag(ASLEEP,true);
            return;
        }
        // A brush wakes it even during the grooming cooldown. Leave the tool in the owner's hand.
        if(restAt!=null) endNap();
        if(brushTicks==0&&(brushShown||tickCount<brushReady)) return;
        if(!quietShoulder(owner)||brushStart!=null&&owner.position().distanceToSqr(brushStart)>.01) {
            endGroom();
            return;
        }
        if(brushStart==null) brushStart=owner.position();
        int washing=++brushTicks-BRUSH_PAUSE;
        if(washing<0) return;
        if(washing>=GROOM_TICKS) {endGroom();return;}
        setDoing(MobBehaviour.Doing.GROOM);
        setDoingPhase(washing/(float)GROOM_TICKS);
        if(washing==0) {
            brushShown=true;
            brushReady=tickCount+100;
            playSound(AtmosphereContent.voice("sugar_glider","chirp"),.3F,1.1F);
            if(!isSilent()&&level() instanceof ServerLevel server)
                server.sendParticles(ParticleTypes.NOTE,getX(),getY()+.38,getZ(),1,0,0,0,0);
        }
    }
    private void endGarden() {
        if(gardenAt!=null) {
            if(doing()==MobBehaviour.Doing.BROWSE) setDoing(MobBehaviour.Doing.IDLE);
            setDoingPhase(0);
        }
        gardenAt=null;
        gardenPlant=null;
        gardenStart=null;
        gardenTicks=0;
    }
    /** The flower in hand is a cue. Collect from a blossom in reach, then spend that pollen once at a bush. */
    private boolean tendGarden(ServerLevel server,Player owner) {
        boolean gather=!carryingPollen();
        if(gather&&server.getGameTime()<gatherAfter) return false;
        if(!owner.mayBuild()||!NaturalSite.griefing(server)||gardenStart!=null&&gardenStart.distanceToSqr(owner.position())>.01)
            return false;
        var origin=owner.blockPosition();
        // Bound both sight lines to loaded terrain, including the offset shoulder.
        if(!blockPosition().closerThan(origin,3)||!server.hasChunksAt(origin.offset(-3,0,-3),origin.offset(3,0,3))
                ||!(owner.pick(Math.min(2.5,owner.blockInteractionRange()),1,false) instanceof BlockHitResult hit)
                ||hit.getType()!=HitResult.Type.BLOCK) return false;
        var at=hit.getBlockPos();
        if(at.equals(pollenFrom)||!server.isLoaded(at)||!server.mayInteract(owner,at)
                ||!mayInteract(server,at)||!server.mayInteract(this,at)) return false;
        var state=server.getBlockState(at);
        if(gather) {
            if(!Trees.blossom(state)||state.is(Blocks.GOLDEN_DANDELION)||state.is(Blocks.SWEET_BERRY_BUSH)
                    ||!state.getFluidState().isEmpty()||Math.abs(at.getY()+.5-getEyeY())>.75
                    ||getEyePosition().distanceToSqr(Vec3.atCenterOf(at))>1.5*1.5) return false;
        } else if(!state.is(Blocks.SWEET_BERRY_BUSH)||state.getValue(SweetBerryBushBlock.AGE)==0
                ||state.getValue(SweetBerryBushBlock.AGE)>=3) return false;
        var contact=server.clip(new ClipContext(getEyePosition(),hit.getLocation(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        if(contact.getType()!=HitResult.Type.MISS&&!(gather&&contact.getBlockPos().equals(at))) return false;
        if(gardenAt==null) {
            gardenAt=at;
            gardenPlant=state;
            gardenStart=owner.position();
        }
        if(!gardenAt.equals(at)||gardenPlant!=state) return false;
        if(++gardenTicks==10) server.sendParticles(ParticleTypes.FALLING_NECTAR,at.getX()+.5,at.getY()+1,at.getZ()+.5,3,.1,.05,.1,0);
        if(gather) {
            setDoing(MobBehaviour.Doing.BROWSE);
            setDoingPhase(gardenTicks/(float)NectarGoal.FEED_FOR);
            if(gardenTicks<NectarGoal.FEED_FOR) return true;
            carryPollen(at);
            gatherAfter=server.getGameTime()+POLLEN_REST;
            server.sendParticles(ParticleTypes.FALLING_NECTAR,getX(),getEyeY(),getZ(),3,.08,.05,.08,0);
            return false;
        }
        if(gardenTicks<40) return true;
        if(server.setBlockAndUpdate(at,state.setValue(SweetBerryBushBlock.AGE,state.getValue(SweetBerryBushBlock.AGE)+1))) {
            carryPollen(null);
            pollinated();
            server.sendParticles(ParticleTypes.HAPPY_VILLAGER,at.getX()+.5,at.getY()+.8,at.getZ()+.5,4,.15,.12,.15,0);
        }
        return false;
    }
    private void endGroom() {
        if(brushTicks>=BRUSH_PAUSE) {
            setDoing(MobBehaviour.Doing.IDLE);
            setDoingPhase(0);
        }
        brushStart=null;
        brushTicks=0;
    }
    @Override public void leaveShoulder(boolean launch) {
        shoulderCarrier=null;
        endGarden();
        endNap();
        endGroom();
        brushShown=false;
        setFlag(SHOULDER,false);
        if(!launch&&!isPassenger()) setPos(HedgehogShoulder.landing(this));
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(FLAGS.equals(key)) noPhysics=onShoulder();
    }
    @Override public boolean isPickable() {return !onShoulder()&&super.isPickable();}
    @Override public boolean isPushable() {return !onShoulder()&&super.isPushable();}
    @Override public boolean canBeLeashed() {return !onShoulder()&&super.canBeLeashed();}
    @Override public boolean canUsePortal(boolean allowPassengers) {return !onShoulder()&&super.canUsePortal(allowPassengers);}
    @Override public boolean dismountsUnderwater() {return true;}

    // ---------------------------------------------------------------- nectar and pollen

    @Override public @Nullable BlockPos pollenFrom() {return pollenFrom;}
    @Override public void carryPollen(@Nullable BlockPos from) {pollenFrom=from;setFlag(POLLEN,from!=null);}
    @Override public void pollinated() {pollinations++;}
    @Override public void fed(float worth) {fed=Math.min(1,fed+worth);}

    // ---------------------------------------------------------------- the busy/keeps plumbing

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(TRUST,(byte)0);
        data.define(FLAGS,(byte)0);
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),(byte)0,
                (byte)(MobBehaviour.Doing.values().length-1))];
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {
        if(doing()!=doing) entityData.set(DOING,(byte)doing.ordinal());
    }
    @Override public void setDoingPhase(float phase) {entityData.set(PHASE,(byte)Math.clamp((int)(phase*100),0,100));}
    public float phase() {return Math.clamp(entityData.get(PHASE)/100F,0,1);}
    /** Its kept place is its DEN, because that is the one a player comes looking for and the one the colony shares. */
    @Override public BlockPos kept() {return den;}
    @Override public void keep(BlockPos pos) {den=pos;}
    public BlockPos den() {return den;}

    private boolean flag(int bit) {return (entityData.get(FLAGS)&bit)!=0;}
    private void setFlag(int bit,boolean on) {
        byte was=entityData.get(FLAGS);
        byte now=(byte)(on?was|bit:was&~bit);
        if(now!=was) entityData.set(FLAGS,now);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void tick() {
        if(needsLanding) {
            needsLanding=false;
            // The owner may already be online. Give the pet its usual break before it can climb again.
            ride.stop();
            leaveShoulder(false);
        }
        super.tick();
    }

    @Override public void aiStep() {
        if(onShoulder()) {
            if(level().isClientSide()) {ease();return;}
            if(!ride.canContinueToUse()||!(getOwner() instanceof Player player)
                    ||shoulderCarrier==null||!shoulderCarrier.refersTo(player)
                    ||!HedgehogShoulder.inRange(distanceToSqr(player))||parrotOnSide(player)) {
                ride.stop();
                return;
            }
            ride.tick();
            if(onShoulder()) {
                followShoulder(player);
                shoulderActivity(player);
            }
            return;
        }
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        fed=Math.max(0,fed-BURN);
        // THE GLIDE IS TICKED ONCE, HERE. A velocity-driven flight ticked from inside its own goal and again from the
        // entity would add every impulse twice, which is a glider that leaves the world.
        if(flight.gliding()) flight.tick();
        setFlag(GLIDING,flight.gliding());
        setFlag(ASLEEP,doing()==MobBehaviour.Doing.SLEEP);
        if(alarmed>0) alarmed--;
        if(feeder!=null) handFeedTick();
        // R369. The pollen it is carrying comes off it as it goes: R401's "the pollen it carries between trees is
        // R369's pollen", and the thing that makes the carrying visible rather than bookkeeping.
        if(carryingPollen()&&tickCount%7==0&&level() instanceof ServerLevel server)
            server.sendParticles(AtmosphereContent.POLLEN,getX(),getY()+.25,getZ(),1,.18,.12,.18,.004);
        // THE FREEZE. R401: "it freezes and stares when a player comes close." Cheap by construction -- one nearest
        // player lookup every ten ticks, at a radius that shrinks as trust grows -- and it is the whole of what trust
        // looks like from outside.
        if(tickCount%10==0) watch();
    }

    /** The stare, and the owl alarm, which are the same glance outward. */
    private void watch() {
        if(onShoulder()||isPassenger()||flight.gliding()||doing()==MobBehaviour.Doing.SLEEP) return;
        // R313 SEAM. Anything hunting near it puts the whole animal on the ground and off the air for a while.
        for(var mob:level().getEntitiesOfClass(Mob.class,getBoundingBox().inflate(14),
                other->other!=this&&(CanopyLife.isOwl(other)||other.getTarget()==this))) {
            alarmed=ALARMED_FOR;
            finishBite();
            setDoing(MobBehaviour.Doing.ALARM);
            getLookControl().setLookAt(mob,60,60);
            return;
        }
        // One search even with a feeder present. A familiar face must not hide a second, unfamiliar player.
        var player=level().getNearestPlayer(getX(),getY(),getZ(),keepAway(),e->e instanceof Player p
                &&p.isAlive()&&!p.isSpectator()&&!isOwnedBy(p)&&(feeder==null||!feeder.refersTo(p)));
        if(player==null) {
            if(alarmed==0&&doing()==MobBehaviour.Doing.ALARM) setDoing(MobBehaviour.Doing.IDLE);
            return;
        }
        // It does NOT flee. It goes still and looks straight at the thing, which is what a small animal in a tree
        // actually does and is the behaviour R401 names.
        finishBite();
        setDoing(MobBehaviour.Doing.ALARM);
        getNavigation().stop();
        getLookControl().setLookAt(player,80,80);
    }

    /** The client's blends. Everything the model reads that is not a hard state is settled toward here, so a state
     *  change is a motion rather than a snap -- which is the note the sea otter was rebuilt for. */
    private void ease() {
        climbO=climb;spreadO=spread;sleepO=sleep;alarmO=alarm;steerO=steer;
        float wantClimb=climbingNow()?1:0;
        float wantSpread=glidingNow()?1:0;
        float wantSleep=asleepNow()?1:0;
        float wantAlarm=doing()==MobBehaviour.Doing.ALARM?1:0;
        // THE MEMBRANE SNAPS OPEN AND FOLDS AWAY SLOWLY, which is what a sheet of skin under tension does and is the
        // difference between a glider and a paper aeroplane.
        spread+=(wantSpread-spread)*(wantSpread>spread?.55F:.12F);
        climb+=(wantClimb-climb)*.25F;
        sleep+=(wantSleep-sleep)*.06F;
        alarm+=(wantAlarm-alarm)*.30F;
        // The tail's steer, read from the turn the client can SEE. The flight lives only on the server: registerGoals,
        // where it is made, is never called on a client, so reading it here was a null on the first tick of every glider
        // a player came near ("Ticking entity", SugarGlider.ease, 2026-09-21). A glider banks as hard as it is turning.
        float turning=glidingNow()?Math.clamp(net.minecraft.util.Mth.wrapDegrees(getYRot()-yRotO)/6F,-1F,1F):0F;
        steer+=(turning-steer)*.20F;
    }

    // ---------------------------------------------------------------- taming, which is a slope

    /** R401. Sap, blossom and fruit -- what it really eats. There is no sap item on this branch (R307's woodpecker
     *  cuts the wells and is on another one), so a honey bottle stands in for sap, which is the closest thing the game
     *  has to a bottle of tree sugar; flowers are the blossom; and the sweet fruit is the fruit. */
    @Override public boolean isFood(ItemStack stack) {
        // Vanilla tags the age-lock item as a flower. Both Animal and courtship consult this diet.
        if(stack.is(Items.GOLDEN_DANDELION)) return false;
        return stack.is(Items.HONEY_BOTTLE)||stack.is(Items.HONEYCOMB)
                ||stack.is(BlockItemTags.FLOWERS.item())
                ||stack.is(Items.SWEET_BERRIES)||stack.is(Items.GLOW_BERRIES)||stack.is(Items.APPLE)
                ||stack.is(Items.MELON_SLICE);
    }

    @Override public InteractionResult interact(Player player,InteractionHand hand,Vec3 location) {
        // Vanilla attaches, transfers and cuts leads before mobInteract runs.
        // A saved holder may still be loading. Replacing its lead also bypasses the last offering's owner check.
        if(player.getItemInHand(hand).is(Items.LEAD)&&HedgehogShoulder.restoringLead(this)) return InteractionResult.PASS;
        if(isTame()&&!isOwnedBy(player)) {
            var held=player.getItemInHand(hand);
            if(held.is(Items.LEAD)||held.is(Items.SHEARS)||player.isSecondaryUseActive()) return InteractionResult.PASS;
        }
        return super.interact(player,hand,location);
    }

    private boolean acceptsFoodFrom(Player player) {
        if(isTame()) return isOwnedBy(player);
        if(getLeashHolder() instanceof Player holder) return holder==player;
        // Before the holder loads, only its saved UUID may finish taming. A fence has no owner.
        var lead=getLeashData();
        return lead==null||lead.delayedLeashInfo==null
                ||lead.delayedLeashInfo.map(id->id.equals(player.getUUID()),knot->true);
    }

    // R401. A still feeder can watch the glider relax and eat. Trust and ownership are awarded by the click alone.
    private boolean calmAtHand(Player player) {
        return player!=null&&player.isAlive()&&!player.isRemoved()&&player.level()==level()&&!player.isSpectator()
                &&(!isTame()||isOwnedBy(player))&&player.onGround()&&!player.isSprinting()&&!player.isSleeping()
                &&player.getDeltaMovement().horizontalDistanceSqr()<=.01&&distanceToSqr(player)<=9
                &&onGround()&&!isPassenger()&&!isVehicle()&&!onShoulder()&&!mayBeLeashed()&&!isNoAi()
                &&!isInWater()&&!isOnFire()&&!isInLava()&&!isInPowderSnow&&hurtTime==0&&alarmed==0
                &&!climbingNow()&&!glidingNow()&&!asleepNow()&&!isInLove();
    }
    private void handFeedTick() {
        var player=feeder.get();
        if(doing()!=MobBehaviour.Doing.GNAW||--biteLeft<=0||!calmAtHand(player)
                ||player.position().distanceToSqr(offeredAt)>.04||biteLeft%5==0&&!hasLineOfSight(player)) {
            finishBite();
            return;
        }
        setDoingPhase(1-biteLeft/(float)HAND_FEED_TICKS);
        getLookControl().setLookAt(player,60,60);
    }
    private void finishBite() {
        if(feeder==null) return;
        feeder=null;
        offeredAt=null;
        if(doing()==MobBehaviour.Doing.GNAW) {
            setDoing(MobBehaviour.Doing.IDLE);
            setDoingPhase(0);
        }
    }

    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(!isAlive()||!player.isAlive()||player.isRemoved()||player.isSpectator()||player.level()!=level()
                ||onShoulder()||needsLanding) return InteractionResult.PASS;
        var held=player.getItemInHand(hand);
        if(held.is(Items.GOLDEN_DANDELION)&&isTame()&&!isOwnedBy(player)) return InteractionResult.PASS;
        if(!isFood(held)) {
            // Let an available offhand interaction run before issuing a stay command.
            if(hand==InteractionHand.MAIN_HAND&&held.isEmpty()&&isTame()&&isOwnedBy(player)) {
                var off=player.getOffhandItem();
                if(isFood(off)||isBaby()&&off.is(Items.GOLDEN_DANDELION)
                        ||off.is(Items.LEAD)&&canBeLeashed()||off.is(Items.NAME_TAG)&&off.has(DataComponents.CUSTOM_NAME))
                    return InteractionResult.PASS;
                if(!level().isClientSide()) {
                    finishBite();
                    setOrderedToSit(!isOrderedToSit());
                    setInSittingPose(isOrderedToSit());
                    getNavigation().stop();
                }
                return InteractionResult.SUCCESS;
            }
            return super.mobInteract(player,hand);
        }
        if(!acceptsFoodFrom(player)) return InteractionResult.PASS;
        if(level().isClientSide()) return InteractionResult.SUCCESS;
        // IT WILL NOT TAKE FOOD FROM A BODY IT DOES NOT TRUST YET UNLESS THAT BODY IS STILL. The offering has to be
        // made; it cannot be thrown at the animal while running past, which is what makes taming it a few minutes of
        // standing quietly rather than a chase.
        if(!isTame()&&player.getDeltaMovement().horizontalDistanceSqr()>.01) return InteractionResult.PASS;
        usePlayerItem(player,hand,held);
        fed=Math.min(1,fed+.30F);
        boolean wasTame=isTame();
        trustScore=Math.min(100,trustScore+TRUST_PER_FEED);
        entityData.set(TRUST,(byte)trustScore);
        // The final taming offering still builds trust. Subsequent meals also tend injuries.
        if(wasTame) {
            if(getHealth()<getMaxHealth()) {
                heal(2F);
                if(level() instanceof ServerLevel server)
                    server.sendParticles(ParticleTypes.HAPPY_VILLAGER,getX(),getEyeY(),getZ(),3,.12,.08,.12,0);
            }
        } else if(trustScore>=TRUST_TAME) {
            tame(player);
            setOrderedToSit(false);
            level().broadcastEntityEvent(this,(byte)7);
        } else {
            level().broadcastEntityEvent(this,(byte)6);
        }
        finishBite();
        if((doing()==MobBehaviour.Doing.IDLE||doing()==MobBehaviour.Doing.ALARM)&&calmAtHand(player)&&hasLineOfSight(player)) {
            feeder=new WeakReference<>(player);
            offeredAt=player.position();
            biteLeft=HAND_FEED_TICKS;
            getNavigation().stop();
            setDoing(MobBehaviour.Doing.GNAW);
            setDoingPhase(0);
        }
        getLookControl().setLookAt(player,60,60);
        return InteractionResult.SUCCESS;
    }

    /** Both feeding a wild glider and inheriting an owner at birth turn temporary stock into a pet. */
    @Override public void setTame(boolean tame,boolean updateAttributes) {
        super.setTame(tame,updateAttributes);
        if(tame) {
            removeTag(LandStock.TAG);
            setPersistenceRequired();
        }
    }

    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var pup=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,pup);
        if(pup!=null&&isTame()&&getOwnerReference()!=null) {
            pup.setOwnerReference(getOwnerReference());
            pup.setTame(true,true);
            pup.trustScore=100;
            pup.entityData.set(TRUST,(byte)100);
        }
        return pup;
    }

    // ---------------------------------------------------------------- the rest of being an entity

    /** R398. Its own voice, from the mod's own bank now rather than a bat's and a fox's: at ease it CHIRPS, and now
     *  and then BARKS to the others in the canopy, a run of small yaps; frightened, it CRABS, the buzzing chatter
     *  that is the one unfriendly noise it has. */
    @Override protected SoundEvent getAmbientSound() {
        if(doing()==MobBehaviour.Doing.ALARM) return AtmosphereContent.voice("sugar_glider","crab");
        return AtmosphereContent.voice("sugar_glider",random.nextInt(3)==0?"bark":"chirp");
    }
    @Override protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {return AtmosphereContent.voice("sugar_glider","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("sugar_glider","death");}
    @Override protected float getSoundVolume() {return .35F;}
    /** It weighs a hundred grams and it lands on a membrane. Fall damage is not what kills a sugar glider. */
    @Override public boolean causeFallDamage(double distance,float multiplier,net.minecraft.world.damagesource.DamageSource source) {
        return false;
    }

    /** R202, R401. Warm wet forest with a tree actually standing on the column. */
    public static boolean checkSpawnRules(EntityType<SugarGlider> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        return MobSpawns.inGliderWood(level,pos);
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        // A vehicle can take the glider before its next tick clears the old perch or pending landing.
        if(!isPassenger()&&(onShoulder()||needsLanding)) output.putBoolean("WasCarried",true);
        output.putFloat("Fed",fed);
        output.putInt("Trust",trustScore);
        output.putInt("Pollinations",pollinations);
        if(gatherAfter>level().getGameTime()) output.putLong("GatherAfter",gatherAfter);
        put(output,"Den",den);put(output,"Trunk",trunk);put(output,"Pollen",pollenFrom);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        // Untagged residents also keep their original coat.
        freshCoat = false;
        super.readAdditionalSaveData(input);
        endGarden();
        gatherAfter=Math.clamp(input.getLongOr("GatherAfter",0L),0L,level().getGameTime()+POLLEN_REST);
        endGroom();
        brushShown=false;
        if(doing()==MobBehaviour.Doing.CLIMB||doing()==MobBehaviour.Doing.SLEEP) setDoing(MobBehaviour.Doing.IDLE);
        clearTreePose();
        shoulderCarrier=null;
        setFlag(SHOULDER,false);
        needsLanding=isTame()&&input.getBooleanOr("WasCarried",false);
        fed=input.getFloatOr("Fed",.6F);
        trustScore=Math.clamp(input.getIntOr("Trust",0),0,100);
        entityData.set(TRUST,(byte)trustScore);
        pollinations=input.getIntOr("Pollinations",0);
        den=get(input,"Den");trunk=get(input,"Trunk");pollenFrom=get(input,"Pollen");
        setFlag(POLLEN,pollenFrom!=null);
    }
    @Override public void restoreFrom(Entity old) {
        super.restoreFrom(old);
        // The same coordinates in another dimension do not point at the home tree.
        if(old.level()!=level()) {den=null;trunk=null;}
    }
    private static void put(ValueOutput output,String name,BlockPos pos) {
        if(pos==null) return;
        output.putInt(name+"X",pos.getX());output.putInt(name+"Y",pos.getY());output.putInt(name+"Z",pos.getZ());
    }
    private static @Nullable BlockPos get(ValueInput input,String name) {
        int x=input.getIntOr(name+"X",Integer.MIN_VALUE);
        return x==Integer.MIN_VALUE?null:new BlockPos(x,input.getIntOr(name+"Y",0),input.getIntOr(name+"Z",0));
    }
}
