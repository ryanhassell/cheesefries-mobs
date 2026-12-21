package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.PlanetModel;

/** Turns broadside, goes still, then puts a trunk between itself and the observer. */
public final class Okapi extends PathfinderMob {
    private static final EntityDataAccessor<Integer> ACT=SynchedEntityData.defineId(Okapi.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> STRIP_START=SynchedEntityData.defineId(Okapi.class,EntityDataSerializers.LONG);
    public static final int IDLE=0,FREEZE=1,SLIP=2,BROWSE=3;
    public float still,stillO,reach,reachO;
    public Okapi(EntityType<? extends Okapi> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,25).add(Attributes.MOVEMENT_SPEED,.257)
                .add(Attributes.STEP_HEIGHT,1);
    }
    public static boolean habitat(PlanetModel planet,int x,int z) {
        return !CrocodileContent.ring(x,z,24,(a,b)->{
            var col=planet.column(a,b);
            return !MobSpawns.dryLand(col,planet.config.seaLevel())
                    ||planet.ecoregions().at(a,b,col).zone()!=Ecoregions.Zone.HOT_RAINFOREST;
        });
    }
    static boolean ground(LevelAccessor level,BlockPos pos) {
        var p=MobSpawns.planet(level);
        return p!=null&&habitat(p,pos.getX(),pos.getZ())&&ForestBird.ground(level,pos);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACT,IDLE);
        data.define(STRIP_START,-1L);
    }
    public int act() {return entityData.get(ACT);}
    /** Only a natural canopy browse has a strip clock. A visitor offering leaves gets a sniff. */
    public float stripTicks(float partial) {
        long start=entityData.get(STRIP_START);
        if(start<0||act()!=BROWSE)return -1;
        float elapsed=level().getGameTime()-start+partial;
        return elapsed<OkapiBrowse.DURATION?Math.max(0,elapsed):-1;
    }
    private void show(int activity) {entityData.set(ACT,activity);}
    @Override protected float getSoundVolume() {return .14F;}
    @Override public int getAmbientSoundInterval() {return 1170;}
    @Override protected SoundEvent getAmbientSound() {return act()==IDLE?BigFaunaCall.OKAPI_CHUFF.event():null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.OKAPI_BLEAT.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            stillO=still;
            reachO=reach;
            still=Mth.approach(still,act()==FREEZE?1:0,.18F);
            reach=Mth.approach(reach,act()==BROWSE&&stripTicks(0)<45?1:0,.057F);
        }
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.37));
        goalSelector.addGoal(2,new Vanish());
        goalSelector.addGoal(3,new Browse());
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.7,120));
        goalSelector.addGoal(5,new RandomLookAroundGoal(this));
    }
    private boolean free() {return onGround()&&!isInWater()&&!isLeashed()&&!isPassenger()&&!isVehicle();}
    private boolean trunk(BlockPos p) {
        return level().getBlockState(p).is(BlockTags.LOGS)&&level().getBlockState(p.above()).is(BlockTags.LOGS);
    }
    private BlockPos cover(Player player) {
        var from=blockPosition();
        var cells=new ArrayList<BlockPos>();
        for(var p:BlockPos.betweenClosed(from.offset(-8,0,-8),from.offset(8,0,8))) {
            if(!level().hasChunkAt(p)||!trunk(p))continue;
            var side=Direction.getApproximateNearest(p.getX()+.5-player.getX(),0,p.getZ()+.5-player.getZ());
            var to=p.relative(side);
            if(to.distSqr(from)<4||!level().hasChunkAt(to)||!level().getBlockState(to.below()).isSolid()
                    ||!level().getBlockState(to).isAir()||!level().getBlockState(to.above()).isAir())continue;
            cells.add(to.immutable());
        }
        return LooseSpots.pickClaimed(random,cells,Spots.Claims.of(level()),LooseSpots.HIDE,1,getUUID(),
                p->-Math.sqrt(p.distSqr(from)),.62,level().getGameTime());
    }
    private final class Vanish extends Goal {
        private int scan,next,held,steps;
        private BlockPos destination;
        private Player observer;
        private float yaw;
        private Vec3 offerFrom;
        private int quietTicks;
        private static final int WAIT=12,REACH=24,SETTLE=8;
        Vanish() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(tickCount<scan||tickCount<next||!free())return false;
            scan=tickCount+12;
            observer=level().getNearestPlayer(Okapi.this,24);
            return observer!=null&&!observer.isCreative()&&!observer.isSpectator()
                    &&(!observer.isShiftKeyDown()||distanceToSqr(observer)<=144)&&hasLineOfSight(observer);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            navigation.stop();
            held=54+random.nextInt(40);
            steps=0;
            offerFrom=null;
            quietTicks=0;
            float direction=bearing();
            yaw=Mth.wrapDegrees(direction-getYRot())>90||Mth.wrapDegrees(direction-getYRot())< -90?direction-180:direction;
            show(FREEZE);
        }
        @Override public boolean canContinueToUse() {
            return observer.isAlive()&&observer.level()==level()&&!isLeashed()&&!isInWater()&&hurtTime==0
                    &&(held>0||destination!=null&&steps<180&&(steps<8||observer.hasLineOfSight(Okapi.this)));
        }
        private float bearing() {
            return (float)Math.toDegrees(Math.atan2(observer.getZ()-getZ(),observer.getX()-getX()));
        }
        private boolean offeringLeaves() {
            double d=distanceToSqr(observer);
            return d>=9&&d<=144&&observer.isShiftKeyDown()&&observer.onGround()&&!observer.isUsingItem()
                    &&observer.isAlive()&&observer.level()==level()&&!observer.isCreative()&&!observer.isSpectator()
                    &&(observer.isHolding(Items.OAK_LEAVES)||observer.isHolding(Items.JUNGLE_LEAVES))
                    &&(offerFrom==null||observer.position().distanceToSqr(offerFrom)<=.01)
                    &&free()&&hurtTime==0&&hasLineOfSight(observer);
        }
        // One curious reach inside the normal freeze. Always leave time to turn broadside again.
        private boolean scentLeaves() {
            if(quietTicks>=WAIT+REACH||(quietTicks<=WAIT&&held<REACH+SETTLE))return false;
            if(!offeringLeaves()) {
                offerFrom=null;
                quietTicks=quietTicks>WAIT?WAIT+REACH:0;
                return false;
            }
            if(offerFrom==null)offerFrom=observer.position();
            return ++quietTicks>WAIT;
        }
        @Override public void tick() {
            if(held>0) {
                navigation.stop();
                boolean reach=scentLeaves();
                if(reach!=(act()==BROWSE))show(reach?BROWSE:FREEZE);
                setYRot(Mth.approachDegrees(getYRot(),reach?bearing()-90:yaw,reach?6:24));
                setYBodyRot(getYRot());
                setYHeadRot(getYRot());
                if(--held>0)return;
                destination=cover(observer);
                if(destination==null)return;
                show(SLIP);
                navigation.moveTo(destination.getX()+.5,destination.getY(),destination.getZ()+.5,.78);
            }
            // Navigation may stop a full block short. Continue to the shadow of the trunk.
            if(destination!=null) {
                var point=net.minecraft.world.phys.Vec3.atCenterOf(destination);
                if(position().distanceToSqr(point)<2.56) {
                    // Allow room for both shoulders to clear the trunk before turning in.
                    navigation.stop();
                    var line=point.subtract(observer.position()).horizontal().normalize();
                    double dx=line.x*1.4,dz=line.z*1.4;
                    if(Math.abs(line.z)>Math.abs(line.x)&&line.z*(getZ()-point.z)<.18) {
                        getMoveControl().setWantedPosition(getX(),destination.getY(),point.z+dz,.7);
                    } else if(Math.abs(line.x)>=Math.abs(line.z)&&line.x*(getX()-point.x)<.18) {
                        getMoveControl().setWantedPosition(point.x+dx,destination.getY(),getZ(),.7);
                    } else getMoveControl().setWantedPosition(point.x+dx*.4,destination.getY(),point.z+dz*.4,.7);
                } else if(navigation.isDone()&&steps%20==0)navigation.moveTo(point.x,destination.getY(),point.z,.78);
            }
            steps++;
        }
        @Override public void stop() {
            if(destination!=null)Spots.Claims.of(level()).release(destination,LooseSpots.HIDE,getUUID());
            destination=null;
            observer=null;
            navigation.stop();
            show(IDLE);
            next=tickCount+260;
        }
    }
    final class Browse extends Goal {
        private int end;
        private OkapiBrowse site;
        private boolean plucked;
        Browse() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private boolean ready() {
            return free()&&isAlive()&&!isNoAi()&&hurtTime==0&&!isOnFire()&&!isInLava()&&getTarget()==null;
        }
        @Override public boolean canUse() {
            if(tickCount<end||act()!=IDLE||!ready()||level().isClientSide())return false;
            end=tickCount+76;
            var target=OkapiBrowse.at(position(),getYRot(),getScale());
            if(!target.aligned(position(),getScale())||!target.accessible(level()))return false;
            site=target;
            return true;
        }
        @Override public void start() {
            navigation.stop();
            show(BROWSE);
            plucked=false;
            entityData.set(STRIP_START,level().getGameTime());
            end=tickCount+OkapiBrowse.DURATION;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {
            return site!=null&&tickCount<end&&stripTicks(0)>=0&&ready()
                    &&site.aligned(position(),getScale())&&site.accessible(level());
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            setYRot(site.yaw());
            setYBodyRot(site.yaw());
            setYHeadRot(site.yaw());
            if(!plucked&&stripTicks(0)==OkapiBrowse.TOUCH) {
                plucked=true;
                playSound(BigFaunaCall.OKAPI_TONGUE.event(),.16F,1);
                if(level() instanceof ServerLevel server) {
                    var fleck=new BlockParticleOption(ParticleTypes.BLOCK,server.getBlockState(site.leaf()));
                    var tip=site.contact();
                    server.sendParticles(fleck,tip.x,site.leaf().getY()-.04,tip.z,2,.04,.02,.04,.01);
                }
            }
        }
        @Override public void stop() {
            if(site==null)return;
            site=null;
            entityData.set(STRIP_START,-1L);
            end=tickCount+128;
            if(act()==BROWSE)show(IDLE);
        }
    }
}
