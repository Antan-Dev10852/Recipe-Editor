package antan.recipe_disabler.network;

import antan.recipe_disabler.RecipeDisabler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SnapshotPayload(boolean open, boolean allowed, String scope, String message,
                              ListsData lists) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SnapshotPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RecipeDisabler.MOD_ID, "snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SnapshotPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, SnapshotPayload::open,
            ByteBufCodecs.BOOL, SnapshotPayload::allowed,
            ByteBufCodecs.STRING_UTF8, SnapshotPayload::scope,
            ByteBufCodecs.STRING_UTF8, SnapshotPayload::message,
            ListsData.STREAM_CODEC, SnapshotPayload::lists,
            SnapshotPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
