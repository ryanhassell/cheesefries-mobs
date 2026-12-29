package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.bird.*;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;

import java.util.EnumSet;

/** A megapode pair trades incubation for a morning visit to geothermally warmed soil. */
public final class Maleo extends PerchBird implements SmallFauna {
    private static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(BirdNestBlock.Kind.SCRAPE,
            BirdBehaviour.ALONE,1,1,180,4400,6600,4,6,BirdEggs.Species.MALEO,false)
            .lived(BirdRoutine.Routine.GENERIC,Courtship.Display.NONE,0,BirdBehaviour.Young.PRECOCIAL);
    private static final EntityDataAccessor<Byte> TASK=SynchedEntityData.defineId(Maleo.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> EMERGED_AT=SynchedEntityData.defineId(Maleo.class,EntityDataSerializers.LONG);
    public static final int EMERGE_TICKS=32;
    private BlockPos scrape;
    private BlockState spent;
    public enum Task {FORAGE,APPROACH,WATCH,DIG,COVER}
    private boolean cock,stocked;
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {stocked=value;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    // This pair tends a geothermal scrape instead of using the common nesting goal.
    @Override public boolean removeWhenFarAway(double distance) {
        return partner==null&&scrape==null&&task()==Task.FORAGE&&super.removeWhenFarAway(distance);
    }
    @Override public void checkDespawn() {
        if(stocked&&!SmallFaunaStock.persistent(this)&&level() instanceof ServerLevel server
                &&server.getNearestPlayer(this,64)==null) {
            discard();
            return;
        }
        super.checkDespawn();
    }

    private int rest;
    private Maleo partner;

    public Maleo(EntityType<? extends Maleo> type,Level level) {super(type,level,1.45,.18,.09);}
    @Override protected Mind.Profile profile() {return Minds.PTARMIGAN;}
    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override protected boolean buildsNest() {return false;}
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {return EnumSet.of(PerchFinder.Kind.ROCK_TOP,PerchFinder.Kind.LOG_TOP);}
    @Override protected int actWeight(Act act) {return switch(act) {case PECK->7;case PREEN->2;case STRETCH->1;default->0;};}
    @Override protected int dwellTicks() {return 60+getRandom().nextInt(140);}
    @Override protected double flushDistance() {return 4;}
    @Override public AgeableMob chick() {return MaleoContent.MALEO.create(level(),EntitySpawnReason.BREEDING);}
    @Override public boolean male() {return cock;}
    @Override public void setMale(boolean value) {cock=value;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(TASK,(byte)0);
        data.define(EMERGED_AT,-1L);
    }
    public Task task() {return Task.values()[entityData.get(TASK)];}
    private void task(Task task) {entityData.set(TASK,(byte)task.ordinal());}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
            EntitySpawnReason reason,SpawnGroupData group) {
        var born=super.finalizeSpawn(level,difficulty,reason,group);
        cock=random.nextBoolean();
        return born;
    }
    // Ephemeral. Neither an egg item, a nearby baby nor a reloaded chick should replay the hatch.
    void digOut(BlockPos pit,BlockState empty) {
        scrape=pit.immutable();
        spent=empty;
        entityData.set(EMERGED_AT,level().getGameTime());
        checkEmergence();
    }
    public float emergence(float partial) {
        long start=entityData.get(EMERGED_AT);
        if(start<0)return -1;
        float elapsed=level().getGameTime()-start+partial;
        return elapsed>=EMERGE_TICKS?-1:Math.max(0,elapsed);
    }
    void checkEmergence() {
        if(scrape==null)return;
        if(emergence(0)<0||!isAlive()||!isBaby()||isNoAi()||hurtTime>0||flight().flying()||isInWater()
                ||isPassenger()||isVehicle()||isLeashed()||tickCount>2&&!onGround()
                ||distanceToSqr(scrape.getX()+.5,scrape.getY()+1,scrape.getZ()+.5)>.09
                ||!level().hasChunkAt(scrape)||level().getBlockState(scrape)!=spent
                ||!level().getBlockState(scrape.above()).isAir())finishEmergence();
    }
    private void finishEmergence() {
        scrape=null;
        spent=null;
        entityData.set(EMERGED_AT,-1L);
    }
    // PF-V5b. A startled lookout warns its own partner while she works the pit.
    @Override protected void flushed() {
        finishEmergence();
        exit=null;
        if(level().isClientSide()||!cock||task()!=Task.WATCH||!flight().flying()||isSilent()
                ||!isAlive()||isBaby()||isPassenger()||isVehicle()||isLeashed()||isNoAi())return;
        var hen=partner;
        if(hen==null||hen.partner!=this||hen.cock||level()!=hen.level()||!hen.readyToPair()
                ||hen.isNoAi()||hen.isLeashed()||hen.isVehicle()||hen.isInWater()||!hen.onGround()
                ||!atWork(hen.task(),distanceToSqr(hen))
                ||!level().hasChunksAt(Math.min(getBlockX(),hen.getBlockX()),Math.min(getBlockZ(),hen.getBlockZ()),
                        Math.max(getBlockX(),hen.getBlockX()),Math.max(getBlockZ(),hen.getBlockZ()))
                ||!hen.hasLineOfSight(this))return;
        var to=alongside(blockPosition(),hen.blockPosition(),flight().target());
        if(to==null||!level().isInWorldBounds(to)||!level().isInWorldBounds(to.above())
                ||!level().getWorldBorder().isWithinBounds(to)||!level().hasChunkAt(to)
                ||!level().getBlockState(to).isAir()||!level().getBlockState(to.above()).isAir())return;
        playSound(BigFaunaCall.MALEO_WHISTLE.event(),.28F,1.24F);
        getNavigation().stop();
        hen.getNavigation().stop();
        task(Task.FORAGE);
        hen.task(Task.FORAGE);
        hen.setAct(Act.NONE);
        hen.goTo(to);
    }

    static boolean atWork(Task task,double distanceSqr) {
        return (task==Task.DIG||task==Task.COVER)&&distanceSqr<=12;
    }

    /** Follow the lookout's escape heading, two blocks to one side. Never turn this into a walk. */
    static BlockPos alongside(BlockPos guard,BlockPos hen,BlockPos target) {
        if(target==null||guard.distSqr(target)>24*24||guard.distSqr(target.atY(guard.getY()))<64)return null;
        boolean eastWest=Math.abs(target.getX()-guard.getX())>Math.abs(target.getZ()-guard.getZ());
        var to=eastWest?target.offset(0,0,hen.getZ()<guard.getZ()?-2:2)
                :target.offset(hen.getX()<guard.getX()?-2:2,0,0);
        return to.distSqr(hen)>16?to:null;
    }
    @Override protected void registerBirdGoals() {
        goalSelector.addGoal(1,new Visit());
        goalSelector.addGoal(1,new Watch());
        goalSelector.addGoal(1,new WalkOff());
        goalSelector.addGoal(2,new WaterAvoidingRandomStrollGoal(this,.9,55) {
            @Override public boolean canUse() {return scrape==null&&super.canUse();}
        });
    }
    @Override public void aiStep() {
        if(!level().isClientSide()&&rest>0)rest--;
        super.aiStep();
        if(!level().isClientSide())checkEmergence();
        // A megapode chick leaves the scrape fully feathered and can escape on its own.
        if(level() instanceof ServerLevel server&&isBaby()&&tickCount%8==0&&onGround()&&!flight().flying()) {
            var player=server.getNearestPlayer(this,3);
            if(player!=null&&!player.isSpectator()&&!player.isShiftKeyDown())flushFrom(player.position());
        }
        if(level() instanceof ServerLevel server&&!isSilent()&&SmallFaunaStock.Rules.day(server)
                &&(task()==Task.WATCH&&tickCount%94==0||random.nextInt(1100)==0))
            playSound(BigFaunaCall.MALEO_WHISTLE.event(),.19F,isBaby()?1.33F:.96F+.08F*random.nextFloat());
    }
    private boolean available() {
        return readyToPair()&&onGround()&&rest==0&&partner==null;
    }
    private boolean readyToPair() {
        return isAlive()&&!isBaby()&&!isPassenger()&&!flight().flying();
    }
    private boolean paired() {
        return partner!=null&&partner.partner==this&&partner.cock!=cock&&partner.level()==level()
                &&readyToPair()&&partner.readyToPair()&&distanceToSqr(partner)<400
                &&level().hasChunkAt(partner.blockPosition());
    }

    // A covered scrape needs no sitter. Take the pair away together on two
    // short, parallel lanes of dry ground. Never route through the pool.
    private record Exit(BlockPos from,Direction heading,BlockPos to,int until) {}
    private Exit exit;

    private boolean freeToWalk() {
        return readyToPair()&&onGround()&&!isNoAi()&&!isLeashed()&&!isVehicle()
                &&!isInWater()&&hurtTime==0&&!isOnFire();
    }

    private void leaveScrape(BlockPos pit,Maleo guard) {
        if(!paired()||!freeToWalk()||!guard.freeToWalk()||!level().hasChunkAt(pit))return;
        var ground=level().getBlockState(pit);
        if(!ground.is(MaleoContent.GROUND)||ground.getValue(MaleoNestBlock.STAGE)!=1)return;
        var a=blockPosition();
        var b=guard.blockPosition();
        var dir=departure(level(),pit,a,b,getDirection());
        if(dir==null)return;
        exit=new Exit(a,dir,a.relative(dir,3),tickCount+40);
        guard.exit=new Exit(b,dir,b.relative(dir,3),guard.tickCount+40);
    }

    static Direction departure(LevelReader level,BlockPos pit,BlockPos a,BlockPos b,Direction first) {
        if(a.getY()!=pit.getY()+1||a.getY()!=b.getY())return null;
        var dir=first;
        for(int i=0;i<4;i++,dir=dir.getClockWise()) {
            if(dir.getStepX()==0?a.getX()==b.getX():a.getZ()==b.getZ())continue;
            if(a.relative(dir).distSqr(pit)<a.distSqr(pit)||b.relative(dir).distSqr(pit)<b.distSqr(pit))continue;
            if(dryLane(level,a,dir)&&dryLane(level,b,dir))return dir;
        }
        return null;
    }

    private static boolean dryLane(LevelReader level,BlockPos from,Direction step) {
        for(int i=1;i<=3;i++) {
            var p=from.relative(step,i);
            if(!level.hasChunkAt(p)||!level.getWorldBorder().isWithinBounds(p)||!level.getBlockState(p).isAir())return false;
            var floor=level.getBlockState(p.below());
            if(!floor.is(Blocks.COARSE_DIRT)&&!floor.is(Blocks.GRAVEL)&&!floor.is(Blocks.DIRT)
                    &&!floor.is(Blocks.GRASS_BLOCK)&&!floor.is(Blocks.STONE))return false;
        }
        return true;
    }

    private final class WalkOff extends Goal {
        WalkOff() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(exit==null)return false;
            var here=blockPosition();
            if(tickCount>=exit.until||!freeToWalk()||partner!=null
                    ||here.distManhattan(exit.from)+here.distManhattan(exit.to)!=3
                    ||distanceToSqr(exit.to.getX()+.5,exit.to.getY(),exit.to.getZ()+.5)<.16)exit=null;
            return exit!=null;
        }
        @Override public void start() {getNavigation().stop();}
        @Override public void stop() {exit=null;}
        @Override public void tick() {
            if(!canUse()||!dryLane(level(),exit.from,exit.heading)) {exit=null;return;}
            var to=exit.to;
            getLookControl().setLookAt(to.getX()+.5,getEyeY(),to.getZ()+.5);
            getMoveControl().setWantedPosition(to.getX()+.5,to.getY(),to.getZ()+.5,.8);
        }
    }

