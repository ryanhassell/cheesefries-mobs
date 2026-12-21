package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.GreatWhales;
import org.realisticworldgen.fabric.mob.BlowGoal;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;

public class BelugaBubbleRingGameTests {
    private static final class Pool implements AutoCloseable {
        final ServerLevel level;
        final BlockPos at;
        final Vec3 start;
        final Beluga whale;
        final BelugaBubbleRingGoal play;

        Pool(GameTestHelper helper,int height) {this(helper,height,true);}
        Pool(GameTestHelper helper,int height,boolean joinNow) {
            level=helper.getLevel();
            at=helper.absolutePos(new BlockPos(2,height,2));
            start=Vec3.atBottomCenterOf(at);
            for(var p:BlockPos.betweenClosed(at.offset(-4,-3,-3),at.offset(4,3,11))) {
                boolean bank=p.getY()==at.getY()-3||Math.abs(p.getX()-at.getX())==4
                        ||p.getZ()==at.getZ()-3||p.getZ()==at.getZ()+11;
                level.setBlock(p,(bank?Blocks.GLASS:Blocks.WATER).defaultBlockState(),18);
            }
            whale=BelugaContent.BELUGA.create(level,EntitySpawnReason.COMMAND);
            whale.setSilent(true);
            whale.setMoulted(true);
            whale.setNoAi(true);
            whale.snapTo(start);
            whale.tick();
            whale.tick(); // The underwater flag samples the preceding eye-fluid state.
            whale.setNoAi(false);
            whale.setYRot(0);
            whale.yBodyRot=whale.yHeadRot=0;
            whale.setXRot(0);
            whale.setDeltaMovement(Vec3.ZERO);
            whale.getGoalSelector().removeAllGoals(g->g instanceof RandomSwimmingGoal);
            play=(BelugaBubbleRingGoal)whale.getGoalSelector().getAvailableGoals().stream()
                    .map(g->g.getGoal()).filter(BelugaBubbleRingGoal.class::isInstance).findFirst().orElseThrow();
            if(joinNow) helper.assertTrue(level.addFreshEntity(whale),"beluga added");
            // Finish the first randomized blow cycle without moving the pool. Use the actual dive clock from here.
            whale.tickCount=Beluga.DOWN;
            var breath=whale.blowGoal();
            breath.tick();
            for(int i=0;i<160&&breath.breath()!=BlowGoal.Breath.DOWN;i++) breath.tick();
            helper.assertTrue(breath.breath()==BlowGoal.Breath.DOWN,"new dive");
            whale.getMoveControl().setWantedPosition(whale.getX(),whale.getY(),whale.getZ(),0);
            whale.tickCount+=BlowGoal.JOIN_AFTER;
            whale.getRandom().setSeed(13L);
        }
        void step() {whale.tickCount++;whale.tick();}
        void begin(GameTestHelper helper) {
            for(int i=0;i<5&&!play.canContinueToUse();i++) step();
            helper.assertTrue(play.canContinueToUse(),"began in free water, work "+whale.working()+" air "+whale.getAirSupply());
        }
        boolean running() {
            return whale.getGoalSelector().getAvailableGoals().stream().anyMatch(g->g.getGoal()==play&&g.isRunning());
        }
        @Override public void close() {
            whale.discard();
            for(var p:BlockPos.betweenClosed(at.offset(-4,-3,-3),at.offset(4,4,11)))
                level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
    }

