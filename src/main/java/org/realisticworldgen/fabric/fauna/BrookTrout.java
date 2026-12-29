package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverFlow;
import org.realisticworldgen.fabric.RiverLee;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.SalmonSwim;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;

import java.util.EnumSet;

/** SMALL FAUNA 2.6 (SF-6). THE BROOK TROUT: a char of cold, clean mountain streams, 14 texels and a hitbox of .55 x .35. In fast
 *  water it holds station facing the current in the slack behind a rock, darts out for drifting food, and at a step in the bed
 *  now and then leaps upstream. It is a plain {@link AbstractFish}, so the otter, the heron and the bear find it with the fish
 *  they already hunt (the food web, SF-2, says which of them may take it), and it snaps at the minnow, the sculpin and the
 *  shrimp ({@link SnapPreyGoal}).
 *
 *  <h2>Cheap by construction</h2>
 *  The server reads the river and the blocks about it at most once every {@link TroutHold#RECHECK} ticks (the flow), every 4
 *  (the lee factor, six block reads), every 100 (the search for a lee, thirty block reads) and, only on a successful leap roll,
 *  a short step search and takeoff recheck. At dart time a trout below freshly laid salmon eggs
 *  can dip into the drift and back without disturbing the nest. The one entity query is the dart's, once in 200 to 400 ticks,
 *  inside a box 2.5 blocks round the fish. Nothing scans every tick.
 *
 *  <h2>Render contract (2.3 + 2.6)</h2>
 *  {@link #hold}, {@link #leap} and {@link #dart} (0..1, client side, eased from the synced {@link Action}); {@link #rise}; the
 *  common ones are the renderer's ({@code inWater}, {@code swim}, {@code individual} from the UUID, {@code flee} from
 *  {@link #flee()}). */
