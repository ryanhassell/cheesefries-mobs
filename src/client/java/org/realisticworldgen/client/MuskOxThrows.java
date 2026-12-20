package org.realisticworldgen.client;

import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.MuskOx;
import java.util.ArrayList;
import java.util.List;

/** R378. The powder a musk ox throws when it puts its head down and goes.
 *
 *  R378 asks for "a musk ox lowering its horns in the snow throws powder", and HALF OF THAT ALREADY EXISTS and is not
 *  touched here. {@link MuskOx#setDisplaying} throws a burst of snow on the tick the RING CLOSES -- the animal's own
 *  code, on the server, at the moment the herd turns outward -- and R399's last rule is that a thing already working
 *  wins. It is left exactly as it is.
 *
 *  What had nothing at all is THE CHARGE. A musk ox in the ring does not chase: it lunges a couple of blocks at
 *  whatever has come inside, puts it on its horns and returns to its station. That lunge is the most violent thing
 *  the animal does and, at the distance a player watches a herd from, it is invisible -- a grey shape moves a body
 *  length and stops. With snow coming off its feet it is a charge.
 *
 *  It is hung off the animal's state and the ground, never a timer, and neither of the two things it asks is a guess:
 *  <ul>
 *  <li>THE RING IS CLOSED. {@code displaying()} is synchronised, because the model draws the lowered head from it, so
 *      the client knows a herd is in its ring without being told anything new. An ox that is not in the ring is a
 *      grazing animal and throws nothing however fast it is walking.</li>
 *  <li>IT IS ACTUALLY MOVING. The charge itself is a server-side counter and is not sent, and it does not need to
 *      be: what a charge IS, is the animal covering ground. So the client measures it the way {@link Footfalls}
 *      measures a stride -- how far the body moved since last tick -- and anything over {@link #LUNGE} is a lunge.
 *      That is a physical test rather than a flag, which is what R399 asks for wherever one will do.</li>
 *  </ul>
 *  And the powder is only thrown where there is snow to throw: the block under the hooves is asked, so a ring that
 *  closes on bare tundra gravel kicks grit and one in a drift comes up white, without either being named here --
 *  {@link GroundParticle} takes its colour from the ground it was born over. */
final class MuskOxThrows extends AnimalThrows {
    /** How far off a charge is worth drawing: {@link Air}'s shared list of things nearby reaches 36 blocks, so a herd
     *  further off than that is not in it and nothing here can reach one. */
    static final double FAR=36;
    /** Blocks a tick over which the animal is charging rather than walking. A grown musk ox walks at about .07. */
    static final double LUNGE=.17;
    /** Particles a tick one charging animal is worth. */
    static final double POWDER=3.4;

    /** Where each ox was last tick, so its speed is the ground it covered. */
    private final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<double[]> last=new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
    /** The charging animals this tick, and how hard each is going. */
    private final List<MuskOx> charging=new ArrayList<>();
    private final List<Double> force=new ArrayList<>();
    private double total;

    @Override public String name() {return "musk ox powder";}
    @Override public double cap() {return 18;}

    @Override void forget() {
        last.clear();charging.clear();force.clear();total=0;
    }

    @Override double survey(Air.State s) {
        charging.clear();force.clear();total=0;
        for(var entity:s.entities) {
            if(!(entity instanceof MuskOx ox)) continue;
            int id=ox.getId();
            var seen=last.get(id);
            double dx=0,dz=0;
            if(seen!=null) {dx=ox.getX()-seen[0];dz=ox.getZ()-seen[1];}
            if(seen==null) last.put(id,new double[]{ox.getX(),ox.getZ()});
            else {seen[0]=ox.getX();seen[1]=ox.getZ();}
            if(!ox.displaying()||!ox.onGround()) continue;
            double moved=Math.hypot(dx,dz);
            if(moved<LUNGE) continue;
            double near=Air.fade(s.distance(ox.getX(),ox.getY(),ox.getZ()),18,FAR);
            if(near<=0) continue;
            double hard=Math.clamp(moved/LUNGE,1,2.2)*near;
            charging.add(ox);force.add(hard);total+=POWDER*hard;
        }
        if(last.size()>64&&charging.isEmpty()) last.clear();
        return total;
    }

    @Override public void emit(Air.State s,double share) {
        if(charging.isEmpty()||share<=0||total<=0) return;
        var random=s.random;var pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<charging.size();i++) {
            var ox=charging.get(i);
            // The ground under the hooves, asked of the block: loose ground comes up and everything else does not.
            var under=s.level.getBlockState(pos.set(ox.getBlockX(),(int)Math.floor(ox.getY()-.02),ox.getBlockZ()));
            var kind=Footfalls.kind(s,under);
            if(kind==Footfalls.Kind.NONE||kind==Footfalls.Kind.SPLASH) continue;
            int count=Air.count(s,share*POWDER*force.get(i)/total);
            double y=ox.getY()+.06;
            for(int n=0;n<count;n++) {
                double x=ox.getX()+(random.nextDouble()-.5)*1.1,z=ox.getZ()+(random.nextDouble()-.5)*1.1;
                if(!Air.inSight(s,x,y,z)) break;
                // Thrown up and BACK along the charge, which is where a hoof puts it, and hanging for a moment after
                // the animal has gone past -- the powder is what is left standing where the charge was.
                boolean grain=kind!=Footfalls.Kind.POWDER&&random.nextDouble()<.5;
                Air.draw(s,grain?AtmosphereContent.STEP_GRAIN:AtmosphereContent.STEP_PUFF,x,y,z,
                        (random.nextDouble()-.5)*.16,.06+random.nextDouble()*.14,(random.nextDouble()-.5)*.16);
            }
        }
    }
}
