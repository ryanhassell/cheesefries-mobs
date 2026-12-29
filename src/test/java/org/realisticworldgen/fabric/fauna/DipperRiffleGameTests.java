package org.realisticworldgen.fabric.fauna;

import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

/** The same stone loses its attraction if its shallow feeding spot freezes or dries up. */
public class DipperRiffleGameTests {
    private static double score(Dipper bird,BlockPos stone) {
        return bird.perchWeight(new PerchFinder.Perch(stone,PerchFinder.Kind.ROCK_TOP,null,Vec3.atCenterOf(stone)));
    }

    @GameTest
    public void dipperBobsOnceAsItSettlesBesideItsRiffle(GameTestHelper h) {
        var level=h.getLevel();
        var stone=h.absolutePos(new BlockPos(3,18,3));
        var water=stone.east();
        var dry=stone.west(2);
        var cells=List.of(stone,dry,water.below(),water);
        for(var p:cells) h.assertTrue(level.getBlockState(p).isAir(),"clear fixture");
        var bird=DipperContent.DIPPER.create(level,EntitySpawnReason.NATURAL);
        var claims=Spots.Claims.of(level);
        var other=UUID.randomUUID();
        long now=level.getGameTime();
        try {
            for(var rock:List.of(stone,dry))level.setBlock(rock,Blocks.STONE.defaultBlockState(),18);
            level.setBlock(water.below(),Blocks.GRAVEL.defaultBlockState(),18);
            level.setBlock(water,Blocks.WATER.defaultBlockState(),18);
            h.assertTrue(Dipper.songHours(level.getDefaultClockTime()),"daylight");
            bird.snapTo(Vec3.atBottomCenterOf(stone.above()));
            bird.setOnGround(true);
            bird.setSongAtForTest(1000);
            bird.getRandom().setSeed(847);
            h.assertTrue(score(bird,stone)==0,"no territory");
            bird.setForageForTest(new DipperForage.Columns(List.of(water.above()),1));
            double wet=score(bird,stone),bank=score(bird,dry);
            var random=RandomSource.create(847);
            int picks=0;
            for(int i=0;i<512;i++) {
                var picked=Spots.pick(random,List.of(stone,dry),p->p.equals(stone)?wet:bank,PerchFinder.TEMP);
                if(stone.equals(picked))picks++;
            }
            // Reserve the other perch to exercise the same real landing in both versions.
            h.assertTrue(claims.claim(dry,PerchFinder.CLAIM,other,1,now),"neighbour held");
            var perch=bird.goalsForTest().stream().filter(g->g.getClass().getSimpleName().equals("PerchGoal"))
                    .findFirst().orElseThrow();
            h.assertTrue(perch.canUse(),"calm adult");
            perch.start();
            try {
                for(int i=0;i<48&&!bird.perched();i++) {
                    perch.tick();
                    // Finish the short hop at the chosen jittered point without running pathfinding.
                    var move=bird.getMoveControl();
                    if(move.hasWanted()) {
                        bird.snapTo(new Vec3(move.getWantedX(),move.getWantedY(),move.getWantedZ()));
                        bird.setOnGround(true);
                    }
                }
                h.assertTrue(bird.perched()&&bird.blockPosition().equals(stone.above())&&bird.onGround()
                        &&bird.perchAct()==PerchBird.Act.NONE,"settled on the free rock");
                bird.tickOwn();
                h.assertTrue(bird.perchAct()==PerchBird.Act.BOB&&bird.bob(.5F)>0,
                        "expected riffle landing bob, wet picks "+picks+"/512");
                h.assertTrue(bank==0&&picks>370&&picks<465&&bird.columnReads()==0,"soft preference only");
                bird.setAct(PerchBird.Act.NONE);
                bird.tickOwn();
                h.assertTrue(bird.perchAct()==PerchBird.Act.NONE,"no second landing bob while still perched");
                h.assertTrue(level.getBlockState(water).is(Blocks.WATER)&&level.getBlockState(water.below()).is(Blocks.GRAVEL)
                        &&claims.free(water.above(),DipperForage.CLAIM,other,1,now),"untouched water, bed and food claim");
                for(var cover:List.of(Blocks.ICE,Blocks.AIR)) {
                    level.setBlock(water,cover.defaultBlockState(),18);
                    h.assertTrue(score(bird,stone)==0,"lost wet edge");
                }
            } finally {perch.stop();}
            h.assertTrue(claims.free(stone,PerchFinder.CLAIM,other,1,now),"perch released");
        } finally {
            claims.release(dry,PerchFinder.CLAIM,other);
            bird.discard();
            for(var p:cells.reversed())level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }
}
