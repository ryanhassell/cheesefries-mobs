package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.realisticworldgen.fabric.fauna.WildlifePages;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.TreeMap;

/** Current connection only. Empty dimension denotes an unknown location, even on a seen form. */
public final class WildlifeDiscoveries {
    private WildlifeDiscoveries() {}
    public record Entry(String species,String form,boolean seen,String dimension,int x,int z) {}
    public static Runnable changed=()->{};
    private static final Session<ClientPacketListener,PacketSender> session=new Session<>(()->changed.run());
    public static List<Entry> entries() {return session.entries();}

    public static void install() {
        ClientPlayConnectionEvents.INIT.register((handler,client)->session.begin(handler));
        ClientPlayConnectionEvents.JOIN.register((handler,sender,client)->session.join(handler,sender));
        ClientPlayNetworking.registerGlobalReceiver(WildlifePages.TYPE,(packet,context)->
                session.receive(context.responseSender(),packet));
        // channelInactive can run off-thread. Never clear a newer listener's journal.
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->client.execute(()->session.end(handler)));
        // The game can discard queued network callbacks while disconnecting.
        // Run on the client thread even when the player has returned to the title.
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            if(client.level==null && client.getConnection()==null) session.detached();
        });
    }

    // Reconfiguration can replace the play listener without closing the connection.
    // Fabric supplies the same per-play sender at JOIN and on that listener's payloads.
    static final class Session<H,S> {
        private final Runnable refresh;
        private WeakReference<H> owner=new WeakReference<>(null);
        private WeakReference<S> source=new WeakReference<>(null);
        private List<Entry> current=List.of();
        private boolean joined;

        Session(Runnable refresh) {this.refresh=refresh;}
        List<Entry> entries() {return current;}

        void begin(H handler) {
            owner=new WeakReference<>(handler);
            joined=false;
            source.clear();
            if(current.isEmpty()) return;
            current=List.of();
            refresh.run();
        }

        void join(H handler,S sender) {
            if(!owner.refersTo(handler)) return;
            source=new WeakReference<>(sender);
            joined=true;
        }

        void detached() {
            // INIT may precede both the level and the first player tick.
            if(joined) begin(null);
        }

        void receive(S sender,WildlifePages packet) {
            if(sender==null||!source.refersTo(sender)) return;
            current=update(current,packet);
            refresh.run();
        }

        void end(H handler) {
            if(owner.refersTo(handler)) begin(null);
        }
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
