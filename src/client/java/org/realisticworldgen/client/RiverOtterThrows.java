package org.realisticworldgen.client;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.particles.ParticleTypes;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import java.util.ArrayList;
import java.util.List;

/** R378, R365. The mud a river otter throws at the foot of its slide.
 *
 *  R365's slide is the animal: down the same bank on its belly, into the water, again and again, for nothing. From the
 *  far bank the run itself is a brown shape moving quickly, and what says it is a SLIDE -- and that there is a chute there
 *  worth going to find -- is what happens at the bottom: the otter hits the water and the wet mud of the lip goes with
 *  it. So that is the throw, and the only one.
 *
 *  It hangs off the animal's own state: {@code SlideGoal} sends {@code SLIDE} with the run's phase climbing, and the run
 *  ends when the otter reaches the water. The tick the state LEAVES {@code SLIDE} after a real run is the foot. Then two
 *  physical questions decide what it throws, both asked of blocks (R399):
 *  <ul>
 *  <li>is the otter's own column WATER, at the water's own surface -- if the run ended on the bank, nothing is thrown;</li>
 *  <li>where is the LIP -- walked back up the run from the water to the first column that is not -- because the mud is
 *      thrown off the lip, born over it and coloured by it ({@link GroundParticle} takes the block's own colour), and flies
 *      forward into the water. A chute worn into clay throws clay and one worn into dark earth throws dark earth, without
 *      either being named here.</li>
 *  </ul>
 *  The chase, the fish on a rock and the holt throw nothing: the chase is under water and the fish in the mouth is drawn
 *  by the model, which is the better sign of the two. */
final class RiverOtterThrows extends AnimalThrows {
    /** How far into a run the phase has to have got for its end to be a slide and not a stumble at the top. */
    static final int REAL_RUN=10;
    /** How far back up the run the lip is looked for. */
    static final double LIP_BACK=2.5;

    private record Throw(double x,double surface,double z,double fx,double fz,double lipX,double lipY,double lipZ,boolean lip) {}
    private static final class Watch {byte doing,phase;double startX,startZ;}

    private final Int2ObjectOpenHashMap<Watch> watched=new Int2ObjectOpenHashMap<>();
    private final List<Throw> throwing=new ArrayList<>();
    private double total;

    @Override public String name() {return "river otter throws";}
    @Override public double cap() {return AirThrows.OTTER_CAP;}

    @Override void forget() {
        watched.clear();throwing.clear();total=0;
    }

    @Override double survey(Air.State s) {
        throwing.clear();total=0;
        byte slide=(byte)MobBehaviour.Doing.SLIDE.ordinal();
        for(var entity:s.entities) {
            if(!(entity instanceof RiverOtter otter)) continue;
            var was=watched.get(otter.getId());
            byte doing=(byte)otter.doing().ordinal(),phase=(byte)Math.round(otter.phase()*100);
            if(was==null) {
                was=new Watch();was.doing=doing;was.phase=phase;was.startX=otter.getX();was.startZ=otter.getZ();
                watched.put(otter.getId(),was);
                continue;
            }
            if(doing==slide&&was.doing!=slide) {was.startX=otter.getX();was.startZ=otter.getZ();}
            if(was.doing==slide&&doing!=slide&&was.phase>=REAL_RUN
                    &&s.distance(otter.getX(),otter.getY(),otter.getZ())<=AirThrows.NEAR_FAR) foot(s,otter,was);
            was.doing=doing;was.phase=phase;
        }
        if(watched.size()>64&&throwing.isEmpty()) watched.clear();
        return total;
    }
    private void foot(Air.State s,RiverOtter otter,Watch was) {
        double surface=s.waterSurface(otter.getBlockX(),otter.getBlockZ());
        if(surface<=Air.DRY||otter.getY()>surface+.5) return;
        // Which way it came down: from where the run began to where it ended, or the way it faces if it barely moved.
        double dx=otter.getX()-was.startX,dz=otter.getZ()-was.startZ,run=Math.hypot(dx,dz);
        double fx,fz;
        if(run>.5) {fx=dx/run;fz=dz/run;}
        else {double yaw=Math.toRadians(otter.getYRot());fx=-Math.sin(yaw);fz=Math.cos(yaw);}
        // The lip: back up the run to the first column that is not water.
        boolean lip=false;double lx=0,ly=0,lz=0;
        for(double back=.5;back<=LIP_BACK;back+=.5) {
            double x=otter.getX()-fx*back,z=otter.getZ()-fz*back;
            int bx=(int)Math.floor(x),bz=(int)Math.floor(z);
            if(s.wet(bx,bz)) continue;
            lip=true;lx=x;lz=z;ly=s.top(bx,bz)+1.05;
            break;
        }
        throwing.add(new Throw(otter.getX(),surface,otter.getZ(),fx,fz,lx,ly,lz,lip));
        total+=AirThrows.SLIDE_FOOT;
    }

    @Override public void emit(Air.State s,double share) {
        if(throwing.isEmpty()||share<=0||total<=0) return;
        var random=s.random;
        for(var thrown:throwing) {
            int count=Air.count(s,share*AirThrows.SLIDE_FOOT/total);
            if(!Air.inSight(s,thrown.x(),thrown.surface(),thrown.z())) continue;
            double fx=thrown.fx(),fz=thrown.fz();
            for(int i=0;i<count;i++) {
                if(i==0) {Air.draw(s,AtmosphereContent.RIPPLE,thrown.x(),thrown.surface()+.01,thrown.z(),0,.7,0);continue;}
                if(thrown.lip()&&i%2==1) {
                    // Mud off the lip, flung forward and down into the water by the body going over it.
                    boolean grain=i%4!=3;
                    Air.draw(s,grain?AtmosphereContent.STEP_GRAIN:AtmosphereContent.STEP_PUFF,
                            thrown.lipX()+(random.nextDouble()-.5)*.4,thrown.lipY(),thrown.lipZ()+(random.nextDouble()-.5)*.4,
                            fx*(.12+random.nextDouble()*.10),grain?.10+random.nextDouble()*.10:.03,fz*(.12+random.nextDouble()*.10));
                    continue;
                }
                // And the water the otter went into, thrown up and on ahead of it.
                Air.draw(s,ParticleTypes.SPLASH,thrown.x()+(random.nextDouble()-.5)*.5,thrown.surface(),
                        thrown.z()+(random.nextDouble()-.5)*.5,fx*.10+(random.nextDouble()-.5)*.12,
                        .22+random.nextDouble()*.18,fz*.10+(random.nextDouble()-.5)*.12);
            }
        }
    }
}
