package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.Predicate;

/** R433. THE GOALS THAT SEE TO A NEED, each run only while its need is the one the animal's {@link Mind} has weighed
 *  heaviest, and each telling the mind when the need is met -- which is what ends a goal, where before a goal ended when
 *  a timer did.
 *  <ul>
 *  <li>{@link Drink}: to water it remembers or can find near by, down to the edge, a drink, and the place kept.</li>
 *  <li>{@link Forage}: to something it eats -- a block its species grazes or browses, kept by a predicate -- and a meal.
 *      An animal with a feeding goal of its own (a beaver's gnawing, a reindeer's cratering) tells the mind from that
 *      goal instead, and this is not given it.</li>
 *  <li>{@link Rest}: down where it is, if it is safe, in the hours it keeps for rest, until it has rested.</li>
 *  <li>{@link Cohesion}: back to its own kind when it has strayed -- and toward where they are GOING, not where they
 *      stand, so a herd on the move stays one herd.</li>
 *  </ul>
 *  Every one of them holds its target for its run and gives it up for a threat; none of them restarts inside a few
 *  seconds of stopping, the thrash the harness measured in the herd goals. */
public final class NeedGoals {
    private NeedGoals() {}

    /** The one thing all four share: an animal with a mind, and the pause after a run before the next may start. */
    abstract static class NeedGoal extends Goal {
        final PathfinderMob mob;final Mind mind;final double speed;
        int cool,ran;
        NeedGoal(PathfinderMob mob,Mind mind,double speed,EnumSet<Flag> flags) {
            this.mob=mob;this.mind=mind;this.speed=speed;setFlags(flags);
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        boolean ready() {if(cool>0) {cool--;return false;}return true;}
        void rest(int ticks) {cool=ticks;}
        void busy(MobBehaviour.Doing doing) {if(mob instanceof MobBehaviour.Busy b) b.setDoing(doing);}
        boolean renew(BlockPos pos,byte kind) {
            return Spots.Claims.of(mob.level()).refresh(pos,kind,mob.getUUID(),mob.level().getGameTime());
        }
    }

    // ---------------------------------------------------------------- drink

