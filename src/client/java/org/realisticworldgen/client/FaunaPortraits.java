package org.realisticworldgen.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.realisticworldgen.client.WildlifeDiscoveries.Entry;

/** The left index uses engraved silhouettes. Only the chosen entry needs a live 3-D viewport. */
final class FaunaPortraits {
    private FaunaPortraits() {}

    static void stamp(GuiGraphicsExtractor g, Entry entry, int x, int y) {
        if (!entry.seen()) {
            FaunaSilhouettes.draw(g,entry.species(),x,y,1,0xffb7a17e);
            return;
        }
        int ink = entry.form().equals("shiny") ? 0xff943e20 : 0xff294f43;
        FaunaSilhouettes.draw(g,entry.species(),x,y+1,1,0xffd7ad6f);
        FaunaSilhouettes.draw(g,entry.species(),x,y,1,ink);
    }
}