    @GameTest
    public void summerMoultNeedsContactUntilTheLastStroke(GameTestHelper helper) {
        for(boolean interrupt:new boolean[]{false,true})try(var pool=new Pool(helper,91,false)) {
            var whale=pool.whale;
            var bed=pool.at.south(3);
            // Only this gravel cell is a candidate. Keep the two-block water
            // column and exposed surface wide enough for the entire roll.
            for(var p:BlockPos.betweenClosed(bed.offset(-3,-1,-3),bed.offset(3,3,3))) {
                int y=p.getY()-bed.getY();
                Block block=y<0?Blocks.STONE:y<=1?Blocks.WATER:Blocks.AIR;
                pool.level.setBlock(p,block.defaultBlockState(),18);
            }
            pool.level.setBlock(bed.below(),Blocks.GRAVEL.defaultBlockState(),18);
            whale.snapTo(Vec3.atBottomCenterOf(bed).add(0,.86,0));
            whale.setDeltaMovement(Vec3.ZERO);
            whale.setMoulted(false);
            whale.setSeason(org.realisticworldgen.planet.season.SeasonCalendar.Season.SUMMER);
            // Drive just the actual goal and the animal's normal water travel.
            var goal=new org.realisticworldgen.fabric.mob.MoultRubGoal(whale,whale);
            helper.assertTrue(goal.canUse(),"summer bed claimed");
            whale.getRandom().setSeed(42L);
            goal.start();
            try {
                int contacts=0;
                for(int tick=0;tick<125&&!whale.moulted();tick++) {
                    whale.tickCount++;
                    if(interrupt&&contacts==79) {
                        pool.level.setBlock(bed.below(),Blocks.STONE.defaultBlockState(),18);
                        goal.tick();
                        helper.assertFalse(goal.canContinueToUse()||whale.moulted(),"last-tick substrate loss");
                        break;
                    }
                    helper.assertTrue(goal.canContinueToUse(),"still on the summer bed");
                    if(whale.getY()-bed.getY()<=.05501)contacts++;
                    goal.tick();
                    whale.getMoveControl().tick();
                    whale.travelInWater(new Vec3(whale.xxa,whale.yya,whale.zza),0,false,whale.getY());
                }
                helper.assertTrue(contacts==(interrupt?79:80)&&whale.moulted()!=interrupt,"only a complete moult turns white");
                helper.assertTrue(pool.level.getBlockState(bed.below()).is(interrupt?Blocks.STONE:Blocks.GRAVEL),"bed unchanged");
            } finally {goal.stop();}
        }
        helper.succeed();
    }

    @GameTest
    public void adultAndBullSwimThroughOneRingAndWait(GameTestHelper helper) {
        for(double scale:new double[]{1,Beluga.BULL_SCALE}) try(var pool=new Pool(helper,63)) {
            var whale=pool.whale;
            whale.getAttribute(Attributes.SCALE).setBaseValue(scale);
            var ring=new BelugaBubbleRingGoal.Ring(pool.start,new Vec3(0,0,1),scale);
            pool.begin(helper);
            boolean crossed=false;
            for(int i=0;i<BelugaBubbleRingGoal.LIMIT+4;i++) {
                var prev=whale.position();
                pool.step();
                helper.assertTrue(whale.position().distanceTo(prev)<.25,"swim without teleporting");
                if(!crossed&&ring.along(whale.position())>=2.25) {
                    var middle=whale.position().add(0,whale.getBbHeight()/2,0);
                    helper.assertTrue(middle.distanceTo(ring.center(true))<.38,"chest passed inside ring");
                    crossed=true;
                }
            }
            helper.assertTrue(crossed&&!pool.running(),"finished one pass, displacement "+whale.position().subtract(pool.start));
            whale.tickCount+=200;
            helper.assertFalse(pool.play.canUse(),"no back-to-back rings");
            helper.assertTrue(whale.blowGoal().breath()==BlowGoal.Breath.DOWN,"play never advances the breath clock");
        }
        helper.succeed();
    }

    @GameTest
    public void aPodRiseInterruptsPlayAndReachesTheSurface(GameTestHelper helper) {
        try(var pool=new Pool(helper,77)) {
            pool.begin(helper);
            var whale=pool.whale;
            whale.blowGoal().joinRise();
            for(int i=0;i<4;i++) pool.step();
            helper.assertTrue(!pool.running()&&whale.blowGoal().breath()==BlowGoal.Breath.RISING,"pod breath won");
            for(int i=0;i<45&&!whale.blowGoal().blowing();i++) pool.step();
            helper.assertTrue(whale.blowGoal().blowing()&&whale.getY()>pool.start.y+2,"ordinary blow near surface");
        }
        helper.succeed();
    }