    public static final class Drink extends NeedGoal {
        static final int SEARCH=14,DRINK=60;
        /** How near the drinking point it stops, in blocks (a little different for each drink, so a bank is not a line). */
        static final double REACH=1.6,REACH_SPAN=.5;
        private BlockPos water;private int drinking;
        private Vec3 at;private Spots.Approach approach;private double reach;private boolean gaveUp;
        public Drink(PathfinderMob mob,Mind mind,double speed) {super(mob,mind,speed,EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(!mind.profile.drinks()||!mind.wants(Mind.Need.THIRST)||mob.isInWater()||!ready()) return false;
            rest(40);
            water=remembered();
            if(water==null) water=MobBehaviour.nearestWater(mob,SEARCH,4,2);
            return water!=null;
        }
        /** Back to the place it remembers (an area, not the block it drank at): a cell of its own, inside it. */
        private BlockPos remembered() {
            var area=mind.waterArea();
            var level=mob.level();
            if(area==null||area.centre().distanceToSqr(mob.position())>48*48) return null;
            return area.choose(Spots.Claims.of(level),MobBehaviour.SPOT_WATER,MobBehaviour.WATER_CAPACITY,mob.getUUID(),mob.getRandom(),2,
                    c->level.hasChunkAt(c)&&MobBehaviour.waterTop(level,c),level.getGameTime());
        }
        @Override public boolean canContinueToUse() {
            return water!=null&&!gaveUp&&ran<400&&mind.fear()<.5F&&drinking<DRINK&&mind.thirst()>.02F;
        }
        @Override public void start() {
            ran=0;drinking=0;gaveUp=false;
            if(water==null||!mob.level().hasChunkAt(water)) {stop();return;}
            reach=REACH+mob.getRandom().nextDouble()*REACH_SPAN;
            // A point just over the water cell, not its centre: where it will stand to drink is its own.
            at=Spots.jitter(new Spots.LevelEnv(mob.level()),water.above(),mob.getRandom(),.4);
            approach=Spots.approach(mob,at,speed);
        }
        private boolean source() {
            return mob.isAlive()&&mob.level().hasChunkAt(water)&&MobBehaviour.waterTop(mob.level(),water);
        }
        // The bank can be one block above the surface. Being in some other water is not arrival.
        static boolean inReach(Vec3 feet,BlockPos water,Vec3 point,double reach) {
            return Math.abs(feet.y-(water.getY()+1))<=1&&Spots.arrived(feet,point,reach);
        }
        @Override public void stop() {
            if(water==null)return;
            // The selector can stop us a tick after the final sip.
            if(drinking>=DRINK&&inReach(mob.position(),water,at,reach)&&source()
                    &&renew(water,MobBehaviour.SPOT_WATER))mind.drank(water);
            Spots.Claims.of(mob.level()).release(water,MobBehaviour.SPOT_WATER,mob.getUUID());
            drinking=0;
            water=null;approach=null;busy(MobBehaviour.Doing.IDLE);mob.getNavigation().stop();rest(200);
        }
        @Override public void tick() {
            if(approach==null||drinking>=DRINK)return;
            ran++;
            boolean here=inReach(mob.position(),water,at,reach);
            if((drinking>0&&!here)||!source()||(ran%20==0&&!renew(water,MobBehaviour.SPOT_WATER))) {
                stop();
                return;
            }
            mob.getLookControl().setLookAt(water.getX()+.5,water.getY()+.5,water.getZ()+.5);
            if(here) {
                mob.getNavigation().stop();
                drinking++;
                busy(MobBehaviour.Doing.BROWSE);
                return;
            }
            if(approach.tick()==Spots.State.GAVE_UP) gaveUp=true;
        }
    }

    // ---------------------------------------------------------------- forage

