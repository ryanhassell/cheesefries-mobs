package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.ReefShark;

/** MORE FAUNA MF-B13 (reef_shark.md 9): what the reef shark's model (MF-I13) needs of one shark this frame. The behaviour card
 *  writes it; the install card animates every {@link ReefShark.Act}. The server syncs {@code act}, {@code beat}, {@code tellTicks}
 *  and {@code baby}; {@code individual} comes from the UUID; the swim motion (turn, work) is client side. MF-V3: the voice hook plays
 *  the two events (strike, splash); the server already plays them at their cause. */
public class ReefSharkRenderState extends LivingEntityRenderState {
    public ReefShark.Act act=ReefShark.Act.CRUISE;
    /** The tail beat rate, 0 to 1 (never 0: a shark keeps swimming). */
    public float beat=.5F;
    /** The synced tell counter: 0, or 1 + ticks of the 10-tick tell shown ({@code Tell.progress} turns it into a blend). */
    public int tellTicks;
    /** A pup (the model draws the same parts at .35 scale). */
    public boolean baby;
    /** A number of its own, 0 to 1, from the UUID, that puts its beat out of step with the next shark's. */
    public float individual;

    /** Every sound the reef shark makes (MF-V3, reef_shark.md 8; no pup voice, no call). */
    public enum Voice {STRIKE("strike"),SPLASH("splash");
        /** The part of the event name: {@code mob.reef_shark.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="reef_shark";
    /** MF-V3: one call per voice event plays it where the shark is ({@link FaunaVoiceHook}). */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}

    // ---- MF-I13: what the renderer adds each frame (the install card animates every Act; see ReefSharkMotion)
    /** How much of each {@link ReefShark.Act} is in the pose, by ordinal; the renderer eases it over a few ticks so a change of act is a
     *  blend and never a snap. NULL means "exactly {@link #act}" (the studio and the unit tests). All zero is the straight, level rest pose. */
    public float[] weight;
    /** The tail stroke's phase, radians, accumulated a tick at a time at the rate the beat sets (a phase that is only ever added to never jumps). */
    public float stroke;
    /** How hard it is turning, -1 to 1, positive to its right ({@code SwimMotion.turn}), and its own pitch in radians, nose down positive. */
    public float turn,pitch;
    /** A brief broadside look during an adult's curious pass, positive to its right. */
    public float glance;
    /** Progress of the tell, 0 to 1 ({@code Tell.progress} of the synced counter against the 10 ticks): it holds its pose while it runs. */
    public float tell;
    /** The idle life's share, 0 to 1 (1 in the game). The studio's rest pose sets 0 so it is the picked look's straight pose to the texel. */
    public float idle=1F;
}
