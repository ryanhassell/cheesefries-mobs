package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.DiveForageGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

public class ManateeGrazeGameTests {
    private static final class Meadow implements AutoCloseable {
        final BlockPos floor;
        final ServerLevel level;
        final Manatee cow;

        Meadow(GameTestHelper helper,int height) {
            level=helper.getLevel();
            floor=helper.absolutePos(new BlockPos(3,height,3));
            for(var p:BlockPos.betweenClosed(floor.offset(-4,0,-4),floor.offset(4,4,4))) {
                int y=p.getY()-floor.getY();
                level.setBlock(p,(y==0?Blocks.SAND:y==1?Blocks.SEAGRASS:Blocks.WATER).defaultBlockState(),18);
            }
            // Banks keep the full duck-and-flee maneuver inside this raised test pool.
            for(var p:BlockPos.betweenClosed(floor.offset(-5,0,-5),floor.offset(5,5,5)))
                if(Math.abs(p.getX()-floor.getX())==5||Math.abs(p.getZ()-floor.getZ())==5)
                    level.setBlock(p,Blocks.SANDSTONE.defaultBlockState(),18);
            cow=ManateeContent.MANATEE.create(level,EntitySpawnReason.COMMAND);
            cow.setSilent(true);
            cow.getRandom().setSeed(37L);
            cow.setNoAi(true);
            cow.snapTo(Vec3.atBottomCenterOf(floor).add(0,4.35,0));
            cow.tick();
            cow.setNoAi(false);
            cow.setDeltaMovement(Vec3.ZERO);
            cow.getRandom().setSeed(37L);
            cow.feed(0);
            cow.getGoalSelector().removeAllGoals(g->g instanceof RandomSwimmingGoal);
            level.addFreshEntity(cow);
        }

        int claimsAt(BlockPos tuft) {
            return Spots.Claims.of(level).holders(tuft.below(),LooseSpots.BED,null,level.getGameTime());
        }

        void step() {
            cow.tickCount++;
            cow.tick();
        }
        @Override public void close() {
            cow.discard();
            for(var p:BlockPos.betweenClosed(floor.offset(-5,0,-5),floor.offset(5,5,5)))
                level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
    }

    @GameTest
    public void aGrazeEndsWithTheEyesInAirAndTheTuftIntact(GameTestHelper helper) {
        try(var meadow=new Meadow(helper,41)) {
            var cow=meadow.cow;
            int work=0,rising=0,breaths=0,sweeps=0,wisps=0,prior=0,last=0;
            int low=cow.getAirSupply();
            for(int i=0;i<900;i++) {
                meadow.step();
                low=Math.min(low,cow.getAirSupply());
                if(cow.pose()==Manatee.Pose.GRAZE) {
                    int side=cow.nuzzleSide();
                    if(side!=0&&prior==0) {
                        helper.assertTrue(last==0||side==-last,"alternating muzzle sweeps");
                        sweeps++;
                        last=side;
                    }
                    if(side!=0&&ManateeGrazing.wispDue(work,cow.getUUID())) {
                        var lip=ManateeGrazing.lip(cow.position(),cow.yBodyRot,cow.getScale(),side);
                        helper.assertTrue(prior==side,"head already moving before the wisp");
                        helper.assertTrue(meadow.level.getBlockState(BlockPos.containing(lip)).is(Blocks.SEAGRASS),
                                "flecks at the lip over living seagrass");
                        helper.assertTrue(meadow.claimsAt(BlockPos.containing(lip))==1,"lip over the reserved bed");
                        wisps++;
                    }
                    prior=side;
                    work++;
                }
                if(work>0&&cow.pose()==Manatee.Pose.RISE) rising++;
                if(work>0&&cow.pose()==Manatee.Pose.BREATHE) {
                    helper.assertFalse(cow.isUnderWater(),"nose actually clear");
                    breaths++;
                    if(breaths>=30&&cow.getAirSupply()==cow.getMaxAirSupply()) break;
                }
            }
            helper.assertTrue(work>=Manatee.WORK_TICKS-1,"worked tuft for "+work+" ticks");
            helper.assertTrue(sweeps==6&&wisps==6,"sweeps "+sweeps+" puff windows "+wisps);
            helper.assertTrue(cow.mind().ateAt()>=0,"a real nibble registered");
            helper.assertTrue(low<cow.getMaxAirSupply()-500,"spent air during the dive");
            helper.assertTrue(rising>0&&breaths>=30,"rise "+rising+" breath "+breaths+" pose "+cow.pose());
            helper.assertTrue(cow.getAirSupply()==cow.getMaxAirSupply(),"replenished air");
            for(var p:BlockPos.betweenClosed(meadow.floor.offset(-4,1,-4),meadow.floor.offset(4,1,4)))
                helper.assertTrue(meadow.level.getBlockState(p).is(Blocks.SEAGRASS),"short seagrass retained");
        }
        helper.succeed();
    }