    private final class Watch extends Goal {
        Watch() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(!cock||partner==null) return false;
            if(paired()) return true;
            partner=null;
            task(Task.FORAGE);
            return false;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void stop() {getNavigation().stop();}
        @Override public void tick() {
            if(!canUse()) {stop();return;}
            if(distanceToSqr(partner)>8) getNavigation().moveTo(partner,1.1);
            else {
                getNavigation().stop();
                if(tickCount%25==0) getLookControl().setLookAt(getX()+random.nextInt(9)-4,getEyeY(),getZ()+random.nextInt(9)-4);
            }
        }
    }

    private final class Visit extends Goal {
        private BlockPos pit;
        private int ticks,work;
        private Maleo guard;
        private boolean buried;
        Visit() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(cock||!available()||!(level() instanceof ServerLevel server)||!SmallFaunaStock.Rules.day(server))return false;
            rest=120;
            guard=server.getEntitiesOfClass(Maleo.class,getBoundingBox().inflate(14),m->m.cock&&m.available())
                    .stream().min(java.util.Comparator.comparingDouble(Maleo.this::distanceToSqr)).orElse(null);
            if(guard==null)return false;
            pit=MaleoGround.find(server,blockPosition());
            return pit!=null;
        }
        @Override public void start() {
            partner=guard;
            guard.partner=Maleo.this;
            ticks=work=0;
            buried=false;
            task(Task.APPROACH);
            guard.task(Task.WATCH);
        }
        @Override public boolean canContinueToUse() {
            return guard!=null&&partner==guard&&paired()&&ticks<420&&work<130&&level().hasChunkAt(pit)
                    &&blockPosition().distSqr(pit)<=16*16
                    &&level().getBlockState(pit).is(MaleoContent.GROUND)
                    &&level().getBlockState(pit).getValue(MaleoNestBlock.STAGE)==0;
        }
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            ticks++;
            if(distanceToSqr(pit.getX()+.5,pit.getY()+1,pit.getZ()+.5)>2.25) {
                if(ticks%20==1) {
                    var path=getNavigation().createPath(pit.above(),0);
                    if(path!=null)getNavigation().moveTo(path,1.08);
                }
                work=0;
                task(Task.APPROACH);
                return;
            }
            getNavigation().stop();
            getLookControl().setLookAt(pit.getX()+.5,pit.getY()+.95,pit.getZ()+.5);
            if(distanceToSqr(guard)>12||!onGround())return;
            work++;
            task(work<88?Task.DIG:Task.COVER);
            if(work%16==1)playSound(net.minecraft.sounds.SoundEvents.GRAVEL.stepSound().orElseThrow().value(),.23F,1.18F);
            if(work==130&&level() instanceof ServerLevel server) buried=MaleoNestBlock.bury(server,pit);
        }
        @Override public void stop() {
            if(guard==null)return;
            rest=buried?12000:160;
            if(buried)leaveScrape(pit,guard);
            if(guard.partner==Maleo.this) {
                guard.partner=null;
                guard.rest=rest;
                guard.task(Task.FORAGE);
            }
            partner=guard=null;
            task(Task.FORAGE);
            getNavigation().stop();
        }
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("MaleoCock",cock);
        output.putInt("MaleoRest",rest);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        cock=input.getBooleanOr("MaleoCock",false);
        rest=Math.clamp(input.getIntOr("MaleoRest",0),0,12000);
        exit=null;
        finishEmergence();
    }
}
