package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.realisticworldgen.fabric.fauna.WildlifePages;

import java.util.List;
import java.util.TreeMap;

/** Current connection only. Empty dimension denotes an unknown location, even on a seen form. */
public final class WildlifeDiscoveries {
    private WildlifeDiscoveries() {}
    public record Entry(String species,String form,boolean seen,String dimension,int x,int z) {}
    private static List<Entry> current=List.of();
    public static Runnable changed=()->{};
    public static List<Entry> entries() {return current;}

    public static void install() {
        ClientPlayNetworking.registerGlobalReceiver(WildlifePages.TYPE,(packet,context)->{
            current=update(current,packet);
            changed.run();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{
            current=List.of();
            changed.run();
        });
    }

    static List<Entry> update(List<Entry> previous,WildlifePages packet) {
        var index=new TreeMap<String,Entry>();
        if(!packet.replace()) {
            for(var e:previous) index.put(e.species+"."+e.form,e);
        }
        for(var row:packet.rows()) {
            if(!packet.replace()&&!index.containsKey(row.key())) continue;
            int dot=row.key().indexOf('.');
            index.put(row.key(),new Entry(row.key().substring(0,dot),row.key().substring(dot+1),
                    row.seen(),row.dimension(),row.x(),row.z()));
        }
        return List.copyOf(index.values());
    }
}
