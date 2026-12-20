package org.realisticworldgen.client;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.Orca;
import java.util.ArrayList;
import java.util.List;

/** R378, R333. What an orca pod throws: its blows, and the wave it raises when it washes a floe.
 *
 *  THE BLOW. A pod surfaces to breathe together (R333's own words), so what a player sees across the water is a row of
 *  small low puffs going up at once, and then again. Each is the orca's own shape ({@link AirThrows#ORCA}), a third of a
 *  humpback's, put up on the tick {@link Orca#blows()} changes and at the water's own surface over the blowhole. Found by
 *  this effect's own search out to {@link AirThrows#ORCA_FAR}, as the whale's are, and for the same reason.
 *
 *  THE WAVE, read off the pod's own synchronised state and never a clock. A floe run is {@code LINE} with its phase
 *  standing for where in the run the animal is ({@code WashFloeGoal}: forming up, the run, the dive, the wash):
 *  <ul>
 *  <li>THE RUN pushes a BOW WAVE: foam and spray off the head of each animal coming in fast at the surface, which is
 *      what makes four dark shapes abreast read as an attack from the ice.</li>
 *  <li>THE DIVE is where the wave is made: the animals turn down at the floe's edge and the water they were driving
 *      keeps going. The edge is remembered on that tick.</li>
 *  <li>THE WASH is the wave breaking: on that tick a line of spray and foam goes up at the ice edge and is thrown
 *      FORWARD, over the floe. It is born on the last column of WATER before the ice, found by walking back from where the
 *      animal dived -- R399's rule that anything drawn on water is drawn on water -- and it is the spray that lands on the
 *      ice, not a sheet drawn on top of it. Each animal of the pod throws its own stretch of the line, so four abreast is
 *      one long wave.</li>
 *  </ul>
 *  The baitball and the harrying of a whale throw nothing: both happen under water round animals whose own movement is
 *  the picture, and a churn of particles over a baitball would stand where a player cannot see the ball at all. */
final class OrcaThrows extends AnimalThrows {
    /** How far ahead of the middle an orca's blowhole is, in blocks: behind its head, about a quarter of eight metres. */
    static final double BLOWHOLE=1.6;
    /** Phases of a floe run, in hundredths, as {@code Orca} sends them: the run, the dive and the wash. */
    static final int RUN=60,DIVE=85,WASH=100;
    /** How fast an animal has to be going to push a bow wave, blocks a tick. */
    static final double PUSHING=.12;
    /** How far back from the dive the wave looks for open water, and the half-width of each animal's stretch of it. */
    static final double EDGE_BACK=4,STRETCH=1.4;

    private static final byte BLOW=0,BOW=1,WAVE=2;
    private record Throw(byte kind,double x,double z,double fx,double fz,double surface,double rate) {}
    private static final class Watch {byte blows,work,phase;double lastX,lastZ,edgeX,edgeZ,edgeFx,edgeFz;boolean edge;}

    private final List<Orca> orcas=new ArrayList<>();
    private final Int2ObjectOpenHashMap<Watch> watched=new Int2ObjectOpenHashMap<>();
    private final List<Throw> throwing=new ArrayList<>();
    private int search;
    private double total;

    @Override public String name() {return "orca throws";}
    @Override public double cap() {return AirThrows.ORCA_CAP;}

    @Override void forget() {
        orcas.clear();watched.clear();throwing.clear();search=0;total=0;
    }

