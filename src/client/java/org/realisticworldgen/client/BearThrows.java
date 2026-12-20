package org.realisticworldgen.client;

import it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.BrownBear;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import java.util.ArrayList;
import java.util.List;

/** R378. What a brown bear throws while it works, so a player at a distance can tell what it is doing.
 *
 *  R304 gave the bear pieces of work that act on the world, and R378 asks that each of them be legible from
 *  further away than the animal's own animation is. All three are read from the bear's OWN STATE and never from a
 *  timer: {@link BrownBear#doing()} and {@link BrownBear#phase()} are synchronised for exactly this reason -- the
 *  goals say what the animal is doing and how far through it is, so the client can put the spray on the water on the
 *  same tick the paw reaches it instead of guessing a rhythm and drifting out of step with it.
 *
 *  THE SWIPE. {@code SWIPE} runs for fourteen ticks with the phase climbing, and the fish is taken at the BOTTOM of
 *  it -- so the strike is the moment the state leaves {@code SWIPE}, not the moment it enters. That single tick is
 *  where the spray goes, and it goes AT THE WATER: {@link Air.State#waterSurface} of the column the paw came down
 *  in, which is R399's first rule and the reason this does not draw a fountain on the bank. A swipe over dry ground
 *  throws nothing at all.
 *
 *  THE NEST. {@code RaidNestGoal} tears a nest open in five passes, and the nest's own block already throws its
 *  crumbs where the paw is, close up. What it does not do is read from across a clearing, so what is added is the
 *  bear's half rather than the nest's: comb torn loose and a thread of honey off the muzzle, thrown on the tick a
 *  pass ENDS (the phase falls back), out along the line the animal's head is on. Five throws, one a pass, and the
 *  raid is over when the goal says it is.
 *
 *  THE DIGGING, which the bear no longer does (reported from play: "get rid of the digging"): it grazes instead, and
 *  the grazing goal throws the plant's own bits on the server. The spoil is kept for any animal that still works the
 *  ground with {@code DigForageGoal} -- a steady low bid, thrown BACKWARD under the animal, for as long as the state
 *  holds.
 *
 *  Nothing is drawn for {@code STUNG}: the bees doing the stinging are vanilla's own and are already in the air. */
final class BearThrows extends AnimalThrows {
    /** How far off a bear's work is worth drawing. It is {@link Air}'s own shared list of things nearby that really
     *  bounds this -- that list reaches 36 blocks and no further -- so this is that reach and not a wish. */
    static final double FAR=36;
    /** Droplets one strike throws, bits of comb one pass tears loose, and earth a tick a working bear throws. */
    static final double SPRAY=11,COMB=5,SPOIL=.55;
    /** How far in front of its own head the bear's work is: the paw, the muzzle, the ground under it. */
    static final double REACH=1.35;

    static final byte STRUCK=1,TORE=2,DIGS=4;
    /** What each bear was doing last tick, and how far through it was. */
    private final Int2ByteOpenHashMap was=new Int2ByteOpenHashMap();
    private final Int2ByteOpenHashMap phase=new Int2ByteOpenHashMap();
    /** What each bear has done THIS tick: resolved in want, spent in emit. */
    private final Int2ByteOpenHashMap did=new Int2ByteOpenHashMap();
    private final List<BrownBear> here=new ArrayList<>();
    private double total;

    @Override public String name() {return "bear throws";}
    @Override public double cap() {return 26;}

    @Override void forget() {
        was.clear();phase.clear();did.clear();here.clear();total=0;
    }

    @Override double survey(Air.State s) {
        did.clear();here.clear();total=0;
        for(var entity:s.entities) {
            if(!(entity instanceof BrownBear bear)) continue;
            int id=bear.getId();
            var doing=bear.doing();
            byte now=(byte)doing.ordinal(),step=(byte)(bear.phase()*100);
            boolean knew=was.containsKey(id);
            byte before=was.put(id,now),lastPhase=phase.put(id,step);
            if(!knew) continue;                                   // the first sighting is not a piece of work
            if(s.distance(bear.getX(),bear.getY(),bear.getZ())>FAR) continue;
            byte done=0;
            // THE STRIKE: the tick the swipe ENDS, which is the tick the paw is in the water. A swipe abandoned
            // early -- the fish moved, the goal stopped -- never reached the bottom and throws nothing.
            if(before==(byte)MobBehaviour.Doing.SWIPE.ordinal()&&now!=before&&lastPhase>50) {done|=STRUCK;total+=SPRAY;}
            // A PASS of the raid ends when the phase falls back to start the next one.
            if(doing==MobBehaviour.Doing.RAID&&before==now&&step<lastPhase) {done|=TORE;total+=COMB;}
            // The bear no longer digs (reported from play); a boar that does would throw the same spoil.
            if(doing==MobBehaviour.Doing.DIG) {done|=DIGS;total+=SPOIL;}
            if(done!=0) {did.put(id,done);here.add(bear);}
        }
        if(was.size()>96&&did.isEmpty()) {was.clear();phase.clear();}
        return total;
    }

