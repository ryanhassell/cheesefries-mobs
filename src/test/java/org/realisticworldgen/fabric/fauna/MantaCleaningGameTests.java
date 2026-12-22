package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;
import org.realisticworldgen.fabric.mob.PreyFright;
import org.realisticworldgen.fabric.mob.Shoal;

import static org.realisticworldgen.fabric.fauna.MantaCleaningStation.*;

public class MantaCleaningGameTests {
    private static final class Reef implements AutoCloseable {
        final ServerLevel level;
        final BlockPos coral;
        final Vec3 hover;
        final MantaRay ray;
        final TropicalFish fish;
        final int goals;
        Reef(GameTestHelper helper,int height,int side) {
            level=helper.getLevel();
            coral=helper.absolutePos(new BlockPos(3,height,3));
            hover=Vec3.atBottomCenterOf(coral.above(3));
            for(var p:BlockPos.betweenClosed(coral.offset(-5,0,-4),coral.offset(5,5,4)))
                level.setBlock(p,(p.getY()==coral.getY()?Blocks.SAND:Blocks.WATER).defaultBlockState(),18);
            level.setBlock(coral,Blocks.BRAIN_CORAL_BLOCK.defaultBlockState(),18);
            ray=MantaRayContent.MANTA_RAY.create(level,EntitySpawnReason.COMMAND);
            ray.setSilent(true);
            ray.setNoAi(true);
            ray.snapTo(hover);
            ray.tick();
            ray.tick();
            ray.setNoAi(false);
            ray.meal().sate(level.getGameTime());
            ray.setDeltaMovement(Vec3.ZERO);
            ray.setYRot(0);
            ray.yHeadRot=ray.yBodyRot=0;
            helper.assertTrue(level.addFreshEntity(ray),"ray added");
            // A seeded first patrol leg uses the actual coral scan, claim, arrival and hold.
            ray.getRandom().setSeed(0L);
            var patrol=ray.patrolGoal();
            patrol.start();
            patrol.tick();
            patrol.tick();
            helper.assertTrue(patrol.run().phase()==PatrolWaterGoal.Phase.HOLD,"actual coral hold "+patrol.run().phase());
            for(int i=0;i<8;i++) {ray.tickCount++;ray.tick();}
            helper.assertTrue(ray.state()==MantaRay.State.IDLE,"hovering over coral "+ray.state());
            fish=EntityTypes.TROPICAL_FISH.create(level,EntitySpawnReason.NATURAL);
            fish.setSilent(true);
            fish.setNoAi(true);
            var spawn=hover.add(side*2.7,-.92,.35);
            fish.snapTo(spawn);
            fish.tick();
            fish.tick();
            fish.setNoAi(false);
            fish.getRandom().setSeed(71L);
            fish.setDeltaMovement(Vec3.ZERO);
            helper.assertTrue(level.addFreshEntity(fish),"tropical fish added");
            goals=fish.getGoalSelector().getAvailableGoals().size();
        }
        void step() {ray.tickCount++;ray.tick();fish.tickCount++;fish.tick();}
        void begin(GameTestHelper helper) {
            for(int i=0;i<26&&!ray.cleaning.occupied();i++) step();
            helper.assertTrue(ray.cleaning.occupied(),"invitation, state "+ray.state()+" ticks "+ray.stateTicks()+" fish "+fish.position().subtract(hover)
                    +" water "+fish.isUnderWater()+" speed "+fish.getDeltaMovement().length()+" bounds "+fish.getBbWidth()+" x "+fish.getBbHeight());
        }
        void inspect(GameTestHelper helper) {
            begin(helper);
            for(int i=0;i<APPROACH&&ray.cleaning.occupied()&&!ray.cleaning.inspecting();i++) step();
            helper.assertTrue(ray.cleaning.inspecting(),"approach reached wing "+fish.position().subtract(hover));
        }
        void released(GameTestHelper helper) {
            helper.assertFalse(ray.cleaning.occupied(),"no longer engaged");
            helper.assertTrue(fish.getGoalSelector().getAvailableGoals().size()==goals,"visitor goal detached");
        }
        @Override public void close() {
            ray.patrolGoal().stop();
            ray.discard();
            fish.discard();
            for(var p:BlockPos.betweenClosed(coral.offset(-5,0,-4),coral.offset(5,5,4)))
                level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
    }

