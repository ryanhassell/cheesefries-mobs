package org.realisticworldgen.client;

import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import org.realisticworldgen.fabric.Crab;
import org.realisticworldgen.fabric.FlyingFish;
import org.realisticworldgen.fabric.HermitCrab;
import org.realisticworldgen.fabric.Heron;
import org.realisticworldgen.fabric.SeaOtter;

/** R398. The idle voices of this mod's animals, said where they are and how they are.
 *
 *  Hurt, death and every voice tied to a behaviour stay where they belong -- on the animal, at the instant the thing
 *  happens, played by the server the way every mob in the game speaks. An otter's knock fires on the tick a blow lands,
 *  a heron's bill clatters as it flushes. Those are right already and nothing here touches them.
 *
 *  What vanilla's ambient timer cannot do is the four things R398 asks for beyond having a sound at all, so the idle
 *  voice is said here instead:
 *
 *  <ul>
 *  <li>IT ANSWERS WHERE IT IS MADE. Under water it is the muffled variant and not a filter -- water does not roll the
 *      top off a sound, it changes what the sound IS by the time it has travelled any distance. Under a roof it carries
 *      a chamber's tail. In wind it is lost, because a voice a hundred blocks downwind of a gale is gone; in cold still
 *      air it carries further than it has any right to, which is why a winter morning is so loud.
 *  <li>IT ANSWERS THE ANIMAL'S STATE. A beast at rest speaks quietly and seldom; one that is moving hard, hurt, or has
 *      something near it speaks louder and more often.
 *  <li>IT DOES NOT STACK. Every voice goes through {@link Air#speak}, the same gate the biome one-shots use, so a raft
 *      of otters or a colony is a voice at a time and never a chorus -- and the animals are taken NEAREST FIRST, so the
 *      one a player can actually see is the one they hear.
 *  <li>A YOUNG ANIMAL IS A SMALLER ONE. The pitch is lifted for a baby, which is exactly what a smaller resonator does
 *      and is the same rule vanilla applies to its own mobs.
 *  </ul>
 *
 *  The animals are named here rather than asked, because the mod's animals do not share a supertype.
 *
 *  WHICH ANIMALS ARE HERE, and it is a choice with a reason rather than a list that grew. An animal speaks at rest
 *  through exactly one of two mechanisms and never both, or a player hears it twice:
 *  <ul>
 *  <li>through {@code getAmbientSound} on the mob, which the SERVER runs, so every player in earshot hears the same
 *      call from the same place -- which is what a herd, a colony or a haul-out needs, because those are things
 *      several players stand round together;
 *  <li>through this class, which the client runs for its own player only, and which is worth the trade for the small,
 *      quiet, near things whose voices R398 says must answer the wind, the cold, a roof and the water -- a crab
 *      clicking two blocks away is a different sound in a gale and this is the only place that arithmetic exists.
 *  </ul>
 *  So the musk ox, reindeer, bear, gannet, pelican, penguin, pangolin, dung beetle, walrus, narwhal and ibex say their
 *  resting voice from the mob; the otter, the heron, the crab and the hermit crab say theirs here. A lane adding an
 *  animal picks one, and {@link #idle} returning null for an animal that has {@code getAmbientSound} is not an
 *  omission -- it is the other half of this rule. */
final class AnimalVoices implements AirEffect {
    /** How far an idle voice is worth saying from, and the ticks between one animal speaking and the same one again. */
    static final double FAR=40;
    static final int REST=260,BUSY=110;

    private final Int2LongOpenHashMap due=new Int2LongOpenHashMap();

    @Override public String name() {return "animal voices";}
    @Override public double want(Air.State s) {return 0;}
    @Override public void emit(Air.State s,double share) {}

    @Override public void voice(Air.State s) {
        // s.living is already nearest first, so the animal a player can see is the one that gets the gate.
        for(var animal:s.living) {
            String sound=idle(animal);
            if(sound==null&&!BigFaunaIdle.supported(animal)) continue;
            double distance=s.distance(animal.getX(),animal.getEyeY(),animal.getZ());
            if(distance>FAR) continue;
            double effort=Breath.effort(animal);
            long at=due.getOrDefault(animal.getId(),0L);
            if(at==0) {due.put(animal.getId(),s.time+REST);continue;}
            if(s.time<at) continue;
            int period=(int)Math.round(REST-(REST-BUSY)*effort);
            due.put(animal.getId(),s.time+period/2+s.random.nextInt(Math.max(2,period)));
            float volume=(float)(.75*carry(s,animal)*(.7+.5*effort));
            if(volume<=.05F) continue;
            if(sound==null) {
                var call=BigFaunaIdle.choose(animal,s.random.nextInt(8));
                if(call!=null)Air.speak(s,call.event(),animal.getX(),animal.getEyeY(),animal.getZ(),
                        volume,.97F+s.random.nextFloat()*.06F);
                continue;
            }
            // The older species share one file between ages.
            float pitch=(animal.isBaby()?1.45F:1F)*(.94F+s.random.nextFloat()*.12F);
            Air.speak(s,sound,animal.getX(),animal.getEyeY(),animal.getZ(),volume,pitch);
        }
        if(due.size()>96) due.clear();
    }

    /** What this animal says when it has nothing in particular to say, and under water where it matters. Null for one
     *  that does not speak at rest at all, which is most of them: silence is a choice here, not an omission. */
    static String idle(LivingEntity animal) {
        if(animal instanceof SeaOtter) return "mob.otter.squeak";
        if(animal instanceof Heron heron) return heron.isInWater()?null:"mob.heron.croak";
        if(animal instanceof Crab) return "mob.crab.click";
        if(animal instanceof HermitCrab) return "mob.hermitcrab.scrape";
        // A flying fish makes no sound at rest; it has nothing to make one with. Its voice is its body leaving the
        // water, and that is played where it happens.
        if(animal instanceof FlyingFish) return null;
        return null;
    }

    /** How well a voice carries from there to here: the one place R398's "answers where it is made" is arithmetic
     *  rather than a choice of file. */
    private double carry(Air.State s,LivingEntity animal) {
        double near=Air.fade(s.distance(animal.getX(),animal.getEyeY(),animal.getZ()),8,FAR);
        if(near<=0) return 0;
        // Wind takes a voice away with it, and a gale takes it altogether.
        double wind=1-.75*Math.clamp(s.wind/AirWind.STORM,0,1);
        // Cold still air is denser and quieter, and a voice in it carries much further than it has any right to, which
        // is why a winter morning sounds so close.
        double cold=s.freezing&&s.wind<AirWind.CALM*1.5?1.25:1;
        // Under a roof, the room holds it: not louder, but it does not run away either.
        var pos=BlockPos.containing(animal.getX(),animal.getEyeY(),animal.getZ());
        boolean roofed=s.level.getBrightness(LightLayer.SKY,pos)<6;
        double chamber=roofed?1.12:1;
        // Under water a voice barely gets out at all, and what does is close and dull.
        double water=animal.isInWater()!=s.underwater?.35:1;
        return near*wind*cold*chamber*water;
    }
}
