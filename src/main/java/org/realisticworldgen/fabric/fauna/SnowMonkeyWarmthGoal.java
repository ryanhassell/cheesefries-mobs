package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.HuddleGoal;

import java.util.EnumSet;

/** A calm adult offers a youngster its left side on a cold night. Both MOVE/LOOK goals
 * must own their animal before the youngster can approach, and both sit only on arrival. */
final class SnowMonkeyWarmthGoal extends Goal {
    static final int JOIN=12,APPROACH=80,REST=200,COOLDOWN=600,RETRY=80;
    static final double RANGE=4,SIDE=SnowMonkey.PAIR_SIDE,FORWARD=SnowMonkey.PAIR_FORWARD;
    static final double ARRIVE=.013,DRIFT=SnowMonkey.PAIR_DRIFT;

    // Ground acceleration includes this factor twice (speed and forward input).
    // Taper by its square root so the last centimetres still fit the approach time.
    static double pace(double distance) {return Math.clamp(Math.sqrt(distance*1.5),.20,.92);}
    private final Member self;
    private SnowMonkeyWarmthGoal candidate,mate;
    private long deadline,nextSearch,available;
    private boolean running,seated;
    private int yaw;

    SnowMonkeyWarmthGoal(SnowMonkey monkey) {this(new Live(monkey));}