    @GameTest
    public void bothWingsGetTwoPassesAndACooldown(GameTestHelper helper) {
        for(int side:new int[]{-1,1}) try(var reef=new Reef(helper,59,side)) {
            var fish=reef.fish;
            var ray=reef.ray;
            float health=fish.getHealth();
            reef.begin(helper);
            int contacts=0,ticks=0;
            boolean high=false;
            for(int i=0;i<APPROACH+INSPECT+LEAVE+5&&ray.cleaning.occupied();i++) {
                var before=fish.position();
                reef.step();
                helper.assertTrue(fish.position().distanceTo(before)<.115,"natural swim speed");
                helper.assertTrue(ray.state()==MantaRay.State.IDLE&&ray.position().distanceTo(reef.hover)<.45,"station hover");
                helper.assertFalse(ray.getBoundingBox().intersects(fish.getBoundingBox()),"clear of the ray's body");
                if(ray.cleaning.inspecting()) {
                    var rel=fish.getBoundingBox().getCenter().subtract(ray.position());
                    helper.assertTrue(rel.x*side>.92&&rel.x*side<1.48&&rel.y<-.21,"beneath the correct wing "+rel);
                    if(rel.y>-.385&&!high) contacts++;
                    high=rel.y>-.385;
                    ticks++;
                }
            }
            helper.assertTrue(ticks>=INSPECT-2&&contacts==2,"inspection ticks "+ticks+" rises "+contacts+" end "+fish.position().subtract(reef.hover));
            helper.assertTrue((fish.getX()-ray.getX())*side>1.8,"turned back out");
            helper.assertTrue(health==fish.getHealth()&&reef.level.getBlockState(reef.coral).is(Blocks.BRAIN_CORAL_BLOCK),"no damage");
            reef.step(); // The ray detaches the completed visit on its next turn.
            reef.released(helper);
            for(int i=0;i<60;i++) {reef.step();helper.assertFalse(ray.cleaning.occupied(),"no immediate repeat");}
        }
        helper.succeed();
    }

    @GameTest
    public void aNewObstacleInterruptsAndIsNeverCrossed(GameTestHelper helper) {
        try(var reef=new Reef(helper,74,1)) {
            reef.begin(helper);
            var block=reef.coral.offset(1,2,0);
            reef.level.setBlock(block,Blocks.STONE.defaultBlockState(),18);
            for(int i=0;i<4;i++) reef.step();
            reef.released(helper);
            helper.assertTrue(reef.level.getBlockState(block).is(Blocks.STONE),"stone untouched");
            helper.assertTrue(reef.fish.getBoundingBox().minX>block.getX()+1,"stayed outside the obstruction");
            helper.assertFalse(open(reef.level,new AABB(block)),"solid box refused");
            helper.assertFalse(open(reef.level,new AABB(reef.hover,reef.hover.add(7,0,0))),"long sweep refused");
        }
        helper.succeed();
    }

    @GameTest
    public void missingCoralAndLostPatrolCancel(GameTestHelper helper) {
        for(boolean coral:new boolean[]{true,false}) try(var reef=new Reef(helper,89,-1)) {
            reef.inspect(helper);
            if(coral) reef.level.setBlock(reef.coral,Blocks.SAND.defaultBlockState(),18);
            else reef.ray.patrolGoal().stop();
            reef.ray.serverStep();
            reef.released(helper);
        }
        helper.succeed();
    }

    @GameTest
    public void eitherAnimalCanRetreatAndARemovedRayLetsGo(GameTestHelper helper) {
        for(int i=0;i<3;i++) try(var reef=new Reef(helper,104,1)) {
            reef.inspect(helper);
            if(i==2) reef.ray.discard();
            else {
                var animal=i==0?reef.fish:reef.ray;
                helper.assertTrue(animal.hurtServer(reef.level,animal.damageSources().generic(),1F),"damage registered");
                reef.step();
            }
            reef.released(helper);
        }
        helper.succeed();
    }

    @GameTest
    public void pupsKeptFishAndSchoolsAreLeftAlone(GameTestHelper helper) {
        for(int i=0;i<5;i++) try(var reef=new Reef(helper,119,1)) {
            var other=EntityTypes.TROPICAL_FISH.create(reef.level,EntitySpawnReason.NATURAL);
            try {
                switch(i) {
                    case 0->reef.ray.setPup(true);
                    case 1->reef.fish.setFromBucket(true);
                    case 2->reef.fish.setCustomName(net.minecraft.network.chat.Component.literal("Coral"));
                    case 3->reef.fish.startFollowing(other);
                    case 4->other.startFollowing(reef.fish);
                }
                for(int j=0;j<25;j++) {reef.ray.tickCount++;reef.ray.serverStep();}
                reef.released(helper);
            } finally {other.discard();}
        }
        helper.succeed();
    }

    @GameTest
    public void aReefSharkScareLeavesTheFishFreeToEscape(GameTestHelper helper) {
        try(var reef=new Reef(helper,134,1)) {
            reef.inspect(helper);
            var shark=ReefSharkContent.type().create(reef.level,EntitySpawnReason.NATURAL);
            try {
                shark.snapTo(reef.fish.position().add(-2,0,0));
                int pushed=PreyFright.list(shark,java.util.List.of(reef.fish),Shoal.FLEE);
                helper.assertTrue(pushed==1,"reef fish startled");
                var before=reef.fish.getDeltaMovement();
                reef.ray.serverStep();
                reef.released(helper);
                helper.assertTrue(before.equals(reef.fish.getDeltaMovement())&&before.x>.11,"escape momentum retained");
            } finally {shark.discard();}
        }
        helper.succeed();
    }

