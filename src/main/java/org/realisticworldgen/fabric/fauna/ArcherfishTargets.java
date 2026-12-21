package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** SMALL FAUNA 2.14 (SF-14). WHAT AN ARCHERFISH SPITS AT, and what the jet does. Pure rules and one bounded search; the goal
 *  ({@link SpitGoal}) and the fish ({@link Archerfish}) call it.
 *
 *  <h2>The targets, in this order and no others</h2>
 *  <ol>
 *  <li>{@link Kind#PROPAGULE}: a HANGING mangrove propagule on leaves above. With {@code mobGriefing} on it is broken and drops its
 *      item (it floats on the water; the fish nudges it and loses interest); at most once per {@link #PROPAGULE_EVERY} ticks
 *      per fish.</li>
 *  <li>{@link Kind#PLAYER}: a player whose eyes are {@link #FACE_LOW} to {@link #FACE_HIGH} above the surface and who is leaning
 *      over (crouching, or looking down): the jet hits the face, a splash at the eyes, no damage, a burning player is put out;
 *      at most once per {@link #PLAYER_EVERY} ticks per player.</li>
 *  <li>{@link Kind#LEAF}: practice at the underside of an overhanging leaf block: four BLOCK particles of that leaf fall, nothing
 *      is removed.</li>
 *  </ol>
 *  NO insect is ever a target: there is no insect entity, particle or block in the list, and the only entity this search asks
 *  the level for is a {@link Player}.
 *
 *  <h2>Cost</h2>
 *  One search is one pass over the blocks of a box 3.5 out and 3 up from the fish (at most 7 x 7 x 3 reads) and ONE player query
 *  inside that same box. The goal runs it at most once every 20 ticks. */
public final class ArcherfishTargets {
    private ArcherfishTargets() {}

    /** The three targets, in the order they are tried. */
    public enum Kind {PROPAGULE,PLAYER,LEAF}
    /** The order the targets are tried in (the test reads it). */
    public static final List<Kind> ORDER=List.of(Kind.PROPAGULE,Kind.PLAYER,Kind.LEAF);

    /** How far out (blocks) and how far up (blocks above the surface) it reaches. */
    public static final double OUT=3.5D,UP=3.0D;
    /** A face is a target when the eyes are this far above the surface (low, high). */
    public static final double FACE_LOW=.5D,FACE_HIGH=3.0D;
    /** A player who is looking down at least this steep (degrees of pitch) counts as leaning over. */
    public static final float LEAN_PITCH=30F;
    /** Ticks between searches; the aim; the rest after a spit; the pacing per fish (propagule) and per player (face). */
    public static final int THINK_EVERY=20,AIM_MIN=20,AIM_MAX=40,REST_MIN=400,REST_MAX=800,PROPAGULE_EVERY=2400,PLAYER_EVERY=600;
    /** Points of the jet's arc, and the body's tilt while it aims (degrees). */
    public static final int ARC_POINTS=6;
    public static final float TILT_DEGREES=30F;
    /** Leaf particles of a practice shot. */
    public static final int LEAF_CRUMBS=4;

    /** What a search found. {@code at} is the point the jet goes to. */
    public record Choice(Kind kind,BlockPos block,Player player,Vec3 at) {
        // The chunk can leave during the 20 to 40 ticks of aim.
        boolean available(LevelReader level) {return kind==Kind.PLAYER||level.hasChunkAt(block);}
    }

    // ---------------------------------------------------------------- pure rules

    /** The box one search looks in: 3.5 out each way, from half a block under the surface to 3 above it. */
    public static AABB box(double x,double z,double surfaceY) {
        return new AABB(x-OUT,surfaceY-.5D,z-OUT,x+OUT,surfaceY+UP,z+OUT);
    }
    /** Whether a point is within the horizontal reach. */
    public static boolean withinOut(double dx,double dz) {return dx*dx+dz*dz<=OUT*OUT;}
    /** Whether eyes at this height are a face to spit at, and the player is leaning over. */
    public static boolean faceRule(double eyeY,double surfaceY,double dx,double dz,boolean crouching,float pitch) {
        double above=eyeY-surfaceY;
        return withinOut(dx,dz)&&above>=FACE_LOW&&above<=FACE_HIGH&&(crouching||pitch>=LEAN_PITCH);
    }
    /** Whether this player is a face to spit at from a fish at {@code (x, z)} under {@code surfaceY}. */
    public static boolean isFace(Player player,double x,double z,double surfaceY) {
        if(player.isSpectator()||!player.isAlive()) return false;
        return faceRule(player.getEyeY(),surfaceY,player.getX()-x,player.getZ()-z,player.isShiftKeyDown(),player.getXRot());
    }
    /** Whether a hanging propagule may be knocked down: only with {@code mobGriefing} on, only a hanging one, and only after the fish's own rest. */
    public static boolean propaguleBreaks(boolean griefing,boolean hanging,long now,long nextAllowed) {
        return griefing&&hanging&&now>=nextAllowed;
    }
    public static int aimTicks(RandomSource random) {return AIM_MIN+random.nextInt(AIM_MAX-AIM_MIN+1);}
    public static int restTicks(RandomSource random) {return REST_MIN+random.nextInt(REST_MAX-REST_MIN+1);}

    /** The jet: {@link #ARC_POINTS} points from the mouth to the target along a short arc that rises a little in the middle. */
    public static Vec3[] arc(Vec3 from,Vec3 to) {
        Vec3[] points=new Vec3[ARC_POINTS];
        double rise=Math.min(.6D,from.distanceTo(to)*.15D);
        for(int i=0;i<ARC_POINTS;i++) {
            double t=(i+1D)/ARC_POINTS;
            double lift=rise*4D*t*(1D-t);
            points[i]=new Vec3(Mth.lerp(t,from.x,to.x),Mth.lerp(t,from.y,to.y)+lift,Mth.lerp(t,from.z,to.z));
        }
        return points;
    }

    /** A per-player rest on being spat at, bounded: the oldest entry goes once there are {@link #CAP}. A stamp in the future
     *  (a different world, a rewound clock) counts as expired. */
    public static final class Ledger {
        public static final int CAP=128;
        private final Map<UUID,Long> stamps=new LinkedHashMap<>(64,.75F,true) {
            @Override protected boolean removeEldestEntry(Map.Entry<UUID,Long> eldest) {return size()>CAP;}
        };
        public synchronized boolean ready(UUID player,long now) {
            Long at=stamps.get(player);
            return at==null||now<at||now-at>=PLAYER_EVERY;
        }
        public synchronized void mark(UUID player,long now) {stamps.put(player,now);}
        public synchronized int size() {return stamps.size();}
    }
    /** The game's ledger of faces already hit. */
    public static final Ledger FACES=new Ledger();

    // ---------------------------------------------------------------- the search

    /** Where the players in a box come from: the real level, or a test's. Asked once per search, for {@link Player} only. */
    @FunctionalInterface public interface Players {List<Player> in(AABB box);}
    /** The default source: the level's players inside the box. */
    public static Players playersOf(Level level) {return box->level.getEntitiesOfClass(Player.class,box);}

    /** One search from a fish at {@code (x, z)} whose water ends at {@code surfaceY}. Tries a hanging propagule, then a face, then
     *  a leaf, and returns the first it finds; null when there is nothing. {@code propaguleReady} is the fish's own rest. */
    public static Choice search(Level level,double x,double z,double surfaceY,boolean propaguleReady,Players players,Ledger faces,long now) {
        return searchLoaded(level,x,z,surfaceY,propaguleReady,players,faces,now);
    }
    static Choice searchLoaded(LevelReader level,double x,double z,double surfaceY,boolean propaguleReady,Players players,Ledger faces,long now) {
        var chunks=new Spots.LoadedColumns(level,Mth.floor(x),Mth.floor(z));
        AABB box=box(x,z,surfaceY);
        BlockPos nearestPropagule=null,nearestLeaf=null;
        double propaguleD=Double.MAX_VALUE,leafD=Double.MAX_VALUE;
        // The blocks: from the first cell wholly above the surface up to UP over it, inside the horizontal reach.
        int y0=(int)Math.floor(surfaceY+FACE_LOW-.5D)+1,y1=(int)Math.floor(surfaceY+UP);
        var cursor=new BlockPos.MutableBlockPos();
        int x0=Mth.floor(x-OUT),x1=Mth.floor(x+OUT),z0=Mth.floor(z-OUT),z1=Mth.floor(z+OUT);
        for(int bx=x0;bx<=x1;bx++) for(int bz=z0;bz<=z1;bz++) {
            double dx=bx+.5D-x,dz=bz+.5D-z;
            if(!withinOut(dx,dz)||!chunks.loaded(bx,bz)) continue;
            BlockState state=null;
            for(int by=y0;by<=y1;by++) {
                cursor.set(bx,by,bz);
                BlockState below=state;
                state=level.getBlockState(cursor);
                if(state.isAir()) continue;
                double d=dx*dx+dz*dz+Math.pow(by+.5D-surfaceY,2);
                if(propaguleReady&&isHangingPropagule(state)) {
                    if(d<propaguleD) {propaguleD=d;nearestPropagule=cursor.immutable();}
                } else if(isLeaf(state)&&(below!=null?below:level.getBlockState(cursor.below())).isAir()) {
                    // the UNDERSIDE of a leaf: open air below it.
                    if(d<leafD) {leafD=d;nearestLeaf=cursor.immutable();}
                }
            }
        }
        if(nearestPropagule!=null) return new Choice(Kind.PROPAGULE,nearestPropagule,null,Vec3.atCenterOf(nearestPropagule));
        for(Player player:players.in(box)) {
            if(!isFace(player,x,z,surfaceY)) continue;
            if(!faces.ready(player.getUUID(),now)) continue;
            return new Choice(Kind.PLAYER,null,player,new Vec3(player.getX(),player.getEyeY(),player.getZ()));
        }
        if(nearestLeaf!=null) return new Choice(Kind.LEAF,nearestLeaf,null,Vec3.atBottomCenterOf(nearestLeaf));
        return null;
    }
    /** A leaf block: any vanilla leaf (they all extend LeavesBlock) or anything in the leaves tag (a mod's own). */
    public static boolean isLeaf(BlockState state) {return state.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock||state.is(BlockTags.LEAVES);}
    public static boolean isHangingPropagule(BlockState state) {
        return state.is(Blocks.MANGROVE_PROPAGULE)&&state.getValue(MangrovePropaguleBlock.HANGING);
    }

    // ---------------------------------------------------------------- the jet

    /** Where the jet's particles and sounds go. Real levels send them; a test records them. */
    public interface Fx {
        void particles(ParticleOptions particle,double x,double y,double z,int count,double dx,double dy,double dz,double speed);
        void sound(SoundEvent sound,double x,double y,double z,float volume,float pitch);
        static Fx of(Level level) {
            return new Fx() {
                @Override public void particles(ParticleOptions p,double x,double y,double z,int n,double dx,double dy,double dz,double speed) {
                    if(level instanceof ServerLevel server) server.sendParticles(p,x,y,z,n,dx,dy,dz,speed);
                }
                @Override public void sound(SoundEvent s,double x,double y,double z,float volume,float pitch) {
                    level.playSound(null,x,y,z,s,SoundSource.NEUTRAL,volume,pitch);
                }
            };
        }
    }
    /** Sound hooks: vanilla events until SF-22 points them at the voices {@code archerfish.spit} and {@code archerfish.hit}. */
    public static SoundEvent spitSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("archerfish","spit");}
    public static SoundEvent hitSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("archerfish","hit");}

    /** Whether {@code mobGriefing} is on. A plain (non-server) level is treated as off. */
    public static boolean griefing(Level level) {return level instanceof ServerLevel server&&server.getGameRules().get(GameRules.MOB_GRIEFING);}

    /** Fires the jet from {@code mouth} at {@code choice}: the arc of SPLASH points, then the effect on the target. Nothing here
     *  damages anything. Returns whether a propaguleBreak actually broke the block (the fish then rests longer on propagules). */
    public static boolean spit(Level level,Entity fish,Vec3 mouth,Choice choice,boolean griefing,Fx fx,Ledger faces,long now) {
        for(Vec3 p:arc(mouth,choice.at())) fx.particles(ParticleTypes.SPLASH,p.x,p.y,p.z,1,0,0,0,0);
        fx.sound(spitSound(),mouth.x,mouth.y,mouth.z,.5F,1.2F);
        switch(choice.kind()) {
            case PROPAGULE->{
                BlockState state=level.getBlockState(choice.block());
                if(propaguleBreaks(griefing,isHangingPropagule(state),now,Long.MIN_VALUE)) {
                    return level.destroyBlock(choice.block(),true,fish);
                }
            }
            case PLAYER->{
                Player player=choice.player();
                faces.mark(player.getUUID(),now);
                fx.particles(ParticleTypes.SPLASH,player.getX(),player.getEyeY(),player.getZ(),8,.2,.1,.2,.05);
                fx.sound(hitSound(),player.getX(),player.getEyeY(),player.getZ(),.5F,1.4F);
                if(player.isOnFire()) player.clearFire();
            }
            case LEAF->{
                BlockState leaf=level.getBlockState(choice.block());
                // Aiming takes 20–40 ticks. Only an exposed leaf still gets a practice hit.
                if(!isLeaf(leaf)||!level.getBlockState(choice.block().below()).isAir()) return false;
                fx.particles(new BlockParticleOption(ParticleTypes.BLOCK,leaf),choice.block().getX()+.5D,choice.block().getY(),
                        choice.block().getZ()+.5D,LEAF_CRUMBS,.2,.0,.2,.02);
                fx.sound(hitSound(),choice.block().getX()+.5D,choice.block().getY(),choice.block().getZ()+.5D,.3F,1.6F);
            }
        }
        return false;
    }

    /** Convenience for a search without a ledger of its own: the game's. */
    public static Choice search(Level level,double x,double z,double surfaceY,boolean propaguleReady,long now) {
        return search(level,x,z,surfaceY,propaguleReady,playersOf(level),FACES,now);
    }
}
