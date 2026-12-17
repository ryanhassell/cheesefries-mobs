package org.realisticworldgen.fabric.fauna;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.6 (SF2-12). The molehills a level holds, as packed block positions, at most {@link MoleWorks#LEVEL_CAP}: what the
 *  works counts "at most 12 within 32 of a player" from. A position here is a claim, not a promise: the works checks the block before
 *  it trusts one, and forgets those whose block has gone (broken, built over, or decayed). */
public final class MoleWorksSavedData extends SavedData {
    static final Codec<MoleWorksSavedData> CODEC=Codec.LONG.listOf(0,MoleWorks.LEVEL_CAP).fieldOf("hills")
            .xmap(list->new MoleWorksSavedData(new MoleWorks.Hills(list)),data->data.hills.packed()).codec();
    public static final SavedDataType<MoleWorksSavedData> TYPE=new SavedDataType<>(
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"molehills"),MoleWorksSavedData::blank,CODEC,
            DataFixTypes.LEVEL);

    private final MoleWorks.Hills hills;

    static MoleWorksSavedData blank() {return new MoleWorksSavedData(new MoleWorks.Hills());}
    private MoleWorksSavedData(MoleWorks.Hills hills) {
        this.hills=hills;
        hills.onChange(this::setDirty);
    }
    public MoleWorks.Hills hills() {return hills;}
    public static MoleWorksSavedData of(ServerLevel level) {return level.getDataStorage().computeIfAbsent(TYPE);}
}
