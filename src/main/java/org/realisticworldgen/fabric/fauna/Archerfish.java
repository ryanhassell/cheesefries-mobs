package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;

public final class Archerfish extends AbstractFish implements Mind.Holder,SmallFauna {
    /** What the shot is doing, synced as a byte. */
    public enum Phase {IDLE,AIM,SPIT,FLEE}
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Archerfish.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SURFACE=SynchedEntityData.defineId(Archerfish.class,EntityDataSerializers.BYTE);

    public static final float WIDTH=.45F,HEIGHT=.3F;
    /** It hangs this far (blocks) under the surface, to its feet; pulls only when more than the dead band off; at most this hard. */
    public static final double HANG_DEPTH=.45D,DEADBAND=.25D,PULL_MAX=.04D,PULL_GAIN=.12D;
    /** The largest gap (blocks) between its back and the surface that still counts as hanging at the top (the contract's 0). */
    public static final double BAND=1.0D;
    /** Ticks between surface reads, the cells walked, and the steps the synced value is cut into. */
    public static final int SURFACE_LOOK=10,SURFACE_SCAN=12,SURFACE_STEPS=10;
    /** Its snap at a shrimp swarm: reach in blocks, rest in ticks. */
    public static final double SNAP_REACH=1.0D;
    public static final int SNAP_MIN=1200,SNAP_MAX=2400;
    /** A flight from a heron, a pelican or an otter: ticks, and blocks a tick. */
    public static final int FLEE_FOR=20;
    public static final double FLEE_SPEED=.12D;
    /** Ticks an otter would take to eat one in its jaws (the card adds the line; the food web decides whether it ever does). */
    public static final int EAT_TICKS=60;

    private boolean stocked;
    private int fleeing;
    private double fleeX=1,fleeZ;
    private Mind mind;
    private double surfaceNow=Double.NaN;
    /** Client only: the eased show, now and last tick. */
    public float aim,aimO,spit,spitO,surface,surfaceO,flee,fleeO;
    /** Client only: the eased swim speed (now, last tick) and the tail's accumulated phase in radians (now, last tick), which the
     *  renderer reads so the beat rate can change without a jump. */
    public float swimE,swimEO,beat,beatO;