public final class BrookTrout extends AbstractFish implements Mind.Holder,SmallFauna,ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean fresh = freshCoat && !fromBucket();
        freshCoat = false;
        return fresh;
    }

    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat = false;
        super.readAdditionalSaveData(input);
    }

    @Override public void loadFromBucketTag(CompoundTag tag) {
        freshCoat = false;
        super.loadFromBucketTag(tag);
    }

    /** What it is doing, synced as a byte so a client can ease the show. */
    public enum Action {FREE,HOLD,DART,LEAP,RISE}
    private static final EntityDataAccessor<Byte> ACTION=SynchedEntityData.defineId(BrookTrout.class,EntityDataSerializers.BYTE);

    public static final float WIDTH=.55F,HEIGHT=.35F;
    public static final double MAX_HEALTH=4D;
    /** Its snap at prey (minnow, sculpin, shrimp): reach in blocks, and the rest after a lunge or a meal, in ticks. */
    public static final double SNAP_REACH=1.2D;
    public static final int SNAP_MIN=1200,SNAP_MAX=2400;
    /** A flight from an otter, a heron or a bear: ticks, and blocks a tick. */
    public static final int FLEE_FOR=24;
    public static final double FLEE_SPEED=.14D;
    /** A leap: ticks airborne at most; the rise before it; a cosmetic rise to the surface one in this many ticks. */
    public static final int LEAP_TICKS=16,RISE_TICKS=80,RISE_ODDS=1200;

    private boolean stocked;
    private int fleeing;
    private double fleeX=1,fleeZ;
    private Mind mind;
    /** Client only, eased 0..1 with the previous tick's value: the render contract. */
    public float hold,holdO,leap,leapO,dart,dartO,rise,riseO;

    public BrookTrout(EntityType<? extends BrookTrout> type,Level level) {
        super(type,level);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return AbstractFish.createAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.BROOK_TROUT,random);return mind;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked trout is never written to a chunk (it despawns behind the player like a fish); a bucketed or named one is. */
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    /** Built in the Mob constructor, before this class's fields exist: the goals read nothing of the fish but what they ask later. */
    @Override protected void registerGoals() {
        super.registerGoals();
        // The snap is short and decisive: above the avoidance of a player, below a panic.
        goalSelector.addGoal(1,new SnapPreyGoal(this,e->true,SNAP_REACH,SNAP_MIN,SNAP_MAX,false));
        goalSelector.addGoal(3,new TroutHold(this));
        goalSelector.addGoal(6,new TroutFace(this));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACTION,(byte)Action.FREE.ordinal());
    }
    public Action action() {return Action.values()[Math.clamp(entityData.get(ACTION),(byte)0,(byte)(Action.values().length-1))];}
    public void setAction(Action action) {if(action()!=action) entityData.set(ACTION,(byte)action.ordinal());}
    /** 0..1 while it flees (the render contract's {@code flee}). */
    public float flee() {return Math.clamp(fleeing/(float)FLEE_FOR,0F,1F);}

    @Override public ItemStack getBucketItemStack() {return new ItemStack(BrookTroutContent.BUCKET_OF_BROOK_TROUT);}
    // Silent but for vanilla's flop, swim and hurt (design 2.0.7: SF-22 may point these at a voice later).
    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.BROOK_TROUT_FLOP;}
    @Override protected SoundEvent getSwimSound() {return WildlifeSounds.BROOK_TROUT_SWIM;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.BROOK_TROUT_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.BROOK_TROUT_DEATH;}

    /** Where a trout may be PLACED outside the stock: an egg, a command, a bucket anywhere in water; the stock has its own rules
     *  (the table row) and the vanilla spawner never rolls for it (no biome lists it). */
    public static boolean checkSpawnRules(EntityType<BrookTrout> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()||!isInWater()) return;
        mind().tick(this);
        if(fleeing==0&&mind().fear()>=.8F&&mind().threatAt() instanceof Vec3 at) {
            double dx=getX()-at.x,dz=getZ()-at.z,d=Math.sqrt(dx*dx+dz*dz);
            if(d<mind().flightFrom(this,mind().threat())*1.2) {
                if(d<1e-3) {dx=fleeX;dz=fleeZ;d=1;}
                fleeX=dx/d;fleeZ=dz/d;
                fleeing=FLEE_FOR;
            }
        }
        if(fleeing>0) {
            fleeing--;
            double ease=fleeing/(double)FLEE_FOR;
            var v=getDeltaMovement();
            setDeltaMovement(v.x+fleeX*FLEE_SPEED*ease,v.y,v.z+fleeZ*FLEE_SPEED*ease);
            float yaw=(float)(Mth.atan2(fleeZ,fleeX)*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);yBodyRot=yaw;
        }
    }
    boolean fleeingNow() {return fleeing>0;}

    /** The client eases the show so the body settles into its hold and rears into its leap instead of snapping between poses. */
    private void ease() {
        holdO=hold;leapO=leap;dartO=dart;riseO=rise;
        var now=action();
        hold=Math.clamp(hold+Math.clamp((now==Action.HOLD?1F:0F)-hold,-.09F,.09F),0,1);
        leap=Math.clamp(leap+Math.clamp((now==Action.LEAP?1F:0F)-leap,-.25F,.25F),0,1);
        dart=Math.clamp(dart+Math.clamp((now==Action.DART?1F:0F)-dart,-.25F,.25F),0,1);
        rise=Math.clamp(rise+Math.clamp((now==Action.RISE?1F:0F)-rise,-.12F,.12F),0,1);
    }

    // ---------------------------------------------------------------- facing the current (slow water)

    /** Rheotaxis for water too slow to hold in: it turns its nose into any current over {@link BrookTroutRules#FACE_FLOW}, as
     *  the salmon and the cod do. Without a river field, a trout drifting in flowing water can briefly fan its fins
     *  to brake. LOOK only, so it yields to a swim. One current lookup every 20 ticks, on the level clock. */
    static final class TroutFace extends Goal {
        private final BrookTrout fish;
        private long next,nextBrace;
        private BrookTroutCurrent brace;
        private float yaw;
        private boolean river;
        TroutFace(BrookTrout fish) {this.fish=fish;setFlags(EnumSet.of(Goal.Flag.LOOK));}
        @Override public boolean canUse() {
            var level=fish.level();
            if(level.isClientSide()||!fish.isInWater()||fish.getMoveControl().hasWanted()) return false;
            long now=level.getGameTime();
            if(brace!=null) return freeToBrace()&&now<brace.until();
            if(now>=next) {
                next=now+TroutHold.RECHECK;
                Vec3 u=RiverFlow.velocity(level,fish.blockPosition());
                river=u!=null&&BrookTroutRules.faces(Math.hypot(u.x,u.z));
                if(river) yaw=(float)(Mth.atan2(-u.z,-u.x)*Mth.RAD_TO_DEG)-90;
                if(!river&&freeToBrace()) {
                    brace=BrookTroutCurrent.catchDrift(level,u,fish.position(),fish.getDeltaMovement(),now,nextBrace);
                    if(brace!=null) nextBrace=now+BrookTroutCurrent.COOLDOWN;
                }
            }
            return river||brace!=null;
        }
        private boolean freeToBrace() {
            return fish.isAlive()&&!fish.isPassenger()&&!fish.fleeingNow()&&fish.hurtTime==0&&fish.mind().fear()<.8F
                    &&fish.getNavigation().isDone()&&!fish.getMoveControl().hasWanted();
        }
        @Override public void stop() {
            if(brace!=null&&fish.action()==Action.HOLD) fish.setAction(Action.FREE);
            brace=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            if(brace!=null) {
                Vec3 v=fish.getDeltaMovement();
                if(!fish.isInWater()||!freeToBrace()||!brace.valid(fish.level(),fish.position(),v,fish.level().getGameTime())) {
                    stop();
                    return;
                }
                float turn=brace.turn(fish.getYRot());
                fish.setYRot(turn);
                fish.yHeadRot=fish.yBodyRot=turn;
                fish.setAction(Action.HOLD);
                fish.setDeltaMovement(brace.brake(v,turn));
                return;
            }
            if(!river) return;
            fish.setYRot(Mth.rotLerp(.12F,fish.getYRot(),yaw));
            fish.yBodyRot=fish.getYRot();
        }
    }

    // ---------------------------------------------------------------- HOLD, DART, LEAP

    /** The hold goal: in FAST or RAPID water it picks a station (the lee behind a rock within 6 blocks, else where it is), faces
     *  upstream and keeps it with {@link BrookTroutRules#stationSpeed}; every 200 to 400 ticks it darts out 1 to 2 blocks and
     *  comes back; at a step in the bed it sometimes leaps. All pacing is on the level clock, so it holds however seldom the
     *  selector asks. */
    static final class TroutHold extends Goal {
        /** Ticks between reads of the river; between searches for a lee; between lee-factor reads. */
        static final int RECHECK=20,LOOK_FOR_LEE=100,LEE_READ=4;
        private final BrookTrout fish;
        private long nextRead,nextLeeSearch,nextLeeRead,nextDart,leapUntil,leapPendingUntil,riseUntil,dartUntil;
        /** Unit upstream direction (floats, from the flow) and the cell step nearest it. */
        private double upX=1,upZ;
        private int ux=1,uz;
        private double free,strength=1,lee,pushDown;
        private boolean holding,flowKnown,onLee;
        private Vec3 river;
        private TroutStep step;
        private TroutRoeDrift drift;
        private Vec3 station;
        private double lastX,lastZ,lastDisp;
        private boolean havePrev;
        private int dartTick;
        private double dartX,dartZ,dartDist;

        TroutHold(BrookTrout fish) {this.fish=fish;setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));}

        private long now() {return fish.level().getGameTime();}

        /** Reads the river at the fish (one lookup): the free stream, its direction, whether the water holds it. */
        private void readRiver() {
            var level=fish.level();
            Vec3 u=RiverFlow.velocity(level,fish.blockPosition());
            double speed=u==null?0:Math.hypot(u.x,u.z);
            river=u;
            free=speed;
            flowKnown=speed>.002;
            holding=BrookTroutRules.holds(speed);
            if(!flowKnown) return;
            upX=-u.x/speed;upZ=-u.z/speed;
            ux=Math.abs(upX)>=Math.abs(upZ)?(upX>0?1:-1):0;
            uz=ux==0?(upZ>0?1:-1):0;
            strength=RiverFlow.strength(level);
        }
        private void readLee() {
            if(!flowKnown) {lee=0;pushDown=0;return;}
            lee=free*strength>=RiverLee.MIN_CURRENT?RiverLee.factor(fish.level(),fish.getX(),fish.getY(),fish.getZ(),-upX,-upZ):0;
            pushDown=BrookTroutRules.pushDown(free*strength,lee);
        }
        /** Picks the station: the lee behind a rock within reach, else where the fish is. */
        private void chooseStation() {
            var cell=BrookTroutRules.leeNear(fish.level(),fish.blockPosition(),ux,uz);
            onLee=cell!=null;
            station=onLee?Vec3.atCenterOf(cell):fish.position();
            nextLeeSearch=now()+LOOK_FOR_LEE;
        }

        @Override public boolean canUse() {
            if(fish.level().isClientSide()||!fish.isInWater()||fish.fleeingNow()) return false;
            long now=now();
            if(now<nextRead) return holding;
            nextRead=now+RECHECK;
            readRiver();
            // Wildlife lacks the river field. Roll at the same rate on the existing 20-tick clock,
            // and borrow the goal only for a jump, never a simulated station in ordinary water.
            if(river==null&&fish.getRandom().nextInt(BrookTroutRules.LEAP_ODDS/RECHECK)==0&&calm()) {
                step=TroutStep.find(fish.level(),fish.blockPosition(),null);
            }
            // Below holding speed borrow only the dart, never a station. Use the
            // river check and the same dart clock, with no query in Wildlife.
            if(!holding&&step==null&&BrookTroutRules.faces(free)&&now>=nextDart) {
                nextDart=now+BrookTroutRules.nextDart(fish.getRandom());
                if(fish.getNavigation().isDone()) tryDrift(now);
            }
            return holding||step!=null||drift!=null;
        }
        private boolean calm() {
            return fish.isAlive()&&!fish.isNoAi()&&!fish.isPassenger()&&!fish.isVehicle()&&!fish.isLeashed()
                    &&!fish.fleeingNow()&&fish.hurtTime==0&&fish.mind().fear()<.8F;
        }
        private boolean active(long now) {
            if(!calm()) return false;
            if(leapUntil!=0) return TroutStep.inFlight(now,leapUntil,fish.isInWater(),
                    fish.horizontalCollision||fish.verticalCollision);
            return now<leapPendingUntil&&fish.isInWater()&&step.overChannel(fish.blockPosition());
        }
        @Override public boolean canContinueToUse() {
            if(drift!=null) {
                if(!driftSafe()) return false;
                if(now()-drift.start()<TroutRoeDrift.END) return true;
                drift=null; // Resume the original station and its dart clock in fast water.
            }
            if(step!=null) return active(now());
            if(!holding||fish.fleeingNow()||!fish.isInWater()) return false;
            long now=now();
            if(now>=nextRead) {nextRead=now+RECHECK;readRiver();}
            return holding;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}

        @Override public void start() {
            if(drift!=null) {
                fish.setAction(Action.DART);
                return;
            }
            if(step!=null) {
                beginRise(now());
                return;
            }
            readLee();
            chooseStation();
            nextDart=now()+BrookTroutRules.nextDart(fish.getRandom());
            havePrev=false;leapUntil=0;leapPendingUntil=0;riseUntil=0;dartUntil=0;
            fish.setAction(Action.HOLD);
        }
        @Override public void stop() {
            drift=null;
            if(step!=null) {
                step=null;
                leapUntil=leapPendingUntil=0;
                fish.setXRot(0);
                // Forget the old lee after landing or interruption.
                holding=false;
            }
            station=null;
            fish.setAction(Action.FREE);
        }

        @Override public void tick() {
            long now=now();
            if(drift!=null) {
                var motion=drift.move(fish.level(),fish.getBoundingBox(),now,driftSafe());
                if(motion==null) {
                    drift=null;
                    fish.setAction(holding?Action.HOLD:Action.FREE);
                    return;
                }
                fish.setYRot(drift.turn(fish.getYRot(),now));
                fish.yHeadRot=fish.yBodyRot=fish.getYRot();
                fish.setAction(drift.darting(now)?Action.DART:Action.HOLD);
                fish.setDeltaMovement(motion);
                return;
            }
            if(step!=null) {
                if(!active(now)) stop();
                else if(leapUntil!=0) fish.setXRot(fish.getDeltaMovement().y>0?-50:35);
                else risingToLeap(now);
                return;
            }
            if(!holding) return;
            if(now>=nextLeeRead) {nextLeeRead=now+LEE_READ;readLee();}
            if(!onLee&&now>=nextLeeSearch) chooseStation();
            double px=fish.getX(),pz=fish.getZ();
            lastDisp=havePrev?(px-lastX)*upX+(pz-lastZ)*upZ:0;
            lastX=px;lastZ=pz;havePrev=true;

            if(dartUntil>now) {darting(now);return;}
            if(riseUntil>now) {rising();return;}
            fish.setAction(Action.HOLD);

            if(flowKnown) face();
            holdStation();

            // The rare things, each asked on the level clock and each cheap before it is rolled.
            if((fish.tickCount+fish.getId())%BrookTroutRules.LEAP_CHECK==0) {
                var random=fish.getRandom();
                if(BrookTroutRules.leapRoll(random)&&calm()) {
                    var candidate=TroutStep.find(fish.level(),fish.blockPosition(),river);
                    if(candidate!=null) {
                        step=candidate;
                        beginRise(now);
                        return;
                    }
                } else if(random.nextInt(RISE_ODDS/BrookTroutRules.LEAP_CHECK)==0
                        &&fish.level().getFluidState(fish.blockPosition().above()).is(FluidTags.WATER)) {
                    riseUntil=now+20;
                }
            }
            if(now>=nextDart) startDart(now);
        }

        private void face() {
            float yaw=(float)(Mth.atan2(upZ,upX)*Mth.RAD_TO_DEG)-90;
            fish.setYRot(Mth.rotLerp(.25F,fish.getYRot(),yaw));
            fish.yBodyRot=fish.getYRot();
        }

        /** The hold: swim exactly as hard as the water pushes and the offset from the station asks, steer the sideways drift and
         *  the depth back to the station, and when far from it (after a dart or a scare) go back at a burst. */
        private void holdStation() {
            if(station==null) return;
            var v=fish.getDeltaMovement();
            double dx=fish.getX()-station.x,dz=fish.getZ()-station.z;
            double along=dx*upX+dz*upZ,side=-dx*upZ+dz*upX,dist=Math.hypot(dx,dz);
            double vx=v.x,vz=v.z,vy=v.y*.8;
            if(dist>2.5) {
                // Home: a burst straight back, whatever the current.
                double hx=-dx/dist,hz=-dz/dist,a=SalmonSwim.thrust(BrookTroutRules.BURST*.8);
                vx+=hx*a;vz+=hz*a;
            } else {
                double s=BrookTroutRules.stationSpeed(pushDown,along,lastDisp,fish.tickCount);
                double a=SalmonSwim.thrust(s);
                vx+=upX*a;vz+=upZ*a;
                // The sideways drift is steered out (the sideways unit is (-upZ, upX)).
                vx+=upZ*side*.03;vz-=upX*side*.03;
                vx-=(-upZ)*((v.x*(-upZ)+v.z*upX))*.25;vz-=upX*((v.x*(-upZ)+v.z*upX))*.25;
            }
            vy+=Math.clamp((station.y-fish.getY())*.06,-.03,.03);
            fish.setDeltaMovement(vx,vy,vz);
            fish.setXRot(0);
        }

        // ---- the dart: out 1 to 2 blocks for a drifting prey (or into the stream), and back

        private boolean driftSafe() {
            return calm()&&fish.isInWater()&&!fish.horizontalCollision&&!fish.verticalCollision;
        }

        private boolean tryDrift(long now) {
            if(!driftSafe()||strength<=0) return false;
            drift=TroutRoeDrift.find(fish.level(),fish.getBoundingBox(),river,now,TroutRoeDrift::fresh);
            return drift!=null;
        }

        private void startDart(long now) {
            var random=fish.getRandom();
            double dist=BrookTroutRules.dartDistance(random.nextFloat());
            double hx=upX,hz=upZ;
            // One look for prey, in a box 2.5 blocks round the fish, once in 200 to 400 ticks.
            LivingEntity best=null;double closest=Double.MAX_VALUE;int seen=0;
            for(var e:fish.level().getEntitiesOfClass(LivingEntity.class,fish.getBoundingBox().inflate(2.5),
                    c->c!=fish&&c.isAlive()&&!c.isPassenger())) {
                if(++seen>SnapPreyGoal.MAX_CANDIDATES) break;
                if(!SnapPreyGoal.strictAllows(FoodWeb.id(fish),FoodWeb.id(e),e.getScale(),FoodWeb.edible(e),e instanceof net.minecraft.world.entity.player.Player)) continue;
                double d=fish.distanceToSqr(e);
                if(d<closest) {closest=d;best=e;}
            }
            if(best!=null) {
                double bx=best.getX()-fish.getX(),bz=best.getZ()-fish.getZ(),bl=Math.hypot(bx,bz);
                if(bl>1e-3) {hx=bx/bl;hz=bz/bl;dist=Math.min(dist,Math.max(.5,bl));}
            } else {
                // Live prey always wins. Otherwise a fresh mound can direct this dart.
                if(now>=riseUntil&&tryDrift(now+1)) {
                    havePrev=false;
                    nextDart=now+BrookTroutRules.nextDart(random);
                    fish.setAction(Action.DART);
                    return;
                }
                // Into the stream, a little to either side of straight up it.
                double turn=(random.nextDouble()-.5)*1.4,cos=Math.cos(turn),sin=Math.sin(turn);
                double rx=hx*cos-hz*sin,rz=hx*sin+hz*cos;
                hx=rx;hz=rz;
            }
            dartX=hx;dartZ=hz;dartDist=dist;dartTick=0;
            dartUntil=now+BrookTroutRules.DART_TICKS+1;
            nextDart=now+BrookTroutRules.nextDart(random);
            fish.setAction(Action.DART);
        }
        private void darting(long now) {
            // Six ticks out, six back, the velocity set each tick so the length is the length: dist/6 a tick.
            int half=BrookTroutRules.DART_TICKS/2;
            double step=dartDist/half*(dartTick<half?1:-1);
            dartTick++;
            fish.setDeltaMovement(dartX*step,fish.getDeltaMovement().y*.8,dartZ*step);
            fish.setYRot(Mth.rotLerp(.4F,fish.getYRot(),(float)(Mth.atan2(dartZ,dartX)*Mth.RAD_TO_DEG)-90));
            fish.yBodyRot=fish.getYRot();
            if(dartUntil<=now+1) fish.setAction(Action.HOLD);
        }

        // ---- the leap: rise to the surface, then throw itself up and forward over the step

        private void beginRise(long now) {
            fish.getNavigation().stop();
            leapPendingUntil=now+RISE_TICKS;
            fish.setAction(Action.RISE);
        }
        private void risingToLeap(long now) {
            float yaw=Mth.approachDegrees(fish.getYRot(),step.up().toYRot(),24F);
            fish.setYRot(yaw);
            fish.yHeadRot=fish.yBodyRot=yaw;
            var level=fish.level();
            var cell=fish.blockPosition();
            if(!level.hasChunkAt(cell)||!level.getBlockState(cell).is(Blocks.WATER)) {
                stop();
                return;
            }
            var aim=step.approach(fish.position());
            if(!step.aligned(aim,yaw)) {
                fish.setDeltaMovement(aim);
                return;
            }
            if(!step.equals(TroutStep.find(level,cell,RiverFlow.velocity(level,cell)))) {stop();return;}
            var impulse=step.impulse(fish.position(),fish.getRandom().nextFloat());
            if(impulse==null) {stop();return;}
            fish.setDeltaMovement(impulse);
            leapUntil=now+LEAP_TICKS;leapPendingUntil=0;
            fish.setAction(Action.LEAP);
            if(fish.level() instanceof ServerLevel server) {
                server.playSound(null,fish.blockPosition(),WildlifeSounds.BROOK_TROUT_SPLASH,SoundSource.NEUTRAL,.3F,1.5F);
                server.sendParticles(ParticleTypes.SPLASH,fish.getX(),fish.getY()+.2,fish.getZ(),8,.15,.05,.15,.1);
            }
        }

        // ---- a cosmetic rise: up to the surface and back, a ring where it breaks

        private void rising() {
            fish.setAction(Action.RISE);
            if(flowKnown) face();
            var v=fish.getDeltaMovement();
            boolean atTop=!fish.level().getFluidState(fish.blockPosition().above()).is(FluidTags.WATER);
            fish.setDeltaMovement(v.x*.9,atTop?-.02:Math.min(.1,v.y+.05),v.z*.9);
            if(atTop&&fish.level() instanceof ServerLevel server&&riseUntil-now()>10) {
                server.sendParticles(ParticleTypes.SPLASH,fish.getX(),fish.getY()+.3,fish.getZ(),3,.1,.02,.1,.02);
                riseUntil=now()+10;
            }
        }
    }
}
