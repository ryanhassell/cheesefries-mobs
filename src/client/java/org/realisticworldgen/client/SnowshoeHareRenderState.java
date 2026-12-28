package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.SnowshoeHare;
import org.realisticworldgen.planet.season.SeasonCoat;

/** MORE FAUNA MF-B6 (snowshoe_hare.md 9). What the snowshoe hare model needs of one hare this frame. The state enum is the entity's own
 *  ({@link SnowshoeHare.State}: IDLE, HOP, BOLT, WATCH, THUMP, FREEZE, GRAZE, BROWSE, FORM, SLEEP), because the server writes it; this
 *  class carries it, the coat (the synced skin byte in {@link SeasonCoat.Coat} order), the jink lean and the identity number. The install
 *  card (MF-I6) fills these in its renderer and animates every state. */
public final class SnowshoeHareRenderState extends LivingEntityRenderState {
    final CompanionMotion companion=new CompanionMotion();
    public SnowshoeHare.State state=SnowshoeHare.State.IDLE;
    /** The state it left, and how far across the change it is (0 just changed, 1 settled): the model blends the two poses, so a sit or a
     *  freeze is eased in and never snapped (MF-I6). The renderer writes both. */
    public SnowshoeHare.State from=SnowshoeHare.State.IDLE;
    public float mix=1F;
    /** 0 to 1 through a THUMP (the entity's own phase of the doing, written by the renderer). */
    public float phase;
    /** Which coat skin to draw. */
    public SeasonCoat.Coat coat=SeasonCoat.Coat.SUMMER;
    /** -1, 0 or 1: the body leans into a jink while it bolts. */
    public int jink;
    /** 0 to 1 from the UUID: puts its ears, blinks and breath out of step with the next hare. */
    public float individual=.5F;
    /** A leveret (the baby look). */
    public boolean leveret;

    /** The voices MF-V2 will give it. */
    public enum Voice {THUMP("thump"),SCREAM("scream"),GRUNT("grunt"),LEVERET_SQUEAK("leveret.squeak");
        /** The part of the event name: {@code mob.snowshoe_hare.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="snowshoe_hare";
    /** MF-V2: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); a young animal's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
