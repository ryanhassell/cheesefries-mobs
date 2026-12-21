package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.BioBayContent;
import org.realisticworldgen.fabric.mob.SwimControl;

import java.util.EnumSet;

/** SMALL FAUNA 2.25 (SF2-31). The comb jelly: a walnut-sized clear lobed ctenophore of the bioluminescent bays, rowing slowly with its
 *  eight lines of comb plates. It has no goals worth the name: it drifts, and it keeps to the middle of its water.
 *
 *  <ul>
 *  <li><b>Band.</b> Never within {@link CombJellyRules#SURFACE_GAP} of the surface or {@link CombJellyRules#BED_GAP} of the bed: the
 *      column is read every {@link CombJellyRules#BAND_EVERY} ticks and a jelly that has left its band is steered back before it
 *      drifts again ({@link CombJellyRules#band}).</li>
 *  <li><b>Drift.</b> Slow wandering at {@link CombJellyRules#DRIFT}, pulsing with the comb beat ({@link CombJellyRules#thrust}),
 *      to a spot of its own a few blocks off.</li>
 *  <li><b>Group.</b> Groups of 2-4 within four: a straggler drifts to a point on a ring round its neighbour, its own point, so the
 *      group spreads. Near neighbours turn apart when both lobes have room.</li>
 *  <li><b>Night glow.</b> Client: the eight comb rows light in a six-step rainbow, only when the night is dark enough
 *      ({@link #night}); nothing glows by day.</li>
 *  <li><b>Disturb.</b> A player or a fish within two blocks: a blue-green flash of the body for {@link CombJellyRules#FLASH_TICKS}
 *      ticks ({@link #flash}) and {@link CombJellyRules#SPARKS} {@code bioluminescent_spark} particles; then it rests.</li>
 *  <li><b>Bounded.</b> Stocked, not persistent, never saved unless a name tag asked it to stay. Eats nothing in the mod; nothing eats
 *      it; drops nothing; no bucket (2.0.5).</li>
 *  </ul>
 *  Render contract (2.25): {@link #beat} (the comb beat's phase 0..1), {@link #flash} (0..1) and {@link #night} (0..1), plus the common
 *  {@link #individual}, {@link #inWater}, {@link #swim}. */
public final class CombJelly extends WaterAnimal implements SmallFauna {
    public static final double MAX_HEALTH=2,MOVEMENT_SPEED=.1;
    /** The entity event the server broadcasts when the body flashes. */
    public static final byte FLASH_EVENT=98;

    private boolean stocked;
    /** The water column's top and the bed's top (world y) from the last read, and ticks until the next. NaN before the first read. */
    private double surfaceTop=Double.NaN,bedTop=Double.NaN;
    private int bandIn,cohesionIn,flashLeft,restLeft;
    /** Client only: ticks into the flash (-1 when none). */
    private int flashAge=-1;

