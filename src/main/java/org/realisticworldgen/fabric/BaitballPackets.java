package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** R349, R399. Where a baitball is, told to the players who could see it.
 *
 *  The churn a ball throws up is an effect, drawn on the client in the atmosphere lane's budget ({@code BaitballChurn}),
 *  and it has to be visible from much further than the client knows about fish: a cod is tracked to a player four
 *  chunks off and a player on a boat is meant to see a ball from across the water. So the server says, twice a second,
 *  that there is a ball HERE, this big, this full and this far packed -- and nothing about where its surface is, because
 *  the client reads the water's own surface from the fluid at the columns it draws on, which is R399's first rule and
 *  the only honest answer. */
public final class BaitballPackets {
    private BaitballPackets() {}

    /** One ball, as the client needs it: an id to keep it apart from another, its middle, its radius, how many fish are
     *  still in it, and how far it is packed (0 a loose shoal, 1 a ball). */
    public record Ball(int id,float x,float y,float z,float radius,int fish,float packed) implements CustomPacketPayload {
        public static final Type<Ball> TYPE=new Type<>(Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"baitball_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Ball> CODEC=StreamCodec.of((b,p)->{
            b.writeInt(p.id);b.writeFloat(p.x);b.writeFloat(p.y);b.writeFloat(p.z);b.writeFloat(p.radius);
            b.writeShort(p.fish);b.writeFloat(p.packed);
        },b->{
            int id=b.readInt();float x=b.readFloat(),y=b.readFloat(),z=b.readFloat(),radius=b.readFloat();
            int fish=b.readShort();float packed=b.readFloat();
            if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(z)||!(radius>=0&&radius<16)||fish<0||fish>512||!Float.isFinite(packed))
                throw new IllegalArgumentException("Invalid baitball");
            return new Ball(id,x,y,z,radius,fish,Math.max(0,Math.min(1,packed)));
        });
        @Override public Type<Ball> type() {return TYPE;}
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Ball.TYPE,Ball.CODEC);
    }
}
