package antan.recipe_disabler.network;

import antan.recipe_disabler.RecipeDisabler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record EditorPayload(String sourceId, String json) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<EditorPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RecipeDisabler.MOD_ID, "editor"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EditorPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, EditorPayload::sourceId,
            ByteBufCodecs.stringUtf8(1_000_000), EditorPayload::json,
            EditorPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
