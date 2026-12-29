package org.realisticworldgen.fabric;

import java.util.ArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.GroomGoal;
import org.realisticworldgen.fabric.mob.HaulOutGoal;
import org.realisticworldgen.fabric.mob.RaftGoal;

public class SeaOtterRaftGameTests {
    private static final class Pool implements AutoCloseable {
        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos at;
        final ArrayList<SeaOtter> otters=new ArrayList<>();
        Pool(GameTestHelper helper,int height) {
            this.helper=helper;
            level=helper.getLevel();
            at=helper.absolutePos(new BlockPos(3,height,3));
            for(var p:BlockPos.betweenClosed(at.offset(-4,0,-3),at.offset(4,0,3)))
                level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
        }
        SeaOtter add(double x,double z) {
            var o=SeaOtterMob.SEA_OTTER.create(level,EntitySpawnReason.COMMAND);
            o.setNoAi(true);
            o.snapTo(Vec3.atBottomCenterOf(at).add(x,.64,z));
            o.tick();
            o.setNoAi(false);
            o.setDeltaMovement(Vec3.ZERO);
            o.hunger(340);
            o.setSilent(true);
            otters.add(o);
            level.addFreshEntity(o);
            return o;
        }
        void link(SeaOtter a,SeaOtter b) {
            helper.assertTrue(a.raft.canUse(),"first invitation");
            a.raft.start();
            helper.assertTrue(b.raft.canUse(),"accepted invitation");
            b.raft.start();
            for(int i=0;i<95&&a.raftSide()==0;i++) {
                a.raft.tick();b.raft.tick();
                a.travelInWater(Vec3.ZERO,0,false,a.getY());
                b.travelInWater(Vec3.ZERO,0,false,b.getY());
            }
            helper.assertTrue(a.raftSide()!=0&&a.raftSide()==-b.raftSide(),"paired and reaching");
        }
        void released(SeaOtter a,SeaOtter b) {
            helper.assertFalse(a.raft.paired()||b.raft.paired()||a.raftSide()!=0||b.raftSide()!=0,"both free");
        }
        @Override public void close() {
            for(var o:otters) o.discard();
            for(var p:BlockPos.betweenClosed(at.offset(-4,0,-3),at.offset(4,0,3)))
                level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
    }

    @GameTest
    public void seaOtterFitsBetweenBankWalls(GameTestHelper helper) {
        try(var pool=new Pool(helper,45)) {
            var o=pool.add(0,0);
            var bank=pool.at.east();
            var floor=pool.level.getBlockState(bank.below());
            var goal=new HaulOutGoal(o,1,4,900,1) {
                @Override protected boolean wantsToHaulOut() {return true;}
            };
            try {
                pool.level.setBlock(bank.below(),Blocks.STONE.defaultBlockState(),18);
                pool.level.setBlock(bank,Blocks.AIR.defaultBlockState(),18);
                pool.level.setBlock(bank.north(),Blocks.STONE.defaultBlockState(),18);
                pool.level.setBlock(bank.south(),Blocks.STONE.defaultBlockState(),18);
                helper.assertTrue(goal.canUse(),"one dry opening at the waterline");
                o.getRandom().setSeed(38L); // The first offset would put the otter through the north wall.
                goal.start();
                goal.tick();
                var move=o.getMoveControl();
                helper.assertTrue(move.hasWanted(),"kept the usable bank");
                var target=new Vec3(move.getWantedX(),move.getWantedY(),move.getWantedZ());
                var box=o.getBoundingBox().move(target.subtract(o.position()));
                helper.assertTrue(bank.equals(BlockPos.containing(target))&&pool.level.noBlockCollision(o,box),
                        "the whole otter must fit at the landing point");
                o.snapTo(target);
                goal.tick();
                helper.assertTrue(goal.hauledOut(),"settled on the clear bank");
            } finally {
                goal.stop();
                pool.level.setBlock(bank.below(),floor,18);
            }
        }
        helper.succeed();
    }

