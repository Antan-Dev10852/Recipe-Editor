package antan.recipe_disabler.client;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class ClientNet {
    private static Consumer<CustomPacketPayload> sender = payload -> {
    };
    private static BooleanSupplier availability = () -> true;

    private ClientNet() {
    }

    public static void setSender(Consumer<CustomPacketPayload> value) {
        sender = value;
    }

    public static void setAvailability(BooleanSupplier value) {
        availability = value;
    }

    public static boolean canSend() {
        return availability.getAsBoolean();
    }

    public static void send(CustomPacketPayload payload) {
        sender.accept(payload);
    }
}