    @GameTest
    public void bothAnimalsMustBeReadyBeforeARepeat(GameTestHelper helper) {
        for(boolean fishFirst:new boolean[]{false,true}) try(var reef=new Reef(helper,149,1)) {
            reef.begin(helper);
            var ray=reef.ray;
            var fish=reef.fish;
            ray.cleaning.release();
            if(fishFirst) fish.tickCount+=COOLDOWN;
            else ray.tickCount+=COOLDOWN;
            ray.serverStep();
            reef.released(helper);
            if(!fishFirst) {fish.tickCount+=COOLDOWN;ray.tickCount+=SEARCH;}
            else ray.tickCount+=COOLDOWN;
            ray.serverStep();
            helper.assertTrue(ray.cleaning.occupied(),"both cooldowns elapsed");
            helper.assertTrue(fish.getGoalSelector().getAvailableGoals().size()==reef.goals+1,"only one active visit");
        }
        helper.succeed();
    }

    @GameTest
    public void losingDepthOrAirEndsAVisitWithoutToppingUpAir(GameTestHelper helper) {
        for(boolean gap:new boolean[]{true,false}) try(var reef=new Reef(helper,164,1)) {
            reef.inspect(helper);
            if(gap) reef.level.setBlock(reef.coral.offset(2,2,0),Blocks.AIR.defaultBlockState(),18);
            else reef.ray.setAirSupply(90);
            if(gap) for(int i=0;i<3;i++) reef.step();
            else reef.ray.serverStep();
            reef.released(helper);
            if(!gap) helper.assertTrue(reef.ray.getAirSupply()==90,"no artificial refill");
        }
        helper.succeed();
    }

    @GameTest
    public void blockingAnInvitationBeforeTheFirstFishTickCancelsIt(GameTestHelper helper) {
        try(var reef=new Reef(helper,179,1)) {
            for(int i=0;i<24&&!reef.ray.cleaning.occupied();i++) {
                reef.ray.tickCount++;
                reef.ray.tick();
            }
            helper.assertTrue(reef.ray.cleaning.occupied(),"pending invitation");
            reef.level.setBlock(reef.coral.offset(1,2,0),Blocks.STONE.defaultBlockState(),18);
            reef.ray.tickCount++;
            reef.ray.tick();
            reef.released(helper);
        }
        helper.succeed();
    }

    @GameTest
    public void aPausedPartnerCannotKeepTheVisitAlive(GameTestHelper helper) {
        for(boolean rayPaused:new boolean[]{true,false}) try(var reef=new Reef(helper,194,1)) {
            reef.inspect(helper);
            var ticking=rayPaused?reef.fish:reef.ray;
            for(int i=0;i<7;i++) {ticking.tickCount++;ticking.tick();}
            helper.assertFalse(reef.ray.cleaning.occupied(),"released when ray paused = "+rayPaused);
            reef.ray.serverStep();
            reef.released(helper);
        }
        helper.succeed();
    }

    @GameTest
    public void aBoatTripEndsTheOldShoreSearch(GameTestHelper helper) {
        var level=helper.getLevel();
        var start=helper.absolutePos(new BlockPos(3,209,3)).west(3);
        var end=start.east(5);
        var oldPool=start.east(2);
        var nearPool=end.east(2);
        var oldState=level.getBlockState(oldPool);
        var nearState=level.getBlockState(nearPool);
        var ray=MantaRayContent.MANTA_RAY.create(level,EntitySpawnReason.COMMAND);
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        try {
            level.setBlock(oldPool,Blocks.WATER.defaultBlockState(),18);
            level.setBlock(nearPool,Blocks.WATER.defaultBlockState(),18);
            ray.setNoAi(true);
            ray.setSilent(true);
            ray.snapTo(Vec3.atBottomCenterOf(start));
            ray.setOnGround(true);
            ray.tickCount=8;
            ray.serverStep();
            helper.assertTrue(ray.getDeltaMovement().x>0&&ray.state()==MantaRay.State.STRANDED,"first shore");
            boat.snapTo(ray.position());
            helper.assertTrue(ray.startRiding(boat),"ray boarded");
            ray.setDeltaMovement(Vec3.ZERO);
            ray.setOnGround(true); // retained by a paused rider
            ray.tickCount=16;
            ray.serverStep();
            helper.assertTrue(ray.state()!=MantaRay.State.STRANDED&&ray.getDeltaMovement().lengthSqr()==0,
                    "no hop while seated");
            boat.snapTo(Vec3.atBottomCenterOf(end));
            ray.stopRiding();
            ray.snapTo(Vec3.atBottomCenterOf(end));
            ray.setOnGround(true);
            ray.tickCount=24;
            ray.serverStep();
            helper.assertTrue(ray.getDeltaMovement().x>0&&ray.state()==MantaRay.State.STRANDED,
                    "first hop toward water two east, not the still-wet old site three west");
        } finally {
            ray.discard();
            boat.discard();
            level.setBlock(oldPool,oldState,18);
            level.setBlock(nearPool,nearState,18);
        }
        helper.succeed();
    }
}
