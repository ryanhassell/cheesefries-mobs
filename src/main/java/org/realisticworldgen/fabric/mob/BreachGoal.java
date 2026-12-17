package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.Mudskipper;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** MORE FAUNA MF-G0d (design/more-fauna/G0.md card MF-G0d, RUN3.md 4, RUN4 G8). THE BREACH: a big fish or ray shoots up out of
 *  the water, hangs, and comes down flat on its belly (the manta) or on its side (the sturgeon), with a heavy splash. Built once
 *  because two lanes make it at the same time; each animal adds only its {@link Breach} parameters.
 *
 *  <p>WAIT a countdown (re-rolled from the animal's UUID, so a school does not leap together). At zero the REFUSALS run, cheapest
 *  first and the two entity queries last: the water is not deep enough, the surface is too far above, there is no clear air
 *  over the surface (a roof, ice, a boat, a tree), land lies along the leap line, no player is near to see it, a boat is near.
 *  A refusal waits {@link Breach#retry} ticks (the player query is made at most that often). Then DIVE a few blocks under the
 *  surface, RISE nose up with fast beats, and leave the water at {@link Mudskipper#launchFor} the apex with a forward push;
 *  AIRBORNE is ballistic (the animal's swim control has out-of-water factor 0) and the SPLASH on coming down is vanilla's,
 *  quiet near nobody. No damage, no knockback. The animal reads {@link #phase()} and {@link #landing()} for its pose (nose up,
 *  then FLAT or SIDE on landing). */
public final class BreachGoal extends Goal {
    public enum Landing {FLAT,SIDE}
    public enum Phase {WAIT,DIVE,RISE,AIRBORNE,SPLASH}
    /** Why a breach did not go. */
    public enum Refusal {NONE,SHALLOW,SURFACE_FAR,COVERED,LAND_NEAR,NO_PLAYER,BOAT}

    /** The numbers of a breach. {@link #flat()} is the manta's and {@link #side()} the sturgeon's; the animals use the withers. */
    public record Breach(int countMin,int countMax,int retry,int minDepth,double surfaceWithin,double playerWithin,int airOver,int airHalf,
                         int landLine,double boatWithin,double apex,double forward,Landing landing,float splashPitch,float splashVolume,
                         double diveBelow,int diveMin,int diveMax) {
        /** The manta: every 1200 to 3600 ticks, water 4 deep, surface within 6, a player within 32, 3 cells of air over a 3 x 3,
         *  no land within 4 on the line, no boat within 4, apex 1.6, flat on its belly, the heavy splash at pitch .7. */
        public static Breach flat() {
            return new Breach(1200,3600,600,4,6,32,3,1,4,4,1.6,.12,Landing.FLAT,.7F,.35F,3,10,20);
        }
        /** The sturgeon: the same machine on its side, lighter (pitch .9). */
        public static Breach side() {
            return new Breach(1200,3600,600,4,6,32,3,1,4,4,1.6,.12,Landing.SIDE,.9F,.35F,3,10,20);
        }
        public Breach withApex(double apex) {
            return new Breach(countMin,countMax,retry,minDepth,surfaceWithin,playerWithin,airOver,airHalf,landLine,boatWithin,apex,forward,landing,splashPitch,splashVolume,diveBelow,diveMin,diveMax);
        }
        public Breach withCountdown(int min,int max) {
            return new Breach(min,max,retry,minDepth,surfaceWithin,playerWithin,airOver,airHalf,landLine,boatWithin,apex,forward,landing,splashPitch,splashVolume,diveBelow,diveMin,diveMax);
        }
        public Breach withForward(double forward) {
            return new Breach(countMin,countMax,retry,minDepth,surfaceWithin,playerWithin,airOver,airHalf,landLine,boatWithin,apex,forward,landing,splashPitch,splashVolume,diveBelow,diveMin,diveMax);
        }
        public Breach withSplash(float pitch,float volume) {
            return new Breach(countMin,countMax,retry,minDepth,surfaceWithin,playerWithin,airOver,airHalf,landLine,boatWithin,apex,forward,landing,pitch,volume,diveBelow,diveMin,diveMax);
        }
        /** The upward speed that peaks {@link #apex} blocks above the launch point. */
        public double launch() {return Mudskipper.launchFor(apex);}
        /** The {@code n}th countdown of this animal, in {@code [countMin, countMax]}, fixed by the UUID and {@code n}. */
        public int countdown(UUID who,int n) {
            long h=who.getMostSignificantBits()*0x9E3779B97F4A7C15L^who.getLeastSignificantBits()^(n+1L)*0xBF58476D1CE4E5B9L;
            h^=h>>>31;h*=0x94D049BB133111EBL;h^=h>>>29;
            return countMin+(int)Math.floorMod(h,(long)(countMax-countMin)+1);
        }
    }

    /** The cells around a breach, as the refusals read them. */
    public interface Probe {
        boolean water(int x,int y,int z);
        /** Nothing in the way and no fluid: air a leap can pass through (not ice, not a leaf, not a boat's block). */
        boolean clearAir(int x,int y,int z);
        /** A cell with a body (the bank). */
        boolean solid(int x,int y,int z);
    }

    /** The refusals, in order. {@code surfaceY} is the y of the top water cell of the column; {@code surfaceGap} how far the
     *  animal is under the surface; {@code (dirX,dirZ)} the unit leap line. The two entity queries are asked last, only when the
     *  cells all pass. */
    public static Refusal check(Breach b,Probe pr,int x,int surfaceY,int z,double surfaceGap,double dirX,double dirZ,
                                BooleanSupplier playerNear,BooleanSupplier boatNear) {
        for(int i=0;i<b.minDepth();i++) if(!pr.water(x,surfaceY-i,z)) return Refusal.SHALLOW;
        if(surfaceGap>b.surfaceWithin()) return Refusal.SURFACE_FAR;
        for(int dy=1;dy<=b.airOver();dy++) for(int dx=-b.airHalf();dx<=b.airHalf();dx++) for(int dz=-b.airHalf();dz<=b.airHalf();dz++)
            if(!pr.clearAir(x+dx,surfaceY+dy,z+dz)) return Refusal.COVERED;
        for(int i=1;i<=b.landLine();i++) {
            int lx=x+(int)Math.round(dirX*i),lz=z+(int)Math.round(dirZ*i);
            if(pr.solid(lx,surfaceY,lz)||pr.solid(lx,surfaceY+1,lz)) return Refusal.LAND_NEAR;
        }
        if(!playerNear.getAsBoolean()) return Refusal.NO_PLAYER;
        if(boatNear.getAsBoolean()) return Refusal.BOAT;
        return Refusal.NONE;
    }

    /** The live cells of a level. */
    public record LevelProbe(LevelReader level) implements Probe {
        @Override public boolean water(int x,int y,int z) {
            var pos=new BlockPos(x,y,z);
            return level.hasChunkAt(pos)&&level.getFluidState(pos).is(FluidTags.WATER);
        }
        @Override public boolean clearAir(int x,int y,int z) {
            var pos=new BlockPos(x,y,z);
            if(!level.hasChunkAt(pos)) return false;
            var state=level.getBlockState(pos);
            return state.getCollisionShape(level,pos).isEmpty()&&state.getFluidState().isEmpty();
        }
        @Override public boolean solid(int x,int y,int z) {
            var pos=new BlockPos(x,y,z);
            if(!level.hasChunkAt(pos)) return true;
            var state=level.getBlockState(pos);
            return !state.getCollisionShape(level,pos).isEmpty();
        }
    }

    // ---------------------------------------------------------------- the goal

    private static final int HEADINGS=4,RISE_MAX=40,AIR_MAX=160;
    private final Mob mob;private final Breach b;private final Consumer<Phase> onPhase;
    private Phase phase=Phase.WAIT;
    private int n,countdown,timer,airTicks;
    private double dirX=1,dirZ=0;
    private int surfaceY;

    /** {@code onPhase} (may be null) is told each phase as it starts, for the animal's pose. */
    public BreachGoal(Mob mob,Breach breach,Consumer<Phase> onPhase) {
        this.mob=mob;this.b=breach;this.onPhase=onPhase==null?p->{}:onPhase;
        this.countdown=breach.countdown(mob.getUUID(),n);
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public Phase phase() {return phase;}
    public Landing landing() {return b.landing();}
    public int countdown() {return countdown;}
    private void go(Phase to) {phase=to;onPhase.accept(to);}

    @Override public boolean canUse() {
        if(phase!=Phase.WAIT||!mob.isInWater()||mob.isPassenger()) return false;
        if(--countdown>0) return false;
        if(!(mob.level() instanceof ServerLevel level)) return false;
        var probe=new LevelProbe(level);
        int x=mob.getBlockX(),z=mob.getBlockZ();
        int top=mob.getBlockY();
        while(top-mob.getBlockY()<24&&probe.water(x,top+1,z)) top++;
        double gap=top+1-mob.getY();
        var refusal=Refusal.NONE;
        for(int h=0;h<HEADINGS;h++) {
            double a=mob.getRandom().nextDouble()*Math.PI*2;
            dirX=Math.cos(a);dirZ=Math.sin(a);
            refusal=check(b,probe,x,top,z,gap,dirX,dirZ,()->level.getNearestPlayer(mob,b.playerWithin())!=null,
                    ()->!level.getEntitiesOfClass(AbstractBoat.class,mob.getBoundingBox().inflate(b.boatWithin())).isEmpty());
            if(refusal!=Refusal.LAND_NEAR) break;
        }
        if(refusal!=Refusal.NONE) {countdown=b.retry();return false;}
        surfaceY=top;
        return true;
    }
    @Override public boolean canContinueToUse() {return phase!=Phase.WAIT;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        timer=b.diveMin()+mob.getRandom().nextInt(Math.max(1,b.diveMax()-b.diveMin()+1));
        go(Phase.DIVE);
    }
    @Override public void stop() {
        if(phase!=Phase.WAIT) go(Phase.WAIT);
        countdown=b.countdown(mob.getUUID(),++n);
        airTicks=0;
    }
    @Override public void tick() {
        var control=mob.getMoveControl();
        double surface=surfaceY+1;
        switch(phase) {
            case DIVE->{
                control.setWantedPosition(mob.getX()+dirX*2,surface-b.diveBelow()-mob.getBbHeight(),mob.getZ()+dirZ*2,1.0);
                mob.setXRot(25);
                if(--timer<=0) {timer=0;go(Phase.RISE);}
            }
            case RISE->{
                control.setWantedPosition(mob.getX()+dirX*2,surface+1,mob.getZ()+dirZ*2,2.2);
                mob.setXRot(-45);
                ++timer;
                if(mob.getY()+mob.getBbHeight()*.5>=surface-.1||timer>RISE_MAX) launch((ServerLevel)mob.level(),surface);
            }
            case AIRBORNE->{
                ++airTicks;
                var v=mob.getDeltaMovement();
                mob.setXRot(v.y>0?-40:(b.landing()==Landing.FLAT?10:30));
                if(mob.isInWater()&&airTicks>4) land((ServerLevel)mob.level());
                else if(mob.onGround()||airTicks>AIR_MAX) {go(Phase.SPLASH);go(Phase.WAIT);}
            }
            default->{}
        }
        mob.yBodyRot=mob.getYRot();
    }

    private void launch(ServerLevel level,double surface) {
        mob.setYRot((float)(Math.toDegrees(Math.atan2(dirZ,dirX))-90));
        mob.setDeltaMovement(dirX*b.forward(),b.launch(),dirZ*b.forward());
        airTicks=0;
        level.sendParticles(ParticleTypes.SPLASH,mob.getX(),surface,mob.getZ(),14,.4,.1,.4,.2);
        level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH_HIGH_SPEED,SoundSource.NEUTRAL,b.splashVolume()*.8F,b.splashPitch()+.2F);
        go(Phase.AIRBORNE);
    }
    private void land(ServerLevel level) {
        go(Phase.SPLASH);
        level.sendParticles(ParticleTypes.SPLASH,mob.getX(),mob.getY()+.2,mob.getZ(),30,.6,.1,.6,.25);
        level.playSound(null,mob.blockPosition(),SoundEvents.PLAYER_SPLASH_HIGH_SPEED,SoundSource.NEUTRAL,b.splashVolume(),b.splashPitch());
        mob.setXRot(0);
        go(Phase.WAIT);
    }
}
