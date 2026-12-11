package antan.recipe_disabler.client;

import antan.recipe_disabler.RecipeDisabler;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public final class UiStyle {
    public enum State {
        NORMAL,
        HOVER,
        DISABLED,
        SELECTED
    }

    public static final int TEXT = 0xE3F4F6;
    public static final int TEXT_MUTED = 0x8FA9AE;
    public static final int ACCENT = 0x7FE3E8;
    public static final int TEXT_DISABLED = 0x5B6B70;

    private static final ResourceLocation PANEL = sprite("panel");
    private static final ResourceLocation PLATE = sprite("plate");
    private static final ResourceLocation WELL = sprite("well");
    private static final ResourceLocation BUTTON = sprite("button");
    private static final ResourceLocation BUTTON_HOVER = sprite("button_hover");
    private static final ResourceLocation BUTTON_DISABLED = sprite("button_disabled");
    private static final ResourceLocation BUTTON_SELECTED = sprite("button_selected");
    private static final ResourceLocation ROW_HOVER = sprite("row_hover");
    private static final ResourceLocation ROW_SELECTED = sprite("row_selected");
    private static final ResourceLocation SLOT = sprite("slot");
    private static final ResourceLocation SLOT_HOVER = sprite("slot_hover");
    private static final ResourceLocation SLOT_SELECTED = sprite("slot_selected");
    private static final ResourceLocation SCROLL_TRACK = sprite("scroll_track");
    private static final ResourceLocation SCROLL_THUMB = sprite("scroll_thumb");
    private static final ResourceLocation ARROW = sprite("arrow");

    private UiStyle() {
    }

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(RecipeDisabler.MOD_ID, name);
    }

    public static void panel(GuiGraphics context, int x, int y, int w, int h) {
        context.blitSprite(PANEL, x, y, w, h);
    }

    public static void plate(GuiGraphics context, int x, int y, int w, int h) {
        context.blitSprite(PLATE, x, y, w, h);
    }

    public static void well(GuiGraphics context, int x, int y, int w, int h) {
        context.blitSprite(WELL, x, y, w, h);
    }

    public static void button(GuiGraphics context, int x, int y, int w, int h, State state) {
        ResourceLocation sprite;
        switch (state) {
            case HOVER:
                sprite = BUTTON_HOVER;
                break;
            case DISABLED:
                sprite = BUTTON_DISABLED;
                break;
            case SELECTED:
                sprite = BUTTON_SELECTED;
                break;
            default:
                sprite = BUTTON;
                break;
        }
        context.blitSprite(sprite, x, y, w, h);
    }

    public static void row(GuiGraphics context, int x, int y, int w, int h, boolean selected, boolean hovered) {
        if (selected) {
            context.blitSprite(ROW_SELECTED, x, y, w, h);
        } else if (hovered) {
            context.blitSprite(ROW_HOVER, x, y, w, h);
        }
    }

    public static void slot(GuiGraphics context, int x, int y, int size, boolean selected, boolean hovered) {
        context.blitSprite(selected ? SLOT_SELECTED : hovered ? SLOT_HOVER : SLOT, x, y, size, size);
    }

    public static void scrollbar(GuiGraphics context, int x, int y, int h, int thumbY, int thumbH, boolean active) {
        context.blitSprite(SCROLL_TRACK, x, y, 6, h);
        if (active) context.blitSprite(SCROLL_THUMB, x, thumbY, 6, thumbH);
    }

    public static void arrow(GuiGraphics context, int x, int y) {
        context.blitSprite(ARROW, x, y, 22, 15);
    }
}
