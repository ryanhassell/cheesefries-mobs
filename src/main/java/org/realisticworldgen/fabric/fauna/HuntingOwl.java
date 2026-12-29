package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import org.realisticworldgen.fabric.QuicksandBlock;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Senses;

/** Open-country owls. Between visits to perches, cross a stretch of open ground. */
public final class HuntingOwl extends PerchBird implements SmallFauna, ShinyCharm.FreshFieldHost {
    private final boolean snowy;
    private boolean freshCoat;
    private boolean stocked;
    private int patrol;
    private int offeringUntil;
    private Player visitor;
    private long lastListen=Long.MIN_VALUE/2;
    private int heardPlayer;
    private float listenO,listen,heardYaw;

    public HuntingOwl(EntityType<? extends HuntingOwl> type,Level level,boolean snowy) {
        // BirdFlight multiplies these speed and lift coefficients by 11.5 and 9 respectively.
        super(type,level,snowy?4:2.5,snowy?.061:.049,snowy?.050:.041);
        this.snowy=snowy;
        freshCoat=snowy;
        patrol=60+random.nextInt(100);
    }

    public boolean snowy() {return snowy;}

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    @Override public void readAdditionalSaveData(ValueInput input) {
        // Old owls can have no attachment at all. Loading one still closes the draw.
        freshCoat=false;
        super.readAdditionalSaveData(input);
    }

    @Override protected Mind.Profile profile() {return Minds.BURROWING_OWL;}
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {
        return snowy?EnumSet.of(PerchFinder.Kind.ROCK_TOP,PerchFinder.Kind.LOG_TOP,PerchFinder.Kind.POST)
                :EnumSet.of(PerchFinder.Kind.BRANCH,PerchFinder.Kind.LOG_TOP,PerchFinder.Kind.POST);
    }
    @Override protected double perchWeight(PerchFinder.Perch perch) {
        return perch.kind()==(snowy?PerchFinder.Kind.ROCK_TOP:PerchFinder.Kind.POST)?3:0;
    }
    @Override protected int dwellTicks() {
        return !snowy&&!level().isDarkOutside()?420+random.nextInt(220):100+random.nextInt(120);
    }
    @Override protected int actWeight(Act act) {
        return switch(act) {
            case BOB -> snowy?2:5;
            case STRETCH -> snowy?3:1;
            case PREEN -> 3;
            default -> 0;
        };
    }

    @Override public boolean isPickable() {return !CompanionShoulder.riding(this)&&super.isPickable();}
    @Override public boolean canBeLeashed() {return !CompanionShoulder.riding(this)&&super.canBeLeashed();}
    @Override public boolean canUsePortal(boolean passengers) {
        return !CompanionShoulder.riding(this)&&super.canUsePortal(passengers);
    }
    @Override public boolean isPushable() {return !CompanionShoulder.riding(this)&&super.isPushable();}

    @Override public void aiStep() {
        if(CompanionShoulder.tick(this))return;
        super.aiStep();
        listenStep();
    }

    /** BN-11 LOOK. A barn owl fixes on a footstep it heard but couldn't see.
     *  Use the existing perception sample and hold its direction, without tracking the player through cover. */
    void listenStep() {
        if(snowy)return;
        float code=display();
        if(level().isClientSide()) {
            listenO=listen;
            if(code>0)heardYaw=(Math.round(code*100)-50)*2;
            listen=code>0?Math.min(1,listen+.25F):Math.max(0,listen-.2F);
            return;
        }
        if(waitingForFood()||WildCompanions.bonded(this)) {
            if(code>0)setDisplay(0);
            return;
        }
        long now=level().getGameTime(),age=now-lastListen;
        if(code==0&&(age<100||!Mind.senseDue(getId(),now,profile().senseEvery())))return;
        var mind=mind();
        if(!isAlive()||isBaby()||isNoAi()||!onGround()||isInWater()||isPassenger()||isVehicle()
                ||flying()||hoverPoint()!=null||!getNavigation().isDone()||getDeltaMovement().horizontalDistanceSqr()>.0004
                ||hurtTime>0||isOnFire()||crouching()||perchAct()!=Act.NONE||mind.fear()>=.7F
                ||mind.how()!=Senses.Sense.SOUND||!(mind.threat() instanceof Player player)
                ||player.level()!=level()||player.isSpectator()||player.isCreative()
                ||code>0&&(age>=20||player.getId()!=heardPlayer)) {
            if(code>0)setDisplay(0);
            return;
        }
        double distance=distanceToSqr(player),range=profile().senses().hearing()*1.6;
        if(distance<=FLUSH_DEFAULT*FLUSH_DEFAULT||distance>range*range) {
            if(code>0)setDisplay(0);
            return;
        }
        if(code>0)return;
        // Mind can remember a sound for several samples after it goes quiet.
        var heard=mind.threatAt();
        double audible=profile().senses().hearing()*Senses.loudness(player);
        if(heard==null||!heard.equals(player.position())||distance>audible*audible)return;
        double dx=heard.x-getX(),dz=heard.z-getZ();
        if(dx*dx+dz*dz<1)return;
        float yaw=Mth.wrapDegrees((float)(Mth.atan2(-dx,dz)*Mth.RAD_TO_DEG)-yBodyRot);
        // Owls have no breeding display. Reserve 0 for idle and use 1..99 for two-degree steps.
        setDisplay((50+Math.clamp(Math.round(yaw*.5F),-49,49))*.01F);
        lastListen=now;
        heardPlayer=player.getId();
    }
    public float listening(float partial) {return Mth.lerp(partial,listenO,listen);}
    public float heardYaw() {return heardYaw;}

