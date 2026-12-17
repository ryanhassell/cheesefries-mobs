package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Saiga;
import org.realisticworldgen.fabric.fauna.SaigaCoat;

/** BIG FAUNA BF-B5 (2.5 item 4). THE RENDER CONTRACT of the saiga: what the install's model reads off the entity, and the one hook
 *  BF-V fills with sound. The install (BF-I5) wrote {@code SaigaModel} and {@code SaigaRenderer} to this.
 *
 *  <p>{@link Pose} is every state of the design (1.6) and mirrors {@link org.realisticworldgen.fabric.fauna.Saiga.Work} one for one
 *  (the renderer fills it from {@code Saiga.work()}). Nothing here is eased: the renderer fills it each frame. */
public final class SaigaRenderState extends LivingEntityRenderState {
    /** Every state the model draws: idle (the nose breathes), walk, amble, gallop, graze, bolt, roar (males), sleep. */
    public enum Pose {IDLE,WALK,AMBLE,GALLOP,GRAZE,BOLT,ROAR,SLEEP}
    /** Every sound the saiga makes (BF-V gives each an event). */
    public enum Voice {NASAL_GRUNT,ROAR,LAMB_BLEAT}

    public Pose pose=Pose.IDLE;
    /** The coat by the local month: one rig, two coats (sandy in summer, nearly white in winter). */
    public SaigaCoat coat=SaigaCoat.SUMMER;
    /** A grown male carries horns; a female and a lamb never do (a lamb is {@code isBaby}). */
    public boolean male;
    /** 0 to 1 from the UUID: puts the nose breath, the ear flick and the stride out of step with the next saiga. */
    public float individual=.37F;

    /** Reads the entity: the synced state, at the frame. */
    public void from(Saiga saiga) {
        pose=Pose.valueOf(saiga.work().name());
        coat=saiga.coat();
        male=saiga.male();
        individual=saiga.individual();
    }

    /** BF-V fills this: one call per voice event the animal makes. Empty until then. */
    public void voice(Voice voice) {}
}
