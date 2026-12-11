package antan.recipe_disabler.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;

public record ListsData(List<String> disabled, List<String> kept, List<String> custom, int confirmThreshold) {
    public static final StreamCodec<ByteBuf, List<String>> STRINGS =
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());
    public static final StreamCodec<ByteBuf, ListsData> STREAM_CODEC = StreamCodec.composite(
            STRINGS, ListsData::disabled,
            STRINGS, ListsData::kept,
            STRINGS, ListsData::custom,
            ByteBufCodecs.VAR_INT, ListsData::confirmThreshold,
            ListsData::new);

    public static ListsData empty() {
        return new ListsData(List.of(), List.of(), List.of(), 50);
    }
}
