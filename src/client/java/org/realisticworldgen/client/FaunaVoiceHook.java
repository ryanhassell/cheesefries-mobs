package org.realisticworldgen.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.realisticworldgen.fabric.AtmosphereContent;

/** MORE FAUNA MF-V1. The body of every {@code voice(Voice)} hook of run 1's render states (red deer, wild boar, badger, raccoon, lynx): one
 *  call plays that voice's event ({@code mob.<animal>.<part>}) where the animal stands, quietly and without a pitch-up for a young one.
 *
 *  <p>The renderer or the install calls the hook once at the moment the pose begins, for a voice the server cannot time (a grunt in a graze, the
 *  dig's scrape); the voices the server already plays at their cause ({@code CallGoal}'s roar, {@code ClashGoal}'s crack, hurt, death) are not
 *  called a second time. The files are the bear's loudness band, so the volume here stays 1: a voice is made quiet in its file, not in the call. */
final class FaunaVoiceHook {
    private FaunaVoiceHook() {}

    /** The event name of one voice: {@code event("red_deer","calf.bleat")} is {@code mob.red_deer.calf.bleat}. */
    static String event(String animal,String part) {return "mob."+animal+"."+part;}

    /** Whether a voice is a young animal's own event: its part carries the young name ahead of a dot ({@code calf.}, {@code piglet.}, {@code cub.}, {@code kit.}, {@code kitten.}). */
    static boolean young(String part) {return part.indexOf('.')>=0;}

    /** The pitch of one call: a small spread by the animal's own {@code individual} (0 to 1), and none for a young one, whose voice is its own recipe. */
    static float pitch(String part,float individual) {
        return young(part)?1F:.95F+Math.clamp(individual,0F,1F)*.1F;
    }

    /** Play the voice at the render state's position. Does nothing without a world, or if the event is not registered (logged by the registry, not here). */
    static boolean play(EntityRenderState state,String animal,String part,float individual) {
        var game=Minecraft.getInstance();
        var level=game==null?null:game.level;
        if(level==null) return false;
        SoundEvent sound;
        try {sound=AtmosphereContent.voice(animal,part);}
        catch(IllegalArgumentException missing) {return false;}
        level.playLocalSound(state.x,state.y,state.z,sound,SoundSource.NEUTRAL,1F,pitch(part,individual),false);
        return true;
    }

    static void play(EntityRenderState state,org.realisticworldgen.fabric.fauna.BigFaunaCall call,float individual) {
        var game=Minecraft.getInstance();
        if(game==null||game.level==null)return;
        game.level.playLocalSound(state.x,state.y,state.z,call.event(),SoundSource.NEUTRAL,1F,.97F+.06F*individual,false);
    }
}
