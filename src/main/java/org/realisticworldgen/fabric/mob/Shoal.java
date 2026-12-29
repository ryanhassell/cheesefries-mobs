package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class Shoal {
    public enum State {SCHOOL,BALL,OVER}

    public static final double CRUISE=.10,HURRY=.19;

    public static final double TURN=.045,AHEAD=7;
    /** How far the shoal may wander from its place. */
    public static final double LEASH=36;

    public static final int LAG=36,HISTORY=64;
    /** Half the width and half the height of the body when it is cruising, per the square root of the fish in it. */
    public static final double WIDE=.42,TALL=.20;
    /** How hard a fish is pulled to its target, how quickly it takes up the velocity it wants, and its top speed. */
    public static final double PULL=.09,TAKE_UP=.24,TOP=.36;

    public static final int PROBE=5,LEAD_PROBE=10;
    /** How far a diver, a boat and a hunter clear round themselves, and how hard a fish is shoved out of the way. */
    public static final double PLAYER_GAP=2.6,HUNTER_GAP=1.9,FLEE=.20;
    /** The ball: how much space a fish takes in it, how far under the surface its middle floats (beyond its radius), and
     *  how fast its fish mill round it, in blocks a tick at the rim. */
    public static final double PACKING=.50,BALL_UNDER=.9,MILL=.20;
    /** How long a ball holds after the last thing that worked it, and how many fish make it worth holding at all. */
    public static final int CALM=260,END=6;
    /** A fish that cannot get back to its place for this long has lost the shoal, and is let go. */
    public static final int LOST=120;
    /** A fish out of the water this long is not leaping, it is stranded. */
    public static final int STRANDED=40;

    // ---------------------------------------------------------------- the registry

    private static final Map<ServerLevel,List<Shoal>> LIVE=new WeakHashMap<>();
    /** Every shoal on a level that is not over. Server thread only. */
    public static List<Shoal> live(ServerLevel level) {
        return LIVE.getOrDefault(level,List.of());
    }
    /** The nearest shoal to a point within reach that has at least {@code least} fish, or null. What every animal that
     *  eats fish asks instead of searching the water for fish of its own -- a list of a handful of shoals, not a box. */
    public static Shoal nearest(Level level,double x,double y,double z,double reach,int least) {
        if(!(level instanceof ServerLevel server)) return null;
        Shoal best=null;double closest=reach*reach;
        for(var shoal:live(server)) {
            if(shoal.state==State.OVER||shoal.fish.size()<least) continue;
            double dx=shoal.cx-x,dy=shoal.cy-y,dz=shoal.cz-z,d=dx*dx+dy*dy+dz*dz;
            if(d<closest) {closest=d;best=shoal;}
        }
        return best;
    }
    /** Ticks every shoal on a level, and drops the ones that are over. Called once a tick at the start of the level's own. */
    public static void tickAll(ServerLevel level) {
        var shoals=LIVE.get(level);
        if(shoals==null||shoals.isEmpty()) return;
        if(!level.tickRateManager().runsNormally()) return;
        for(int i=shoals.size()-1;i>=0;i--) {
            var shoal=shoals.get(i);
            shoal.tick();
            if(shoal.state==State.OVER) shoals.remove(i);
        }
    }

    /** What {@link #start(ServerLevel,double,double,double,int,long)} makes: vanilla's cod (R349). */
    public static final EntityType<? extends Mob> DEFAULT_SPECIES=EntityTypes.COD;
    /** Puts a new shoal of {@code count} vanilla cod in the water at a point, and registers it. Returns null if the point
     *  is not in water. */
    public static Shoal start(ServerLevel level,double x,double y,double z,int count,long key) {
        return start(level,x,y,z,count,key,DEFAULT_SPECIES);
    }
    /** SMALL FAUNA 2.10. The same, of any species that is a {@link ShoalMember}: herring for a cold sea's bait ball, cod
     *  elsewhere. A species that is not a member is refused (its fish would run their own AI inside the shoal): the result is
     *  null and no fish is made. */
    public static Shoal start(ServerLevel level,double x,double y,double z,int count,long key,EntityType<? extends Mob> species) {
        var at=BlockPos.containing(x,y,z);
        if(!water(level,at)) return null;
        var shoal=new Shoal(level,x,y,z,key,count);
        var random=level.getRandom();
        for(int i=0;i<count;i++) {
            var fish=species.create(level,EntitySpawnReason.EVENT);
            if(fish==null) break;
            double r=Math.sqrt(count)*.35;
            double px=x+(random.nextDouble()-.5)*2*r,py=y+(random.nextDouble()-.5)*r*.6,pz=z+(random.nextDouble()-.5)*2*r;
            if(!water(level,BlockPos.containing(px,py,pz))) {px=x;py=y;pz=z;}
            fish.snapTo(px,py,pz,random.nextFloat()*360,0);
            if(!shoal.join(fish)) continue;
            level.addFreshEntity(fish);
        }
        if(shoal.fish.isEmpty()) return null;
        LIVE.computeIfAbsent(level,k->new ArrayList<>()).add(shoal);
        return shoal;
    }
    /** Makes a shoal of fish that already exist, and registers it: for a test bench, which wants the SAME fish measured
     *  plain and then in a shoal. */
    public static Shoal adopt(ServerLevel level,List<? extends Mob> members,long key) {
        if(members.isEmpty()) return null;
        double x=0,y=0,z=0;
        for(var m:members) {x+=m.getX();y+=m.getY();z+=m.getZ();}
        int n=members.size();
        var shoal=new Shoal(level,x/n,y/n,z/n,key,n);
        for(var m:members) shoal.join(m);
        if(shoal.fish.isEmpty()) return null;
        LIVE.computeIfAbsent(level,k->new ArrayList<>()).add(shoal);
        return shoal;
    }

    // ---------------------------------------------------------------- the shoal

    private final ServerLevel level;
    private final long key;
    private final double homeX,homeZ;
    private final ArrayList<Mob> fish;
    /** Per fish, in step with {@link #fish}: its slot along, across and up the body, its own phase, its place on the
     *  ball (angle, radial share, height share), how far it is pushed aside by rock, how long it has been lost or dry. */
    private float[] along,across,up,phase,angle,rim,height,aside;
    private short[] lost,dry;

    private double lx,ly,lz,heading,headingGoal,wantY;
    private final double[] pathX=new double[HISTORY],pathY=new double[HISTORY],pathZ=new double[HISTORY],pathH=new double[HISTORY];
    private int head;
    /** The body's middle, and the ball's. */
    private double cx,cy,cz,bx,by,bz;
    private State state=State.SCHOOL;
    /** 0 while cruising and 1 when fully balled: the two shapes are blended, so a shoal PACKS rather than teleports. */
    private double balled;
    private int ticks,lastHunted=Integer.MIN_VALUE/2,eaten,started;
    /** Fish let go without being eaten: stranded out of the water, lost behind rock, or gone from the world some other
     *  way (a bucket, an unloaded chunk). For a report: a shoal that sheds fish is a shoal that is not holding together. */
    private int stranded,strayed,vanished;
    /** The most fish at once that were parting round rock (pushed to their own side of the body's line), and the most
     *  that were shying from a diver, a boat or a hunter: the two ways a shoal opens and closes, counted. */
    private int mostAside,mostShying;
    private double surface=Double.NaN,floor=Double.NaN;
    private final ArrayList<LivingEntity> hunters=new ArrayList<>();
    private final ArrayList<Entity> near=new ArrayList<>();
    /** What took fish from this shoal, by kind, for a report and for the evidence. */
    private final Map<String,Integer> takenBy=new java.util.TreeMap<>();
    private final java.util.Set<String> seen=new java.util.TreeSet<>();

    private Shoal(ServerLevel level,double x,double y,double z,long key,int capacity) {
        this.level=level;this.key=key;
        homeX=x;homeZ=z;
        lx=x;ly=y;lz=z;wantY=y;cx=x;cy=y;cz=z;bx=x;by=y;bz=z;
        heading=headingGoal=level.getRandom().nextDouble()*Math.PI*2;
        for(int i=0;i<HISTORY;i++) {pathX[i]=x;pathY[i]=y;pathZ[i]=z;pathH[i]=heading;}
        fish=new ArrayList<>(capacity);
        along=new float[capacity];across=new float[capacity];up=new float[capacity];phase=new float[capacity];
        angle=new float[capacity];rim=new float[capacity];height=new float[capacity];aside=new float[capacity];
        lost=new short[capacity];dry=new short[capacity];
        started=0;
    }

    /** Takes a fish into this shoal: gives it a slot in the body and a place on the ball. */
    private boolean join(Mob member) {
        if(!(member instanceof ShoalMember extended)) return false;
        int i=fish.size();
        if(i>=along.length) grow();
        var random=level.getRandom();
        fish.add(member);
        extended.realisticWorldgen$setShoal(this);
        // Along the body, front-heavy: more fish near the head than trailing at the tail.
        along[i]=(float)(Math.pow(random.nextDouble(),1.3)*LAG);
        double gauss=random.nextGaussian()*.45;
        across[i]=(float)Math.clamp(gauss,-1,1);
        up[i]=(float)Math.clamp(random.nextGaussian()*.45,-1,1);
        phase[i]=(float)(random.nextDouble()*Math.PI*2);
        // A place in a sphere, uniformly: a direction and the cube root of a draw.
        double u=random.nextDouble()*2-1,a=random.nextDouble()*Math.PI*2,r=Math.cbrt(.15+.85*random.nextDouble());
        angle[i]=(float)a;
        rim[i]=(float)(Math.sqrt(1-u*u)*r);
        height[i]=(float)(u*r*.85);
        aside[i]=0;lost[i]=0;dry[i]=0;
        member.getNavigation().stop();
        return true;
    }
    /** A name tag gives the player this fish immediately, even if a save or hunt precedes the next tick. */
    public void releaseNamed(Mob member) {
        if(!member.hasCustomName()) return;
        for(int i=0;i<fish.size();i++) if(fish.get(i)==member) {
            release(i,false);
            return;
        }
    }

    private void grow() {
        int n=Math.max(8,along.length*2);
        along=java.util.Arrays.copyOf(along,n);across=java.util.Arrays.copyOf(across,n);up=java.util.Arrays.copyOf(up,n);
        phase=java.util.Arrays.copyOf(phase,n);angle=java.util.Arrays.copyOf(angle,n);rim=java.util.Arrays.copyOf(rim,n);
        height=java.util.Arrays.copyOf(height,n);aside=java.util.Arrays.copyOf(aside,n);
        lost=java.util.Arrays.copyOf(lost,n);dry=java.util.Arrays.copyOf(dry,n);
    }
    /** Lets a fish go, at slot {@code i}: it is a vanilla cod again from its next tick. The last fish takes its slot. */
    private void release(int i,boolean flee) {
        var member=fish.get(i);
        if(member instanceof ShoalMember extended&&extended.realisticWorldgen$shoal()==this) extended.realisticWorldgen$setShoal(null);
        if(flee&&member.isAlive()) {
            var v=member.getDeltaMovement();
            member.setDeltaMovement(v.x*2.5,v.y-.12,v.z*2.5);
        }
        int last=fish.size()-1;
        fish.set(i,fish.get(last));fish.remove(last);
        along[i]=along[last];across[i]=across[last];up[i]=up[last];phase[i]=phase[last];
        angle[i]=angle[last];rim[i]=rim[last];height[i]=height[last];aside[i]=aside[last];
        lost[i]=lost[last];dry[i]=dry[last];
    }

    // ---------------------------------------------------------------- what the world can ask and tell it

    public State state() {return state;}
    public int size() {return fish.size();}
    public int eaten() {return eaten;}
    public long key() {return key;}
    public int age() {return ticks;}
    public boolean over() {return state==State.OVER;}
    /** Where the fish are: the ball's middle when it is balled, the body's middle when it is not. */
    public Vec3 centre() {return balled>.5?new Vec3(bx,by,bz):new Vec3(cx,cy,cz);}
    public double x() {return balled>.5?bx:cx;}
    public double y() {return balled>.5?by:cy;}
    public double z() {return balled>.5?bz:cz;}
    /** The ball's radius for the fish it holds now: it shrinks as they are eaten. */
    public double radius() {return Math.max(.8,PACKING*Math.cbrt(Math.max(1,fish.size()))*1.28);}
    /** How far packed it is, 0 cruising to 1 balled. */
    public double balled() {return balled;}
    /** The water's own surface over the shoal, from the fluid, or NaN before it has been read. */
    public double surface() {return surface;}
    /** Ticks since anything last worked it. */
    public int sinceHunted() {return ticks-lastHunted;}
    public List<LivingEntity> hunters() {return Collections.unmodifiableList(hunters);}
    public Map<String,Integer> takenBy() {return Collections.unmodifiableMap(takenBy);}
    /** Fish let go without being eaten, by why: stranded, strayed behind rock, gone from the world some other way. */
    public String shed() {return String.format(java.util.Locale.ROOT,"stranded %d, strayed %d, gone %d",stranded,strayed,vanished);}
    /** The most fish at once parting round rock, and shying from a body. */
    public String parted() {return String.format(java.util.Locale.ROOT,"round rock %d, from a body %d",mostAside,mostShying);}
    /** The fish, for a bench or a report. Not to be changed. */
    public List<Mob> fish() {return Collections.unmodifiableList(fish);}

    /** Something that eats fish is working this shoal. It balls up, and holds the ball for {@link #CALM} ticks after
     *  the last of these. The hunter is also something the fish flinch from while it is near. */
    public void hunted(LivingEntity by) {hunted(by,true);}
    /** The same, saying whether the fish should also shy from it. Something big that swims through the ball is shied
     *  from, and the hole it punches is the picture; a gannet is under water for three seconds and faster than any fish
     *  near it, so a ball that shied from a diving bird would only be a ball no gannet could ever take from. */
    public void hunted(LivingEntity by,boolean shied) {
        if(state==State.OVER) return;
        lastHunted=ticks;
        if(by==null) return;
        if(!shied) {seen.add(kind(by));return;}
        seen.add(kind(by));
        if(!hunters.contains(by)) {
            if(hunters.size()>=12) hunters.remove(0);
            hunters.add(by);
        }
    }

    /** A hunter takes fish: up to {@code most} of them, the nearest to {@code (x,y,z)} within {@code reach}. They are
     *  TAKEN, not killed at range: discarded from the world, which is what being swallowed is, and counted. Returns
     *  how many. This is the only way a shoal loses fish to a predator that does not carry the fish off itself. */
    public int take(LivingEntity by,double x,double y,double z,double reach,int most) {
        if(state==State.OVER||most<=0) return 0;
        hunted(by,false);
        int taken=0;
        double r2=reach*reach;
        for(int k=0;k<most;k++) {
            int best=-1;double closest=r2;
            for(int i=0;i<fish.size();i++) {
                var f=fish.get(i);
                // A bucket can remove a member between prune and the next bite.
                if(!f.isAlive()) continue;
                double dx=f.getX()-x,dy=f.getY()-y,dz=f.getZ()-z,d=dx*dx+dy*dy+dz*dz;
                if(d<closest) {closest=d;best=i;}
            }
            if(best<0) break;
            var f=fish.get(best);
            release(best,false);
            f.discard();
            taken++;
        }
        if(taken>0) credit(by,taken);
        return taken;
    }
    /** Something carried a fish off the shoal itself -- a gannet with one in its bill, a pelican with one in its pouch --
     *  and the shoal notices on its next tick. This says who, so the tally is right. */
    public void credit(LivingEntity by,int count) {
        eaten+=count;
        takenBy.merge(by==null?"unknown":kind(by),count,Integer::sum);
    }
    private static String kind(LivingEntity by) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(by.getType()).getPath();
    }
    /** Every kind of animal that has worked this shoal, whether or not it took anything. */
    public java.util.Set<String> seen() {return Collections.unmodifiableSet(seen);}
    /** Ends the shoal now: every fish still in it scatters as a vanilla cod. */
    public void scatter() {
        for(int i=fish.size()-1;i>=0;i--) release(i,true);
        state=State.OVER;
    }
    /** Ends the shoal now and takes its fish out of the world with it: nobody is near enough to see them go. */
    public void vanish() {
        for(int i=fish.size()-1;i>=0;i--) {var f=fish.get(i);release(i,false);f.discard();}
        state=State.OVER;
    }

    // ---------------------------------------------------------------- the tick

    /** One tick of the whole shoal. Called by {@link #tickAll}, and by nothing else but a bench that is timing it. */
    public void tick() {
        if(state==State.OVER) return;
        ticks++;
        prune();
        if(fish.isEmpty()) {state=State.OVER;return;}
        if((ticks+(int)key)%20==0) look();
        boolean hunting=ticks-lastHunted<CALM;
        if(state==State.BALL&&fish.size()<=END) {scatter();return;}
        state=hunting&&fish.size()>END?State.BALL:State.SCHOOL;
        balled=Math.clamp(balled+(state==State.BALL?.035:-.012),0,1);
        steerLead(hunting);
        middle();
        if(balled>0) steerBall();
        steerFish();
    }

    /** Drops every fish that is no longer the shoal's to move: gone from the world, dead, carried off by something, or
     *  stranded out of the water. A fish that died or was carried is counted as eaten. */
    private void prune() {
        for(int i=fish.size()-1;i>=0;i--) {
            var f=fish.get(i);
            if(f.isRemoved()) {
                // A fish discarded by take() was released before it was removed, so a fish still here that was KILLED
                // died on some other account -- and one unloaded with its chunk, or bucketed, was not eaten at all.
                if(f.getRemovalReason()==Entity.RemovalReason.KILLED) credit(f.getLastHurtByMob(),1);
                else vanished++;
                release(i,false);continue;
            }
            if(!f.isAlive()) {
                // Dying: a player's sword, a drowned's trident, or something that eats by biting.
                credit(f.getLastHurtByMob(),1);
                release(i,false);continue;
            }
            if(f.isPassenger()) {
                // In a bill or a pouch. The thing carrying it is what took it.
                credit(f.getVehicle() instanceof LivingEntity carrier?carrier:null,1);
                release(i,false);continue;
            }
            if(!f.isInWater()) {
                if(++dry[i]>STRANDED) {stranded++;release(i,false);continue;}
            } else dry[i]=0;
            if(lost[i]>LOST) {strayed++;release(i,true);}
        }
    }

    private void look() {
        near.clear();
        double reach=radius()+PLAYER_GAP+2+Math.sqrt(fish.size())*.6;
        var box=new AABB(x()-reach-LAG*CRUISE,y()-reach,z()-reach-LAG*CRUISE,x()+reach+LAG*CRUISE,y()+reach,z()+reach+LAG*CRUISE);
        near.addAll(level.getEntities((Entity)null,box,e->e instanceof Player player&&!player.isSpectator()||e instanceof AbstractBoat));
        for(int i=hunters.size()-1;i>=0;i--) {
            var h=hunters.get(i);
            if(!h.isAlive()||h.isRemoved()||h.distanceToSqr(x(),y(),z())>48*48) hunters.remove(i);
        }

        var cursor=new BlockPos.MutableBlockPos(Mth.floor(balled>.5?bx:lx),Mth.floor(balled>.5?by:ly),Mth.floor(balled>.5?bz:lz));
        int top=level.getMaxY();
        if(water(level,cursor)) {
            while(cursor.getY()<top&&level.getFluidState(cursor.above()).is(FluidTags.WATER)) cursor.move(0,1,0);
            surface=cursor.getY()+level.getFluidState(cursor).getHeight(level,cursor);
            int y0=Mth.floor(balled>.5?by:ly);
            cursor.setY(y0);
            int bottom=level.getMinY();
            while(cursor.getY()>bottom&&cursor.getY()>y0-48&&level.getFluidState(cursor.below()).is(FluidTags.WATER)) cursor.move(0,-1,0);
            floor=cursor.getY();
        }
    }

    private void steerLead(boolean hunting) {
        if(ticks%LEAD_PROBE==0) probe();
        double turn=Mth.wrapDegrees((headingGoal-heading)*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD;
        heading+=Math.clamp(turn,-TURN,TURN);
        double speed=(hunting||!near.isEmpty()?HURRY:CRUISE)*(1-.85*balled);
        lx+=Math.cos(heading)*speed;
        lz+=Math.sin(heading)*speed;
        ly+=Math.clamp(wantY-ly,-.05,.05);
        if(balled>.5) {

            lx+=(bx-lx)*.05;lz+=(bz-lz)*.05;ly+=(by-ly)*.05;
        }
        head=(head+1)%HISTORY;
        pathX[head]=lx;pathY[head]=ly;pathZ[head]=lz;pathH[head]=heading;
    }

    private void probe() {
        var random=level.getRandom();
        // Wandering, gently: most probes leave the heading alone.
        if(random.nextInt(4)==0) headingGoal=heading+(random.nextDouble()-.5)*1.1;
        double hx=homeX-lx,hz=homeZ-lz;
        if(hx*hx+hz*hz>LEASH*LEASH) headingGoal=Math.atan2(hz,hx)+(random.nextDouble()-.5)*.5;
        if(!open(lx+Math.cos(headingGoal)*AHEAD,ly,lz+Math.sin(headingGoal)*AHEAD)) {
            double[] tries={.6,-.6,1.2,-1.2,1.9,-1.9,Math.PI};
            for(double t:tries) {
                double h=heading+t;
                if(open(lx+Math.cos(h)*AHEAD,ly,lz+Math.sin(h)*AHEAD)) {headingGoal=h;break;}
            }
        }
        if(Double.isFinite(surface)&&Double.isFinite(floor)) {
            double depth=surface-floor;
            double under=Math.clamp(depth*.4,2.5,9);
            wantY=Math.max(floor+2,surface-under);
        }
    }
    // The leader and the outer slots can cross an unloading edge before the fish themselves.
    // Read the ready column directly. Vertical probes stay in that same column.
    private static boolean water(ServerLevel level,BlockPos at) {
        var chunk=level.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
        return chunk!=null&&chunk.getFluidState(at).is(FluidTags.WATER);
    }
    private boolean open(double x,double y,double z) {
        var at=BlockPos.containing(x,y,z);
        return water(level,at)&&level.getFluidState(at.below(2)).is(FluidTags.WATER);
    }

    /** The middle of the body, from a spread of its fish -- eight of them, not all of them. */
    private void middle() {
        int n=fish.size(),step=Math.max(1,n/8),count=0;
        double x=0,y=0,z=0;
        for(int i=0;i<n;i+=step) {var f=fish.get(i);x+=f.getX();y+=f.getY();z+=f.getZ();count++;}
        cx=x/count;cy=y/count;cz=z/count;
    }

    /** THE BALL: up under the surface, and edged away from whatever is working it. */
    private void steerBall() {
        if(state==State.BALL&&balled<.08) {bx=cx;by=cy;bz=cz;}
        double r=radius();
        if(Double.isFinite(surface)) {
            double want=surface-r-BALL_UNDER;
            if(Double.isFinite(floor)) want=Math.max(want,floor+r+.5);
            by+=Math.clamp(want-by,-.04,.04);
        }
        // Edged off the nearest hunter, slowly: a ball is pushed about the sea by what is eating it.
        LivingEntity closest=null;double best=12*12;
        for(var h:hunters) {double d=h.distanceToSqr(bx,by,bz);if(d<best) {best=d;closest=h;}}
        if(closest!=null) {
            double dx=bx-closest.getX(),dz=bz-closest.getZ(),d=Math.sqrt(dx*dx+dz*dz);
            if(d>.01) {bx+=dx/d*.018;bz+=dz/d*.018;}
        }
        // Never into rock: the ball's four edges are checked once a second and it is pushed back off any that are not water.
        if(ticks%20==0) {
            double[][] edges={{r+.5,0},{-r-.5,0},{0,r+.5},{0,-r-.5}};
            for(var e:edges) if(!water(level,BlockPos.containing(bx+e[0],by,bz+e[1]))) {
                bx-=Math.signum(e[0])*.5;bz-=Math.signum(e[1])*.5;
            }
        }
    }

    /** THE BODY. One loop over the fish: each is given the velocity that carries it toward its place. */
    private void steerFish() {
        int n=fish.size();
        double r=radius();
        double sqrtN=Math.sqrt(n);
        double wide=WIDE*sqrtN,tall=TALL*sqrtN;

        int back=(head-1+HISTORY)%HISTORY;
        double leadVX=pathX[head]-pathX[back],leadVY=pathY[head]-pathY[back],leadVZ=pathZ[head]-pathZ[back];
        double t=ticks;
        int asideNow=0,shyingNow=0;
        for(int i=0;i<n;i++) {
            var f=fish.get(i);
            double px=f.getX(),py=f.getY(),pz=f.getZ();
            var v=f.getDeltaMovement();
            if(!f.isInWater()) {
                // Out of the water -- thrown up by the ball, or leaping -- and falling back: no steering, only gravity.
                f.setDeltaMovement(v.x*.98,v.y-.08,v.z*.98);
                face(f,v.x,v.y,v.z);
                continue;
            }
            // Where it would be in the cruising body.
            int k=(head-Math.min(HISTORY-1,(int)along[i])+HISTORY)%HISTORY;
            double h=pathH[k],sideX=-Math.sin(h),sideZ=Math.cos(h);
            double sway=across[i]*wide+aside[i];
            double wobble=Math.sin(t*.06+phase[i])*.35;
            double tx=pathX[k]+sideX*(sway+wobble),ty=pathY[k]+up[i]*tall+Math.sin(t*.041+phase[i]*1.7)*.18,tz=pathZ[k]+sideZ*(sway+wobble);
            double fx=leadVX,fy=leadVY*.5,fz=leadVZ;
            if(balled>0) {
                // Where it would be in the ball, milling: faster round the inside, which is what a ball's fish do.
                double share=Math.max(.25,rim[i]);
                double a=angle[i]+t*MILL/(r*share);
                double ballX=bx+Math.cos(a)*r*rim[i],ballY=by+height[i]*r,ballZ=bz+Math.sin(a)*r*rim[i];
                double mill=MILL*(.8+.2*share);
                double millX=-Math.sin(a)*mill,millZ=Math.cos(a)*mill;
                tx+=(ballX-tx)*balled;ty+=(ballY-ty)*balled;tz+=(ballZ-tz)*balled;
                fx+=(millX-fx)*balled;fy*=1-balled;fz+=(millZ-fz)*balled;
            }
            double dx=tx-px,dy=ty-py,dz=tz-pz;
            double wantX=dx*PULL+fx,wantY=dy*PULL+fy,wantZ=dz*PULL+fz;
            // Flinching: from divers, boats and whatever is hunting it.
            double calmX=wantX,calmZ=wantZ;
            if(Math.abs(aside[i])>1) asideNow++;
            for(int e=0;e<near.size();e++) {
                var body=near.get(e);
                double gap=PLAYER_GAP+body.getBbWidth()*.5;
                double ox=px-body.getX(),oy=py-(body.getY()+body.getBbHeight()*.5),oz=pz-body.getZ();
                double d2=ox*ox+oy*oy+oz*oz;
                if(d2<gap*gap&&d2>1e-4) {double d=Math.sqrt(d2),push=FLEE*(1-d/gap)/d;wantX+=ox*push;wantY+=oy*push;wantZ+=oz*push;}
            }
            for(int e=0;e<hunters.size();e++) {
                var body=hunters.get(e);
                double gap=HUNTER_GAP+body.getBbWidth()*.5;
                double ox=px-body.getX(),oy=py-(body.getY()+body.getBbHeight()*.5),oz=pz-body.getZ();
                double d2=ox*ox+oy*oy+oz*oz;
                if(d2<gap*gap&&d2>1e-4) {double d=Math.sqrt(d2),push=FLEE*1.3*(1-d/gap)/d;wantX+=ox*push;wantY+=oy*push;wantZ+=oz*push;}
            }
            if(wantX!=calmX||wantZ!=calmZ) shyingNow++;
            double speed2=wantX*wantX+wantY*wantY+wantZ*wantZ;
            if(speed2>TOP*TOP) {double s=TOP/Math.sqrt(speed2);wantX*=s;wantY*=s;wantZ*=s;}
            double nx=v.x+(wantX-v.x)*TAKE_UP,ny=v.y+(wantY-v.y)*TAKE_UP,nz=v.z+(wantZ-v.z)*TAKE_UP;
            f.setDeltaMovement(nx,ny,nz);
            face(f,nx,ny,nz);
            // ROCK IN THE WAY. Staggered, one block read: a fish whose place is in rock is pushed to its own side of the
            // body's line, and the push decays once its place is water again -- so the body parts round a pillar and closes.
            if(((i+ticks)%PROBE)==0) {
                boolean blocked=balled<.5&&!water(level,BlockPos.containing(tx,ty,tz));
                if(blocked) aside[i]=(float)Math.clamp(aside[i]+(across[i]>=0?1.4:-1.4),-6,6);
                else aside[i]*=.7F;
                lost[i]=(short)(dx*dx+dy*dy+dz*dz>14*14?lost[i]+PROBE:Math.max(0,lost[i]-PROBE));
            }
        }
        count(asideNow,shyingNow);
    }
    private int asideLast;
    private void count(int asideNow,int shyingNow) {
        asideLast=asideNow;
        mostAside=Math.max(mostAside,asideNow);mostShying=Math.max(mostShying,shyingNow);
    }
    /** Fish pushed aside by rock on the last tick: none, once the body has closed again. */
    public int asideNow() {return asideLast;}
    private static void face(Mob f,double vx,double vy,double vz) {
        double flat=Math.sqrt(vx*vx+vz*vz);
        if(flat>.004) {
            float yaw=(float)(Mth.atan2(vz,vx)*Mth.RAD_TO_DEG)-90;
            f.setYRot(yaw);f.yBodyRot=yaw;f.yHeadRot=yaw;
        }
        f.setXRot((float)Math.clamp(-Mth.atan2(vy,Math.max(.01,flat))*Mth.RAD_TO_DEG,-50,50));
    }

    /** A fish of this shoal takes its step: the velocity {@link #steerFish} gave it, moved with its own collision. This is
     *  ALL a shoal fish does on the server in place of vanilla's {@code aiStep}. */
    public void step(Mob member) {
        member.move(MoverType.SELF,member.getDeltaMovement());
    }
}