    @GameTest
    public void seaOtterAbandonsAnIcedLanding(GameTestHelper helper) {
        try(var pool=new Pool(helper,45)) {
            var o=pool.add(0,0);
            var bank=pool.at.east();
            var old=pool.level.getBlockState(bank.below());
            var goal=new HaulOutGoal(o,1,4,900,1) {
                @Override protected boolean wantsToHaulOut() {return true;}
            };
            try {
                pool.level.setBlock(bank.below(),Blocks.STONE.defaultBlockState(),18);
                pool.level.setBlock(bank,Blocks.AIR.defaultBlockState(),18);
                helper.assertTrue(goal.canUse(),"open haul-out beside the pool");
                goal.start();
                goal.tick();
                var move=o.getMoveControl();
                helper.assertTrue(move.hasWanted()&&bank.equals(BlockPos.containing(move.getWantedX(),move.getWantedY(),move.getWantedZ())),
                        "steering to the bank");
                helper.assertTrue(goal.canContinueToUse(),"shore still clear");
                pool.level.setBlock(bank,Blocks.ICE.defaultBlockState(),18);
                helper.assertFalse(goal.canContinueToUse(),"ice closed the landing");
                goal.stop();
                helper.assertFalse(move.hasWanted(),"stale swim order cleared");
            } finally {
                goal.stop();
                pool.level.setBlock(bank.below(),old,18);
            }
        }
        helper.succeed();
    }

    @GameTest
    public void pupKeepsMooringThroughSplashdownAndBoardsOnReturn(GameTestHelper helper) {
        try(var pool=new Pool(helper,75)) {
            var mother=pool.add(0,0);
            var pup=pool.add(0,0);
            pup.setBaby(true);
            pup.setParent(mother.getUUID());
            helper.assertTrue(pup.startRiding(mother,true,false),"pup aboard before the dive");
            var tip=pool.at.east(2).below();
            var old=pool.level.getBlockState(tip);
            try {
                pool.level.setBlock(tip,Blocks.KELP.defaultBlockState(),18);
                mother.stage(org.realisticworldgen.fabric.mob.DiveForageGoal.Stage.DOWN);
                helper.assertTrue(!pup.isPassenger()&&tip.equals(pup.moored()),"released beside kelp");
                for(int i=0;i<35;i++) {
                    pup.tickCount++;
                    pup.tick();
                    helper.assertTrue(pup.wrapped()&&tip.equals(pup.moored()),"kept through landing "+i);
                }
                helper.assertTrue(pup.isInWater(),"floating free of the diving mother");
                mother.stage(org.realisticworldgen.fabric.mob.DiveForageGoal.Stage.NONE);
                for(int i=0;i<120&&!pup.isPassenger();i++) {
                    pup.tickCount++;
                    pup.tick();
                }
                helper.assertTrue(pup.getVehicle()==mother,"rejoined own mother");
                pup.tickCount++;
                pup.rideTick();
                helper.assertTrue(!pup.wrapped()&&pup.moored()==null,"released the stipe");
            } finally {
                pool.level.setBlock(tip,old,18);
            }
        }
        helper.succeed();
    }

