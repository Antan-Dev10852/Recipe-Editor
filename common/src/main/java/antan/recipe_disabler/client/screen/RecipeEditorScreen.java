package antan.recipe_disabler.client.screen;

import antan.recipe_disabler.client.ClientNet;
import antan.recipe_disabler.client.RecipeDraft;
import antan.recipe_disabler.client.UiStyle;
import antan.recipe_disabler.client.widget.PixelButton;
import antan.recipe_disabler.network.SaveRecipePayload;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class RecipeEditorScreen extends Screen {
    private static final int PANEL_W = 392;
    private static final int PANEL_H = 256;
    private static final int SLOT = 18;
    private static final int GRID_X = 16;
    private static final int GRID_Y = 44;
    private static final int OUTPUT_X = 108;
    private static final int OUTPUT_Y = 62;
    private static final int COLUMNS = 12;
    private static final int ROWS = 8;
    private static final int PICKER_X = 152;
    private static final int PICKER_Y = 44;
    private static final int SCROLLER_W = 6;
    private static final int SCROLLER_H = 15;

    private static List<String> allItems;

    private final RecipeManagerScreen parent;
    private final String sourceId;
    private final RecipeDraft draft;
    private final List<String> candidates = new ArrayList<>();
    private final Map<String, ItemStack> stacks = new HashMap<>();
    private final Map<String, String> itemNames = new HashMap<>();
    private boolean replaceOriginal;
    private String nameText = "";
    private String countText = "1";
    private String xpText = "0.1";
    private String timeText = "200";
    private String pickerText = "";
    private String error = "";
    private int selected;
    private int scroll;
    private boolean dragging;
    private int left;
    private int top;
    private EditBox nameField;
    private EditBox countField;
    private EditBox xpField;
    private EditBox timeField;
    private EditBox pickerField;
    private PixelButton typeButton;
    private PixelButton replaceButton;

    public RecipeEditorScreen(RecipeManagerScreen parent, String sourceId, String json) {
        super(Component.translatable("gui.recipe_disabler.editor.title"));
        this.parent = parent;
        this.sourceId = sourceId == null ? "" : sourceId;
        RecipeDraft loaded = new RecipeDraft();
        if (json != null) {
            try {
                loaded = RecipeDraft.fromJson(JsonParser.parseString(json).getAsJsonObject());
            } catch (RuntimeException e) {
                error = Component.translatable("gui.recipe_disabler.editor.error.unsupported", e.getMessage()).getString();
            }
        }
        this.draft = loaded;
        this.countText = String.valueOf(draft.count);
        this.xpText = String.valueOf(draft.experience);
        this.timeText = String.valueOf(draft.cookingTime);
        this.selected = RecipeDraft.isSingle(draft.type) ? 4 : 0;
        ResourceLocation id = ResourceLocation.tryParse(this.sourceId);
        if (id != null) {
            boolean isCustom = parent.isCustomId(this.sourceId);
            this.nameText = isCustom ? id.getPath() : id.getPath().replace('/', '_') + "_edit";
            this.replaceOriginal = !isCustom;
        }
    }

    private static List<String> items() {
        if (allItems == null) {
            List<String> ids = new ArrayList<>();
            for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
                if (!id.equals(ResourceLocation.withDefaultNamespace("air"))) ids.add(id.toString());
            }
            ids.sort(String::compareTo);
            allItems = ids;
        }
        return allItems;
    }

    private String nameOf(String id) {
        return itemNames.computeIfAbsent(id, key -> {
            ItemStack stack = stackOf(key);
            return (stack.isEmpty() ? key : stack.getHoverName().getString()).toLowerCase(Locale.ROOT);
        });
    }

    private ItemStack stackOf(String id) {
        return stacks.computeIfAbsent(id, key -> {
            ResourceLocation identifier = ResourceLocation.tryParse(key);
            if (identifier == null) return ItemStack.EMPTY;
            Optional<Item> item = BuiltInRegistries.ITEM.getOptional(identifier);
            return item.map(found -> new ItemStack(found)).orElse(ItemStack.EMPTY);
        });
    }

    @Override
    protected void init() {
        left = (width - PANEL_W) / 2;
        top = (height - PANEL_H) / 2;

        pickerField = new EditBox(font, left + 150, top + 21, 230, 16,
                Component.translatable("gui.recipe_disabler.editor.search"));
        pickerField.setMaxLength(128);
        pickerField.setHint(Component.translatable("gui.recipe_disabler.editor.search_placeholder"));
        pickerField.setValue(pickerText);
        pickerField.setResponder(value -> {
            pickerText = value;
            scroll = 0;
            refilter();
        });
        addRenderableWidget(pickerField);
        setInitialFocus(pickerField);

        typeButton = addRenderableWidget(new PixelButton(left + 8, top + 104, Component.empty(), button -> cycleType()));

        countField = new EditBox(font, left + 84, top + 106, 50, 16,
                Component.translatable("gui.recipe_disabler.editor.count"));
        countField.setMaxLength(2);
        countField.setFilter(value -> value.matches("\\d{0,2}"));
        countField.setHint(Component.translatable("gui.recipe_disabler.editor.count"));
        countField.setValue(countText);
        countField.setResponder(value -> countText = value);
        addRenderableWidget(countField);

        nameField = new EditBox(font, left + 8, top + 130, 126, 16,
                Component.translatable("gui.recipe_disabler.editor.name"));
        nameField.setMaxLength(64);
        nameField.setHint(Component.translatable("gui.recipe_disabler.editor.name"));
        nameField.setValue(nameText);
        nameField.setResponder(value -> nameText = value);
        addRenderableWidget(nameField);

        xpField = new EditBox(font, left + 8, top + 154, 60, 16,
                Component.translatable("gui.recipe_disabler.editor.xp"));
        xpField.setMaxLength(6);
        xpField.setFilter(value -> value.matches("\\d{0,3}(\\.\\d{0,2})?"));
        xpField.setHint(Component.translatable("gui.recipe_disabler.editor.xp"));
        xpField.setValue(xpText);
        xpField.setResponder(value -> xpText = value);
        addRenderableWidget(xpField);

        timeField = new EditBox(font, left + 74, top + 154, 60, 16,
                Component.translatable("gui.recipe_disabler.editor.time"));
        timeField.setMaxLength(5);
        timeField.setFilter(value -> value.matches("\\d{0,5}"));
        timeField.setHint(Component.translatable("gui.recipe_disabler.editor.time"));
        timeField.setValue(timeText);
        timeField.setResponder(value -> timeText = value);
        addRenderableWidget(timeField);

        replaceButton = addRenderableWidget(new PixelButton(left + 8, top + 198, Component.empty(), button -> {
            replaceOriginal = !replaceOriginal;
            updateWidgets();
        }));
        addRenderableWidget(new PixelButton(left + 164, top + 198,
                Component.translatable("gui.recipe_disabler.editor.clear"), button -> clearAll()));
        addRenderableWidget(new PixelButton(left + 240, top + 198,
                Component.translatable("gui.recipe_disabler.editor.save"), button -> save()));
        addRenderableWidget(new PixelButton(left + 316, top + 198,
                Component.translatable("gui.recipe_disabler.editor.cancel"), button -> onClose()));

        refilter();
        updateWidgets();
    }

    private void updateWidgets() {
        boolean cooking = RecipeDraft.isCooking(draft.type);
        xpField.visible = cooking;
        timeField.visible = cooking;
        countField.visible = !cooking;
        replaceButton.visible = !sourceId.isEmpty() && !parent.isCustomId(sourceId);
        typeButton.setMessage(Component.translatable("gui.recipe_disabler.editor.type." + draft.type));
        replaceButton.setMessage(Component.translatable(replaceOriginal
                ? "gui.recipe_disabler.editor.replace_yes" : "gui.recipe_disabler.editor.replace_no"));
    }

    private void cycleType() {
        int index = (RecipeDraft.TYPES.indexOf(draft.type) + 1) % RecipeDraft.TYPES.size();
        draft.type = RecipeDraft.TYPES.get(index);
        if (RecipeDraft.isSingle(draft.type)) {
            if (draft.grid[4] == null) {
                for (int i = 0; i < 9; i++) {
                    if (draft.grid[i] != null) {
                        draft.grid[4] = draft.grid[i];
                        break;
                    }
                }
            }
            if (selected < 9) selected = 4;
        }
        timeText = String.valueOf(RecipeDraft.defaultTime(draft.type));
        timeField.setValue(timeText);
        error = "";
        updateWidgets();
    }

    private void clearAll() {
        for (int i = 0; i < 9; i++) {
            draft.grid[i] = null;
        }
        draft.output = null;
        selected = RecipeDraft.isSingle(draft.type) ? 4 : 0;
        error = "";
    }

    private void refilter() {
        candidates.clear();
        String query = pickerText.trim().toLowerCase(Locale.ROOT);
        if (query.startsWith("#")) {
            if (query.length() > 1 && ResourceLocation.tryParse(query.substring(1)) != null) candidates.add(query);
        } else {
            for (String id : items()) {
                if (query.isEmpty() || nameOf(id).contains(query)) candidates.add(id);
            }
        }
        scroll = clampScroll(scroll);
    }

    private int clampScroll(int value) {
        int rows = (candidates.size() + COLUMNS - 1) / COLUMNS;
        return Math.max(0, Math.min(value, Math.max(0, rows - ROWS)));
    }

    private boolean slotActive(int index) {
        return !RecipeDraft.isSingle(draft.type) || index == 4;
    }

    private int slotX(int index) {
        return left + GRID_X + (index % 3) * SLOT;
    }

    private int slotY(int index) {
        return top + GRID_Y + (index / 3) * SLOT;
    }

    private String slotValue(int index) {
        return index == RecipeDraft.OUTPUT_SLOT ? draft.output : draft.grid[index];
    }

    private void setSlot(int index, String value) {
        if (index == RecipeDraft.OUTPUT_SLOT) {
            draft.output = value;
            if (value != null && nameText.isEmpty()) {
                ResourceLocation id = ResourceLocation.tryParse(value);
                if (id != null) {
                    nameText = "custom_" + id.getPath();
                    nameField.setValue(nameText);
                }
            }
        } else {
            draft.grid[index] = value;
        }
    }

    private void assign(String value) {
        if (selected < 0) return;
        setSlot(selected, value);
        error = "";
        if (selected < 8 && !RecipeDraft.isSingle(draft.type)) selected++;
    }

    private void save() {
        Optional<String> invalid = draft.validate();
        if (invalid.isPresent()) {
            error = Component.translatable("gui.recipe_disabler.editor.error." + invalid.get()).getString();
            return;
        }
        String name = nameText.trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty()) {
            error = Component.translatable("gui.recipe_disabler.editor.error.name").getString();
            return;
        }
        draft.count = parseInt(countText, 1);
        draft.experience = parseFloat(xpText, 0.1f);
        draft.cookingTime = parseInt(timeText, RecipeDraft.defaultTime(draft.type));
        String replace = replaceButton.visible && replaceOriginal ? sourceId : "";
        ClientNet.send(new SaveRecipePayload(name, draft.toJson().toString(), replace));
        onClose();
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static float parseFloat(String value, float fallback) {
        try {
            return Float.parseFloat(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        UiStyle.panel(context, left, top, PANEL_W, PANEL_H);
        UiStyle.plate(context, left + 4, top + 4, PANEL_W - 8, 14);
        UiStyle.plate(context, left + 4, top + 237, PANEL_W - 8, 15);
        UiStyle.well(context, left + 8, top + 40, 132, 149);
        UiStyle.well(context, left + 148, top + 40, 236, 151);
        context.drawString(font, title, left + 8, top + 7, UiStyle.TEXT, true);

        for (int i = 0; i < 9; i++) {
            if (slotActive(i)) drawSlot(context, slotX(i), slotY(i), draft.grid[i], i == selected, mouseX, mouseY);
        }
        UiStyle.arrow(context, left + 82, top + 63);
        drawSlot(context, left + OUTPUT_X, top + OUTPUT_Y, draft.output, selected == RecipeDraft.OUTPUT_SLOT,
                mouseX, mouseY);

        int first = scroll * COLUMNS;
        for (int i = 0; i < COLUMNS * ROWS; i++) {
            int index = first + i;
            if (index >= candidates.size()) break;
            int x = left + PICKER_X + (i % COLUMNS) * SLOT;
            int y = top + PICKER_Y + (i / COLUMNS) * SLOT;
            drawSlot(context, x, y, candidates.get(index), false, mouseX, mouseY);
        }
        int rows = (candidates.size() + COLUMNS - 1) / COLUMNS;
        int max = rows - ROWS;
        int handleY = top + PICKER_Y;
        if (max > 0) {
            handleY = top + PICKER_Y + (int) ((ROWS * SLOT - SCROLLER_H) * (scroll / (double) max));
        }
        UiStyle.scrollbar(context, left + PICKER_X + COLUMNS * SLOT + 2, top + PICKER_Y, ROWS * SLOT,
                handleY, SCROLLER_H, max > 0);

        if (!error.isEmpty()) {
            context.drawString(font, font.plainSubstrByWidth(error, PANEL_W - 16), left + 8, top + 241,
                    0xFF8A8A, false);
        }
    }

    private void drawSlot(GuiGraphics context, int x, int y, String value, boolean isSelected, int mouseX, int mouseY) {
        boolean hovered = mouseX >= x && mouseX < x + SLOT && mouseY >= y && mouseY < y + SLOT;
        UiStyle.slot(context, x, y, SLOT, isSelected, hovered);
        if (value == null) return;
        if (value.startsWith("#")) {
            context.drawCenteredString(font, "#", x + SLOT / 2, y + 5, UiStyle.ACCENT);
        } else {
            ItemStack stack = stackOf(value);
            if (!stack.isEmpty()) context.renderItem(stack, x + 1, y + 1);
        }
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        String hovered = hoveredValue(mouseX, mouseY);
        if (hovered == null) return;
        List<Component> lines = new ArrayList<>();
        if (hovered.startsWith("#")) {
            lines.add(Component.translatable("gui.recipe_disabler.editor.tag", hovered));
        } else {
            ItemStack stack = stackOf(hovered);
            if (!stack.isEmpty()) lines.add(stack.getHoverName());
            lines.add(Component.literal(hovered).withStyle(ChatFormatting.GRAY));
        }
        context.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private String hoveredValue(int mouseX, int mouseY) {
        for (int i = 0; i < 9; i++) {
            if (slotActive(i) && inside(mouseX, mouseY, slotX(i), slotY(i)) && draft.grid[i] != null) {
                return draft.grid[i];
            }
        }
        if (inside(mouseX, mouseY, left + OUTPUT_X, top + OUTPUT_Y)) return draft.output;
        int cell = cellAt(mouseX, mouseY);
        return cell >= 0 ? candidates.get(cell) : null;
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + SLOT && mouseY >= y && mouseY < y + SLOT;
    }

    private int cellAt(double mouseX, double mouseY) {
        double relX = mouseX - (left + PICKER_X);
        double relY = mouseY - (top + PICKER_Y);
        if (relX < 0 || relY < 0 || relX >= COLUMNS * SLOT || relY >= ROWS * SLOT) return -1;
        int index = (scroll + (int) (relY / SLOT)) * COLUMNS + (int) (relX / SLOT);
        return index < candidates.size() ? index : -1;
    }

    private boolean onScroller(double mouseX, double mouseY) {
        int x = left + PICKER_X + COLUMNS * SLOT + 2;
        return mouseX >= x && mouseX < x + SCROLLER_W && mouseY >= top + PICKER_Y
                && mouseY < top + PICKER_Y + ROWS * SLOT;
    }

    private int scrollFromMouse(double mouseY) {
        int rows = (candidates.size() + COLUMNS - 1) / COLUMNS;
        int max = Math.max(0, rows - ROWS);
        double fraction = (mouseY - (top + PICKER_Y) - SCROLLER_H / 2.0) / (ROWS * SLOT - SCROLLER_H);
        fraction = Math.max(0.0, Math.min(1.0, fraction));
        return (int) Math.round(fraction * max);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && onScroller(mouseX, mouseY)) {
            dragging = true;
            scroll = scrollFromMouse(mouseY);
            return true;
        }
        for (int i = 0; i < 9; i++) {
            if (slotActive(i) && inside(mouseX, mouseY, slotX(i), slotY(i))) {
                if (button == 1) {
                    draft.grid[i] = null;
                } else {
                    selected = i;
                }
                return true;
            }
        }
        if (inside(mouseX, mouseY, left + OUTPUT_X, top + OUTPUT_Y)) {
            if (button == 1) {
                draft.output = null;
            } else {
                selected = RecipeDraft.OUTPUT_SLOT;
            }
            return true;
        }
        int cell = cellAt(mouseX, mouseY);
        if (cell >= 0 && button == 0) {
            assign(candidates.get(cell));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging) {
            scroll = scrollFromMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = clampScroll(scroll + (int) -Math.signum(verticalAmount));
        return true;
    }
}