    @Override public void emit(Air.State s,double share) {
        if(here.isEmpty()||share<=0||total<=0) return;
        var random=s.random;
        for(var bear:here) {
            byte done=did.get(bear.getId());
            if(done==0) continue;
            // Where the work is: out in front of the head the animal is actually pointing, which the client has.
            double yaw=Math.toRadians(bear.getYHeadRot());
            double ahead=-Math.sin(yaw),across=Math.cos(yaw);
            double px=bear.getX()+ahead*REACH,pz=bear.getZ()+across*REACH;
            if((done&STRUCK)!=0) strike(s,bear,px,pz,share*SPRAY/total,random);
            if((done&TORE)!=0) {
                int count=Air.count(s,share*COMB/total);
                double y=bear.getY()+bear.getBbHeight()*(bear.reared()?.92:.62);
                for(int i=0;i<count;i++) {
                    if(!Air.inSight(s,px,y,pz)) break;
                    // Comb, and the honey that comes with it: torn outward and falling, not rising.
                    Air.draw(s,i%3==0?ParticleTypes.FALLING_HONEY:AtmosphereContent.FRAGMENT,
                            px+(random.nextDouble()-.5)*.5,y+(random.nextDouble()-.5)*.4,pz+(random.nextDouble()-.5)*.5,
                            ahead*.10+(random.nextDouble()-.5)*.14,.02+random.nextDouble()*.10,
                            across*.10+(random.nextDouble()-.5)*.14);
                }
            }
            if((done&DIGS)!=0) {
                int count=Air.count(s,share*SPOIL/total);
                double y=bear.getY()+.05;
                for(int i=0;i<count;i++) {
                    // The spoil: thrown back under the animal, low and fast, and a little dust hanging over it.
                    double x=px+(random.nextDouble()-.5)*.6,z=pz+(random.nextDouble()-.5)*.6;
                    if(!Air.inSight(s,x,y,z)) break;
                    boolean grain=random.nextDouble()<.7;
                    Air.draw(s,grain?AtmosphereContent.STEP_GRAIN:AtmosphereContent.STEP_PUFF,x,y,z,
                            -ahead*(.12+random.nextDouble()*.14),grain?.14+random.nextDouble()*.12:.03,
                            -across*(.12+random.nextDouble()*.14));
                }
            }
        }
    }

    /** The spray off a strike, at the water's own surface and nowhere else.
     *
     *  R399: the column in front of the paw is asked whether it is WATER, by the block, and the droplets are born at
     *  the fluid's own top face. A bear that swiped at a fish in a shallow and a bear that swiped at nothing on a
     *  gravel bar look different, because one of them threw water and the other did not. */
    private void strike(Air.State s,LivingEntity bear,double px,double pz,double share,net.minecraft.util.RandomSource random) {
        double surface=s.waterSurface((int)Math.floor(px),(int)Math.floor(pz));
        if(surface<=Air.DRY) surface=s.waterSurface(bear.getBlockX(),bear.getBlockZ());
        if(surface<=Air.DRY) return;
        int count=Air.count(s,share);
        for(int i=0;i<count;i++) {
            double x=px+(random.nextDouble()-.5)*1.1,z=pz+(random.nextDouble()-.5)*1.1;
            if(!Air.inSight(s,x,surface,z)) break;
            Air.draw(s,random.nextInt(4)==0?AtmosphereContent.SEA_FOAM:ParticleTypes.SPLASH,x,surface,z,
                    (random.nextDouble()-.5)*.30,.22+random.nextDouble()*.26,(random.nextDouble()-.5)*.30);
        }
    }
}