    public static final class Forage extends NeedGoal {
        final Predicate<BlockState> food;final int radius,eat;
        private BlockPos at;private int eating;
        /** BIRDS-NESTS 2.7. The point it walks to (inside the food's cell, not its centre) and the walk there. */
        private Vec3 eatAt;private Spots.Approach approach;private double reach;private boolean gaveUp;
        /** Whether, finding nothing in reach, it goes and looks further off (and where it is heading when it does). */
        private boolean roams;private Vec3 roam;private int roamed;
        /** @param food what it eats, as a block it stands on or at.
         *  @param radius how far round it looks for it.
         *  @param eat how long a meal takes, in ticks. */
        public Forage(PathfinderMob mob,Mind mind,double speed,Predicate<BlockState> food,int radius,int eat) {
            super(mob,mind,speed,EnumSet.of(Flag.MOVE,Flag.LOOK));this.food=food;this.radius=radius;this.eat=eat;
        }
        /** R433. A HUNGRY ANIMAL WITH NOTHING IN REACH GOES AND LOOKS -- a dozen and more blocks off, on ONE heading held
         *  for a while and then turned, as a forager quarters ground -- instead of standing where there was nothing,
         *  which the harness measured as the idle share of every grazer put down on bare ground. */
        public Forage roams() {roams=true;return this;}
        @Override public boolean canUse() {
            if(!mind.wants(Mind.Need.HUNGER)||!ready()) return false;
            rest(40);
            roam=null;
            at=remembered();
            if(at==null) at=find();
            if(at!=null&&(Safety.lethal(mob,Vec3.atBottomCenterOf(at.above()))||Safety.lethal(mob,Vec3.atBottomCenterOf(at)))) {
                Spots.Claims.of(mob.level()).release(at,MobBehaviour.SPOT_FORAGE,mob.getUUID());
                at=null;
            }
            if(at==null&&roams) {
                // Quarter the ground: keep the last heading most of the time, turn it now and then.
                double heading=roamed>0&&mob.getRandom().nextInt(3)>0?lastHeading:mob.getRandom().nextDouble()*Math.PI*2;
                lastHeading=heading;
                for(int k=0;k<4&&roam==null;k++) {
                    double a=heading+(k==0?0:(mob.getRandom().nextDouble()-.5)*1.6);
                    var to=net.minecraft.world.entity.ai.util.LandRandomPos.getPosTowards(mob,16,6,
                            mob.position().add(Math.cos(a)*16,0,Math.sin(a)*16));
                    if(to!=null&&!Safety.lethal(mob,to)) roam=to;
                }
                if(roam!=null) {roamed++;return true;}
            }
            return at!=null;
        }
        private double lastHeading;
        private boolean edible(BlockPos cell) {return food.test(mob.level().getBlockState(cell))&&!mind.avoids(cell);}
        /** Back to the place it fed (an area, not the tuft it ate): a food cell of its own inside it, not the one in front of
         *  it and not the same one for every animal that remembers the meadow. */
        private BlockPos remembered() {
            var area=mind.foodArea();
            if(area==null||area.centre().distanceToSqr(mob.position())>32*32) return null;
            var level=mob.level();
            return area.choose(Spots.Claims.of(level),MobBehaviour.SPOT_FORAGE,1,mob.getUUID(),mob.getRandom(),2,
                    c->!c.closerThan(mob.blockPosition(),2)&&level.hasChunkAt(c)&&edible(c),level.getGameTime());
        }
        /** Up to eight food cells found by rings from a random start, one picked by softmax over the distance and claimed
         *  (one animal to a tuft), so two grazers side by side do not walk to the same one. */
        private BlockPos find() {
            var level=mob.level();var from=mob.blockPosition();
            return Spots.choose(new Spots.LevelEnv(level),Spots.Claims.of(level),MobBehaviour.SPOT_FORAGE,1,mob.getUUID(),from,radius,2,
                    mob.getRandom(),this::edible,c->-Math.sqrt(c.distSqr(from)),MobBehaviour.WATER_TEMP,level.getGameTime());
        }
        @Override public boolean canContinueToUse() {
            if(roam!=null) return ran<200&&mind.fear()<.5F&&!gaveUp&&approach.state()==Spots.State.MOVING;
            return at!=null&&!gaveUp&&ran<400&&mind.fear()<.5F&&eating<eat;
        }
        @Override public void start() {
            ran=0;eating=0;gaveUp=false;
            if(roam!=null) {approach=Spots.approach(mob,roam,speed);return;}
            if(at==null||!mob.level().hasChunkAt(at)) {stop();return;}
            reach=1.2+mob.getRandom().nextDouble()*.4;
            eatAt=Spots.jitter(new Spots.LevelEnv(mob.level()),at,mob.getRandom(),.4);
            approach=Spots.approach(mob,eatAt,speed);
        }
        private boolean available() {
            return mob.isAlive()&&mob.level().hasChunkAt(at)&&edible(at);
        }
        static boolean inReach(Vec3 feet,BlockPos food,Vec3 point,double reach) {
            // Keep the vertical allowance for turf and high browsing.
            double x=feet.x-point.x,z=feet.z-point.z;
            return Math.abs(food.getY()-feet.y)<2.5&&x*x+z*z<=reach*reach;
        }
        @Override public void stop() {
            if(at==null&&roam==null)return;
            if(at!=null&&eating>=eat&&inReach(mob.position(),at,eatAt,reach)&&available()
                    &&renew(at,MobBehaviour.SPOT_FORAGE)) {mind.ate(at);roamed=0;}
            eating=0;
            // A roam ends in a look round, straight away: that is what it walked there for.
            rest(roam!=null?10:160);
            if(at!=null) Spots.Claims.of(mob.level()).release(at,MobBehaviour.SPOT_FORAGE,mob.getUUID());
            at=null;roam=null;approach=null;busy(MobBehaviour.Doing.IDLE);mob.getNavigation().stop();
        }
        @Override public void tick() {
            if(approach==null||eating>=eat)return;
            ran++;
            if(roam!=null) {if(approach.tick()==Spots.State.GAVE_UP) gaveUp=true;return;}
            boolean here=inReach(mob.position(),at,eatAt,reach);
            if((eating>0&&!here)||!available()||(ran%20==0&&!renew(at,MobBehaviour.SPOT_FORAGE))) {
                stop();
                return;
            }
            mob.getLookControl().setLookAt(at.getX()+.5,at.getY()+.2,at.getZ()+.5);
            if(here) {
                mob.getNavigation().stop();
                eating++;
                busy(MobBehaviour.Doing.BROWSE);
                return;
            }
            if(approach.tick()==Spots.State.GAVE_UP) gaveUp=true;
        }
    }

