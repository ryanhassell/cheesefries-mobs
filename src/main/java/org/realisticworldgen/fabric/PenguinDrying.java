package org.realisticworldgen.fabric;

import net.minecraft.world.entity.EntityEvent;

/** R435. One shake after a swim, if the adult actually stops on dry ground.
 * No navigation claim, retained location, weather test or nearby bird search. */
final class PenguinDrying {
    static final int MIN_SWIM=40,WINDOW=36,SETTLE=12,LENGTH=20,REST=400;
    private int landed,last,still,start,next;
    private boolean pending,shaking;

    boolean pending() {return pending;}

    void ashore(int now,int swum,boolean chick) {
        if(chick||swum<MIN_SWIM||now<next) return;
        landed=last=now;
        still=0;
        pending=true;
    }

    byte tick(int now,Penguin.Work work,boolean grounded,boolean dry,boolean stillHere,
              boolean safe,boolean occupied) {
        if(!pending) return 0;
        if(now!=last+1||!grounded||!safe||occupied||work!=Penguin.Work.STAND&&work!=Penguin.Work.WALK)
            return cancel();
        last=now;
        boolean settled=work==Penguin.Work.STAND&&dry&&stillHere;
        if(shaking) {
            if(!settled) return cancel();
            if(now-start>=LENGTH) pending=shaking=false;
            return 0;
        }
        if(now-landed>WINDOW) return cancel();
        still=settled?still+1:0;
        if(still<SETTLE) return 0;
        start=now;
        next=now+REST;
        shaking=true;
        return EntityEvent.SHAKE_WETNESS;
    }

    byte cancel() {
        boolean stop=shaking;
        pending=shaking=false;
        return stop?EntityEvent.CANCEL_SHAKE_WETNESS:0;
    }
}