    public CombJelly(EntityType<? extends CombJelly> type,Level level) {
        super(type,level);
        moveControl=new SwimControl<>(this,30,10,SwimControl.factor(CombJellyRules.DRIFT,MOVEMENT_SPEED),.1F);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
        bandIn=random.nextInt(CombJellyRules.BAND_EVERY);
        cohesionIn=random.nextInt(CombJellyRules.COHESION_EVERY);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }
    @Override public boolean canBreatheUnderwater() {return true;}

    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new BandGoal());
        goalSelector.addGoal(3,new CohesionGoal());
        goalSelector.addGoal(5,new DriftGoal());
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {super.defineSynchedData(data);}

    // ---------------------------------------------------------------- the render contract (2.25, 2.3)

    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    public float swim() {return Math.clamp((float)getDeltaMovement().length()/(float)CombJellyRules.DRIFT,0F,1F);}
    /** The comb beat's phase 0..1; a function of the age and the UUID, so both sides agree. */
    public float beat(float partial) {return CombJellyRules.beat(tickCount+partial,individual());}
    /** The disturbance flash 0..1 (client: from the event; server: from its own count). */
    public float flash(float partial) {
        if(level().isClientSide()) return flashAge<0?0F:CombJellyRules.flash(flashAge+partial);
        return flashLeft>0?CombJellyRules.flash(CombJellyRules.FLASH_TICKS-flashLeft):0F;
    }
    /** How dark the night is at this animal, 0..1 (2.25: the glow's gate). */
    public float night() {return CombJellyRules.night(level().getDefaultClockTime());}
    /** Whether the eight comb rows glow now: only at night. */
    public boolean glowing() {return CombJellyRules.glows(night());}

    // ---------------------------------------------------------------- the swim

    /** The drift: the push its control asks for, pulsing with the beat; the water takes a tenth back, nothing sinks it. */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        SwimControl.swim(this,input.scale(CombJellyRules.thrust(beat(0))),0);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            if(flashAge>=0&&++flashAge>=CombJellyRules.FLASH_TICKS) flashAge=-1;
            return;
        }
        serverTick();
    }
    /** The server half of {@link #aiStep}: the column read, the flash's count and the disturbance. Public so a test can drive it. */
    public void serverTick() {
        if(flashLeft>0) flashLeft--;
        if(restLeft>0) restLeft--;
        if(--bandIn<=0) {bandIn=CombJellyRules.BAND_EVERY;readColumn();}
        if(tickCount%CombJellyRules.DISTURB_EVERY==0&&CombJellyRules.mayFlash(flashLeft,restLeft)&&isInWater()) {
            for(var e:level().getEntities(this,getBoundingBox().inflate(CombJellyRules.DISTURB_RANGE),e->e.isAlive())) {
                boolean who=e instanceof Player p&&!p.isSpectator()||e instanceof AbstractFish;
                if(CombJellyRules.disturbs(who,e.distanceTo(this))) {disturb();break;}
            }
        }
    }
    /** The flash and the sparks (2.25). Public so a test can drive it. */
    public void disturb() {
        flashLeft=CombJellyRules.FLASH_TICKS;restLeft=CombJellyRules.REST_TICKS;
        if(level() instanceof ServerLevel server) {
            server.broadcastEntityEvent(this,FLASH_EVENT);
            server.sendParticles(BioBayContent.BIOLUMINESCENT_SPARK,getX(),getY()+CombJellyRules.HEIGHT/2,getZ(),CombJellyRules.SPARKS,
                    .15,.15,.15,.01);
            level().playSound(null,getX(),getY(),getZ(),WildlifeSounds.COMB_JELLY_POP,SoundSource.NEUTRAL,.2F,1F);
        }
    }
    @Override public void handleEntityEvent(byte event) {
        if(event==FLASH_EVENT) flashAge=0;
        else super.handleEntityEvent(event);
    }
    public int flashLeft() {return flashLeft;}
    public int restLeft() {return restLeft;}

    // ---------------------------------------------------------------- the column

    /** Reads the water column here: the top of the water, and the top of the bed. */
    void readColumn() {
        double top=SwimControl.surfaceAbove(this,CombJellyRules.COLUMN_READ);
        if(Double.isNaN(top)) {surfaceTop=bedTop=Double.NaN;return;}
        var cursor=new BlockPos.MutableBlockPos(blockPosition().getX(),blockPosition().getY(),blockPosition().getZ());
        int y=blockPosition().getY();
        int floor=y;
        for(int i=0;i<CombJellyRules.COLUMN_READ;i++) {
            cursor.setY(y-i);
            if(!level().getFluidState(cursor).is(FluidTags.WATER)) {floor=y-i+1;break;}
            floor=y-i;
        }
        surfaceTop=top;bedTop=floor;
    }
    public double surfaceTop() {return surfaceTop;}
    public double bedTop() {return bedTop;}
    boolean haveColumn() {return !Double.isNaN(surfaceTop)&&!Double.isNaN(bedTop);}
    /** Sets the column by hand (a test's seam). */
    public void setColumn(double surfaceTop,double bedTop) {this.surfaceTop=surfaceTop;this.bedTop=bedTop;}

    // ---------------------------------------------------------------- the goals

    /** Steers a jelly that has left its band back into it, before anything else. */
    private final class BandGoal extends Goal {
        BandGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            return isInWater()&&haveColumn()&&CombJellyRules.needsCorrection(getY(),surfaceTop,bedTop);
        }
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public void tick() {
            double y=CombJellyRules.clampToBand(getY(),surfaceTop,bedTop);
            getMoveControl().setWantedPosition(getX(),y,getZ(),1.0);
        }
    }

    /** The same scan brings a straggler back or gives a close neighbour space. */
    private final class CohesionGoal extends CombJellyRoute {
        private CombJelly close;

        CohesionGoal() {super(CombJelly.this::position,CombJelly.this::getMoveControl,200);}

        private boolean calm() {
            return isAlive()&&isInWater()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&getScale()==1
                    &&hurtTime==0&&!horizontalCollision&&!verticalCollision
                    &&CombJellySpacing.ready(getY(),surfaceTop,bedTop,flashLeft,restLeft);
        }

        @Override Vec3 choose() {
            if(!isInWater()||--cohesionIn>0)return null;
            cohesionIn=CombJellyRules.COHESION_EVERY;
            var group=level().getEntitiesOfClass(CombJelly.class,getBoundingBox().inflate(CombJellyRules.NEIGHBOUR_SCAN),
                    j->j!=CombJelly.this&&j.isAlive()&&j.isInWater());
            CombJelly neighbour=null;
            double best=Double.MAX_VALUE;
            for(var j:group) {
                double d=distanceToSqr(j);
                if(d<best) {best=d;neighbour=j;}
            }
            if(neighbour==null)return null;
            var away=CombJellySpacing.apart(position(),neighbour.position(),getId(),neighbour.getId());
            if(away!=null) {
                if(!calm())return null;
                for(var j:group)if(j!=neighbour&&CombJellySpacing.crowded(position(),away,j.position()))return null;
                if(!CombJellySpacing.clear(level(),position(),away))return null;
                close=neighbour;
                return away;
            }
            var at=CombJellyRules.cohesionTarget(getX(),getZ(),neighbour.getX(),neighbour.getZ(),random);
            if(at==null)return null;
            double y=haveColumn()?CombJellyRules.pickHeight(neighbour.getY(),surfaceTop,bedTop,random):neighbour.getY();
            var cell=BlockPos.containing(at[0],y,at[1]);
            if(!level().hasChunkAt(cell)||!level().getFluidState(cell).is(FluidTags.WATER)
                    ||!level().getFluidState(cell.above()).is(FluidTags.WATER))return null;
            return new Vec3(at[0],y,at[1]);
        }

        @Override boolean keep(Vec3 to,int age) {
            if(close==null)return true;
            return calm()&&close.isAlive()&&close.level()==level()&&close.isInWater()
                    &&CombJellySpacing.keep(level(),position(),close.position(),to,age);
        }

        @Override double speed(Vec3 to) {
            return close==null?1:CombJellySpacing.speed(position(),to,getYRot());
        }

        @Override public void stop() {
            close=null;
            super.stop();
        }
    }

    /** The slow wander: a spot of its own a few blocks off, inside the band. */
    private final class DriftGoal extends CombJellyRoute {
        DriftGoal() {super(CombJelly.this::position,CombJelly.this::getMoveControl,300);}
        @Override Vec3 choose() {
            return isInWater()&&random.nextInt(40)==0?pickDrift(random):null;
        }
    }
    /** A spot of open water within {@link CombJellyRules#WANDER} blocks, inside the band; each jelly picks its own bearing. */
    public Vec3 pickDrift(RandomSource random) {
        for(int i=0;i<6;i++) {
            double x=getX()+(random.nextDouble()*2-1)*CombJellyRules.WANDER,z=getZ()+(random.nextDouble()*2-1)*CombJellyRules.WANDER;
            double y=haveColumn()?CombJellyRules.pickHeight(getY(),surfaceTop,bedTop,random):getY();
            var cell=BlockPos.containing(x,y,z);
            if(level().hasChunkAt(cell)&&level().getFluidState(cell).is(FluidTags.WATER)&&level().getFluidState(cell.above()).is(FluidTags.WATER))
                return new Vec3(x,y,z);
        }
        return null;
    }

    // ---------------------------------------------------------------- where it comes from

    /** The stock places it; a spawn egg and a command may put it in any water. */
    public static boolean checkSpawnRules(EntityType<CombJelly> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND) return true;
        return level.getFluidState(pos).is(FluidTags.WATER)&&level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- stocked and saved

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }

    // ---------------------------------------------------------------- the voices (2.0.6): silent but for vanilla's splash

    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.COMB_JELLY_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.COMB_JELLY_DEATH;}
}
