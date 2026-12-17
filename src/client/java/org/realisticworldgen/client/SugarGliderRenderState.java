package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** R401, R334. What the sugar glider's model needs of one glider this frame.
 *
 *  All of it is either a hard state the server decided or a blend the entity has already eased on the client, never a
 *  thing the model works out for itself from a velocity: a membrane that opened because the model guessed would open a
 *  frame or two after the animal left the tree, and a glider whose wing arrives late is a glider falling. */
public final class SugarGliderRenderState extends LivingEntityRenderState {
    public MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    /** 0 to 1 through the current piece of work, synced from the server. */
    public float phase;
    /** 1 when it is on bark rather than on the ground. */
    public float climb;
    /** Whether it is going DOWN the trunk, which a glider does head first. */
    public boolean headDown;
    /** 0 folded against the flank, 1 stretched out: the whole silhouette in a glide. */
    public float spread;
    /** 1 when it is curled in a ball in the den. */
    public float sleep;
    /** 1 when it has frozen and is staring at something. */
    public float alarm;
    /** -1 to 1: how hard the tail is steering the glide. */
    public float steer;
    /** Riding a player, and which shoulder, so it leans into the neck from the right side. */
    public boolean riding,leftShoulder;
    /** A number of its own, 0 to 1, so a colony of them never twitches as one animal. */
    public float individual;
}