    SnowMonkeyWarmthGoal(Member self) {
        this.self=self;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    /** Cardinal headings leave space between the two axis-aligned hitboxes at every seat. */
    static int heading(Vec3 adult,Vec3 young) {
        double x=young.x-adult.x,z=young.z-adult.z;
        return Math.abs(x)>=Math.abs(z)?(x>=0?0:180):(z>=0?90:-90);
    }

    static Vec3 slot(Vec3 adult,int yaw) {
        return switch(yaw) {
            case 0 -> adult.add(SIDE,0,FORWARD);
            case 90 -> adult.add(-FORWARD,0,SIDE);
            case 180 -> adult.add(-SIDE,0,-FORWARD);
            default -> adult.add(FORWARD,0,-SIDE);
        };
    }

    private boolean ready(float cold) {
        return self.now()>=available&&self.ready(cold,seated);
    }

    private boolean inReach(SnowMonkeyWarmthGoal other) {
        Vec3 a=self.pos(),b=other.self.pos();
        return Math.abs(a.y-b.y)<.04&&a.distanceToSqr(b)<=RANGE*RANGE;
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canUse() {
        if(mate!=null) {
            if(valid()) return true;
            interrupt();
            return false;
        }
        long now=self.now();
        if(now<nextSearch||!ready(HuddleGoal.START)) return false;
        nextSearch=now+20;
        // Either animal can ask first. Reuse the troop read, never scan for another entity.
        candidate=self.nearest(this);
        return candidate!=null;
    }

    boolean eligible(SnowMonkeyWarmthGoal other) {
        return other!=null&&other.mate==null&&!other.running&&self.young()!=other.self.young()
                &&inReach(other)&&other.ready(HuddleGoal.START);
    }

    @Override public void start() {
        running=true;
        if(mate==null) {
            if(!eligible(candidate)) {candidate=null;return;}
            mate=candidate;
            mate.mate=this;
            deadline=mate.deadline=self.now()+JOIN;
            yaw=mate.yaw=self.young()?heading(mate.self.pos(),self.pos()):heading(self.pos(),mate.self.pos());
        } else deadline=mate.deadline=self.now()+APPROACH;
        candidate=null;
        self.halt();
    }

    private boolean valid() {
        if(mate==null||mate.mate!=this||self.now()>=deadline||!inReach(mate)
                ||self.young()==mate.self.young()) return false;
        float cold=seated?HuddleGoal.HOLD:HuddleGoal.START;
        if(!ready(cold)||!mate.ready(cold)) return false;
        if(!seated) return true;
        Vec3 adult=self.young()?mate.self.pos():self.pos(),young=self.young()?self.pos():mate.self.pos();
        return young.distanceToSqr(slot(adult,yaw))<=DRIFT*DRIFT;
    }

    @Override public boolean canContinueToUse() {return valid();}

    @Override public void tick() {
        if(!valid()) {interrupt();return;}
        if(!mate.running) return;
        if(!self.young()||seated) {self.face(yaw);return;}

        Vec3 target=slot(mate.self.pos(),yaw);
        if(!self.clear(target)) {interrupt();return;}
        if(self.pos().distanceToSqr(target)>ARRIVE*ARRIVE) {
            self.approach(target);
            return;
        }
        self.halt();
        self.face(yaw);
        if(!self.settled(yaw)||!mate.self.settled(yaw)) return;
        deadline=mate.deadline=self.now()+REST;
        seated=mate.seated=true;
        self.pose(true);
        mate.self.pose(true);
    }

    /** Either goal may be preempted. Release the shared pose and book both waits once,
     * even when the second stop callback arrives several ticks later. */
    void interrupt() {
        if(mate==null) return;
        var other=mate;
        long retry=self.now()+(seated?COOLDOWN:RETRY);
        release(retry);
        other.release(retry);
    }

    private void release(long retry) {
        mate=null;
        available=retry;
        if(seated) self.pose(false);
        seated=false;
        if(running) self.halt();
    }

    @Override public void stop() {interrupt();running=false;}

    interface Member {
        long now();
        Vec3 pos();
        boolean young();
        boolean ready(float cold,boolean seated);
        SnowMonkeyWarmthGoal nearest(SnowMonkeyWarmthGoal requester);
        boolean clear(Vec3 target);
        void face(int yaw);
        boolean settled(int yaw);
        void approach(Vec3 target);
        void halt();
        void pose(boolean on);
    }

    private record Live(SnowMonkey mob) implements Member {
        public long now() {return mob.level().getGameTime();}
        public Vec3 pos() {return mob.position();}
        public boolean young() {return mob.isBaby();}
        public boolean ready(float cold,boolean seated) {
            return mob.isAlive()&&!mob.isNoAi()&&mob.onGround()&&!mob.isPassenger()&&!mob.isVehicle()&&!mob.isLeashed()
                    &&mob.hurtTime==0&&!mob.isOnFire()&&!mob.isInLava()&&mob.getTarget()==null
                    &&!mob.getNavigation().isInProgress()&&mob.freeForPair()&&mob.huddle()==seated
                    &&mob.chill()>=cold&&safe(mob.level(),pos());
        }
        public SnowMonkeyWarmthGoal nearest(SnowMonkeyWarmthGoal requester) {
            SnowMonkey best=null;
            for(var m:mob.troop()) {
                if(m.level()!=mob.level()||!requester.eligible(m.warmth)) continue;
                if(best==null||mob.distanceToSqr(m)<mob.distanceToSqr(best)
                        ||mob.distanceToSqr(m)==mob.distanceToSqr(best)&&m.getUUID().compareTo(best.getUUID())<0) best=m;
            }
            return best==null?null:best.warmth;
        }
        public boolean clear(Vec3 target) {
            var seat=mob.getBoundingBox().move(target.subtract(pos())).inflate(.08);
            for(var m:mob.troop()) {
                if(m.isAlive()&&m.getBoundingBox().intersects(seat)) return false;
            }
            return lane(mob.level(),pos(),target);
        }
        public void face(int yaw) {
            float turn=Mth.approachDegrees(mob.getYRot(),yaw,25);
            mob.setYRot(turn);
            mob.setYHeadRot(turn);
            mob.setYBodyRot(turn);
        }
        public boolean settled(int yaw) {
            return Math.abs(Mth.wrapDegrees(mob.getYRot()-yaw))<2&&mob.getDeltaMovement().horizontalDistanceSqr()<.0001;
        }
        public void approach(Vec3 target) {
            int direction=(int)Math.round(Math.toDegrees(Math.atan2(pos().x-target.x,target.z-pos().z)));
            face(direction);
            if(Math.abs(Mth.wrapDegrees(mob.getYRot()-direction))>10) return;
            double distance=pos().distanceTo(target);
            mob.getMoveControl().setWantedPosition(target.x,target.y,target.z,pace(distance));
        }
        public void halt() {
            mob.getNavigation().stop();
            mob.getMoveControl().setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
        }
        public void pose(boolean on) {mob.pairHuddle(on);}
    }

    static boolean safe(LevelReader level,Vec3 pos) {
        BlockPos cell=BlockPos.containing(pos);
        if(!level.hasChunkAt(cell)||!SnowMonkey.groundCell(level,cell)) return false;
        var feet=level.getBlockState(cell);
        var under=level.getBlockState(cell.below());
        return !feet.is(Blocks.POWDER_SNOW)&&!feet.is(Blocks.SWEET_BERRY_BUSH)&&!feet.is(Blocks.WITHER_ROSE)
                &&!under.is(Blocks.CACTUS)&&!under.is(Blocks.CAMPFIRE)&&!under.is(Blocks.SOUL_CAMPFIRE);
    }

    /** Direct steps only on the same continuous dry floor, including the edges of the young animal. */
    static boolean lane(LevelReader level,Vec3 from,Vec3 to) {
        int steps=Math.max(1,Mth.ceil(from.distanceTo(to)*3));
        double edge=SnowMonkey.WIDTH*SnowMonkey.BABY_SCALE*.5;
        for(int i=0;i<=steps;i++) {
            var p=from.lerp(to,(double)i/steps);
            if(!safe(level,p.add(-edge,0,-edge))||!safe(level,p.add(-edge,0,edge))
                    ||!safe(level,p.add(edge,0,-edge))||!safe(level,p.add(edge,0,edge))) return false;
        }
        return true;
    }
}
