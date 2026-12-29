package org.realisticworldgen.fabric.fauna;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gameevent.DynamicGameEventListener;
import net.minecraft.world.phys.Vec3;

/** A solitary hunter listens, taps a forepaw and springs toward the movement in the grass. */
public final class ManedWolf extends PathfinderMob implements ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    public enum Work { ROAM, STALK, LISTEN, TAP, LEAP, LAND, PEEK }
    private static final EntityDataAccessor<Integer> WORK=SynchedEntityData.defineId(ManedWolf.class,EntityDataSerializers.INT);
    private static final Work[] ACTIONS=Work.values();
    private DynamicGameEventListener<ManedWolfRustle> rustles;
    public float crouch,crouchO,tap,tapO,air,airO,land,landO,rise,riseO;
    public ManedWolf(EntityType<? extends ManedWolf> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,19).add(Attributes.MOVEMENT_SPEED,.29);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,0);
    }
    public Work work() {return ACTIONS[entityData.get(WORK)];}
    void show(Work work) {if(work()!=work)entityData.set(WORK,work.ordinal());}
    @Override protected float getSoundVolume() {return .33F;}
    @Override protected SoundEvent getAmbientSound() {return work()==Work.ROAM?BigFaunaCall.MANED_WOLF_BARK.event():null;}
    @Override public int getAmbientSoundInterval() {return 410;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.MANED_WOLF_GROWL.event();}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.41));
        goalSelector.addGoal(2,new Pounce());
        var rustle=new ManedWolfRustle(this);
        rustles=new DynamicGameEventListener<>(rustle);
        goalSelector.addGoal(3,rustle);
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.91,112));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override public void updateDynamicGameEventListener(BiConsumer<DynamicGameEventListener<?>,ServerLevel> update) {
        if(rustles!=null&&level() instanceof ServerLevel server) update.accept(rustles,server);
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            crouchO=crouch;tapO=tap;airO=air;landO=land;riseO=rise;
            rise=Mth.approach(rise,work()==Work.PEEK&&isAlive()&&!isNoAi()&&!isPassenger()&&hurtTime==0?1:0,.15F);
            crouch=Mth.approach(crouch,work()==Work.LISTEN||work()==Work.TAP?1:0,.14F);
            tap=Mth.approach(tap,work()==Work.TAP?1:0,.34F);
            air=Mth.approach(air,work()==Work.LEAP?1:0,.23F);
            land=Mth.approach(land,work()==Work.LAND?1:0,.24F);
        }
    }
    private final class Pounce extends Goal {
        GrassMouse mouse;
        int checkAt,until,moveAt,listen,airborne,settle;
        private BlockPos tuft;
        private int peekTicks;
        private boolean checkedGrass;
        Pounce() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        private boolean free() {
            return isAlive()&&!isNoAi()&&hurtTime==0&&!mayBeLeashed()&&!isPassenger()&&!isVehicle()
                    &&!isInWater()&&!isInLava()&&!isOnFire();
        }
        private boolean available(GrassMouse prey) {
            if(prey.level()!=level()||!prey.exposed())return false;
            var a=blockPosition();
            var b=prey.blockPosition();
            // hasChunksAt expects ordered corners. Check before following or looking through unloaded terrain.
            return level().hasChunksAt(Math.min(a.getX(),b.getX()),Math.min(a.getZ(),b.getZ()),
                    Math.max(a.getX(),b.getX()),Math.max(a.getZ(),b.getZ()));
        }
        private boolean canPeek() {
            if(!blockPosition().equals(tuft)||Math.abs(getY()-tuft.getY())>.02||Math.abs(getScale()-1)>.01
                    ||!level().isInWorldBounds(tuft.above(2))||!level().isInWorldBounds(tuft.below())
                    ||!level().getWorldBorder().isWithinBounds(tuft))return false;
            var low=level().getBlockState(tuft);
            if(!low.is(Blocks.TALL_GRASS)||low.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)!=DoubleBlockHalf.LOWER)return false;
            var high=level().getBlockState(tuft.above());
            return high.is(Blocks.TALL_GRASS)&&high.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER
                    &&level().getBlockState(tuft.above(2)).isAir()
                    &&level().getBlockState(tuft.below()).isFaceSturdy(level(),tuft.below(),Direction.UP);
        }
        @Override public boolean canUse() {
            if(tickCount<checkAt||!free()||!onGround())return false;
            checkAt=tickCount+26;
            mouse=level().getEntitiesOfClass(GrassMouse.class,getBoundingBox().inflate(14,2,14),
                    m->m.onGround()&&available(m)&&hasLineOfSight(m)&&distanceToSqr(m)>1.1).stream()
                    .min(Comparator.comparingDouble(m->distanceToSqr(m))).orElse(null);
            return mouse!=null;
        }
        @Override public void start() {
            until=tickCount+160;
            moveAt=listen=airborne=settle=peekTicks=0;
            checkedGrass=false;
            show(Work.STALK);
        }
        @Override public boolean canContinueToUse() {
            if(mouse==null||!free()||tickCount>until)return false;
            if(work()==Work.LAND)return settle<14;
            return work()==Work.LEAP||distanceToSqr(mouse)<256&&available(mouse);
        }
        @Override public void stop() {
            if(mouse==null)return;
            navigation.stop();
            checkAt=tickCount+(airborne>0?1200:80);
            show(Work.ROAM);
            mouse=null;
            tuft=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            if(work()==Work.LAND) {settle++;return;}
            if(work()==Work.LEAP) {
                airborne++;
                if(!onGround()||airborne<3)return;
                show(Work.LAND);
                if(distanceToSqr(mouse)<2.25&&available(mouse)
                        &&hasLineOfSight(mouse)&&level() instanceof ServerLevel server
                        &&mouse.hurtServer(server,damageSources().mobAttack(ManedWolf.this),5)&&!mouse.isAlive()) {
                    heal(3);
                }
                return;
            }
            getLookControl().setLookAt(mouse,34,27);
            if(distanceToSqr(mouse)>16||!hasLineOfSight(mouse)) {
                show(Work.STALK);
                listen=peekTicks=0;
                if(tickCount>=moveAt) {navigation.moveTo(mouse,1.08);moveAt=tickCount+9;}
                return;
            }
            navigation.stop();
            if(!onGround()) {
                if(work()==Work.PEEK) {peekTicks=0;show(Work.STALK);}
                return;
            }
            // Listen above one intact tuft before the normal crouch. Never restart on a moving target.
            if(!checkedGrass) {
                checkedGrass=true;
                tuft=blockPosition();
                peekTicks=18;
            }
            if(peekTicks>0) {
                if(canPeek()) {peekTicks--;show(Work.PEEK);return;}
                peekTicks=0;
            }
            if(++listen<24) {show(Work.LISTEN);return;}
            if(listen==24)show(Work.TAP);
            if(listen==27)show(Work.LISTEN);
            if(listen==30) {
                playSound(BigFaunaCall.MANED_WOLF_TAP.event(),.31F,1);
                mouse.flush(position());
            }
            if(listen<34)return;
            Vec3 delta=mouse.position().subtract(position());
            if(Math.abs(delta.y)>1.15||!level().noCollision(ManedWolf.this,
                    getBoundingBox().expandTowards(delta.x,2.45,delta.z))) {
                until=tickCount;
                return;
            }
            show(Work.LEAP);
            until=tickCount+57;
            setDeltaMovement(delta.x/5.82,.56,delta.z/5.82);
            needsSync=true;
        }
    }
}
