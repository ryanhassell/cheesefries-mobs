package org.realisticworldgen.fabric.mob;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;

public final class BighornLickTests {
    static void check(boolean value) {if(!value) throw new AssertionError("salt visit");}
    @org.junit.jupiter.api.Test void sixFacesAndTwoShifts() {
        var origin=new BlockPos(3808,69,-2840);
        var faces=new ArrayList<BlockPos>();
        for(int i=0;i<6;i++) faces.add(origin.offset(i%3,0,i/3));
        check(MineralLicks.ledge(origin,faces.subList(0,5))==null);
        var distant=new ArrayList<>(faces);
        distant.set(5,origin.offset(9,0,0));
        check(MineralLicks.ledge(origin,distant)==null);
        distant.set(5,origin.above(3));
        check(MineralLicks.ledge(origin,distant)==null);
        var shelf=MineralLicks.ledge(origin,faces);
        check(shelf!=null&&shelf.faces().size()==6);
        var claims=new Spots.Claims();
        var rng=RandomSource.create(42);
        var used=new HashSet<BlockPos>();
        var flock=new ArrayList<UUID>();
        for(int i=0;i<12;i++) {
            var id=new UUID(1234,i);
            flock.add(id);
            var found=shelf.reserve(claims,id,rng,origin.east(),0,faces::contains);
            if(i<6)check(found!=null&&used.add(found));
            else check(found==null);
        }
        for(int i=0;i<6;i++) claims.releaseAll(flock.get(i));
        used.clear();
        for(int i=6;i<12;i++) {
            var found=shelf.reserve(claims,flock.get(i),rng,origin.east(),1,faces::contains);
            check(found!=null&&used.add(found));
        }
        // The sixth face is across a gap, outside tongue reach. A sheep
        // beside the occupied five must not reserve the inaccessible sixth.
        var isolated=origin.offset(5,0,0);
        var seam=new ArrayList<>(faces.subList(0,5));
        seam.add(isolated);
        var narrow=MineralLicks.ledge(origin,seam);
        var queue=new Spots.Claims();
        for(int i=0;i<5;i++) check(narrow.reserve(queue,flock.get(i),rng,origin.east().above(),0,seam::contains)!=null);
        check(narrow.reserve(queue,flock.get(5),rng,origin.east().above(),0,seam::contains)==null);
        check(isolated.equals(narrow.reserve(queue,flock.get(6),rng,isolated.above(),0,seam::contains)));
        faces.remove(0);
        check(!shelf.active(faces::contains));
        faces.clear();
        for(int time=0;time<24000;time++) check(!shelf.active(faces::contains));
        check(LickGoal.window(0)==LickGoal.window(5999)&&LickGoal.window(6000)!=LickGoal.window(0));
        check(LickGoal.window(12000)==Long.MIN_VALUE&&LickGoal.window(23999)==Long.MIN_VALUE);
        check(LickGoal.window(24000)!=LickGoal.window(0));
        var pile=new MineralLicks.Site(List.of(origin),true);
        check(pile.active(origin::equals)&&!pile.active(p->false));
        System.out.println("LICK_TESTS faces=6 simultaneous=6 waiting=6 second=6 removed=24000 visits=2");
    }
}