    @Override protected boolean calmAround(Player nearby) {
        if(WildCompanions.bonded(this))return true;
        if(nearby!=null&&!nearby.isSpectator()&&nearby.isHolding(stack->WildCompanions.likes(this,stack))
                &&hurtTime==0&&onGround()&&!flying()&&hasLineOfSight(nearby)) {
            // A short grace period lets the player swap stacks without causing a panic flight.
            visitor=nearby;
            offeringUntil=tickCount+16;
        } else if(!waitingForFood())visitor=null;
        return waitingForFood();
    }
    private boolean waitingForFood() {return (tickCount<offeringUntil||WildCompanions.eating(this))&&hurtTime==0;}
    @Override protected void flushFrom(Vec3 from) {
        if(!WildCompanions.bonded(this))super.flushFrom(from);
    }
    @Override protected void registerBirdGoals() {goalSelector.addGoal(1,new CompanionGoal());}

    /** Use the same collision-aware flight as patrols. Don't start a new route every time
     * the owner takes a step, and never ask the planner to cross an unloaded world. */
    final class CompanionGoal extends Goal {
        private int nextFlight;
        CompanionGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return WildCompanions.bonded(HuntingOwl.this)||waitingForFood();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            getNavigation().stop();
            setAct(Act.NONE);
            setDisplay(0);
            if(flying())flight().stop();
        }
        @Override public void stop() {visitor=null;companionPerch(false);}
        @Override public void tick() {
            boolean bonded=WildCompanions.bonded(HuntingOwl.this);
            if(bonded)visitor=null;
            Player friend=bonded?WildCompanions.owner(HuntingOwl.this):visitor;
            if(friend!=null&&(!friend.isAlive()||friend.isSpectator()||friend.level()!=level()))friend=null;
            boolean seeking=bonded&&WildlifeCourtship.seeking(HuntingOwl.this,level().getGameTime());
            boolean follow=bonded&&friend!=null&&!WildCompanions.staying(HuntingOwl.this)&&!seeking
                    &&!isPassenger()&&!isVehicle()&&!mayBeLeashed()&&pinPoint()==null
                    &&!WildCompanions.eating(HuntingOwl.this);
            if(flying()&&!follow)flight().stop();
            companionPerch(!flying()&&onGround()&&!isInWater()&&!isPassenger());
            if(friend==null||seeking)return;
            double distance=distanceToSqr(friend);
            if(!flying()&&distance<=36)getLookControl().setLookAt(friend,36,20);
            if(!follow||tickCount<nextFlight||!(level() instanceof ServerLevel world))return;
            if(!flying()&&distance<=25&&!isInWater())return;
            // Keep the current glide until its landing is genuinely out of date.
            if(flying()&&flight().target().distToCenterSqr(friend.position())<64)return;
            nextFlight=tickCount+20;
            if(distance>24*24) {
                if(WildCompanions.catchUp(HuntingOwl.this,friend))flight().stop();
                return;
            }
            var spot=landing(world,friend.blockPosition());
            if(spot!=null) {
                getNavigation().stop();
                companionPerch(false);
                flight().flyTo(BlockPos.containing(spot),spot.add(
                        random.nextDouble()*.24-.12,0,random.nextDouble()*.24-.12));
            } else if(distance>=144&&WildCompanions.catchUp(HuntingOwl.this,friend))flight().stop();
        }
    }

    /** Prefer a raised perch just outside the owner's path. Check a bounded ring,
     * with a different starting direction for each owl and no extra chunk loads. */
    Vec3 landing(ServerLevel world,BlockPos near) {
        for(int dy=2;dy>=-2;dy--)for(int i=0;i<8;i++) {
            var side=Direction.from2DDataValue((getId()+i)&3);
            var spot=near.above(dy).relative(side,2);
            if(i>=4)spot=spot.relative(side.getClockWise(),2);
            if(!world.isInWorldBounds(spot)||!world.getWorldBorder().isWithinBounds(spot)
                    ||!world.hasChunkAt(spot))continue;
            var floor=world.getBlockState(spot.below());
            if(!floor.isFaceSturdy(world,spot.below(),Direction.UP)||getType().isBlockDangerous(floor)
                    ||floor.getBlock() instanceof QuicksandBlock||!floor.getFluidState().isEmpty()
                    ||floor.is(Blocks.POWDER_SNOW)||floor.is(Blocks.MAGMA_BLOCK)||floor.is(BlockTags.INVALID_SPAWN_INSIDE)
                    ||WildCompanions.unsafeSupport(this,spot,floor))continue;
            var feet=world.getBlockState(spot);
            if(!feet.isAir()&&!feet.is(Blocks.SNOW)&&!feet.is(Blocks.SHORT_GRASS)&&!feet.is(Blocks.TALL_GRASS))continue;
            var shape=feet.getCollisionShape(world,spot);
            var point=Vec3.atBottomCenterOf(spot).add(0,shape.isEmpty()?0:shape.max(Direction.Axis.Y),0);
            var box=getBoundingBox().move(point.subtract(position())).inflate(.12,0,.12);
            if(world.noCollision(this,box)&&!world.containsAnyLiquid(box)&&world.getEntitiesOfClass(LivingEntity.class,box,
                    e->e!=this&&e.isAlive()).isEmpty())return point;
        }
        return null;
    }

    @Override protected void routineTick() {
        if(waitingForFood()||WildCompanions.bonded(this))return;
        if(isBaby()||!onGround()||--patrol>0||!(level() instanceof ServerLevel world))return;
        patrol=40+random.nextInt(60);
        if(!snowy&&!world.isDarkOutside()&&random.nextInt(5)!=0)return;
        if(perchAct()!=Act.NONE||!getNavigation().isDone())return;
        // A bare meadow or snowfield may have no elevated perches. Pick a dry landing
        // with sky overhead and let BirdFlight solve the climb, approach and touchdown.
        for(int i=0;i<5;i++) {
            double bearing=random.nextDouble()*Math.PI*2;
            int range=(snowy?18:11)+random.nextInt(9);
            var column=blockPosition().offset((int)(Math.cos(bearing)*range),0,(int)(Math.sin(bearing)*range));
            if(!world.hasChunkAt(column))continue;
            var target=world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,column);
            if(Math.abs(getY()-target.getY())>6||!world.canSeeSky(target)
                    ||!world.getFluidState(target.below()).isEmpty()||!world.getFluidState(target).isEmpty()
                    ||!world.noCollision(this,getBoundingBox().move(net.minecraft.world.phys.Vec3.atBottomCenterOf(target).subtract(position()))))continue;
            goTo(target);
            patrol=(snowy?165:105)+random.nextInt(160);
            break;
        }
    }

    // These stock birds have no clutch block or breeding goal. Never write another bird's eggs.
    @Override protected boolean buildsNest() {return false;}
    @Override public BirdBehaviour.Kind kind() {return BurrowingOwl.NESTING;}
    @Override public AgeableMob chick() {return (AgeableMob)getType().create(level(),EntitySpawnReason.BREEDING);}
    @Override public SoundEvent callSound() {return voice("burrowing_owl","coo",null);}
    @Override protected void flushed() {
        cry("burrowing_owl",snowy?"coo":"chatter",null,.22F,snowy?.72F:1.12F);
    }
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean value) {
        stocked=value;
        if(value)addTag(LandStock.TAG);
    }
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(stocked&&level() instanceof ServerLevel server&&!SmallFaunaStock.persistent(this)
                &&server.getNearestPlayer(this,80)==null)discard();
        else super.checkDespawn();
    }
}
