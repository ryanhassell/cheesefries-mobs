package org.realisticworldgen.client;

import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.fauna.WildBoar;

import java.util.ArrayList;
import java.util.List;

/** MORE FAUNA MF-I2. What a rooting wild boar throws: the spoil of {@code DigForageGoal}, thrown BACKWARD under the animal, low and fast, with a
 *  little dust hanging over it, for as long as it holds {@link WildBoar.Work#ROOT}. {@code BearThrows} reads only a {@code BrownBear} (and the bear
 *  no longer digs), so this is a copy of its digging emitter for the boar. The server already puts the block's own break particles on the cell
 *  being worked; this is the part that reads from further away. Nothing is drawn for any other state. Installed by {@code WildBoarRenderer.layers}. */
final class WildBoarThrows implements AirEffect {
    /** How far off a rooting boar is worth drawing (the shared list of nearby things reaches 36 blocks), and the earth thrown a tick. */
    static final double FAR=36,SPOIL=.55;
    /** How far in front of its own head the work is: the ground under the snout. */
    static final double REACH=1.0;

    private final List<WildBoar> here=new ArrayList<>();
    private double total;

    @Override public String name() {return "wild boar throws";}
    @Override public double cap() {return 14;}

    @Override public double want(Air.State s) {
        here.clear();total=0;
        for(var entity:s.entities) {
            if(!(entity instanceof WildBoar boar)||boar.isBaby()) continue;
            if(boar.work()!=WildBoar.Work.ROOT) continue;
            if(s.distance(boar.getX(),boar.getY(),boar.getZ())>FAR) continue;
            here.add(boar);total+=SPOIL;
        }
        return total;
    }

    @Override public void emit(Air.State s,double share) {
        if(here.isEmpty()||share<=0||total<=0) return;
        var random=s.random;
        for(var boar:here) {
            double yaw=Math.toRadians(boar.getYHeadRot());
            double ahead=-Math.sin(yaw),across=Math.cos(yaw);
            double px=boar.getX()+ahead*REACH,pz=boar.getZ()+across*REACH;
            int count=Air.count(s,share*SPOIL/total);
            double y=boar.getY()+.05;
            for(int i=0;i<count;i++) {
                double x=px+(random.nextDouble()-.5)*.5,z=pz+(random.nextDouble()-.5)*.5;
                if(!Air.inSight(s,x,y,z)) break;
                boolean grain=random.nextDouble()<.7;
                Air.draw(s,grain?AtmosphereContent.STEP_GRAIN:AtmosphereContent.STEP_PUFF,x,y,z,
                        -ahead*(.12+random.nextDouble()*.14),grain?.14+random.nextDouble()*.12:.03,
                        -across*(.12+random.nextDouble()*.14));
            }
        }
    }
}
