package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** TM-I2. What the termite model needs of one body this frame: the head-down pause eased on the client, the nip's swing, a number of
 *  its own, and the two skin flags. The gait comes from the walk animation the game already tracks. */
public final class TermiteRenderState extends LivingEntityRenderState {
    /** 0 to 1, head down: the pause at the end of a leg, eased by the entity so the head never snaps. */
    public float bow;
    /** 0 to 1 to 0, the nip: the head lunges and the jaws drop. The game's attack swing, which the server starts with the nip. */
    public float nip;
    /** A number of its own, 0 to 1, from the UUID: puts the feelers' twitch out of step with its neighbours'. */
    public float individual;
    /** The alarm skin (dark head, black jaw tips): a breach sent it out or turned it. */
    public boolean soldier;
    /** The paler nymph skin and its own build. {@link #isBaby} carries the same flag so the renderer picks the young model. */
    public boolean young;
}
