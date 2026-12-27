package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.season.FaunaClimate;
import org.realisticworldgen.planet.season.SeasonCalendar.Season;
import org.realisticworldgen.planet.season.SeasonLaws;

/** Only the local climate is scripted. No changes to the dimension calendar or the bear's movement. */
public final class BearWinterGameTests {
    private static final BlockPos HEAD=new BlockPos(1,2,3);
    private static final FaunaClimate.Reading WINTER=weather(Season.WINTER,SeasonLaws.TEMPERATE);
    private static final FaunaClimate.Reading SPRING=weather(Season.SPRING,SeasonLaws.TEMPERATE);

    private static FaunaClimate.Reading weather(Season season,byte mode) {
        double temp=season==Season.WINTER?-5:8;
        return new FaunaClimate.Reading((float)season.centre,season,false,temp,temp,temp,mode,7);
    }

    private static ServerPlayer.RespawnConfig spawn(Level level,BlockPos p) {
        return new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(),p,0,0),false);
    }

    private static final class Home implements AutoCloseable {
        final GameTestHelper h;
        final ServerPlayer owner;
        final BrownBear bear;
        final BlockPos head,foot;
        FaunaClimate.Reading local=WINTER;
        int reads;

        @SuppressWarnings("removal")
        Home(GameTestHelper h,boolean black) {
            this.h=h;
            var level=h.getLevel();
            for(int x=0;x<8;x++) for(int z=1;z<=6;z++) h.setBlock(x,1,z,Blocks.STONE);
            head=h.absolutePos(HEAD);
            foot=h.absolutePos(HEAD.south());
            var bed=Blocks.BED.blue().defaultBlockState().setValue(AbstractBedBlock.FACING,h.getAbsoluteDirection(Direction.NORTH));
            level.setBlock(foot,bed.setValue(AbstractBedBlock.PART,BedPart.FOOT),18);
            level.setBlock(head,bed.setValue(AbstractBedBlock.PART,BedPart.HEAD),18);
            intact();
            owner=h.makeMockServerPlayerInLevel();
            owner.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
            owner.setGameMode(GameType.SURVIVAL);
            owner.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,2,1))));
            owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            owner.setRespawnPosition(spawn(level,head),false);
            bear=(black?BrownBearContent.BLACK_BEAR:BrownBearContent.BROWN_BEAR).create(level,EntitySpawnReason.COMMAND);
            bear.snapTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(6,2,3))));
            bear.setOnGround(true); // The immediate route probe runs before the first physics tick.
            bear.tame(owner);
            h.assertTrue(level.addFreshEntity(bear)&&bear.getOwner()==owner,"registered owner and companion");
        }

        void intact() {
            for(var p:new BlockPos[]{head,foot}) {
                var state=h.getLevel().getBlockState(p);
                h.assertTrue(state.is(Blocks.BED.blue())&&!state.getValue(AbstractBedBlock.OCCUPIED)
                        &&state.getValue(AbstractBedBlock.PART)==(p.equals(head)?BedPart.HEAD:BedPart.FOOT)
                        &&state.getValue(AbstractBedBlock.FACING)==h.getAbsoluteDirection(Direction.NORTH),
                        "bed changed or occupied at "+p);
            }
        }

        CompanionDenGoal goal() {
            return new CompanionDenGoal(bear,(level,pos)->{
                h.assertTrue(level==h.getLevel()&&pos.equals(head),"expected local climate at pillow, got "+pos);
                reads++;
                return local;
            });
        }

        CompanionDenGoal install() {
            var selector=bear.getGoalSelector();
            var entries=selector.getAvailableGoals().stream().filter(w->w.getGoal() instanceof CompanionDenGoal).toList();
            h.assertTrue(entries.size()==1,"expected one tame winter goal");
            var registered=entries.getFirst();
            var injected=goal();
            // The click and save paths refer to this same instance, independently of GoalSelector.
            try {
                var field=BrownBear.class.getDeclaredField("winterDen");
                field.setAccessible(true);
                h.assertTrue(field.get(bear)==registered.getGoal(),"den command and selector disagree");
                field.set(bear,injected);
            } catch(ReflectiveOperationException e) {throw new AssertionError(e);}
            selector.removeGoal(registered.getGoal());
            selector.addGoal(registered.getPriority(),injected);
            return injected;
        }

        @Override public void close() {
            var list=h.getLevel().getServer().getPlayerList();
            if(list.getPlayer(owner.getUUID())==owner)list.remove(owner);
        }
    }

    @GameTest(maxTicks=210)
    public void brownBearWalksHomeAndWakesInSpring(GameTestHelper h) {walk(h,false);}

    @GameTest(maxTicks=240)
    public void blackBearRespectsWakeAndStay(GameTestHelper h) {walk(h,true);}

    private static void walk(GameTestHelper h,boolean manual) {
        var home=new Home(h,manual);
        var bear=home.bear;
        var goal=home.install();
        var start=bear.position();
        h.onEachTick(new Runnable() {
            int settled=-1;
            int beforeSpring;
            boolean walked;

            @Override public void run() {
                try {observe();}
                catch(RuntimeException|Error e) {home.close();throw e;}
            }

            private void observe() {
                home.intact();
                int age=bear.tickCount;
                h.assertTrue(bear.isAlive()&&bear.isEffectiveAi(),"inactive companion at "+age);
                boolean staying=manual&&settled>=0&&age-settled>95;
                h.assertTrue(bear.isOrderedToSit()==staying&&bear.isInSittingPose()==staying,
                        "unexpected stay state at "+age);
                if(settled<0) {
                    if(!bear.asleep()) {
                        walked|=!bear.getNavigation().isDone()&&bear.distanceToSqr(start)>.04;
                        h.assertTrue(age<85,"never reached bed, position "+bear.position()+" reads "+home.reads);
                        return;
                    }
                    var p=bear.blockPosition();
                    double r2=Math.min(p.distSqr(home.head),p.distSqr(home.foot));
                    h.assertTrue(walked&&bear.onGround()&&bear.distanceToSqr(start)>1&&r2>=4&&r2<=12
                            &&home.head.equals(goal.restingAt())&&bear.getNavigation().isDone(),
                            "expected a real walk to a dry spot outside the dismount ring");
                    settled=age;
                    if(manual) {
                        var guest=h.makeMockPlayer(GameType.SURVIVAL);
                        bear.interact(guest,InteractionHand.MAIN_HAND,Vec3.ZERO);
                        h.assertTrue(bear.asleep(),"guest woke bear");
                        click(false);
                        h.assertTrue(!bear.asleep()&&!home.owner.isPassenger()&&!bear.isOrderedToSit()
                                &&goal.restingAt()==null,"first click should only wake");
                    } else {
                        home.close(); // A settled sleeper can spend winter here after logout.
                        h.assertTrue(home.owner.isRemoved()&&bear.getOwner()==null,"mock owner did not leave");
                    }
                    return;
                }
                int elapsed=age-settled;
                if(manual) {
                    if(!staying) {
                        h.assertTrue(!bear.asleep(),"went straight back to sleep at "+elapsed);
                        if(elapsed<95)return; // beyond the ordinary 80-tick search backoff
                        click(true);
                        h.assertTrue(bear.asleep()&&bear.isOrderedToSit()&&bear.isInSittingPose(),"explicit stay lost");
                        h.assertFalse(home.goal().canUse(),"winter goal superseded sit");
                        home.local=SPRING;
                        return;
                    }
                    h.assertTrue(bear.asleep(),"ordinary stay lost in spring");
                    if(elapsed<140)return;
                    click(false);
                    h.assertTrue(!bear.asleep()&&!bear.isOrderedToSit(),"manual stay would not release");
                } else if(elapsed<=48) {
                    h.assertTrue(bear.asleep()&&home.head.equals(goal.restingAt()),"lost winter sleep after logout");
                    if(elapsed==48) {
                        beforeSpring=home.reads;
                        home.local=SPRING;
                    }
                    return;
                } else if(bear.asleep()) {
                    h.assertTrue(elapsed<96,"still asleep after spring recheck");
                    return;
                }
                if(!manual)h.assertTrue(home.reads>beforeSpring,"woke without checking the spring climate");
                h.assertTrue(goal.restingAt()==null&&!bear.isInSittingPose(),"stale pillow or pose");
                home.close();
                h.succeed();
            }

            private void click(boolean sneak) {
                home.owner.setShiftKeyDown(sneak);
                h.assertTrue(bear.interact(home.owner,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction(),
                        "owner interaction ignored");
            }
        });
    }

    @GameTest
    public void onlyTheOwnersCurrentLocalBedInWinter(GameTestHelper h) {
        try(var home=new Home(h,false)) {
            var owner=home.owner;
            var level=h.getLevel();
            var here=owner.getRespawnConfig();
            owner.setRespawnPosition(null,false);
            h.assertFalse(home.goal().canUse(),"another player's bed is not home");
            owner.setRespawnPosition(new ServerPlayer.RespawnConfig(here.respawnData(),true),false);
            h.assertFalse(home.goal().canUse(),"forced spawn");
            owner.setRespawnPosition(new ServerPlayer.RespawnConfig(
                    LevelData.RespawnData.of(Level.NETHER,home.head,0,0),false),false);
            h.assertFalse(home.goal().canUse(),"same coordinates in another dimension");
            owner.setRespawnPosition(spawn(level,home.head.east(4096)),false);
            h.assertFalse(home.goal().canUse(),"remote spawn");
            var anchor=h.absolutePos(new BlockPos(1,2,5));
            level.setBlock(anchor,Blocks.RESPAWN_ANCHOR.defaultBlockState(),18);
            owner.setRespawnPosition(spawn(level,anchor),false);
            h.assertFalse(home.goal().canUse(),"anchor with a real bed nearby");
            h.assertTrue(home.reads==0,"irrelevant respawn reached climate lookup");
            owner.setRespawnPosition(spawn(level,home.foot),false);
            home.local=SPRING;
            h.assertFalse(home.goal().canUse(),"spring");
            home.local=weather(Season.WINTER,SeasonLaws.ASEASONAL);
            h.assertFalse(home.goal().canUse(),"aseasonal site");
            home.local=WINTER;
            var walking=home.goal();
            h.assertTrue(walking.canUse(),"valid foot did not resolve to head");
            walking.start();
            h.assertTrue(!home.bear.asleep()&&!home.bear.getNavigation().isDone(),"expected approach");
            // Cross HOME vertically within this chunk. No remote chunks or teleport ticks.
            var origin=owner.position();
            owner.snapTo(origin.add(0,18,0));
            h.assertFalse(walking.canContinueToUse(),"owner left during approach");
            walking.stop();
            h.assertFalse(home.goal().canUse(),"started while owner was away");
            h.assertTrue(home.bear.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                    .anyMatch(g->g instanceof FollowOwnerGoal&&g.canUse()),"away from home, follow should be eligible");
            owner.snapTo(origin);
            home.intact();
        }
        h.succeed();
    }

    @GameTest
    public void rememberedPillowMustStillHaveASafeNook(GameTestHelper h) {
        try(var home=new Home(h,true)) {
            var level=h.getLevel();
            var nook=h.absolutePos(HEAD.east(3));
            home.bear.snapTo(Vec3.atBottomCenterOf(nook));
            home.bear.setOnGround(true);
            h.assertTrue(resumes(home),"positive bedside control");
            level.setBlock(nook.below(),Blocks.MAGMA_BLOCK.defaultBlockState(),18);
            h.assertFalse(resumes(home),"dangerous floor");
            level.setBlock(nook.below(),Blocks.STONE.defaultBlockState(),18);
            var wall=h.absolutePos(HEAD.east());
            level.setBlock(wall,Blocks.STONE.defaultBlockState(),18);
            h.assertFalse(resumes(home),"separate room");
            level.setBlock(wall,Blocks.AIR.defaultBlockState(),18);
            h.assertTrue(resumes(home),"open nook did not recover");
            level.setBlock(home.foot,Blocks.AIR.defaultBlockState(),18);
            h.assertFalse(resumes(home),"broken bed");
        }
        h.succeed();
    }

    private static boolean resumes(Home home) {
        var goal=home.goal();
        goal.restore(home.head);
        return goal.canUse();
    }
}
