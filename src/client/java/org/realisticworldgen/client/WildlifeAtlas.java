package org.realisticworldgen.client;

import org.realisticworldgen.atlas.WildlifeMap;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** The wildlife-only distribution has no planet map. Never load the bridge on it. */
public final class WildlifeAtlas {
    private WildlifeAtlas() {}
    public static void install() {
        WildlifeDiscoveries.changed=PlanetBridge::refresh;
    }
    public static boolean canOpen() {
        if(!WildlifeMap.available()) return false;
        var player=Minecraft.getInstance().player;
        if(player==null) return false;
        if(player.isCreative()) return true;
        var inv=player.getInventory();
        var key=Identifier.fromNamespaceAndPath("realistic_worldgen","atlas");
        for(int i=0;i<inv.getContainerSize();i++) {
            if(key.equals(BuiltInRegistries.ITEM.getKey(inv.getItem(i).getItem()))) return true;
        }
        return false;
    }
    public static void open(WildlifeDiscoveries.Entry e) {
        if(canOpen()&&e.seen()&&!e.dimension().isEmpty()) PlanetBridge.open(e);
    }
    private static final class PlanetBridge {
        static WildlifeMap.Sighting mark(WildlifeDiscoveries.Entry e) {
            // The Atlas expects an unqualified entity path for its pin labels.
            String path=WildlifeMorphs.speciesId(e.species()).getPath();
            return new WildlifeMap.Sighting(path,e.form(),e.dimension(),e.x(),e.z());
        }
        static void refresh() {
            WildlifeMap.replace(WildlifeDiscoveries.entries().stream()
                    .filter(e->e.seen()&&!e.dimension().isEmpty()).map(PlanetBridge::mark).toList());
        }
        static void open(WildlifeDiscoveries.Entry e) {WildlifeMap.show(mark(e));}
    }
}
