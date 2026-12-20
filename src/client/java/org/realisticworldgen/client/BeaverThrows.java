package org.realisticworldgen.client;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.particles.ParticleTypes;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.Beaver;
import org.realisticworldgen.fabric.mob.GnawTreeGoal;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import java.util.ArrayList;
import java.util.List;

/** R378, R301. What a beaver throws while it works: chips off the trunk, a slap on the water, and a wake behind a log.
 *
 *  Each of the three is read off the animal's own synchronised state, never a clock of this effect's:
 *  <ul>
 *  <li>CHIPS, while it gnaws. {@code GnawTreeGoal} bites every {@link GnawTreeGoal#BITE_EVERY} ticks -- the sound is on
 *      that beat -- and sends how far through the pass it is as the phase, so the bite count is read straight back out
 *      of the phase and the chips fly on the bite. They come off the trunk at the height of the teeth, back toward the
 *      animal and out to the sides, and they are {@link ChipParticle}s: where one falls on water it FLOATS and goes where
 *      the water goes, which is R378's own "float off downstream".</li>
 *  <li>THE SLAP, on the tick {@link Beaver#slaps()} changes: the tail comes down flat on the water behind the animal,
 *      and a crack of spray goes up with a ring spreading from it. Only on water, asked of the block (R399): a beaver
 *      that slapped on a bank would throw nothing, and does.</li>
 *  <li>THE WAKE, for as long as it is swimming with a log on its back and moving: rings laid behind it one after another,
 *      which from a bank is the V a towing beaver draws across its pond -- the single clearest sign, after the log
 *      itself, that the colony is building tonight.</li>
 *  </ul>
 *  Putting a log INTO the dam throws nothing: the block appearing in the dam is the thing a player reads, and the mud
 *  sound is on the same beat. The tree COMING DOWN throws nothing either: the trunk vanishing and the logs lying toward
 *  the water are block changes a player sees for themselves, and the crack is heard. */
final class BeaverThrows extends AnimalThrows {
    /** Where the teeth are: out in front of the animal's middle along its head, and up off the ground. */
    static final double MOUTH=.55,MOUTH_UP=.30;
    /** How far behind the middle the tail is, and how far behind a towing beaver its wake is laid. */
    static final double TAIL=.75,STERN=.60;
    /** How fast a towing beaver has to be going to lay a wake, blocks a tick. */
    static final double TOWING=.045;

    private static final byte CHIPS=0,SLAP=1,WAKE=2;
    private record Throw(byte kind,Beaver beaver,double x,double y,double z,double fx,double fz,double rate) {}
    private static final class Watch {byte doing,bite,slaps;double lastX,lastZ;}

    private final Int2ObjectOpenHashMap<Watch> watched=new Int2ObjectOpenHashMap<>();
    private final List<Throw> throwing=new ArrayList<>();
    private double total;

    @Override public String name() {return "beaver throws";}
    @Override public double cap() {return AirThrows.BEAVER_CAP;}

    /** Which bite of the pass the phase says it is on. The phase is sent in hundredths, truncated, so the tick it
     *  stands for is rounded UP -- which lands on the bite itself rather than a tick short of it. */
    static int bite(float phase) {return (int)Math.ceil(phase*GnawTreeGoal.PASS_TICKS-1e-6)/GnawTreeGoal.BITE_EVERY;}

    @Override void forget() {
        watched.clear();throwing.clear();total=0;
    }

