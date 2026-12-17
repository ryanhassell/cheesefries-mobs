package org.realisticworldgen.fabric.fauna;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.realisticworldgen.fabric.AtmosphereContent;

/** MORE FAUNA MF-V1. Where run 1's animals (red deer, wild boar, badger, raccoon, lynx) look up and play their {@code mob.<animal>.<part>}
 *  events on the server, at the moment the behaviour happens. An event that is not registered (a unit test that has not run the registry)
 *  is silence, never an exception. A young animal's voice is its own event, so nothing here ever pitches a voice up: the spread is the
 *  same small one for every call. */
public final class FaunaVoice {
    private FaunaVoice() {}

    /** The event {@code mob.<animal>.<part>}, or null while it is not registered. */
    public static SoundEvent of(String animal,String part) {
        try {return AtmosphereContent.voice(animal,part);}
        catch(IllegalArgumentException notRegistered) {return null;}
    }

    /** Play it where the animal stands (to everyone near; an {@link Entity}, so a crawler that is not a Mob can speak too), unless this is the client or the event is not registered. */
    public static void say(Entity mob,String animal,String part,float volume) {
        if(mob.level().isClientSide()) return;
        var event=of(animal,part);
        if(event==null) return;
        mob.level().playSound(null,mob.getX(),mob.getY(),mob.getZ(),event,SoundSource.NEUTRAL,volume,
                .96F+mob.getRandom().nextFloat()*.08F);
    }
}
