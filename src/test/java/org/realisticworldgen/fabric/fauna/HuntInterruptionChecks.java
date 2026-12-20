package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;

/** Independent scenarios for a temporary Fabric GameTest world. */
public final class HuntInterruptionChecks {
    private HuntInterruptionChecks() {}

    public static void foxGetsCreditOnSelectorStop(GameTestHelper helper) {fox(helper,"stop");}
    public static void foxGetsCreditOnRunningTick(GameTestHelper helper) {fox(helper,"kill");}
    public static void foxDoesNotEatUnloadedHare(GameTestHelper helper) {fox(helper,"unload");}
    public static void foxDoesNotEatAccidentalDeath(GameTestHelper helper) {fox(helper,"fall");}
    public static void foxPausesAfterTargetLoss(GameTestHelper helper) {fox(helper,"lost");}
    public static void foxPausesForNameTag(GameTestHelper helper) {fox(helper,"name");}
    public static void foxPausesWhenUnableToPursue(GameTestHelper helper) {fox(helper,"unable");}
    public static void foxKeepsReplacementTarget(GameTestHelper helper) {fox(helper,"other");}
    public static void foxEndsLongChase(GameTestHelper helper) {fox(helper,"timeout");}

    private static void fox(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,4,3)));
        var fox=EntityTypes.FOX.create(level,EntitySpawnReason.COMMAND);
        var hare=SnowshoeHareContent.SNOWSHOE_HARE.create(level,EntitySpawnReason.NATURAL);
        var other=EntityTypes.RABBIT.create(level,EntitySpawnReason.COMMAND);
        fox.snapTo(at);
        hare.snapTo(at.add(1,0,0));
        other.snapTo(at);
        boolean[] able={true};
        var hunt=new HareHuntGoal(fox,()->able[0]);
        helper.assertTrue(level.addFreshEntity(hare),"wild hare in range");
        try {
            helper.assertTrue(hunt.canUse()&&fox.getTarget()==hare,"fox selected hare");
            hunt.start();
            long now=level.getGameTime();
            switch(change) {
                case "kill","stop"->{
                    helper.assertTrue(hare.hurtServer(level,level.damageSources().mobAttack(fox),100)&&hare.isDeadOrDying(),"fox kill");
                    if(change.equals("stop"))fox.setTarget(null);
                }
                case "unload","fall"->{
                    helper.assertTrue(hare.hurtServer(level,level.damageSources().mobAttack(fox),1)&&hare.isAlive(),"nonfatal wound");
                    if(change.equals("unload"))hare.discard();
                    else helper.assertTrue(hare.hurtServer(level,level.damageSources().fall(),100)&&hare.isDeadOrDying(),"accidental death");
                }
                case "lost"->fox.setTarget(null);
                case "other"->fox.setTarget(other);
                case "name"->hare.setCustomName(Component.literal("Flake"));
                case "unable"->able[0]=false;
                case "timeout"->{for(int i=1;i<HareHuntGoal.CHASE_MAX;i++)hunt.tick();}
                default->throw new IllegalArgumentException(change);
            }
            if(change.equals("stop"))helper.assertFalse(hunt.canContinueToUse(),"selector ends chase");
            else {
                hunt.tick();
                helper.assertFalse(hunt.canContinueToUse(),"running tick ends chase");
            }
            hunt.stop();
            hunt.stop();
            helper.assertTrue(fox.getTarget()==(change.equals("other")?other:null),"release only the hare target");
            if(change.equals("kill")||change.equals("stop")) {
                long elapsed=hunt.satedUntil()-now;
                helper.assertTrue(elapsed>=HareHuntGoal.SATED_LEAST&&elapsed<=HareHuntGoal.SATED_MOST
                        &&hunt.breakUntil()==0,"fox gets one meal cooldown");
            } else helper.assertTrue(hunt.breakUntil()==now+HareHuntGoal.BREAK&&hunt.satedUntil()==0,
                    "lost chase gets a break and no meal");
        } finally {
            hunt.stop();
            if(!hare.isRemoved())hare.discard();
        }
        helper.succeed();
    }
}