    @GameTest
    public void missingWaterRockIceAndStrongMovementPreventARelease(GameTestHelper helper) {
        try(var pool=new Pool(helper,91)) {
            var whale=pool.whale;
            helper.assertTrue(whale.freeToPlay(),"calm before blockers, submerged "+whale.isUnderWater()+" air "+whale.getAirSupply());
            var center=pool.at.offset(0,0,2);
            for(var block:new Block[]{Blocks.AIR,Blocks.STONE,Blocks.BUBBLE_COLUMN}) {
                pool.level.setBlock(center,block.defaultBlockState(),18);
                whale.tickCount+=100;
                helper.assertFalse(pool.play.canUse(),"blocked lane "+block);
            }
            pool.level.setBlock(center,Blocks.WATER.defaultBlockState(),18);
            pool.level.setBlock(center.above(4),Blocks.ICE.defaultBlockState(),18);
            whale.tickCount+=100;
            helper.assertFalse(pool.play.canUse(),"ice roof");
            pool.level.setBlock(center.above(4),Blocks.AIR.defaultBlockState(),18);
            whale.setDeltaMovement(0,0,.21);
            whale.tickCount+=100;
            helper.assertFalse(pool.play.canUse(),"busy cruising");
            whale.setDeltaMovement(.1,0,0);
            whale.tickCount+=100;
            helper.assertFalse(pool.play.canUse(),"sideways drift");
            whale.setDeltaMovement(Vec3.ZERO);
            whale.setAirSupply(100);
            whale.tickCount+=100;
            helper.assertFalse(pool.play.canUse(),"low reserve");
            whale.setAirSupply(whale.getMaxAirSupply());
            whale.tickCount+=100;
            helper.assertTrue(pool.play.canUse(),"same lane available after recovery");
            pool.play.stop();
        }
        helper.succeed();
    }

    @GameTest
    public void aChangedLaneInterruptsBeforeTheSecondRim(GameTestHelper helper) {
        try(var pool=new Pool(helper,105)) {
            pool.begin(helper);
            var stone=pool.at.offset(0,0,3);
            pool.level.setBlock(stone,Blocks.STONE.defaultBlockState(),18);
            for(int i=0;i<4;i++) pool.step();
            helper.assertTrue(!pool.running()&&!pool.whale.getMoveControl().hasWanted(),"stopped steering");
            helper.assertTrue(pool.level.getBlockState(stone).is(Blocks.STONE),"no block change");
        }
        helper.succeed();
    }

    @GameTest
    public void aPassStopsOnDriftOrResizing(GameTestHelper helper) {
        for(boolean drift:new boolean[]{true,false}) try(var pool=new Pool(helper,161)) {
            pool.begin(helper);
            if(drift) pool.whale.setDeltaMovement(.24,0,0);
            else pool.whale.getAttribute(Attributes.SCALE).setBaseValue(1.3);
            for(int i=0;i<6;i++) pool.step();
            helper.assertFalse(pool.running(),"no steering outside the checked path");
        }
        helper.succeed();
    }

    @GameTest
    public void calvesAndAnIncomingCalfHaveRightOfWay(GameTestHelper helper) {
        try(var pool=new Pool(helper,119)) {
            pool.whale.setCalf(true);
            helper.assertFalse(pool.play.canUse(),"calves never initiate a pass");
            pool.whale.setCalf(false);
            pool.whale.tickCount+=100;
            pool.begin(helper);
            var calf=BelugaContent.BELUGA.create(pool.level,EntitySpawnReason.COMMAND);
            try {
                calf.setCalf(true);
                calf.setNoAi(true);
                calf.snapTo(pool.start.add(0,0,2.25));
                helper.assertTrue(pool.level.addFreshEntity(calf),"calf in the lane");
                for(int i=0;i<4;i++) pool.step();
                helper.assertTrue(!pool.running()&&pool.whale.getZ()<calf.getZ()-1,"calf given room");
            } finally {calf.discard();}
        }
        helper.succeed();
    }