    @Override double survey(Air.State s) {
        throwing.clear();total=0;
        for(var entity:s.entities) {
            if(!(entity instanceof Beaver beaver)) continue;
            var was=watched.get(beaver.getId());
            byte doing=(byte)beaver.doing().ordinal(),bite=(byte)bite(beaver.phase()),slaps=beaver.slaps();
            if(was==null) {
                was=new Watch();was.doing=doing;was.bite=bite;was.slaps=slaps;was.lastX=beaver.getX();was.lastZ=beaver.getZ();
                watched.put(beaver.getId(),was);
                continue;
            }
            double moved=Math.hypot(beaver.getX()-was.lastX,beaver.getZ()-was.lastZ);
            if(s.distance(beaver.getX(),beaver.getY(),beaver.getZ())<=AirThrows.NEAR_FAR) {
                byte gnaw=(byte)MobBehaviour.Doing.GNAW.ordinal();
                if(doing==gnaw&&was.doing==gnaw&&bite!=was.bite) {
                    double yaw=Math.toRadians(beaver.getYHeadRot()),hx=-Math.sin(yaw),hz=Math.cos(yaw);
                    add(new Throw(CHIPS,beaver,beaver.getX()+hx*MOUTH,beaver.getY()+MOUTH_UP,beaver.getZ()+hz*MOUTH,hx,hz,
                            AirThrows.CHIPS));
                }
                double yaw=Math.toRadians(beaver.yBodyRot),fx=-Math.sin(yaw),fz=Math.cos(yaw);
                if(slaps!=was.slaps) {
                    double tx=beaver.getX()-fx*TAIL,tz=beaver.getZ()-fz*TAIL;
                    double surface=swimming(s,beaver,tx,tz);
                    if(surface>Air.DRY) add(new Throw(SLAP,beaver,tx,surface,tz,fx,fz,AirThrows.SLAP));
                }
                if(beaver.carrying()&&moved>=TOWING) {
                    double wx=beaver.getX()-fx*STERN,wz=beaver.getZ()-fz*STERN;
                    double surface=swimming(s,beaver,wx,wz);
                    if(surface>Air.DRY) add(new Throw(WAKE,beaver,wx,surface,wz,fx,fz,AirThrows.WAKE));
                }
            }
            was.doing=doing;was.bite=bite;was.slaps=slaps;was.lastX=beaver.getX();was.lastZ=beaver.getZ();
        }
        if(watched.size()>64&&throwing.isEmpty()) watched.clear();
        return total;
    }
    /** The water's own surface at this point, if the beaver is swimming in it -- floating with its back at the top --
     *  or {@link Air#DRY}. Asked of the block (R399), so the bank, the dam and the lodge roof are never water. */
    private static double swimming(Air.State s,Beaver beaver,double x,double z) {
        double surface=s.waterSurface((int)Math.floor(x),(int)Math.floor(z));
        if(surface<=Air.DRY) return Air.DRY;
        return beaver.getY()<=surface+.2&&beaver.getY()>=surface-1.1?surface:Air.DRY;
    }
    private void add(Throw thrown) {throwing.add(thrown);total+=thrown.rate();}

    @Override public void emit(Air.State s,double share) {
        if(throwing.isEmpty()||share<=0||total<=0) return;
        var random=s.random;
        for(var thrown:throwing) {
            int count=Air.count(s,share*thrown.rate()/total);
            double x=thrown.x(),y=thrown.y(),z=thrown.z(),fx=thrown.fx(),fz=thrown.fz();
            if(!Air.inSight(s,x,y,z)) continue;
            switch(thrown.kind()) {
                case CHIPS->{
                    for(int i=0;i<count;i++) {
                        // Off the trunk back toward the animal and out to either side, up a little and falling.
                        double side=(random.nextDouble()-.5)*.24;
                        Air.draw(s,AtmosphereContent.WOOD_CHIP,x+(random.nextDouble()-.5)*.2,y+(random.nextDouble()-.5)*.15,
                                z+(random.nextDouble()-.5)*.2,-fx*(.05+random.nextDouble()*.08)-fz*side,
                                .10+random.nextDouble()*.12,-fz*(.05+random.nextDouble()*.08)+fx*side);
                    }
                }
                case SLAP->{
                    for(int i=0;i<count;i++) {
                        if(i==0) {Air.draw(s,AtmosphereContent.RIPPLE,x,y+.01,z,0,.85,0);continue;}
                        // A flat tail on water throws a CRACK of spray straight up and a little back, not a fountain.
                        Air.draw(s,i%4==1?AtmosphereContent.SEA_FOAM:ParticleTypes.SPLASH,
                                x+(random.nextDouble()-.5)*.5,y,z+(random.nextDouble()-.5)*.5,
                                -fx*.06+(random.nextDouble()-.5)*.14,.34+random.nextDouble()*.22,
                                -fz*.06+(random.nextDouble()-.5)*.14);
                    }
                }
                default->{
                    // One ring at a time behind it; a train of rings from a moving thing is its wake.
                    for(int i=0;i<count;i++)
                        Air.draw(s,i==0?AtmosphereContent.RIPPLE:ParticleTypes.SPLASH,x,y+.01,z,
                                i==0?0:-fx*.04,i==0?.30:.08,i==0?0:-fz*.04);
                }
            }
        }
    }
}
