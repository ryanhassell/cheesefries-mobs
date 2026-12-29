package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.Narwhal;

/** R364. What the narwhal model needs of one animal this frame. */
public final class NarwhalRenderState extends LivingEntityRenderState {
    public Narwhal.Work work=Narwhal.Work.CRUISE;
    /** 0 to 1 through whatever it is doing, from the server, so a sweep of the tusk lands on the same tick. */
    public float phase;
    /** How far it is up in the hole with its head out, eased: coming up is a rise, not a teleport. */
    public float up;
    /** How far it is into a sweep of the tusk, which is the one fast thing it does. */
    public float sweep;
    /** STUN contribution in [0,sweep]. A standalone pose without tick history uses its work. */
    public float stunSweep=-1;
    float strikeWeight() {
        return stunSweep<0?(work==Narwhal.Work.STUN?sweep:0):stunSweep;
    }
    /** Signed lean towards a calling podmate. */
    public float answer;
    /** Whether the left tooth is exposed, and whether the right one has erupted too. */
    public boolean tusked;
    public boolean twinTusked;
    /** A number of its own, 0 to 1, so a pod does not beat its flukes as one body. */
    public float individual;
}
