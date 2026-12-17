package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** MORE FAUNA MF-B19 (freshwater_mussel.md 9). THE RENDER CONTRACT of the freshwater mussel: what the install's model (MF-I19)
 *  reads off the entity, and the one hook MF-V4 fills with sound. A mussel is a plain {@code Entity} (a {@code Crawler}), not a
 *  living one, so this is an {@link EntityRenderState}; the renderer fills it each frame from the entity's eased client fields
 *  ({@code shut}, {@code bury}) and its synced kind, winter and plough flags.
 *
 *  <p>{@link Pose} is every state of the design: OPEN (the gape breath, siphons out), CLAMPED (the snap, then the pull down) and
 *  PLOUGH (foot out, the shell rocking). Nothing here is eased: the renderer lerps the entity's values. */
public final class FreshwaterMusselRenderState extends EntityRenderState {
    /** Every state the model draws. */
    public enum Pose {OPEN,CLAMPED,PLOUGH}
    /** The two kinds, one rig and two skins. */
    public enum Kind {PEARL,SWAN}
    /** Every sound the mussel makes (MF-V4, freshwater_mussel.md 8). */
    public enum Voice {CLAMP("clamp");
        /** The part of the event name: {@code mob.<animal>.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="freshwater_mussel";

    public Pose pose=Pose.OPEN;
    public Kind kind=Kind.PEARL;
    /** 0 shut to 1 open (the Crawler's eased {@code shut}, inverted). */
    public float gape=1F;
    /** Units (1/16 block) of the shell under the bed line: 3 open, 4 shut, one more in the local winter. */
    public float bury=3F;
    /** 0..1 through the foot cycle of a plough bout. */
    public float plough;
    /** 0..1 from the UUID: the phase of its gape breath and its valve clap. */
    public float individual=.37F;
    /** The local winter: the gape opens half as often. */
    public boolean winter;
    /** MF-I19. The entity's heading in degrees (lerped by the renderer). */
    public float yaw;
    /** MF-I19. 0 siphon drawn in to 1 out. The renderer eases it from the entity's flags (snaps in within 3 ticks, comes out over 20:
     *  the Crawler's own {@code shut} takes 12.5 ticks either way, so it cannot give the slow reopening of freshwater_mussel.md M4). */
    public float siphon=1F;
    /** MF-I19. 0..1 how far the shell has rocked over onto its ventral edge for a plough bout; the renderer eases it. */
    public float rock;

    /** MF-V4: plays the voice's event where the animal is ({@link FaunaVoiceHook}). The server already plays each at its cause, so a caller
     *  uses the hook only for a voice the server cannot time. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
