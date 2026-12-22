package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.EggClock;

public class CanaryAlarmGameTests {
    private static Canary bird(GameTestHelper helper,int x,int z,boolean baby) {
        var level=helper.getLevel();
        var pos=new BlockPos(x,2,z);
        helper.setBlock(pos.below(),Blocks.STONE);
        var bird=CanaryContent.CANARY.create(level,EntitySpawnReason.BREEDING);
        bird.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        bird.setBaby(baby);
        bird.setOnGround(true);
        helper.assertTrue(level.addFreshEntity(bird),"canary added");
        return bird;
    }

    @GameTest
    public void wrenNestlingsReleaseABrokenLedgeOrADistantPin(GameTestHelper helper) {
        var local=new BlockPos(1,2,2);
        var nest=helper.absolutePos(local);
        var ledge=BirdContent.BIRD_NEST.defaultBlockState().setValue(BirdNestBlock.KIND,BirdNestBlock.Kind.LEDGE)
                .setValue(BirdNestBlock.SPECIES,BirdEggs.Species.CANYON_WREN);
        helper.setBlock(local.below(),Blocks.STONE);
        for(boolean moved:new boolean[]{false,true}) {
            helper.setBlock(local,ledge);
            var chick=FaunaTwoContent.CANYON_WREN.create(helper.getLevel(),EntitySpawnReason.BREEDING);
            chick.setAge(EggClock.CHICK_AGE);
            chick.snapTo(Vec3.atBottomCenterOf(nest).add(0,.125,0));
            helper.assertTrue(helper.getLevel().addFreshEntity(chick),"wren hatchling added");
            try {
                var brood=chick.goalsForTest().stream().filter(Brood.NestlingGoal.class::isInstance)
                        .findFirst().orElseThrow();
                helper.assertTrue(brood.canUse(),"the registered wren goal finds its ledge");
                brood.start();
                var pin=chick.pinPoint();
                helper.setBlock(local,ledge.setValue(BirdNestBlock.EGGS,1));
                chick.snapTo(pin.add(.12,0,0));
                brood.tick();
                helper.assertTrue(pin.equals(chick.position()),"ordinary drift corrected after an egg count change");

                chick.beg(true);
                chick.setCrouch(10);
                if(moved) chick.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(local.east(3))));
                else helper.setBlock(local,Blocks.AIR);
                var here=chick.position();
                var motion=new Vec3(.1,-.01,0);
                chick.setDeltaMovement(motion);
                brood.tick(); // interruption after selection, before the next selector cleanup
                helper.assertTrue(chick.pinPoint()==null&&!chick.beg()&&!chick.crouching(),"release the old pose");
                helper.assertTrue(!brood.canContinueToUse()&&chick.isPushable(),"release the old nest");
                helper.assertTrue(here.equals(chick.position())&&motion.equals(chick.getDeltaMovement()),
                        "stale nest must not move or stop the chick");
                brood.stop();
            } finally {
                chick.discard();
            }
        }
        helper.succeed();
    }

    @GameTest
    public void onlyVisibleFledglingsDuckAndASecondFlushCannotProlongIt(GameTestHelper helper) {
        var adult=bird(helper,1,1,false);
        var other=bird(helper,1,2,false);
        var chick=bird(helper,1,4,true);
        var hidden=bird(helper,4,1,true);
        helper.setBlock(new BlockPos(2,2,1),Blocks.STONE);
        chick.beg(true);
        adult.flushed();
        helper.assertTrue(!other.crouching()&&!hidden.crouching(),"adult and hidden chick unaffected");
        helper.assertTrue(chick.crouching()&&!chick.beg(),"chick hides instead of begging");
        for(int i=1;i<Brood.CROUCH_TICKS;i++) chick.tickOwn();
        other.flushed();
        helper.assertTrue(chick.crouch()==1,"another adult cannot restart the timer");
        chick.tickOwn();
        helper.assertTrue(!chick.crouching(),"chick stands again");
        helper.succeed();
    }

    @GameTest
    public void oneVisibleFledglingAnswersThenTakesCover(GameTestHelper helper) {
        var adult=bird(helper,1,1,false);
        var other=bird(helper,1,2,false);
        var chick=bird(helper,1,4,true);
        var farther=bird(helper,1,5,true);
        var hidden=bird(helper,3,1,true);
        helper.setBlock(new BlockPos(2,2,1),Blocks.STONE);
        adult.finishSong();
        helper.assertTrue(chick.sing()>0&&farther.sing()==0&&hidden.sing()==0,"nearest visible chick answers");
        adult.finishSong();
        helper.assertTrue(farther.sing()==0,"one answer per adult");
        other.flushed();
        helper.assertTrue(chick.crouching()&&chick.sing()==0,"takeoff interrupts reply");
        helper.succeed();
    }

    @GameTest
    public void hurtOrAirborneChickImmediatelyGetsUp(GameTestHelper helper) {
        var adult=bird(helper,1,1,false);
        var hurt=bird(helper,2,1,true);
        var falls=bird(helper,3,1,true);
        adult.flushed();
        helper.assertTrue(hurt.crouching()&&falls.crouching(),"both saw the takeoff");
        hurt.hurtTime=5;
        falls.setOnGround(false);
        hurt.tickOwn();
        falls.tickOwn();
        helper.assertTrue(!hurt.crouching()&&!falls.crouching(),"free to move");
        helper.succeed();
    }
}