    // ---------------------------------------------------------------- rest

    public static final class Rest extends NeedGoal {
        public Rest(PathfinderMob mob,Mind mind) {super(mob,mind,0,EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            return mind.wants(Mind.Need.REST)&&ready()&&mob.onGround()&&!mob.isInWater()&&mind.fear()<.3F;
        }
        @Override public boolean canContinueToUse() {
            return ran<3000&&mind.fear()<.35F&&mind.fatigue()>.08F&&!mob.isInWater();
        }
        @Override public void start() {ran=0;mind.rest(true);mob.getNavigation().stop();busy(MobBehaviour.Doing.SLEEP);}
        @Override public void stop() {mind.rest(false);busy(MobBehaviour.Doing.IDLE);rest(400);}
        @Override public void tick() {ran++;mob.getNavigation().stop();}
    }

    // ---------------------------------------------------------------- cohesion

    public static final class Cohesion extends NeedGoal {
        private double cx,cz,px=Double.NaN,pz;private int look;
        public Cohesion(PathfinderMob mob,Mind mind,double speed) {super(mob,mind,speed,EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(mind.profile.company()<=0||!ready()) return false;
            if(!mind.wants(Mind.Need.COMPANY)) return false;
            return read();
        }
        /** Where its kind are, and where they are going: their middle now, and led by how far it moved since the last
         *  look, so a follower heads for where the herd will be and a herd on the move stays one herd. */
        private boolean read() {
            double x=0,z=0;int n=0;
            for(var e:mob.level().getEntities(mob,mob.getBoundingBox().inflate(mind.profile.company()*3),
                    e->e instanceof LivingEntity other&&MobBehaviour.sameKind(mob,other)&&e.isAlive())) {x+=e.getX();z+=e.getZ();n++;}
            if(n==0) return false;
            x/=n;z/=n;
            double leadX=Double.isNaN(px)?0:(x-px)*2,leadZ=Double.isNaN(px)?0:(z-pz)*2;
            px=x;pz=z;
            cx=x+leadX;cz=z+leadZ;
            return true;
        }
        @Override public boolean canContinueToUse() {
            return ran<300&&mind.fear()<.5F&&Math.hypot(cx-mob.getX(),cz-mob.getZ())>mind.profile.company()*.45;
        }
        @Override public void start() {ran=0;look=0;go();}
        private void go() {
            // Not the middle itself: the near side of it, so a herd closes up without piling onto one block.
            double dx=mob.getX()-cx,dz=mob.getZ()-cz,d=Math.max(1e-3,Math.hypot(dx,dz));
            double keep=Math.min(d,mind.profile.company()*.3);
            approach=Spots.approach(mob,new Vec3(cx+dx/d*keep,mob.getY(),cz+dz/d*keep),speed);
            approach.tick();
        }
        private Spots.Approach approach;
        @Override public void stop() {mob.getNavigation().stop();rest(60);}
        @Override public void tick() {
            ran++;
            if(++look>=20) {look=0;if(read()) go();}
            else if(approach!=null) approach.tick();
        }
    }
}