    @GameTest
    public void approachRestAndPartThroughTheGoalSelector(GameTestHelper helper) {
        try(var pool=new Pool(helper,35)) {
            var a=pool.add(-2,-1);
            var b=pool.add(2,1);
            // Keep the real selector, physics and loose raft. Suppress only unrelated random outings.
            for(var o:pool.otters) o.getGoalSelector().removeAllGoals(g->g instanceof GroomGoal
                    ||g instanceof HaulOutGoal||g instanceof SeaOtterGoals.KelpSleep);
            int together=0;
            for(int i=0;i<370;i++) {
                for(var o:pool.otters) {
                    var before=o.position();
                    o.tickCount++;
                    o.tick();
                    helper.assertTrue(before.distanceTo(o.position())<.11,"gentle approach on tick "+i);
                }
                helper.assertFalse(a.getBoundingBox().intersects(b.getBoundingBox()),"personal space on tick "+i);
                if(a.raftSide()!=0) {
                    together++;
                    helper.assertTrue(a.raftSide()==-b.raftSide(),"opposed paws");
                    helper.assertTrue(Math.abs(a.distanceTo(b)-SeaOtterRaftGoal.GAP)<.08,"side by side");
                }
                if(together>0&&!a.raft.paired()) break;
            }
            helper.assertTrue(together>=150,"settled ticks "+together+" distance "+a.distanceTo(b));
            pool.released(a,b);
            helper.assertTrue(a.distanceTo(b)>1.6,"room to drift apart");
            helper.assertTrue(pool.level.getEntitiesOfClass(SeaOtter.class,a.getBoundingBox().inflate(5,1,5)).size()==2,"no new animals");
        }
        helper.succeed();
    }

    @GameTest
    public void handFedUrchinUsesOneItemAndYieldsToAlarm(GameTestHelper helper) {
        var player=helper.makeMockServerPlayer(GameType.SURVIVAL);
        var hand=InteractionHand.MAIN_HAND;
        var food=new ItemStack(KelpForestContent.SEA_URCHIN.asItem(),3);
        player.setItemInHand(hand,food);
        try(var pool=new Pool(helper,30)) {
            var adult=pool.add(0,0);
            adult.hunger(0);
            var eating=new SeaOtterGoals.Eat(adult);
            helper.assertTrue(adult.mobInteract(player,hand).consumesAction(),"feed accepted");
            helper.assertTrue(adult.isInLove()&&food.getCount()==2,"native courtship and single charge");
            helper.assertTrue(eating.canUse(),"hand meal ready");
            eating.start();
            for(int t=0;t<SeaOtter.EAT_OPENED;t++) {
                helper.assertTrue(eating.canContinueToUse()&&adult.act()==SeaOtter.Act.EAT
                        &&adult.prey()==SeaOtter.Prey.URCHIN,"urchin in paws at "+t);
                eating.tick();
            }
            eating.stop();
            helper.assertTrue(!adult.hungry()&&adult.prey()==SeaOtter.Prey.NONE&&!eating.canUse(),"meal completed once");
            helper.assertTrue(adult.isInLove()&&food.getCount()==2,"courtship intact");
            var other=pool.add(2,0);
            other.hunger(0);
            var interrupted=new SeaOtterGoals.Eat(other);
            other.mobInteract(player,hand);
            helper.assertTrue(interrupted.canUse(),"second feed ready");
            interrupted.start();
            interrupted.tick();
            other.warn(player);
            helper.assertFalse(interrupted.canContinueToUse(),"alarm takes priority");
            interrupted.stop();
            helper.assertTrue(other.hungry()&&other.prey()==SeaOtter.Prey.NONE&&!interrupted.canUse(),"no stale prop or reward");
            helper.assertTrue(food.getCount()==1,"no second item use or refund");
        }
        helper.succeed();
    }

    @GameTest
    public void alarmAndFoodReleaseBothPartnersImmediately(GameTestHelper helper) {
        try(var pool=new Pool(helper,50)) {
            var a=pool.add(-1,0);
            var b=pool.add(1,0);
            pool.link(a,b);
            a.warn(b);
            pool.released(a,b);
            helper.assertFalse(a.raft.canUse()||b.raft.canUse(),"no immediate rejoin");
        }
        try(var pool=new Pool(helper,55)) {
            var a=pool.add(-1,0);
            var b=pool.add(1,0);
            pool.link(a,b);
            b.setWork(SeaOtter.Act.RISE);
            b.setPrey(SeaOtter.Prey.CLAM);
            pool.released(a,b);
            var eating=new SeaOtterGoals.Eat(b);
            helper.assertTrue(eating.canUse(),"feeding is ready");
            eating.start();
            a.raft.stop();
            b.raft.stop();
            helper.assertTrue(b.prey()==SeaOtter.Prey.CLAM&&b.work()==SeaOtter.Act.EAT,"meal kept");
        }
        helper.succeed();
    }

