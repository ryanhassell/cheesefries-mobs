package org.realisticworldgen.fabric.fauna;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Private, server-to-owner only. Join/reload replaces the index. A new sighting amends one row. */
public record WildlifePages(boolean replace,List<Row> rows) implements CustomPacketPayload {
    // Reserve room for both archived first locations and rediscovered forms.
    // Keys and dimension IDs are restricted to ASCII, so even a full packet
    // with all first locations stays below the 1 MiB payload ceiling.
    static final int LIMIT=2048;
    private static final Pattern FORM=Pattern.compile("[a-z0-9_]+\\.[a-z0-9_]+");
    static boolean valid(String key) {return key.length()<=96&&FORM.matcher(key).matches();}

    public record Row(String key,boolean seen,String dimension,int x,int z) {
        public Row {
            if(!valid(key)||dimension.length()>128||(!dimension.isEmpty()&&
                    (!seen||Identifier.tryParse(dimension)==null))||
                    (dimension.isEmpty()&&(x!=0||z!=0))) throw new IllegalArgumentException("Invalid wildlife record");
        }
    }

    public WildlifePages {
        if(rows.size()>LIMIT||!replace&&rows.size()!=1) throw new IllegalArgumentException("Invalid wildlife page size");
        rows=List.copyOf(rows);
    }

    // ServerPlayNetworking.canSend must not route a 1,080-row snapshot to a v1 decoder.
    public static final Type<WildlifePages> TYPE=new Type<>(Identifier.fromNamespaceAndPath("realistic_worldgen","wildlife_pages_v2"));
    static final StreamCodec<FriendlyByteBuf,WildlifePages> CODEC=StreamCodec.of((b,p)->{
        b.writeBoolean(p.replace);
        b.writeVarInt(p.rows.size());
        for(var row:p.rows) {
            b.writeUtf(row.key,96);
            b.writeBoolean(row.seen);
            b.writeUtf(row.dimension,128);
            if(!row.dimension.isEmpty()) {
                b.writeInt(row.x);
                b.writeInt(row.z);
            }
        }
    },b->{
        boolean replace=b.readBoolean();
        int n=b.readVarInt();
        if(n<0||n>LIMIT||(!replace&&n!=1)) throw new IllegalArgumentException("Invalid wildlife page size");
        var rows=new ArrayList<Row>(n);
        for(int i=0;i<n;i++) {
            String key=b.readUtf(96);
            boolean seen=b.readBoolean();
            String dimension=b.readUtf(128);
            rows.add(new Row(key,seen,dimension,dimension.isEmpty()?0:b.readInt(),dimension.isEmpty()?0:b.readInt()));
        }
        return new WildlifePages(replace,rows);
    });

    @Override public Type<WildlifePages> type() {return TYPE;}
}
