package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Anglerfish;

/** MORE FAUNA MF-B15 (design/more-fauna/anglerfish.md 9). What the anglerfish's model and glow layer need of one fish this frame: the
 *  render contract the behaviour card writes and the install card (MF-I15) animates, every pose of it. The glow sheet follows the
 *  pose ({@link Anglerfish.Pose#glow()}). */
public final class AnglerfishRenderState extends LivingEntityRenderState {
    /** HOVER, DRIFT, TEMPT, GULP, SWALLOW, SATED, DARK or FLOP (synced as one byte). */
    public Anglerfish.Pose pose=Anglerfish.Pose.HOVER;
    /** The game tick of the last gulp, -1 when none (the model times the jaw from it). */
    public int gulpTick=-1;
    /** 0..1 the swim cycle's speed. */
    public float swim;
    /** A number of its own, 0 to 1 (from the UUID): one fish's phase, side and sway, so no two beat together. */
    public float individual;
    public boolean inWater;
    /** Local time and interrupted release of the server's empty-post sweep. */
    public float searchAge=-1,searchWeight;
    /** MF-I15: the pose before this one, the share of the change to {@link #pose} that has run (0 to 1) and the ticks this pose has been
     *  shown. The renderer keeps them between frames; the model mixes the two poses over {@link AnglerfishModel#easeTicks}. */
    public Anglerfish.Pose prior=Anglerfish.Pose.HOVER;
    public float blend=1F,poseAge;

    /** MF-V3: plays the voice's event where the fish is ({@link FaunaVoiceHook}); the server already plays the gulp as it lands. */
    public void voice(Anglerfish.Voice voice) {FaunaVoiceHook.play(this,Anglerfish.ANIMAL,voice.part,individual);}
}
