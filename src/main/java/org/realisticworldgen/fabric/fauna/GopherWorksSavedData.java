package org.realisticworldgen.fabric.fauna;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** PROSPECTING FAUNA 2 (PF-D2b). The gopher mounds a level holds, as packed block positions, at most {@link MoleWorks#LEVEL_CAP}: what the
 *  works counts "at most 12 within 32 of a player" from. A position here is a claim, not a promise: the works checks the block before
 *  it trusts one, and forgets those whose block has gone (broken, built over, or decayed). */
public final class GopherWorksSavedData extends SavedData {
    static final Codec<GopherWorksSavedData> CODEC=Codec.LONG.listOf(0,MoleWorks.LEVEL_CAP).fieldOf("mounds")
            .xmap(list->new GopherWorksSavedData(new MoleWorks.Hills(list)),data->data.mounds.packed()).codec();
    public static final SavedDataType<GopherWorksSavedData> TYPE=new SavedDataType<>(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"gopher_mounds"),GopherWorksSavedData::blank,CODEC,
            DataFixTypes.LEVEL);

    private final MoleWorks.Hills mounds;

    static GopherWorksSavedData blank() {return new GopherWorksSavedData(new MoleWorks.Hills());}
    private GopherWorksSavedData(MoleWorks.Hills mounds) {
        this.mounds=mounds;
        mounds.onChange(this::setDirty);
    }
    public MoleWorks.Hills mounds() {return mounds;}
    public static GopherWorksSavedData of(ServerLevel level) {return level.getDataStorage().computeIfAbsent(TYPE);}
}