    @GameTest
    public void podAlarmAndDamageEndThePass(GameTestHelper helper) {
        for(boolean alarm:new boolean[]{true,false}) try(var pool=new Pool(helper,133)) {
            pool.begin(helper);
            var whale=pool.whale;
            var orca=GreatWhales.ORCA.create(pool.level,EntitySpawnReason.COMMAND);
            orca.snapTo(pool.start.add(0,0,8));
            if(alarm) whale.warn(orca);
            else helper.assertTrue(whale.hurtServer(pool.level,whale.damageSources().generic(),1F),"injured");
            for(int i=0;i<4;i++) pool.step();
            helper.assertFalse(pool.running(),"gave up play");
            helper.assertFalse(whale.freeToPlay(),"still on alert");
            if(alarm) {
                for(int i=0;i<48&&whale.working()!=Beluga.Work.FLEE;i++) pool.step();
                helper.assertTrue(whale.working()==Beluga.Work.FLEE,"alarm led to retreat");
            }
            orca.discard();
        }
        helper.succeed();
    }

    @GameTest(maxTicks=SnapPreyGoal.THINK_EVERY+6)
    public void aWildHerringWinsAndOnlyTheBiteAnimates(GameTestHelper helper) {
        var pool=new Pool(helper,147,false);
        var whale=pool.whale;
        var snap=(SnapPreyGoal)whale.getGoalSelector().getAvailableGoals().stream()
                .map(g->g.getGoal()).filter(SnapPreyGoal.class::isInstance).findFirst().orElseThrow();
        pool.begin(helper);
        // SnapPreyGoal uses level time. Let its first staggered scan become due during the pass.
        // Keep the swimmer out of the server tick loop while the level clock advances.
        // The scheduled bite should start with exactly the same dive and running play goal.
        helper.assertTrue(snap.scans()==0&&pool.running(),"ring began before the first prey scan");
        helper.runAfterDelay(SnapPreyGoal.THINK_EVERY+2,()->{
            var fish=HerringContent.HERRING.create(pool.level,EntitySpawnReason.NATURAL);
            try(pool) {
                helper.assertTrue(pool.level.addFreshEntity(whale)&&whale.isAlive(),"swimmer entered with its play goal");
                fish.setNoAi(true);
                fish.snapTo(whale.position().add(1.48,0,.2));
                helper.assertTrue(pool.level.addFreshEntity(fish),"wild herring in snap range");
                boolean lunged=false;
                for(int i=0;i<15&&fish.isAlive();i++) {
                    pool.step();
                    if(snap.canContinueToUse()&&!pool.running()) lunged=true;
                }
                helper.assertTrue(lunged&&!fish.isAlive(),"snap took priority, scans "+snap.scans()
                        +" playing "+pool.running()+" removed "+whale.getRemovalReason()
                        +" goals "+whale.getGoalSelector().getAvailableGoals().stream().filter(g->g.isRunning()).map(g->g.getGoal().getClass().getName()).toList());
                int frames=0;
                for(int i=0;i<16;i++) {
                    if(whale.working()==Beluga.Work.FEED) {
                        helper.assertFalse(whale.freeToPlay(),"no play during a bite");
                        frames++;
                    }
                    pool.step();
                }
                helper.assertTrue(frames==12&&snap.cooldownLeft()>=Beluga.SNAP_MIN,
                        "bite lasted "+frames+" ticks, meal cooldown "+snap.cooldownLeft());
            } finally {fish.discard();}
            helper.succeed();
        });
    }
}
