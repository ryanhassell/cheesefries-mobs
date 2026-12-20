package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.WoodlandLife;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.StalkGoal;

final class PredatorChecks {
    private PredatorChecks() {}

    static void hyenas(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        var clan=new Hyena[change.equals("share")?4:1];
        try {
            for(int i=0;i<clan.length;i++) {
                var h=clan[i]=HyenaContent.TYPE.create(level,EntitySpawnReason.NATURAL);
                h.snapTo(Vec3.atBottomCenterOf(at).add(i*.3,0,0));
                h.setHealth(8);
                helper.assertTrue(level.addFreshEntity(h),"clan member present");
            }
            Hyena.lionKill(level,at);
            for(var h:clan) {
                var selector=h.getGoalSelector();
                selector.tick();
                for(int i=1;i<31;i++)selector.tickRunningGoals(false);
                helper.assertTrue(h.work()==Hyena.Work.BITE&&h.getHealth()==8,"one tick left to chew");
            }
            var first=clan[0];
            if(change.equals("leash"))first.setLeashedTo(helper.makeMockPlayer(GameType.SURVIVAL),false);
            int fed=0;
            for(var h:clan) {
                h.getGoalSelector().tickRunningGoals(false);
                if(h.getHealth()==12)fed++;
            }
            int expected=change.equals("leash")?0:Math.min(3,clan.length);
            helper.assertTrue(fed==expected,"expected "+expected+" portions, got "+fed);
            if(change.equals("reload")) {
                var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                helper.assertTrue(first.save(out),"fed hyena saved");
                first.discard();
                var in=TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult());
                var copy=clan[0]=(Hyena)EntityType.loadEntityRecursive(in,level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
                helper.assertTrue(level.addFreshEntity(copy),"fed hyena reloaded");
                Hyena.lionKill(level,at);
                copy.getGoalSelector().tick();
                for(int i=1;i<32;i++) copy.getGoalSelector().tickRunningGoals(false);
                helper.assertTrue(copy.getHealth()==12,"no second meal after reload");
            }
        } finally {for(var h:clan)if(h!=null)h.discard();}
        helper.succeed();
    }

    static <T extends Mob & Mind.Holder> void hungry(T hunter) {
        var data=new CompoundTag();
        var mind=new CompoundTag();
        mind.putFloat("Hunger",1);
        mind.putFloat("Thirst",0);
        mind.putFloat("Fatigue",0);
        data.put("Mind",mind);
        hunter.mind().load(TagValueInput.create(ProblemReporter.DISCARDING,hunter.level().registryAccess(),data));
        for(int i=0;i<40;i++) {hunter.tickCount++;hunter.mind().tick(hunter);}
    }

    static void sable(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        var hunter=SmallFaunaContent.SABLE.create(level,EntitySpawnReason.COMMAND);
        hunter.snapTo(Vec3.atBottomCenterOf(at));
        hungry(hunter);
        var squirrel=WoodlandLife.SQUIRREL.create(level,EntitySpawnReason.NATURAL);
        squirrel.snapTo(Vec3.atBottomCenterOf(at.east()));
        helper.assertTrue(level.addFreshEntity(squirrel),"squirrel present");
        try {
            // Exercise the actual prey selector independently of the time of day.
            var hunt=new SableGoals.Hunt(hunter);
            if(change.equals("kept")) {
                squirrel.setPersistenceRequired();
                helper.assertFalse(hunt.stalk().canUse(),"kept squirrel skipped at selection");
            } else {
                helper.assertTrue(hunt.stalk().canUse()&&hunt.stalk().quarry()==squirrel,"wild squirrel selected");
                hunt.start();
                for(int i=0;i<11;i++)hunt.tick();
                float health=squirrel.getHealth();
                switch(change) {
                    case "name"->squirrel.setCustomName(Component.literal("Hazel"));
                    case "leash"->squirrel.setLeashedTo(helper.makeMockPlayer(GameType.SURVIVAL),false);
                    case "wild"->{}
                    default->throw new IllegalArgumentException(change);
                }
                hunt.tick();
                if(change.equals("wild"))helper.assertTrue(squirrel.getHealth()<health,"wild prey bitten");
                else {
                    helper.assertTrue(squirrel.getHealth()==health,"protection before the bite spared the squirrel");
                    helper.assertFalse(hunt.canContinueToUse(),"pursuit ended");
                }
                hunt.stop();
            }
        } finally {squirrel.discard();}
        helper.succeed();
    }

    static void lynx(GameTestHelper helper,boolean afterKill) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        for(var pos:BlockPos.betweenClosed(at.offset(-2,0,-2),at.offset(2,0,2))) {
            level.setBlockAndUpdate(pos.below(),Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(pos,Blocks.FERN.defaultBlockState());
        }
        var cat=LynxContent.LYNX.create(level,EntitySpawnReason.COMMAND);
        cat.snapTo(Vec3.atBottomCenterOf(at));
        cat.getRandom().setSeed(42);
        hungry(cat);
        var rabbit=EntityTypes.RABBIT.create(level,EntitySpawnReason.NATURAL);
        rabbit.snapTo(Vec3.atBottomCenterOf(at.east()));
        rabbit.setHealth(1);
        var food=new ItemEntity(level,cat.getX(),cat.getY(),cat.getZ(),new ItemStack(Items.RABBIT,8));
        var earlier=new ItemEntity(level,rabbit.getX(),rabbit.getY(),rabbit.getZ(),new ItemStack(Items.RABBIT));
        food.setThrower(helper.makeMockPlayer(GameType.SURVIVAL));
        food.setPickUpDelay(40);
        var hunt=new LynxGoals.Hunt(cat);
        helper.assertTrue(level.addFreshEntity(rabbit),"rabbit present");
        try {
            helper.assertTrue(hunt.canUse(),"lynx hungry");
            hunt.start();
            hunt.tick();
            helper.assertTrue(hunt.stalk().quarry()==rabbit,"rabbit selected from cover");
            helper.assertTrue(level.addFreshEntity(earlier),"identical earlier drop at rabbit's feet");
            if(!afterKill)helper.assertTrue(level.addFreshEntity(food),"player stack before bite");
            for(int i=0;i<12;i++)hunt.tick();
            helper.assertTrue(hunt.stalk().stage()==StalkGoal.Stage.EAT,"rabbit killed");
            if(afterKill)helper.assertTrue(level.addFreshEntity(food),"player stack during meal");
            for(int i=0;i<20;i++) {cat.tickCount++;hunt.tick();}
            helper.assertTrue(food.isAlive()&&food.getItem().getCount()==8,"player keeps all eight raw rabbits");
            helper.assertTrue(earlier.isAlive(),"preexisting loose rabbit preserved");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class,cat.getBoundingBox().inflate(2),
                    i->i!=food&&i!=earlier&&i.getItem().is(Items.RABBIT)).isEmpty(),"no loose raw meat left from kill");
        } finally {hunt.stop();rabbit.discard();food.discard();earlier.discard();}
        helper.succeed();
    }
}
