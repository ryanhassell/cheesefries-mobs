package org.realisticworldgen.fabric.mob;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.fauna.Giraffe;

import static org.junit.jupiter.api.Assertions.*;

class HerdLeaderTests {
    private static final class Member {
        Member leader;
    }

    @Test void ottersAndGiraffesPublishTheirLeader() {
        assertTrue(FollowLeaderGoal.Follower.class.isAssignableFrom(RiverOtter.class));
        assertTrue(FollowLeaderGoal.Follower.class.isAssignableFrom(Giraffe.class));
    }

    @Test void aThirdFollowerCannotCloseTheRing() {
        var a=new Member();
        var b=new Member();
        var c=new Member();
        a.leader=b;
        b.leader=c;
        assertTrue(FollowLeaderGoal.circular(c,a,m->m.leader));
        assertTrue(FollowLeaderGoal.circular(c,b,m->m.leader));
        assertFalse(FollowLeaderGoal.circular(new Member(),a,m->m.leader));
    }

    @Test void candidateWithAnExistingLoopIsRejected() {
        var a=new Member();
        var b=new Member();
        var c=new Member();
        a.leader=b;
        b.leader=c;
        c.leader=b;
        int[] reads={0};
        assertTrue(FollowLeaderGoal.circular(new Member(),a,m->{
            assertTrue(++reads[0]<12);
            return m.leader;
        }));
    }

    @Test void anOpenLineCanGrowAtAnyLength() {
        var tail=new Member();
        var head=tail;
        var newcomer=new Member();
        for(int i=0;i<64;i++) {
            head.leader=new Member();
            head=head.leader;
            assertFalse(FollowLeaderGoal.circular(newcomer,tail,m->m.leader));
            assertTrue(FollowLeaderGoal.circular(head,tail,m->m.leader));
        }
    }
}