    @Override double survey(Air.State s) {
        throwing.clear();total=0;
        if(s.level==null)return 0;
        if(--search<=0) {
            search=AirThrows.SEARCH_EVERY;
            orcas.clear();
            double far=AirThrows.ORCA_FAR;
            orcas.addAll(s.level.getEntitiesOfClass(Orca.class,new AABB(s.x-far,s.y-64,s.z-far,s.x+far,s.y+48,s.z+far)));
            if(orcas.isEmpty()) watched.clear();
        }
        for(var orca:orcas) {
            if(orca.isRemoved()) continue;
            var was=watched.get(orca.getId());
            byte blows=orca.blows(),work=(byte)orca.working().ordinal(),phase=(byte)Math.round(orca.phase()*100);
            if(was==null) {
                was=new Watch();was.blows=blows;was.work=work;was.phase=phase;was.lastX=orca.getX();was.lastZ=orca.getZ();
                watched.put(orca.getId(),was);
                continue;
            }
            float size=orca.getScale()*orca.getAgeScale();
            double yaw=Math.toRadians(orca.yBodyRot),fx=-Math.sin(yaw),fz=Math.cos(yaw);
            double top=orca.getY()+orca.getBbHeight();
            if(blows!=was.blows) {
                double bx=orca.getX()+fx*BLOWHOLE*size,bz=orca.getZ()+fz*BLOWHOLE*size;
                double surface=s.waterSurface((int)Math.floor(bx),(int)Math.floor(bz));
                if(surface>Air.DRY&&top>=surface-WhaleThrows.AT_SURFACE)
                    add(new Throw(BLOW,bx,bz,fx,fz,Math.clamp(orca.getY()+orca.getBbHeight()*.8,surface+.1,surface+.9),
                            AirThrows.ORCA.particles()));
            }
            boolean running=work==(byte)Orca.Work.LINE.ordinal();
            double near=s.distance(orca.getX(),orca.getY(),orca.getZ());
            if(running&&near<=AirThrows.ORCA_WAVE_FAR) {
                double moved=Math.hypot(orca.getX()-was.lastX,orca.getZ()-was.lastZ);
                if(Math.abs(phase-RUN)<=2&&moved>=PUSHING) {
                    double hx=orca.getX()+fx*1.2*size,hz=orca.getZ()+fz*1.2*size;
                    double surface=s.waterSurface((int)Math.floor(hx),(int)Math.floor(hz));
                    if(surface>Air.DRY&&top>=surface-.6) add(new Throw(BOW,hx,hz,fx,fz,surface,AirThrows.ORCA_BOW));
                }
                // The edge, remembered on the tick the animal turns down under the floe.
                if(phase==DIVE&&was.phase!=DIVE) {
                    was.edge=true;was.edgeX=orca.getX();was.edgeZ=orca.getZ();was.edgeFx=fx;was.edgeFz=fz;
                }
                if(phase==WASH&&was.phase!=WASH&&was.edge) {
                    was.edge=false;
                    wave(s,was);
                }
            }
            if(!running) was.edge=false;
            was.blows=blows;was.work=work;was.phase=phase;was.lastX=orca.getX();was.lastZ=orca.getZ();
        }
        if(watched.size()>64&&throwing.isEmpty()) watched.clear();
        return total;
    }
    /** The wave breaks at the last water before the ice: walked back from where the animal dived until the column is
     *  water, a little ahead of it first, because the dive was begun a couple of blocks short of the floe. */
    private void wave(Air.State s,Watch was) {
        for(double back=-1;back<=EDGE_BACK;back+=.5) {
            double x=was.edgeX-was.edgeFx*back,z=was.edgeZ-was.edgeFz*back;
            double surface=s.waterSurface((int)Math.floor(x),(int)Math.floor(z));
            if(surface<=Air.DRY) continue;
            add(new Throw(WAVE,x,z,was.edgeFx,was.edgeFz,surface,AirThrows.ORCA_WAVE));
            return;
        }
    }
    private void add(Throw thrown) {throwing.add(thrown);total+=thrown.rate();}

    @Override public void emit(Air.State s,double share) {
        if(throwing.isEmpty()||share<=0||total<=0) return;
        var random=s.random;
        for(var thrown:throwing) {
            int count=Air.count(s,share*thrown.rate()/total);
            switch(thrown.kind()) {
                case BLOW->WhaleThrows.spout(s,thrown.x(),thrown.surface(),thrown.z(),count,AirThrows.ORCA);
                case BOW->{
                    for(int i=0;i<count;i++) {
                        double across=(random.nextDouble()-.5)*1.2;
                        double x=thrown.x()-thrown.fz()*across,z=thrown.z()+thrown.fx()*across;
                        if(!Air.inSight(s,x,thrown.surface(),z)) break;
                        // Pushed forward and out to the sides, the shape of a bow wave, and low.
                        double out=Math.signum(across)*.08;
                        Air.draw(s,random.nextInt(2)==0?AtmosphereContent.SEA_FOAM:ParticleTypes.SPLASH,x,thrown.surface(),z,
                                thrown.fx()*.18-thrown.fz()*out,.08+random.nextDouble()*.12,thrown.fz()*.18+thrown.fx()*out);
                    }
                }
                default->{
                    for(int i=0;i<count;i++) {
                        double across=(random.nextDouble()-.5)*2*STRETCH;
                        double x=thrown.x()-thrown.fz()*across,z=thrown.z()+thrown.fx()*across;
                        double surface=s.waterSurface((int)Math.floor(x),(int)Math.floor(z));
                        // Over the ice itself nothing is born: the spray that lands there is thrown from the water.
                        if(surface<=Air.DRY||!Air.inSight(s,x,surface,z)) continue;
                        double ahead=.22+random.nextDouble()*.18;
                        switch(i%8) {
                            case 0->Air.draw(s,AtmosphereContent.BLOW,x,surface+.2,z,thrown.fx()*.05,.05+random.nextDouble()*.04,
                                    thrown.fz()*.05);
                            case 3,6->Air.draw(s,AtmosphereContent.SEA_FOAM,x,surface+.05,z,thrown.fx()*ahead*.6,
                                    .05+random.nextDouble()*.05,thrown.fz()*ahead*.6);
                            case 7->Air.draw(s,AtmosphereContent.RIPPLE,x,surface+.01,z,0,.8,0);
                            default->Air.draw(s,ParticleTypes.SPLASH,x,surface,z,thrown.fx()*ahead,.32+random.nextDouble()*.26,
                                    thrown.fz()*ahead);
                        }
                    }
                }
            }
        }
    }
}
