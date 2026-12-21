package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.StripBerriesGoal;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.Year;
import org.realisticworldgen.planet.season.SeasonCalendar;

import java.util.List;

public class BearBerryGameTests {
    private static final List<EntityType<BrownBear>> SPECIES=List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR);

    /** Give vanilla enough horizontal movement to trigger the thorns. Slowing affects the next move. */
    private static double cross(ServerLevel level,BlockPos pos,LivingEntity animal) {
        var start=Vec3.atBottomCenterOf(pos);
        animal.snapTo(start);
        animal.setOldPosAndRot(start.add(-.25,0,0),0,0);
        level.getBlockState(pos).entityInside(level,pos,animal,InsideBlockEffectApplier.NOOP,true);
        animal.move(MoverType.SELF,new Vec3(.25,0,0));
        return animal.getX()-start.x;
    }

    @GameTest
    public void companionsRinseBerryPawsOnlyOnContact(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        var water=at.east().below();
        level.setBlockAndUpdate(at.below(),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(water,Blocks.WATER.defaultBlockState());
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(at.west()));
        for(var type:SPECIES) for(boolean blocked:new boolean[]{false,true}) {
            var bear=type.create(level,EntitySpawnReason.COMMAND);
            bear.snapTo(Vec3.atBottomCenterOf(at));
            bear.setOnGround(true);
            bear.tame(owner);
            bear.makeStuckInBlock(Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,3),Vec3.ZERO);
            var rinse=bear.getGoalSelector().getAvailableGoals().stream()
                    .filter(w->w.getGoal() instanceof BrownBear.RinsePawsGoal).findFirst().orElseThrow();
            helper.assertTrue(rinse.canUse(),"ripe berry stains by open water");
            rinse.start();
            for(int t=1;t<BrownBear.RinsePawsGoal.CONTACT;t++) rinse.tick();
            helper.assertTrue(bear.hasBerryPaws()&&bear.phase()>0,"still stained during the reach");
            if(blocked) level.setBlockAndUpdate(water.above(),Blocks.STONE.defaultBlockState());
            rinse.tick();
            helper.assertTrue(bear.hasBerryPaws()==blocked,"only an unobstructed dip rinses the paws");
            helper.assertTrue(level.getBlockState(water).is(Blocks.WATER),"source remains");
            rinse.stop();
            level.setBlockAndUpdate(water.above(),Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void bushContactOnlyStainsPawsWhenFruiting(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(3,3,3));
        level.setBlockAndUpdate(pos.below(),Blocks.DIRT.defaultBlockState());
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        for(int age=0;age<=3;age++) {
            var bush=Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,age);
            level.setBlockAndUpdate(pos,bush);
            for(var type:SPECIES) for(boolean baby:new boolean[]{false,true}) for(boolean tame:new boolean[]{false,true}) {
                var bear=type.create(level,EntitySpawnReason.COMMAND);
                bear.setBaby(baby);
                if(tame) bear.tame(owner);
                float health=bear.getHealth();
                helper.assertTrue(Math.abs(cross(level,pos,bear)-.25)<1e-5&&bear.getHealth()==health,"no slowdown or thorns");
                helper.assertTrue(bear.hasBerryPaws()==(age>=2)&&!bear.hasBerryFace(),"walking through bush age "+age);
                helper.assertTrue(level.getBlockState(pos)==bush,"contact never harvests");
            }
        }
        var cow=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);
        float health=cow.getHealth();
        helper.assertTrue(cross(level,pos,cow)<.24&&cow.getHealth()<health,"vanilla cow still slowed and scratched");
        level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest
    public void ripeBushAtTheBearsFeetComesFirst(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(3,3,3));
        var full=Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,3);
        for(var site:List.of(pos,pos.north())) {
            level.setBlockAndUpdate(site.below(),Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(site,full);
        }
        var bear=BrownBearContent.BROWN_BEAR.create(level,EntitySpawnReason.COMMAND);
        bear.snapTo(Vec3.atBottomCenterOf(pos));
        var goal=new StripBerriesGoal(bear,bear,1,()->true,age->{});
        helper.assertTrue(goal.canUse(),"ripe patch available");
        goal.start();
        for(int tick=0;tick<StripBerriesGoal.STRIP_TICKS;tick++) goal.tick();
        helper.assertTrue(level.getBlockState(pos)==full.setValue(SweetBerryBushBlock.AGE,1)
                &&level.getBlockState(pos.north())==full,"pick the bush underfoot first");
        goal.stop();
        helper.succeed();
    }

    @GameTest
    public void unreachableBerriesDoNotBlockTheNextBush(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,2,3));
        var high=at.west().above(3);
        var low=at.east();
        var full=Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,3);
        for(var pos:List.of(at,high,low)) level.setBlockAndUpdate(pos.below(),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(high,full);
        var bear=BrownBearContent.BLACK_BEAR.create(level,EntitySpawnReason.COMMAND);
        bear.snapTo(Vec3.atBottomCenterOf(at));
        int[] fruit={0};
        var goal=new StripBerriesGoal(bear,bear,1,()->true,age->fruit[0]+=age);
        helper.assertTrue(goal.canUse(),"fruit on the ledge");
        goal.start();
        for(int i=0;i<StripBerriesGoal.WALK_LIMIT;i++) {
            bear.tickCount++;
            goal.tick();
        }
        helper.assertFalse(goal.canContinueToUse()||fruit[0]!=0,"failed approach earns nothing");
        goal.stop();
        level.setBlockAndUpdate(low,full);
        boolean found=false;
        for(int i=0;i<StripBerriesGoal.LOOK_EVERY&&!found;i++) {
            bear.tickCount+=3;
            found=goal.canUse();
        }
        helper.assertTrue(found,"other fruit available on the next search");
        goal.start();
        for(int i=0;i<StripBerriesGoal.STRIP_TICKS;i++) goal.tick();
        helper.assertTrue(fruit[0]==3&&level.getBlockState(high)==full
                &&level.getBlockState(low)==full.setValue(SweetBerryBushBlock.AGE,1),"only reachable berries eaten");
        goal.stop();
        helper.succeed();
    }

    @GameTest
    public void aNewStoneCornerProtectsTheFruit(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(3,3,3));
        var full=Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,3);
        level.setBlockAndUpdate(pos.below(),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(pos,full);
        for(var type:SPECIES) {
            var bear=type.create(level,EntitySpawnReason.COMMAND);
            bear.snapTo(Vec3.atBottomCenterOf(pos.west().north()).add(.015,0,0));
            int[] fruit={0};
            var goal=new StripBerriesGoal(bear,bear,1,()->true,age->fruit[0]+=age);
            helper.assertTrue(goal.canUse(),"ripe bush visible");
            goal.start();
            for(int tick=1;tick<StripBerriesGoal.STRIP_TICKS;tick++) goal.tick();
            for(var side:List.of(pos.west(),pos.north())) level.setBlockAndUpdate(side,Blocks.STONE.defaultBlockState());
            goal.tick();
            helper.assertTrue(fruit[0]==0&&level.getBlockState(pos)==full,"no bite through a sealed corner");
            goal.stop();
            for(var side:List.of(pos.west(),pos.north())) level.setBlockAndUpdate(side,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void onlySuccessfulWildHarvestStainsFaceAndPaws(GameTestHelper helper) {
        var level=helper.getLevel();
        var pos=helper.absolutePos(new BlockPos(3,3,3));
        level.setBlockAndUpdate(pos.below(),Blocks.DIRT.defaultBlockState());
        var rules=level.getGameRules();
        boolean griefing=rules.get(GameRules.MOB_GRIEFING);
        // Standalone wildlife uses vanilla time without the planet calendar service.
        boolean planet=Seasons.serviceEnabled();
        long before=level.getDefaultClockTime();
        var prior=planet?Seasons.snapshotOf(level):null;
        try {
            long autumn=Year.TICKS*(Seasons.seasonLatitude(level,pos.west())<0?1:5)/8;
            if(planet) Seasons.install(level.dimension(),new Seasons.Snapshot(autumn,0,SeasonCalendar.identity()));
            else level.clockManager().setTotalTicks(level.dimensionType().defaultClock().orElseThrow(),autumn);
            for(var type:SPECIES) for(boolean allow:new boolean[]{false,true}) {
                var bush=Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,3);
                level.setBlockAndUpdate(pos,bush);
                var bear=type.create(level,EntitySpawnReason.COMMAND);
                var food=new CompoundTag();
                food.putFloat("Belly",.1F);
                food.putBoolean("Foraging",true);
                bear.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),food));
                bear.snapTo(Vec3.atBottomCenterOf(pos.west()));
                var goal=bear.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                        .filter(StripBerriesGoal.class::isInstance).findFirst().orElseThrow();
                rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
                helper.assertTrue(goal.canUse(),"hungry bear found autumn berries");
                goal.start();
                for(int tick=1;tick<StripBerriesGoal.STRIP_TICKS;tick++) goal.tick();
                helper.assertFalse(bear.hasBerryFace()||bear.hasBerryPaws(),"no early reward");
                rules.set(GameRules.MOB_GRIEFING,allow,level.getServer());
                goal.tick();
                helper.assertTrue(bear.hasBerryFace()==allow&&bear.hasBerryPaws()==allow,"successful bite only");
                helper.assertTrue(level.getBlockState(pos)==bush.setValue(SweetBerryBushBlock.AGE,allow?1:3),
                        "bush regrows or is protected");
                goal.stop();
            }
        } finally {
            if(planet) Seasons.install(level.dimension(),prior);
            else level.clockManager().setTotalTicks(level.dimensionType().defaultClock().orElseThrow(),before);
            rules.set(GameRules.MOB_GRIEFING,griefing,level.getServer());
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }
}