    @GameTest
    public void emptyWaterAndAnObstructedApproachLeaveOttersAlone(GameTestHelper helper) {
        try(var pool=new Pool(helper,67)) {
            var a=pool.add(-2,0);
            helper.assertFalse(a.raft.canUse(),"alone");
            var b=pool.add(2,0);
            pool.level.setBlock(pool.at,Blocks.STONE.defaultBlockState(),18);
            helper.assertFalse(b.raft.canUse(),"a solid bank separates them");
            pool.level.setBlock(pool.at,Blocks.AIR.defaultBlockState(),18);
            b.tickCount+=100;
            helper.assertFalse(b.raft.canUse(),"a dry gap separates them");
            pool.level.setBlock(pool.at,Blocks.WATER.defaultBlockState(),18);
            a.tickCount+=100;
            a.moor(pool.at);
            helper.assertFalse(a.raft.canUse(),"kelp stays attached");
            a.moor(null);
            a.setBaby(true);
            helper.assertFalse(a.raft.canUse(),"pup stays free");
            b.tickCount+=100;
            helper.assertFalse(b.raft.canUse(),"adult leaves pup alone");
        }
        helper.succeed();
    }

    @GameTest
    public void looseRaftStillCollectsDistantOtters(GameTestHelper helper) {
        try(var pool=new Pool(helper,80)) {
            var a=pool.add(-3.6,0);
            pool.add(3.6,0);
            helper.assertFalse(a.raft.canUse(),"too far to reach");
            var loose=a.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(RaftGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertTrue(loose.canUse(),"the existing gathering behavior remains");
        }
        helper.succeed();
    }

    @GameTest
    public void interruptionsPreventReattachmentAndLeaveRoomForPups(GameTestHelper helper) {
        try(var pool=new Pool(helper,94)) {
            var a=pool.add(-1,0);
            var b=pool.add(1,0);
            pool.link(a,b);
            var pup=pool.add(0,0);
            pup.setBaby(true);
            helper.assertTrue(pup.startRiding(a,true,false),"mother takes her pup");
            a.raft.tick();
            pool.released(a,b);
            helper.assertTrue(pup.getVehicle()==a,"pup remains attached");
            a.raft.stop();
            b.raft.stop();
            var newcomer=pool.add(3,0);
            helper.assertFalse(newcomer.raft.canUse(),"a third otter cannot bypass the cooldown");
        }
        try(var pool=new Pool(helper,100)) {
            var a=pool.add(-1,0);
            var b=pool.add(1,0);
            pool.link(a,b);
            b.discard();
            a.raft.tick();
            pool.released(a,b);
            helper.assertFalse(a.raft.canContinueToUse(),"lost partner");
        }
        helper.succeed();
    }

    @GameTest
    public void anOccupiedLaneAndChangedWaterEndTheApproach(GameTestHelper helper) {
        try(var pool=new Pool(helper,108)) {
            var a=pool.add(-1.6,0);
            var b=pool.add(1.6,0);
            var resting=pool.add(0,0);
            resting.setWork(SeaOtter.Act.SLEEP);
            helper.assertFalse(a.raft.canUse(),"leave sleeping otter alone");
            resting.discard();
            a.tickCount+=100;
            pool.link(a,b);
            pool.level.setBlock(pool.at,Blocks.STONE.defaultBlockState(),18);
            for(int i=0;i<8;i++) {a.raft.tick();b.raft.tick();}
            pool.released(a,b);
        }
        helper.succeed();
    }

    @GameTest
    public void aBusyPartnerAndKelpCanInterruptWithoutSteeringTheOtherOtter(GameTestHelper helper) {
        try(var pool=new Pool(helper,116)) {
            var a=pool.add(-1,0);
            var b=pool.add(1,0);
            helper.assertTrue(a.raft.canUse(),"rest offered");
            a.raft.start();
            for(int i=0;i<12;i++) a.raft.tick();
            pool.released(a,b);
            helper.assertTrue(a.getDeltaMovement().horizontalDistanceSqr()==0&&b.getDeltaMovement().horizontalDistanceSqr()==0,
                    "no pull before both accept");
        }
        try(var pool=new Pool(helper,124)) {
            var a=pool.add(-1,0);
            var b=pool.add(1,0);
            pool.link(a,b);
            b.moor(pool.at);
            pool.released(a,b);
            helper.assertTrue(b.wrapped()&&pool.at.equals(b.moored()),"mooring preserved");
        }
        helper.succeed();
    }

    @GameTest
    public void groomingFollowsThePupAndYieldsToDanger(GameTestHelper helper) {
        var at=helper.absolutePos(new BlockPos(3,82,3));
        helper.assertTrue(helper.getLevel().hasChunksAt(at.offset(-5,0,-4),at.offset(5,1,4)),"loaded pool");
        try(var pool=new Pool(helper,82)) {
            var adult=pool.add(0,0);
            var pup=pool.add(1,0);
            pup.setBaby(true);
            pup.setParent(adult.getUUID());
            var groom=adult.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(GroomGoal.class::isInstance).findFirst().orElseThrow();
            // Start the actual goal directly to skip only its random idle roll.
            groom.start();
            helper.assertTrue(groom.canContinueToUse(),"solo grooming");
            helper.assertTrue(pup.startRiding(adult,true,false),"pup aboard");
            helper.assertFalse(groom.canContinueToUse(),"no roll with a new rider");
            groom.stop();
            groom.start();
            for(int i=0;i<40;i++) {
                helper.assertTrue(groom.canContinueToUse()&&pup.getVehicle()==adult,"still tending the same pup");
                groom.tick();
            }
            helper.assertTrue(adult.act()==SeaOtter.Act.GROOM&&adult.phase()>.25F
                    &&pup.act()==SeaOtter.Act.FLOAT,"one shared grooming clock");
            adult.hunger(0);
            helper.assertFalse(groom.canContinueToUse(),"foraging takes priority");
            groom.stop();
            adult.fed();
            groom.start();
            helper.assertTrue(groom.canContinueToUse(),"ready after feeding");
            pup.stopRiding();
            helper.assertFalse(groom.canContinueToUse(),"no stroke after separation");
            groom.stop();
            helper.assertTrue(pup.startRiding(adult,true,false),"riding again");
            groom.start();
            helper.assertTrue(groom.canContinueToUse(),"resumed with pup");
            helper.assertTrue(pup.hurtServer(pool.level,pup.damageSources().generic(),1),"pup hurt");
            helper.assertFalse(groom.canContinueToUse(),"pup danger interrupts grooming");
            groom.stop();
            helper.assertTrue(adult.act()==SeaOtter.Act.FLOAT&&adult.phase()==0,"gesture cleared");
        }
        helper.succeed();
    }

    @GameTest
    public void actualDamageAndHungerBreakContact(GameTestHelper helper) {
        try(var pool=new Pool(helper,135)) {
            var a=pool.add(0,-1);
            var b=pool.add(0,1);
            pool.link(a,b);
            helper.assertTrue(b.hurtServer(pool.level,b.damageSources().generic(),1),"damage accepted");
            pool.released(a,b);
        }
        try(var pool=new Pool(helper,142)) {
            var a=pool.add(1,0);
            var b=pool.add(-1,0);
            pool.link(a,b);
            b.hunger(0);
            a.raft.tick();
            pool.released(a,b);
            helper.assertTrue(b.hungry(),"ready to forage");
        }
        helper.succeed();
    }
}
