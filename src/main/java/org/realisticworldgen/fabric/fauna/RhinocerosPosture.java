package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.fauna.WhiteRhinoceros.Work;

/** Per tracked rhino, advanced once on the client tick. Rendering only samples the last interval. */
public final class RhinocerosPosture {
    private static final int FOLD=24,DIP=8;
    private int rest,graze,drink,oldRest,oldGraze,oldDrink;
    private boolean started;
    private Work stride;

    public void tick(Work work) {
        if(!started) {
            // Newly tracked animals can already be settled.
            rest=work==Work.SLEEP?FOLD:0;
            graze=work==Work.GRAZE?DIP:0;
            drink=work==Work.DRINK?DIP:0;
            started=true;
        }
        oldRest=rest;
        oldGraze=graze;
        oldDrink=drink;
        // A short shove can stop before the animal has unfolded. Let the walk clock run out
        // under the returning pose rather than switching the partly raised body straight to idle.
        if(work==Work.WALK||work==Work.TROT)stride=work;
        else if(oldRest==FOLD||oldDrink+oldGraze==DIP||work!=Work.SLEEP&&work!=Work.DRINK&&work!=Work.GRAZE)
            stride=null;
        // Fold in 24 ticks. Rise in 12, or 8 under a warning or already moving.
        int rise=switch(work) {
            case TELL,CHARGE,TROT,WALK -> 3;
            default -> 2;
        };
        rest=work==Work.SLEEP?Math.min(FOLD,rest+1):Math.max(0,rest-rise);
        graze=work==Work.GRAZE?Math.min(DIP,graze+1):Math.max(0,graze-1);
        drink=work==Work.DRINK?Math.min(DIP,drink+1):Math.max(0,drink-1);
    }

    public boolean started() {return started;}
    public Work stride() {return stride;}
    public float rest(float partial) {
        float u=Mth.lerp(partial,(float)oldRest,rest)/FOLD;
        return u*u*(3-2*u);
    }
    public float graze(float partial) {return Mth.lerp(partial,(float)oldGraze,graze)/DIP;}
    public float drink(float partial) {return Mth.lerp(partial,(float)oldDrink,drink)/DIP;}
}
