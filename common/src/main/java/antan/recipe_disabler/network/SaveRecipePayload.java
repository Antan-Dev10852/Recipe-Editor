package antan.recipe_disabler.network;

import antan.recipe_disabler.RecipeDisabler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SaveRecipePayload(String name, String json, String replaceId) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SaveRecipePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(RecipeDisabler.MOD_ID, "save_recipe"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveRecipePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SaveRecipePayload::name,
            ByteBufCodecs.STRING_UTF8, SaveRecipePayload::json,
            ByteBufCodecs.STRING_UTF8, SaveRecipePayload::replaceId,
            SaveRecipePayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
