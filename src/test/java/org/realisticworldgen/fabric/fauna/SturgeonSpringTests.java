package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.BreachGoal;
import org.realisticworldgen.planet.Year;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.SturgeonRules.*;

class SturgeonSpringTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Run run=new Run();
    private final GoalSelector goals=new GoalSelector();
    private final RandomSource random=RandomSource.create(847);
    private final UUID id=new UUID(17,847);
    private int tick,leaps,paused,stops,landings,remaining,holds,drops,rolls,polls;
    private int countdown=breachInRun().countdown(id,0);
    private boolean water=true,landWet=true,arrived=true,alarm,boat,reach=true;
    private float season=(float)Year.SPRING;
    private final BreachGoal.Probe pool=new BreachGoal.Probe() {
        public boolean water(int x,int y,int z) {return y<=62&&y>=60;}
        public boolean clearAir(int x,int y,int z) {return y>62;}
        public boolean solid(int x,int y,int z) {return y<60;}
    };

    private final Goal route=new Goal() {
        {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return water&&tick%100==0&&run.begin(season,reach);}
        @Override public boolean canContinueToUse() {return water&&run.stage()!=Stage.IDLE;}
        @Override public void tick() {
            assertEquals(0,remaining);
            if(alarm)return;
            if(arrived)run.arriveCheck(true,.4);
            if(run.stage()==Stage.HOLD) {
                holds++;
                run.tickHold(random);
                if(run.rolling()&&run.rollShare()==0)rolls++;
            } else if(run.stage()==Stage.DROP) {
                drops++;
                run.dropped();
            }
        }
        @Override public void stop() {stops++;run.abort();}
    };
    private final Goal leap=new Goal() {
        @Override public boolean canUse() {
            polls++;
            if(--countdown>0)return false;
            return BreachGoal.check(breachInRun(),pool,0,62,0,1,1,0,()->true,()->boat)==BreachGoal.Refusal.NONE;
        }
        @Override public void start() {
            assertEquals(Stage.HOLD,run.stage());
            assertFalse(run.rolling());
            leaps++;
            remaining=34;
        }
        @Override public boolean canContinueToUse() {return remaining>0;}
        @Override public void tick() {
            assertEquals(SPAWN_TICKS-holds,run.holdLeft());
            water=--remaining==0&&landWet;
        }
        @Override public void stop() {
            landings++;
            remaining=0;
            countdown=breachInRun().countdown(id,leaps);
        }
    };

    private final SturgeonSpring spring=new SturgeonSpring(run,route,leap,
            ()->water&&!alarm&&tick%2==0,()->paused++);

    private void advance(int ticks) {
        for(int i=0;i<ticks;i++,tick++) {
            if(tick%2==0)goals.tick();
            else goals.tickRunningGoals(false);
        }
    }

    @Test void visibleBreachesPreserveAll48000HoldTicksAndOneReturn() {
        goals.addGoal(2,spring);
        advance(60000);
        assertTrue(leaps>20);
        assertEquals(leaps,paused);
        assertEquals(leaps,landings);
        assertTrue(rolls>100);
        assertEquals(SPAWN_TICKS,holds);
        assertEquals(1,drops);
        assertEquals(1,stops);
        assertEquals(Stage.IDLE,run.stage());
        assertTrue(run.spawnedThisYear());
        assertFalse(run.begin(season,true));
        run.season((float)Year.AUTUMN);
        assertTrue(run.begin(season,true));
    }

    @Test void noRunningLeapDuringPushRollAlarmOrBesideBoat() {
        goals.addGoal(2,spring);
        arrived=false;
        countdown=1;
        advance(100);
        assertEquals(Stage.PUSH,run.stage());
        arrived=true;
        advance(4);
        assertTrue(run.rolling());
        alarm=true;
        advance(60);
        assertEquals(0,polls);
        alarm=false;
        boat=true;
        advance(80);
        assertTrue(polls>0);
        assertEquals(0,paused);
        assertEquals(0,leaps);
        assertEquals(Stage.HOLD,run.stage());
    }

    @Test void dryLandingOrExternalStopAbortsWithoutCredit() {
        for(boolean dry:new boolean[]{true,false}) {
            var f=new SturgeonSpringTests();
            f.goals.addGoal(2,f.spring);
            f.countdown=1;
            f.landWet=!dry;
            f.advance(44);
            assertEquals(1,f.leaps);
            assertTrue(f.remaining>0);
            if(!dry)f.goals.disableControlFlag(Goal.Flag.MOVE);
            f.advance(50);
            assertEquals(1,f.stops);
            assertEquals(1,f.landings);
            assertFalse(f.run.spawnedThisYear());
            assertEquals(Stage.IDLE,f.run.stage());
        }
    }

    @Test void noInventedRunOffSeasonOrOffReach() {
        goals.addGoal(2,spring);
        season=(float)Year.WINTER;
        advance(400);
        season=(float)Year.SPRING;
        reach=false;
        advance(400);
        assertEquals(0,polls);
        assertEquals(0,holds);
        assertEquals(Stage.IDLE,run.stage());
    }
}
