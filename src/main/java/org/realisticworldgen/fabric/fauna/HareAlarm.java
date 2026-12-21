package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Senses;
import org.realisticworldgen.fabric.mob.WaryGoal.Stage;

/** The hare's short, direct warning, before it relies on camouflage. */
final class HareAlarm {
    static final int FIRST=3,SECOND=7;
    private long next;
    private boolean watching;

    // WaryGoal holds still for the entire FREEZE style, even at the outer edge of awareness.
    // Leave its navigation and escape decisions alone. A neighbour that heard the warning looks up too.
    static Stage reaction(Stage stage,double distance,double flight,double wary,float fear,Senses.Sense sense) {
        if(stage!=Stage.FREEZE||sense==Senses.Sense.NONE||fear>=.99F||distance<=flight) return stage;
        return distance<=wary||sense==Senses.Sense.TOLD?Stage.WATCH:Stage.FREEZE;
    }

    /** A fresh encounter can sound the alarm only if grounded on entry. No relay or delayed repeat. */
    boolean begin(long now,Stage stage,Senses.Sense sense,boolean ready) {
        boolean entering=stage==Stage.WATCH&&!watching;
        watching=stage==Stage.WATCH;
        if(!entering||!ready||now<next||sense==Senses.Sense.TOLD||sense==Senses.Sense.NONE) return false;
        next=now+SnowshoeHare.THUMP_GAP;
        return true;
    }

    static boolean impact(long elapsed) {return elapsed==FIRST||elapsed==SECOND;}

    /** Both full-size rigs put the left sole one model unit left and about 1.5 behind the centre. */
    static Vec3 foot(Vec3 at,float yaw) {
        return at.add(new Vec3(1/16.0,.025,-1.5/16.0).yRot((float)-Math.toRadians(yaw)));
    }
}
