package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class WalrusShelterGameTests {
    @GameTest
    public void walrusFloeNeedsWaterBelowAndRoomAbove(GameTestHelper helper) {
        var level=helper.getLevel();
        var feet=helper.absolutePos(new BlockPos(3,3,3));
        var floor=feet.below();
        var below=floor.below();
        var oldWater=level.getBlockState(below);
        var oldFloor=level.getBlockState(floor);
        var oldFeet=level.getBlockState(feet);
        var oldHead=level.getBlockState(feet.above());
        var type=PackIceLife.WALRUS;
        try {
            level.setBlock(feet.above(),Blocks.AIR.defaultBlockState(),18);
            level.setBlock(feet,Blocks.AIR.defaultBlockState(),18);
            level.setBlock(floor,Blocks.ICE.defaultBlockState(),18);
            level.setBlock(below,Blocks.WATER.defaultBlockState(),18);
            helper.assertTrue(SpawnPlacements.isSpawnPositionOk(type,level,feet),"open sea ice over water");
            level.setBlock(feet.above(),Blocks.STONE.defaultBlockState(),18);
            helper.assertTrue(!SpawnPlacements.isSpawnPositionOk(type,level,feet),"no headroom");
            level.setBlock(feet.above(),Blocks.AIR.defaultBlockState(),18);
            level.setBlock(feet,Blocks.WATER.defaultBlockState(),18);
            helper.assertTrue(!SpawnPlacements.isSpawnPositionOk(type,level,feet),"submerged floe");
            level.setBlock(feet,Blocks.AIR.defaultBlockState(),18);
            level.setBlock(floor,Blocks.BRITTLE_ICE.defaultBlockState(),18);
            helper.assertTrue(!SpawnPlacements.isSpawnPositionOk(type,level,feet),"fragile lid");
            level.setBlock(floor,Blocks.ICE.defaultBlockState(),18);
            level.setBlock(below,Blocks.AIR.defaultBlockState(),18);
            helper.assertTrue(!SpawnPlacements.isSpawnPositionOk(type,level,feet),"unsupported ice");
            level.setBlock(floor,Blocks.GRAVEL.defaultBlockState(),18);
            level.setBlock(below,Blocks.STONE.defaultBlockState(),18);
            helper.assertTrue(SpawnPlacements.isSpawnPositionOk(type,level,feet),"ordinary beach");
        } finally {
            level.setBlock(below,oldWater,18);
            level.setBlock(floor,oldFloor,18);
            level.setBlock(feet,oldFeet,18);
            level.setBlock(feet.above(),oldHead,18);
        }
        helper.succeed();
    }

    private static final class Beach implements AutoCloseable {
        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos ground;
        final Vec3 spot;
        final Walrus cow,calf;
        final int side;

        Beach(GameTestHelper helper,int height,Block floor,int side) {
            this.helper=helper;
            this.side=side;
            level=helper.getLevel();
            ground=helper.absolutePos(new BlockPos(3,height,3));
            for(var p:BlockPos.betweenClosed(ground.offset(-6,0,-6),ground.offset(6,0,6)))
                level.setBlock(p,floor.defaultBlockState(),18);
            spot=Vec3.atBottomCenterOf(ground.above());
            cow=add(false,0,0);
            calf=add(true,side*3.2,-2.1);
        }
        Walrus add(boolean baby,double x,double z) {
            var animal=PackIceLife.WALRUS.create(level,EntitySpawnReason.COMMAND);
            animal.setSilent(true);
            animal.setBaby(baby);
            UUID id=animal.getUUID();
            animal.setUUID(new UUID(id.getMostSignificantBits(),id.getLeastSignificantBits()|1L));
            animal.snapTo(spot.add(x,0,z));
            animal.setYRot(0);
            animal.yBodyRot=animal.yHeadRot=0;
            animal.setDeltaMovement(new Vec3(0,-.078,0));
            animal.setOnGround(true);
            level.addFreshEntity(animal);
            return animal;
        }
        void tick(Walrus animal) {animal.tickCount++;animal.tick();}
        void step() {
            tick(side>0?calf:cow);
            tick(side>0?cow:calf);
        }
        void settle() {
            helper.assertTrue(calf.motherOf()==cow&&calf.getAgeScale()==.5F,"real calf and mother");
            boolean seen=false;
            for(int i=0;i<WalrusShelter.APPROACH+10&&!calf.sheltering();i++) {
                var pos=calf.position();
                step();
                seen|=calf.shelter().paired();
                helper.assertTrue(calf.distanceToSqr(pos)<.0484,"continuous approach");
                helper.assertTrue(calf.getZ()<cow.getZ(),"behind the tusks");
                if(calf.getZ()-spot.z> -1.7) helper.assertTrue(net.minecraft.util.Mth.degreesDifferenceAbs(calf.yBodyRot,0)<28,
                        "approach parallel, no spin at the flank "+calf.yBodyRot);
            }
            helper.assertTrue(seen&&calf.sheltering()&&cow.sheltering(),"settled "+seen+" offset "+calf.position().subtract(spot)
                    +" mother "+cow.position().subtract(spot)+" yaw "+calf.yBodyRot+"/"+cow.yBodyRot+" "+calf.activity());
        }
        void released() {
            helper.assertTrue(!cow.shelter().paired()&&!calf.shelter().paired(),"both released");
            helper.assertTrue(!cow.sheltering()&&!calf.sheltering(),"both poses cleared");
        }
        @Override public void close() {
            cow.discard();calf.discard();
            for(var p:BlockPos.betweenClosed(ground.offset(-6,-1,-6),ground.offset(6,1,6)))
                level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        }
    }

    @GameTest
    public void walkInRestAndReturnToTheHeap(GameTestHelper helper) {
        for(int side:new int[]{1,-1}) try(var b=new Beach(helper,62,side>0?Blocks.SAND:Blocks.PACKED_ICE,side)) {
            b.settle();
            var intended=b.spot.add(side*WalrusShelter.SIDE,0,-WalrusShelter.BACK);
            for(int i=0;i<WalrusShelter.REST-1;i++) {
                helper.assertTrue(b.calf.sheltering()&&b.cow.sheltering(),"hold "+i);
                helper.assertTrue(b.cow.working()==Walrus.Work.HAUL&&b.calf.working()==Walrus.Work.HAUL,"undisturbed haul-out");
                helper.assertTrue(b.cow.distanceToSqr(b.spot)<.02&&b.calf.distanceToSqr(intended)<.02,"rest at flank "+b.calf.position().subtract(b.spot));
                helper.assertTrue(net.minecraft.util.Mth.degreesDifferenceAbs(b.calf.yBodyRot,b.cow.yBodyRot)<8,"parallel at rest");
                b.step();
            }
            b.step();
            b.released();
            for(int i=0;i<30;i++) {b.step();b.released();}
        }
        helper.succeed();
    }

    @GameTest
    public void interruptionsFreeMotherAndCalf(GameTestHelper helper) {
        for(int i=0;i<7;i++) try(var b=new Beach(helper,94,Blocks.STONE,1)) {
            b.settle();
            switch(i) {
                case 0->b.cow.hurtServer(b.level,b.cow.damageSources().generic(),1);
                case 1->b.calf.setBaby(false);
                case 2->b.cow.discard();
                case 3->b.cow.snapTo(b.spot.add(-1,0,0));
                case 4->b.calf.setNoAi(true);
                case 5->b.level.setBlock(b.calf.blockPosition(),Blocks.WATER.defaultBlockState(),18);
                case 6->{for(int j=0;j<6;j++) b.tick(b.cow);}
            }
            if(i>=3&&i<=5) b.step();
            b.released();
        }
        helper.succeed();
    }

    @GameTest
    public void noWalkThroughAWallOrOverAChannel(GameTestHelper helper) {
        for(int i=0;i<4;i++) try(var b=new Beach(helper,126,Blocks.STONE,1)) {
            var at=b.ground.offset(2,0,-1);
            if(i==0) b.level.setBlock(at.above(),Blocks.STONE.defaultBlockState(),18);
            if(i==1) b.level.setBlock(at,Blocks.WATER.defaultBlockState(),18);
            if(i==2) b.level.setBlock(at,Blocks.MAGMA_BLOCK.defaultBlockState(),18);
            if(i==3) b.calf.snapTo(b.spot.add(1.5,0,1.2));
            helper.assertFalse(b.calf.shelter().canUse(),"blocked route "+i);
            b.released();
        }
        helper.succeed();
    }

    @GameTest
    public void noCrowdingAnOccupiedFlankOrUsingABull(GameTestHelper helper) {
        try(var b=new Beach(helper,190,Blocks.STONE,1)) {
            var sibling=b.add(true,-2.8,-2);
            try {
                b.step();
                helper.assertTrue(b.calf.shelter().paired(),"first calf holds the berth");
                helper.assertFalse(sibling.shelter().canUse(),"only one calf at a time");
                sibling.snapTo(b.spot.add(2,0,-2));
                b.step();
                b.released();
            } finally {sibling.discard();}
        }
        try(var b=new Beach(helper,190,Blocks.STONE,1)) {
            b.cow.discard();
            var bull=PackIceLife.WALRUS.create(b.level,EntitySpawnReason.COMMAND);
            var id=bull.getUUID();
            bull.setUUID(new UUID(id.getMostSignificantBits(),id.getLeastSignificantBits()&~1L));
            bull.snapTo(b.spot);
            bull.setOnGround(true);
            b.level.addFreshEntity(bull);
            try {
                helper.assertTrue(b.calf.motherOf()==bull&&bull.bull(),"nearest grown walrus is a bull");
                helper.assertFalse(b.calf.shelter().canUse(),"leave bulls free to spar");
            } finally {bull.discard();}
        }
        helper.succeed();
    }

    @GameTest
    public void polarBearBreaksUpARestingPair(GameTestHelper helper) {
        try(var b=new Beach(helper,222,Blocks.STONE,1)) {
            b.settle();
            for(var p:BlockPos.betweenClosed(b.ground.offset(-6,-1,3),b.ground.offset(6,0,6)))
                b.level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            var bear=EntityTypes.POLAR_BEAR.create(b.level,EntitySpawnReason.COMMAND);
            bear.setNoAi(true);
            bear.snapTo(b.spot.add(0,0,-5));
            b.level.addFreshEntity(bear);
            try {
                for(int i=0;i<40&&b.calf.sheltering();i++) b.step();
                b.released();
                helper.assertTrue(b.calf.startled()==bear||b.cow.startled()==bear,"herd warned about a real bear");
                helper.assertTrue(b.calf.working()==Walrus.Work.FLEE||b.cow.working()==Walrus.Work.FLEE,
                        "a route to water has priority");
            } finally {bear.discard();}
        }
        helper.succeed();
    }

    @GameTest
    public void aHungryOrCourtingMotherDoesNotSettle(GameTestHelper helper) {
        for(boolean hungry:new boolean[]{false,true}) try(var b=new Beach(helper,254,Blocks.STONE,1)) {
            if(hungry) {
                var saved=new net.minecraft.nbt.CompoundTag();
                saved.putInt("Fed",Walrus.HUNGRY_AT-1);
                saved.putBoolean("Foraging",true);
                b.cow.readAdditionalSaveData(net.minecraft.world.level.storage.TagValueInput.create(
                        net.minecraft.util.ProblemReporter.DISCARDING,b.level.registryAccess(),saved));
            } else b.cow.setInLove(null);
            helper.assertFalse(b.calf.shelter().canUse(),"leave the mother free");
            b.released();
        }
        helper.succeed();
    }

    @GameTest
    public void aHerdAlarmCancelsTheApproach(GameTestHelper helper) {
        try(var b=new Beach(helper,158,Blocks.STONE,1)) {
            var bear=EntityTypes.POLAR_BEAR.create(b.level,EntitySpawnReason.COMMAND);
            b.step();
            helper.assertTrue(b.cow.shelter().paired()&&!b.calf.sheltering(),"approaching");
            b.cow.startle(bear);
            b.released();
            helper.assertTrue(b.cow.startled()==bear,"held threat");
            bear.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void calfRemembersAbsentMotherThroughSaveAndFosterCare(GameTestHelper helper) {
        try(var b=new Beach(helper,30,Blocks.PACKED_ICE,1)) {
            var registries=b.level.registryAccess();
            var mother=PackIceLife.WALRUS.create(b.level,EntitySpawnReason.LOAD);
            var id=mother.getUUID();
            mother.setUUID(new UUID(id.getMostSignificantBits(),id.getLeastSignificantBits()|1L));
            mother.snapTo(b.spot.add(-3,0,-2));
            // The mother is still untracked when the calf loads beside another adult.
            var initial=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,registries);
            b.calf.addAdditionalSaveData(initial);
            initial.putString("Mother",mother.getUUID().toString());
            b.calf.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,registries,initial.buildResult()));
            helper.assertTrue(b.calf.motherOf()==null,"wait for the missing parent before seeking care");
            b.calf.tickCount+=21;
            helper.assertTrue(b.calf.motherOf()==b.cow,"accept a nearby caregiver");
            var saved=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,registries);
            helper.assertTrue(b.calf.save(saved),"save during foster care");
            b.calf.discard();
            var input=TagValueInput.create(ProblemReporter.DISCARDING,registries,saved.buildResult());
            var child=(Walrus)EntityType.loadEntityRecursive(input,b.level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
            try {
                helper.assertTrue(child.isBaby()&&child.motherOf()==null,"wait again after reload");
                child.tickCount+=21;
                helper.assertTrue(child.motherOf()==b.cow,"nearby adult can help after reload");
                helper.assertTrue(b.level.addFreshEntity(mother),"track returning mother");
                helper.assertTrue(child.motherOf()==mother,"rejoin the saved mother even when the caregiver is closer");
                mother.discard();
                helper.assertTrue(child.motherOf()==b.cow,"adoption still works after permanent loss");
            } finally {
                child.discard();
                mother.discard();
            }
        }
        helper.succeed();
    }
}