    @GameTest
    public void lowAirWinsOverAnAdultGrazeAndACalfNeverCrops(GameTestHelper helper) {
        try(var meadow=new Meadow(helper,57)) {
            var cow=meadow.cow;
            for(int i=0;i<180&&cow.pose()!=Manatee.Pose.GRAZE;i++) meadow.step();
            helper.assertTrue(cow.pose()==Manatee.Pose.GRAZE,"working the floor");
            cow.setAirSupply(130);
            for(int i=0;i<8;i++) meadow.step();
            helper.assertFalse(cow.pose()==Manatee.Pose.GRAZE,"low air interrupts immediately");
            var calf=ManateeContent.MANATEE.create(meadow.level,EntitySpawnReason.BREEDING);
            calf.setBaby(true);
            calf.feed(0);
            helper.assertFalse(calf.hungry(),"calf foraging disabled");
            helper.assertTrue(calf.prey(meadow.level,meadow.floor)==null,"calf cannot reserve grass");
            var goal=calf.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(DiveForageGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertFalse(goal.canUse(),"calves cannot start dives for grass");
            calf.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void aVanishedTuftEndsTheSweepAndReleasesTheBed(GameTestHelper helper) {
        for(int j=0;j<2;j++) try(var meadow=new Meadow(helper,73)) {
            var cow=meadow.cow;
            for(int i=0;i<280&&cow.nuzzleSide()==0;i++) meadow.step();
            helper.assertTrue(cow.nuzzleSide()!=0,"muzzle started sweeping");
            var lip=ManateeGrazing.lip(cow.position(),cow.yBodyRot,cow.getScale(),cow.nuzzleSide());
            var tuft=BlockPos.containing(lip);
            helper.assertTrue(meadow.claimsAt(tuft)==1,"tuft reserved");
            meadow.level.setBlock(tuft,Blocks.WATER.defaultBlockState(),18);
            meadow.step();
            helper.assertTrue(cow.nuzzleSide()==0,"no wisps when the tuft disappears");
            for(int i=0;i<14;i++) meadow.step();
            helper.assertFalse(cow.pose()==Manatee.Pose.GRAZE,"no chewing a missing tuft");
            helper.assertTrue(meadow.claimsAt(tuft)==0&&cow.mind().ateAt()<0,"released without a meal");
            helper.assertTrue(meadow.level.getBlockState(tuft).is(Blocks.WATER),"no replanting by the nuzzle");
        }
        helper.succeed();
    }

    @GameTest
    public void dangerInterruptsAnActiveSweep(GameTestHelper helper) {
        try(var meadow=new Meadow(helper,89)) {
            var cow=meadow.cow;
            for(int i=0;i<280&&cow.nuzzleSide()==0;i++) meadow.step();
            helper.assertTrue(cow.nuzzleSide()!=0,"adult grazing");
            helper.assertTrue(cow.hurtServer(meadow.level,cow.damageSources().generic(),1F),"hurt registered");
            helper.assertTrue(cow.nuzzleSide()==0,"hurt ends the sweep immediately");
            for(int i=0;i<5;i++) meadow.step();
            helper.assertTrue(cow.pose()==Manatee.Pose.DUCK,"duck takes priority");
            cow.setAirSupply(130);
            for(int i=0;i<8;i++) meadow.step();
            helper.assertTrue(cow.pose()==Manatee.Pose.RISE||cow.pose()==Manatee.Pose.BREATHE,"low air preempts ducking");
        }
        helper.succeed();
    }

    @GameTest
    public void aCalfCanSurfaceFromTheMeadowOnLowAir(GameTestHelper helper) {
        try(var meadow=new Meadow(helper,105)) {
            var calf=meadow.cow;
            calf.setBaby(true);
            calf.snapTo(Vec3.atBottomCenterOf(meadow.floor).add(0,1.25,0));
            calf.setAirSupply(180);
            int breaths=0;
            float health=calf.getHealth();
            for(int i=0;i<175;i++) {
                meadow.step();
                helper.assertTrue(calf.nuzzleSide()==0&&calf.pose()!=Manatee.Pose.GRAZE,"no calf sweep");
                if(calf.pose()==Manatee.Pose.BREATHE) {
                    helper.assertFalse(calf.isUnderWater(),"calf breathing above the surface");
                    breaths++;
                    if(calf.getAirSupply()==calf.getMaxAirSupply()) break;
                }
            }
            helper.assertTrue(breaths>0&&calf.getAirSupply()==calf.getMaxAirSupply(),
                    "calf recovered at the surface, breaths "+breaths+" air "+calf.getAirSupply()+" pose "+calf.pose());
            helper.assertTrue(health==calf.getHealth(),"no calf damage");
        }
        helper.succeed();
    }

    @GameTest
    public void theEmergencyBreathHoldsAtTheMindReserve(GameTestHelper helper) {
        try(var meadow=new Meadow(helper,121)) {
            var cow=meadow.cow;
            for(int i=0;i<180&&cow.pose()!=Manatee.Pose.GRAZE;i++) meadow.step();
            helper.assertTrue(cow.pose()==Manatee.Pose.GRAZE,"adult on the bed");
            cow.setAirSupply((int)(cow.getMaxAirSupply()*.55));
            boolean rising=false,refilled=false;
            int held=0;
            for(int i=0;i<165;i++) {
                meadow.step();
                if(cow.pose()==Manatee.Pose.RISE) rising=true;
                // Air refills before the goal selector runs. On the final refill tick the
                // selector may already have released BREATHE, depending on the entity ID.
                if(cow.pose()==Manatee.Pose.BREATHE) {
                    helper.assertTrue(rising&&!cow.isUnderWater(),"breath after rising above the surface");
                    held++;
                }
                if(cow.getAirSupply()==cow.getMaxAirSupply()&&held>0&&!cow.isUnderWater()) {
                    refilled=true;
                    break;
                }
                if(cow.pose()!=Manatee.Pose.BREATHE) held=0;
            }
            helper.assertTrue(rising&&refilled&&held>=org.realisticworldgen.fabric.mob.DiveRhythm.BREATH_MIN,
                    "held an uninterrupted surface breath for "+held+" ticks until full, pose "+cow.pose());
            helper.assertTrue(cow.getAirSupply()==cow.getMaxAirSupply(),"refilled from the reserve");
        }
        helper.succeed();
    }

    @GameTest
    public void aStartledAdultFinishesItsInterruptedReturn(GameTestHelper helper) {
        try(var meadow=new Meadow(helper,137)) {
            var cow=meadow.cow;
            for(int i=0;i<810&&cow.pose()!=Manatee.Pose.RISE;i++) meadow.step();
            for(int i=0;i<5;i++) meadow.step();
            helper.assertTrue(cow.pose()==Manatee.Pose.RISE&&cow.isUnderWater(),"leaving the meadow");
            helper.assertTrue(cow.hurtServer(meadow.level,cow.damageSources().generic(),1F),"startled");
            boolean ducked=false,rose=false,refilled=false;
            for(int i=0;i<Manatee.DUCK_TICKS+165;i++) {
                meadow.step();
                if(cow.pose()==Manatee.Pose.DUCK) ducked=true;
                if(ducked&&cow.pose()==Manatee.Pose.RISE) rose=true;
                if(rose&&cow.pose()==Manatee.Pose.BREATHE&&!cow.isUnderWater()&&cow.getAirSupply()==cow.getMaxAirSupply()) {
                    refilled=true;
                    break;
                }
            }
            helper.assertTrue(refilled,"duck "+ducked+" resumed "+rose+" pose "+cow.pose()+" position "+cow.position().subtract(Vec3.atBottomCenterOf(meadow.floor)));
        }
        helper.succeed();
    }
}
