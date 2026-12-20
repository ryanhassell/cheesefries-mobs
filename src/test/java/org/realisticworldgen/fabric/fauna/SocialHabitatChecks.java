package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Tell;

/** Independent scenarios for a Fabric GameTest world. Each public check takes its own helper. */
public final class SocialHabitatChecks {
    private SocialHabitatChecks() {}

    private static ServerPlayer visitor(GameTestHelper helper) {
        var player=helper.makeMockServerPlayerInLevel();
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,2,3))));
        return player;
    }

    public static void giraffeLosesDepartedPlayer(GameTestHelper helper) {kick(helper,"depart");}
    public static void giraffeLosesRemovedPlayer(GameTestHelper helper) {kick(helper,"remove");}
    public static void giraffeKeepsNewProvoker(GameTestHelper helper) {kick(helper,"replace");}
    public static void giraffeKicksNearbyAttacker(GameTestHelper helper) {kick(helper,"stay");}

    private static void kick(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var player=change.equals("depart")?helper.makeMockServerPlayer(GameType.SURVIVAL):helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,2,3))));
        var giraffe=GiraffeContent.GIRAFFE.create(level,EntitySpawnReason.COMMAND);
        giraffe.snapTo(player.position().add(2,0,0));
        giraffe.provoke(player);
        var goal=new GiraffeKickGoal(giraffe);
        boolean ready=false;
        for(int i=0;i<5&&!ready;i++)ready=goal.canUse();
        helper.assertTrue(ready,"adult giraffe responding to "+player.gameMode()+" attacker on "+level.getDifficulty());
        goal.start();
        try {
            for(int i=1;i<Tell.MIN;i++)goal.tick();
            var other=helper.makeMockPlayer(GameType.SURVIVAL);
            switch(change) {
                // Keep coordinates fixed to isolate the level check after a portal transfer.
                case "depart"->{
                    player.setPermanentlyInvulnerable(true);
                    ((ServerPlayer)player).setServerLevel(level.getServer().getLevel(Level.NETHER));
                }
                case "remove"->player.discard();
                case "replace"->giraffe.provoke(other);
                case "stay"->{}
                default->throw new IllegalArgumentException(change);
            }
            goal.tick();
            goal.stop();
            goal.stop();
            if(change.equals("replace"))helper.assertTrue(giraffe.provoker()==other,"second attacker retained");
            helper.assertTrue((giraffe.kickValue()<0)==change.equals("stay"),"only kick the original attacker still here");
        } finally {
            if(player.level()!=level)((ServerPlayer)player).setServerLevel(level);
        }
        helper.succeed();
    }

    public static void sableLosesDepartedVisitor(GameTestHelper helper) {follow(helper,"depart");}
    public static void sableLosesRemovedVisitor(GameTestHelper helper) {follow(helper,"remove");}
    public static void sableFollowsLatestFriend(GameTestHelper helper) {follow(helper,"replace");}
    public static void sableResumesTrustAfterReload(GameTestHelper helper) {follow(helper,"reload");}
    public static void sableKeepsFeedIntervalAfterReload(GameTestHelper helper) {follow(helper,"feed");}
    public static void sableFollowsNearbyFriend(GameTestHelper helper) {follow(helper,"stay");}

    private static void follow(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var player=visitor(helper);
        var sable=SmallFaunaContent.SABLE.create(level,EntitySpawnReason.COMMAND);
        sable.snapTo(player.position().add(5,0,0));
        var now=level.getGameTime();
        for(int i=Sable.TRUST_FULL-1;i>=0;i--)sable.trusted(player.getUUID(),now-i*Sable.FEED_GAP);
        if(change.equals("reload")||change.equals("feed")) {
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            helper.assertTrue(sable.save(out),"trusted sable saved");
            var in=TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult());
            sable=(Sable)EntityType.loadEntityRecursive(in,level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
            helper.assertTrue(sable.trustOf(player)==Sable.TRUST_FULL,"trust retained");
            if(change.equals("feed")) {
                var berries=new ItemStack(Items.SWEET_BERRIES,2);
                var giver=helper.makeMockPlayer(GameType.SURVIVAL);
                giver.setItemInHand(InteractionHand.MAIN_HAND,berries);
                sable.mobInteract(giver,InteractionHand.MAIN_HAND);
                helper.assertTrue(berries.getCount()==2,"reload cannot skip the feeding interval");
                helper.succeed();
                return;
            }
        }
        var goal=new SableGoals.FollowTrusted(sable);
        helper.assertTrue(goal.canUse(),"recent trusted visitor followed");
        goal.start();
        try {
            switch(change) {
                case "depart"->player.setServerLevel(level.getServer().getLevel(Level.NETHER));
                case "remove"->player.discard();
                case "replace"->{
                    var next=helper.makeMockPlayer(GameType.SURVIVAL);
                    for(int i=0;i<Sable.TRUST_FULL;i++)sable.trusted(next.getUUID(),now);
                }
                case "stay","reload"->{}
                default->throw new IllegalArgumentException(change);
            }
            goal.tick();
            boolean following=change.equals("stay")||change.equals("reload");
            helper.assertTrue(goal.canContinueToUse()==following,"only follow the current friend in this level");
            if(!following) {
                helper.assertTrue(sable.getNavigation().isDone(),"obsolete path stopped");
                helper.assertFalse(sable.getLookControl().isLookingAtTarget(),"no new look at the former visitor");
            }
        } finally {
            goal.stop();
            if(player.level()!=level)player.setServerLevel(level);
        }
        helper.succeed();
    }
}
