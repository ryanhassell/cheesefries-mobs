package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.Direction;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** MORE FAUNA MF-B3 (badger.md 9). THE RENDER CONTRACT of the badger: what the install's model reads off the entity, and the one hook
 *  MF-V1 fills with sound. The install (MF-I3) writes {@code BadgerModel} and {@code BadgerRenderer} to this; no renderer is drawn
 *  until then, and the animal is dark (not in any spawn list, stock row or creative tab) until MF-I3 lists it as live.
 *
 *  <p>{@link State} is every state of the design: the server decides the ones it can ({@code Badger#doing()}, the sync'd {@code burrowed},
 *  its trend, the display and bite flags) and the client adds the three gaits from the speed ({@link #stateOf}). HIDDEN draws nothing;
 *  ENTER sinks nose first and EMERGE rises head first; PLAY is the cub's. Nothing here is eased: the renderer fills it each frame. */
public final class BadgerRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum State {IDLE,WALK,TROT,RUN,SNIFF,SNUFFLE,DIG,GROOM,ENTER,EMERGE,HIDDEN,DISPLAY,BITE,PLAY}
    /** Every sound the badger makes (MF-V1 gives each an event). */
    public enum Voice {CHURR("churr"),SNORT("snort"),GROWL("growl"),DIG("dig"),CUB_WHICKER("cub.whicker");
        /** The part of the event name: {@code mob.badger.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="badger";

    public State state=State.IDLE;
    /** 0 up to 1 fully under the mouth (the sink). */
    public float burrowed;
    /** 0 to 1 through the current piece of work (the dig, the snuffle, the groom). */
    public float phase;
    /** The face of the mouth it works at (the bank it digs faces the opposite way), null for none. */
    public Direction mouthFace;
    /** 0 to 1 from the UUID: puts its glances and ear flicks out of step with the next badger. */
    public float individual=.37F;
    /** A cub: half the size, the proportions of a young animal. */
    public boolean cub;

    /** Speeds in blocks per tick for the gaits: WALK (duty .65) from {@link #WALK_AT}, TROT (the usual foraging pace, .48) from
     *  {@link #TROT_AT}, RUN (a gallop, .33, never a bound) from {@link #RUN_AT}. */
    public static final double WALK_AT=.015,TROT_AT=.08,RUN_AT=.17;

    /** The state the entity's synced fields and speed describe. {@code trend}: 1 sinking, -1 rising, 0 steady. */
    public static State stateOf(MobBehaviour.Doing doing,boolean displaying,boolean biting,float burrowed,int trend,double speed) {
        if(burrowed>=.99F) return State.HIDDEN;
        if(burrowed>0F) return trend<0?State.EMERGE:State.ENTER;
        if(biting) return State.BITE;
        if(displaying) return State.DISPLAY;
        switch(doing) {
            case DIG: return State.DIG;
            case SNIFF: return State.SNIFF;
            case GROOM: return State.GROOM;
            case PLAY: return State.PLAY;
            case SCAVENGE: return State.SNUFFLE;
            default: break;
        }
        if(speed>=RUN_AT) return State.RUN;
        if(speed>=TROT_AT) return State.TROT;
        if(speed>=WALK_AT) return State.WALK;
        return State.IDLE;
    }

    /** MF-V1: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); a young animal's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
