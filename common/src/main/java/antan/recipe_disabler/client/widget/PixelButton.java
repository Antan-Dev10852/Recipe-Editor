package antan.recipe_disabler.client.widget;

import antan.recipe_disabler.client.UiStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public final class PixelButton extends Button {
    public static final int WIDTH = 72;
    public static final int HEIGHT = 20;

    public PixelButton(int x, int y, Component message, OnPress onPress) {
        super(x, y, WIDTH, HEIGHT, message, onPress, DEFAULT_NARRATION);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        UiStyle.State state = !active ? UiStyle.State.DISABLED
                : isHoveredOrFocused() ? UiStyle.State.HOVER : UiStyle.State.NORMAL;
        UiStyle.button(graphics, getX(), getY(), WIDTH, HEIGHT, state);
        int color = active ? UiStyle.TEXT : UiStyle.TEXT_DISABLED;
        Font font = Minecraft.getInstance().font;
        String label = font.plainSubstrByWidth(getMessage().getString(), WIDTH - 8);
        graphics.drawCenteredString(font, label, getX() + WIDTH / 2, getY() + (HEIGHT - 9) / 2, color);
    }
}