    public Archerfish(EntityType<? extends Archerfish> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {return AbstractFish.createAttributes().add(Attributes.MAX_HEALTH,4D);}

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.ARCHERFISH,random);return mind;}

    /** Built in the Mob constructor, before this class's fields exist: the goals ask the fish for what they need later. */
    @Override protected void registerGoals() {
        super.registerGoals();
        // It does not run from a player: it spits at one. (Vanilla's fish avoid a player within 8 blocks.)
        goalSelector.removeAllGoals(g->g instanceof AvoidEntityGoal);
        goalSelector.addGoal(1,new SnapPreyGoal(this,e->true,SNAP_REACH,SNAP_MIN,SNAP_MAX,false));
        var shot=new SpitGoal(this);
        goalSelector.addGoal(2,shot);
        goalSelector.addGoal(3,shot.nudge);
        goalSelector.addGoal(5,new Shade(this));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(PHASE,(byte)0);
        data.define(SURFACE,(byte)0);
    }

    @Override public ItemStack getBucketItemStack() {return new ItemStack(SmallFaunaContent.BUCKET_OF_ARCHERFISH);}
    // Silent but for vanilla's flop and hurt (design 2.0.7: SF-22 points the spit and the hit at their voices).
    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.ARCHERFISH_FLOP;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.ARCHERFISH_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.ARCHERFISH_DEATH;}

    /** Where it may be put by an egg, a bucket or a command anywhere in water; the stock decides where in the world. */
    public static boolean checkSpawnRules(EntityType<Archerfish> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- SmallFauna

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked archerfish is never written to a chunk unless a bucket or a name tag asked it to stay. */
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    // ---------------------------------------------------------------- the surface and the leaves (pure over a level reader)

    /** Y of the water's top over {@code pos}: walks up at most {@link #SURFACE_SCAN} cells from a water cell and returns the top of
     *  the last water cell (its fluid height, so a flowing top is honest); NaN when {@code pos} is not water or no top is found. */
    public static double surfaceAbove(LevelReader level,BlockPos pos) {
        var cursor=pos.mutable();
        if(!level.getFluidState(cursor).is(FluidTags.WATER)) return Double.NaN;
        for(int i=0;i<SURFACE_SCAN;i++) {
            var above=level.getFluidState(cursor.above());
            if(!above.is(FluidTags.WATER)) return cursor.getY()+level.getFluidState(cursor).getHeight(level,cursor);
            cursor.move(0,1,0);
        }
        return Double.NaN;
    }
    /** Whether a leaf block hangs within 3 above the surface in this column. */
    public static boolean leavesAbove(LevelReader level,int x,int z,double surfaceY) {
        var cursor=new BlockPos.MutableBlockPos();
        int y0=(int)Math.floor(surfaceY)+1;
        for(int y=y0;y<=y0+2;y++) {
            cursor.set(x,y,z);
            if(ArcherfishTargets.isLeaf(level.getBlockState(cursor))) return true;
        }
        return false;
    }
    /** The stock's block rule, the preference of the card: a column with leaves within 3 above the water is always taken; a bare
     *  column one time in four. */
    public static boolean prefersSpot(LevelReader level,BlockPos pos,RandomSource random) {
        double surface=surfaceAbove(level,pos);
        if(Double.isNaN(surface)) return false;
        return leavesAbove(level,pos.getX(),pos.getZ(),surface)||random.nextInt(4)==0;
    }
    /** Y of the water's top over the fish (NaN out of water). Reads the column when called; the fish keeps one per {@link #SURFACE_LOOK}. */
    public double surfaceY() {return surfaceAbove(level(),blockPosition());}

    // ---------------------------------------------------------------- the pure hang

    /** The vertical nudge of a tick that keeps a fish at {@code y} hanging {@link #HANG_DEPTH} under {@code surface}: none inside the
     *  dead band, none without a surface (NaN). */
    public static double pull(double y,double surface) {
        if(Double.isNaN(surface)) return 0D;
        double d=surface-HANG_DEPTH-y;
        if(Math.abs(d)<=DEADBAND) return 0D;
        return Math.clamp(d*PULL_GAIN,-PULL_MAX,PULL_MAX);
    }
    /** 0..1: how near the top its back is (1 at the surface, 0 a block or more down). */
    public static float nearness(double y,double surface,double height) {
        if(Double.isNaN(surface)) return 0F;
        return Math.clamp((float)(1D-(surface-(y+height))/BAND),0F,1F);
    }
    public static byte pack(float surface) {return (byte)Math.round(Math.clamp(surface,0F,1F)*SURFACE_STEPS);}
    public static float unpack(byte step) {return Math.clamp(step,(byte)0,(byte)SURFACE_STEPS)/(float)SURFACE_STEPS;}

    // ---------------------------------------------------------------- the render contract (server truth where it has one)

    public float individual() {return (float)((getUUID().getLeastSignificantBits()>>>8)&0xFF)/255F;}
    public int variant() {return 0;}
    public float swim() {
        double dx=getX()-xo,dz=getZ()-zo;
        return Math.clamp((float)Math.sqrt(dx*dx+dz*dz)*8F,0F,1F);
    }
    public Phase phase() {return Phase.values()[Math.clamp(entityData.get(PHASE),(byte)0,(byte)(Phase.values().length-1))];}
    public void setPhase(Phase phase) {if(phase()!=phase) entityData.set(PHASE,(byte)phase.ordinal());}
    /** 0..1 while it flees (the contract's {@code flee}). */
    public float flee() {return level().isClientSide()?flee:Math.clamp(fleeing/(float)FLEE_FOR,0F,1F);}
    /** The eased show on a client; the server's truth (phase) elsewhere. */
    public float aim() {return level().isClientSide()?aim:(phase()==Phase.AIM?1F:0F);}
    public float spit() {return level().isClientSide()?spit:(phase()==Phase.SPIT?1F:0F);}
    public float surface() {return level().isClientSide()?surface:unpack(entityData.get(SURFACE));}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()||!isInWater()) return;
        hoverStep();
        mind().tick(this);
        if(fleeing==0&&mind().fear()>=.8F&&mind().threatAt() instanceof Vec3 at) {
            double dx=getX()-at.x,dz=getZ()-at.z,d=Math.sqrt(dx*dx+dz*dz);
            if(d<mind().flightFrom(this,mind().threat())*1.2) {
                if(d<1e-3) {dx=fleeX;dz=fleeZ;d=1;}
                fleeX=dx/d;fleeZ=dz/d;
                fleeing=FLEE_FOR;
                if(phase()==Phase.IDLE) setPhase(Phase.FLEE);
            }
        }
        if(fleeing>0) {
            fleeing--;
            if(fleeing==0&&phase()==Phase.FLEE) setPhase(Phase.IDLE);
            double ease=fleeing/(double)FLEE_FOR;
            var v=getDeltaMovement();
            setDeltaMovement(v.x+fleeX*FLEE_SPEED*ease,v.y,v.z+fleeZ*FLEE_SPEED*ease);
            float yaw=(float)(Mth.atan2(fleeZ,fleeX)*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);yBodyRot=yaw;
        }
    }

    /** The server half of keeping it at the top: reads the surface every {@link #SURFACE_LOOK} ticks, syncs how near the top it is
     *  when that changes, and pulls it up or down by {@link #pull}. Public so a test drives it on a plain level. */
    public void hoverStep() {
        long phase=tickCount+getId();
        if(Double.isNaN(surfaceNow)||phase%SURFACE_LOOK==0) {
            surfaceNow=surfaceAbove(level(),blockPosition());
            byte step=pack(nearness(getY(),surfaceNow,getBbHeight()));
            if(step!=entityData.get(SURFACE)) entityData.set(SURFACE,step);
        }
        double dy=pull(getY(),surfaceNow);
        if(dy!=0D) {
            var v=getDeltaMovement();
            setDeltaMovement(v.x,v.y+dy,v.z);
        }
    }

    private void ease() {
        aimO=aim;spitO=spit;surfaceO=surface;fleeO=flee;
        var now=phase();
        aim=Math.clamp(aim+Math.clamp((now==Phase.AIM?1F:0F)-aim,-.15F,.08F),0F,1F);
        spit=Math.clamp(spit+Math.clamp((now==Phase.SPIT?1F:0F)-spit,-.25F,.6F),0F,1F);
        surface=Math.clamp(surface+Math.clamp(unpack(entityData.get(SURFACE))-surface,-.1F,.1F),0F,1F);
        flee=Math.clamp(flee+Math.clamp((now==Phase.FLEE?1F:0F)-flee,-.1F,.4F),0F,1F);
        swimEO=swimE;beatO=beat;
        swimE+=(swim()-swimE)*.2F;
        beat+=.15F+.45F*swimE+.3F*flee;
    }

    // ---------------------------------------------------------------- shade: swim to water under leaves

    /** When no leaf is over it, every {@link #LOOK} ticks it samples sixteen columns round it (eight directions, two and four
     *  blocks out) and swims to the nearest with leaves within three above the water. All pacing is the level clock. */
    static final class Shade extends Goal {
        static final int LOOK=100,GIVE_UP=100;
        private static final int[][] RING={{1,0},{1,1},{0,1},{-1,1},{-1,0},{-1,-1},{0,-1},{1,-1}};
        private final Archerfish fish;
        private long next;
        private boolean staggered;
        private double tx,ty,tz;
        private int ticks;
        Shade(Archerfish fish) {this.fish=fish;setFlags(EnumSet.of(Goal.Flag.MOVE));}

        @Override public boolean canUse() {
            var level=fish.level();
            if(level.isClientSide()||!fish.isInWater()) return false;
            long now=level.getGameTime();
            if(!staggered) {staggered=true;next=now+1+fish.getRandom().nextInt(LOOK);}
            if(now<next) return false;
            next=now+LOOK;
            double surface=surfaceAbove(level,fish.blockPosition());
            if(Double.isNaN(surface)||leavesAbove(level,fish.getBlockX(),fish.getBlockZ(),surface)) return false;
            return select(level,fish.blockPosition(),surface);
        }
        boolean select(LevelReader level,BlockPos from,double surface) {
            var chunks=new Spots.LoadedColumns(level,from.getX(),from.getZ());
            for(int reach=2;reach<=4;reach+=2) for(int[] d:RING) {
                int x=from.getX()+d[0]*reach,z=from.getZ()+d[1]*reach;
                if(!chunks.loaded(x,z)) continue;
                var pos=new BlockPos(x,(int)Math.floor(surface-.05D),z);
                // surfaceAbove already tests the first fluid cell.
                double s=surfaceAbove(level,pos);
                if(Double.isNaN(s)||!leavesAbove(level,x,z,s)) continue;
                tx=x+.5D;tz=z+.5D;ty=s-HANG_DEPTH;
                return true;
            }
            return false;
        }
        @Override public boolean canContinueToUse() {return ticks<GIVE_UP&&!fish.getNavigation().isDone();}
        @Override public void start() {ticks=0;fish.getNavigation().moveTo(tx,ty,tz,.9D);}
        @Override public void stop() {fish.getNavigation().stop();}
        @Override public void tick() {ticks++;}
    }
}
