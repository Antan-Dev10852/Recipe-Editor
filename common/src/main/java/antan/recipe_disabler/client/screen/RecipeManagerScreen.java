package antan.recipe_disabler.client.screen;

import antan.recipe_disabler.client.ClientNet;
import antan.recipe_disabler.client.UiStyle;
import antan.recipe_disabler.client.widget.PixelButton;
import antan.recipe_disabler.config.Rule;
import antan.recipe_disabler.config.RuleMatcher;
import antan.recipe_disabler.network.ActionPayload;
import antan.recipe_disabler.network.ListsData;
import antan.recipe_disabler.network.SnapshotPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

public final class RecipeManagerScreen extends Screen {
    private static final int PANEL_W = 392;
    private static final int PANEL_H = 256;
    private static final int ROWS = 8;
    private static final int ROW_H = 18;
    private static final int LIST_W = 166;
    private static final int LIST_H = ROWS * ROW_H;
    private static final int LEFT_X = 10;
    private static final int RIGHT_X = 207;
    private static final int LIST_Y = 42;
    private static final int TAB_W = 56;
    private static final int TAB_H = 14;
    private static final int TAB_Y = 20;
    private static final int SCROLLER_W = 6;
    private static final int SCROLLER_H = 15;
    private static final int SCROLLER_OFFSET = 168;

    private final List<String> recipeIds = new ArrayList<>();
    private final List<String> filtered = new ArrayList<>();
    private final Map<String, RecipeHolder<?>> recipeMap = new HashMap<>();
    private final Map<String, String> names = new HashMap<>();
    private final List<String> namespaces = new ArrayList<>();
    private List<String> disabled;
    private List<String> kept;
    private List<String> custom;
    private String scope;
    private String status;
    private int confirmThreshold;
    private int tab;
    private int namespaceIndex = -1;
    private String searchText = "";
    private String selectedRecipe;
    private String selectedTemplate;
    private String pendingConfirm;
    private int patternMatches = -1;
    private int leftScroll;
    private int rightScroll;
    private int dragging;
    private int lastRecipeCount = -1;
    private int left;
    private int top;
    private EditBox search;
    private PixelButton namespaceButton;
    private PixelButton disableButton;
    private PixelButton keepButton;
    private PixelButton editButton;
    private PixelButton removeButton;
    private PixelButton scopeButton;

    public RecipeManagerScreen(SnapshotPayload snapshot) {
        super(Component.translatable("gui.recipe_disabler.title"));
        applyLists(snapshot);
        this.status = snapshot.message();
    }

    private static List<String> sorted(List<String> source) {
        List<String> copy = new ArrayList<>(source);
        copy.sort(String::compareTo);
        return copy;
    }

    private void applyLists(SnapshotPayload snapshot) {
        ListsData lists = snapshot.lists();
        disabled = sorted(lists.disabled());
        kept = sorted(lists.kept());
        custom = sorted(lists.custom());
        confirmThreshold = lists.confirmThreshold();
        scope = snapshot.scope();
    }

    public boolean isCustomId(String id) {
        return custom.contains(id);
    }

    @Override
    protected void init() {
        left = (width - PANEL_W) / 2;
        top = (height - PANEL_H) / 2;

        search = new EditBox(font, left + LEFT_X, top + 21, 100, 16,
                Component.translatable("gui.recipe_disabler.search"));
        search.setMaxLength(256);
        search.setHint(Component.translatable("gui.recipe_disabler.placeholder"));
        search.setValue(searchText);
        search.setResponder(value -> {
            searchText = value;
            selectedRecipe = null;
            leftScroll = 0;
            refilter();
            updateButtons();
        });
        addRenderableWidget(search);
        setInitialFocus(search);

        namespaceButton = addRenderableWidget(new PixelButton(left + LEFT_X + 104, top + 19,
                Component.empty(), button -> cycleNamespace()));

        int row1 = top + 194;
        int row2 = top + 216;
        disableButton = addRenderableWidget(new PixelButton(left + 8, row1,
                Component.translatable("gui.recipe_disabler.button.disable"), button -> onDisable()));
        keepButton = addRenderableWidget(new PixelButton(left + 84, row1,
                Component.translatable("gui.recipe_disabler.button.keep"), button -> send("KEEP", currentTarget())));
        editButton = addRenderableWidget(new PixelButton(left + 160, row1,
                Component.translatable("gui.recipe_disabler.button.edit"), button -> onEdit()));
        removeButton = addRenderableWidget(new PixelButton(left + 236, row1,
                Component.translatable("gui.recipe_disabler.button.remove"), button -> removeSelected()));
        addRenderableWidget(new PixelButton(left + 312, row1,
                Component.translatable("gui.recipe_disabler.button.undo"), button -> send("UNDO", "")));
        addRenderableWidget(new PixelButton(left + 8, row2,
                Component.translatable("gui.recipe_disabler.button.apply"), button -> send("APPLY", "")));
        addRenderableWidget(new PixelButton(left + 84, row2,
                Component.translatable("gui.recipe_disabler.button.save"), button -> send("SAVE", "")));
        addRenderableWidget(new PixelButton(left + 160, row2,
                Component.translatable("gui.recipe_disabler.button.reload"), button -> send("RELOAD", "")));
        scopeButton = addRenderableWidget(new PixelButton(left + 236, row2,
                Component.empty(), button -> send("SCOPE", "global".equals(scope) ? "world" : "global")));
        addRenderableWidget(new PixelButton(left + 312, row2,
                Component.translatable("gui.recipe_disabler.button.new"),
                button -> minecraft.setScreen(new RecipeEditorScreen(this, "", null))));

        reloadRecipes();
        updateButtons();
    }

    private RegistryAccess registries() {
        return minecraft != null && minecraft.level != null ? minecraft.level.registryAccess() : null;
    }

    private void reloadRecipes() {
        recipeIds.clear();
        recipeMap.clear();
        TreeSet<String> spaces = new TreeSet<>();
        if (minecraft != null && minecraft.level != null) {
            for (RecipeHolder<?> entry : minecraft.level.getRecipeManager().getRecipes()) {
                String id = entry.id().toString();
                recipeIds.add(id);
                recipeMap.put(id, entry);
                spaces.add(entry.id().getNamespace());
            }
            lastRecipeCount = recipeIds.size();
        }
        recipeIds.sort(String::compareTo);
        namespaces.clear();
        namespaces.addAll(spaces);
        if (namespaceIndex >= namespaces.size()) namespaceIndex = -1;
        refilter();
    }

    private String nameOf(String id) {
        return displayNameCached(id).toLowerCase(Locale.ROOT);
    }

    private String displayNameCached(String id) {
        String cached = names.get(id);
        if (cached == null) {
            RecipeHolder<?> entry = recipeMap.get(id);
            cached = entry == null ? id : displayName(entry, id);
            names.put(id, cached);
        }
        return cached;
    }

    private String displayName(RecipeHolder<?> entry, String id) {
        RegistryAccess registries = registries();
        if (registries != null) {
            ItemStack result = entry.value().getResultItem(registries);
            if (!result.isEmpty()) return result.getHoverName().getString();
        }
        return id;
    }

    private String namespaceFilter() {
        return namespaceIndex >= 0 && namespaceIndex < namespaces.size() ? namespaces.get(namespaceIndex) : null;
    }

    private void cycleNamespace() {
        namespaceIndex = namespaceIndex + 1 >= namespaces.size() ? -1 : namespaceIndex + 1;
        leftScroll = 0;
        refilter();
        updateButtons();
    }

    private void refilter() {
        filtered.clear();
        String query = searchText.trim().toLowerCase(Locale.ROOT);
        Optional<Rule> rule = query.indexOf(':') > 0 ? Rule.parse(query) : Optional.empty();
        String space = namespaceFilter();
        RegistryAccess registries = registries();
        int matches = 0;
        for (String id : recipeIds) {
            RecipeHolder<?> entry = recipeMap.get(id);
            if (space != null && !entry.id().getNamespace().equals(space)) continue;
            boolean byRule = rule.isPresent()
                    && RuleMatcher.matches(rule.get(), entry.id(), entry, registries, true,
                    RuleMatcher.DEFAULT_FOLDERS);
            if (byRule) matches++;
            if (query.isEmpty() || byRule || nameOf(id).contains(query)) {
                filtered.add(id);
            }
        }
        patternMatches = rule.isPresent() ? matches : -1;
        leftScroll = clamp(leftScroll, filtered.size());
    }

    public void applySnapshot(SnapshotPayload snapshot) {
        applyLists(snapshot);
        status = snapshot.message();
        pendingConfirm = null;
        if (minecraft == null || minecraft.level == null
                || minecraft.level.getRecipeManager().getRecipes().size() != lastRecipeCount) {
            reloadRecipes();
        }
        List<String> current = currentTemplates();
        if (selectedTemplate != null && !current.contains(selectedTemplate)) selectedTemplate = null;
        rightScroll = clamp(rightScroll, current.size());
        updateButtons();
    }

    private List<String> currentTemplates() {
        switch (tab) {
            case 1:
                return kept;
            case 2:
                return custom;
            default:
                return disabled;
        }
    }

    private String currentTarget() {
        if (selectedRecipe != null) return selectedRecipe;
        return searchText.trim().toLowerCase(Locale.ROOT);
    }

    private void updateButtons() {
        boolean hasTarget = !currentTarget().isEmpty();
        if (pendingConfirm != null && !pendingConfirm.equals(currentTarget())) pendingConfirm = null;
        disableButton.active = hasTarget;
        keepButton.active = hasTarget;
        removeButton.active = selectedTemplate != null;
        editButton.active = selectedRecipe != null || (tab == 2 && selectedTemplate != null);
        disableButton.setMessage(pendingConfirm == null
                ? Component.translatable("gui.recipe_disabler.button.disable")
                : Component.translatable("gui.recipe_disabler.button.disable_confirm", patternMatches));
        String space = namespaceFilter();
        namespaceButton.setMessage(space == null
                ? Component.translatable("gui.recipe_disabler.namespace.all")
                : Component.translatable("gui.recipe_disabler.namespace", space));
        scopeButton.setMessage(Component.translatable("gui.recipe_disabler.button.scope", scope));
    }

    private void onDisable() {
        String target = currentTarget();
        if (target.isEmpty()) return;
        boolean large = selectedRecipe == null && patternMatches > confirmThreshold;
        if (large && !target.equals(pendingConfirm)) {
            pendingConfirm = target;
            updateButtons();
            return;
        }
        pendingConfirm = null;
        send("DISABLE", target);
    }

    private void onEdit() {
        if (selectedRecipe != null) {
            send("CLONE", selectedRecipe);
        } else if (tab == 2 && selectedTemplate != null) {
            send("CLONE", selectedTemplate);
        }
    }

    private void removeSelected() {
        if (selectedTemplate == null) return;
        String action = tab == 1 ? "UNKEEP" : tab == 2 ? "DELETE_CUSTOM" : "ENABLE";
        send(action, selectedTemplate);
    }

    private void send(String action, String target) {
        status = Component.translatable("gui.recipe_disabler.working").getString();
        ClientNet.send(new ActionPayload(action, target));
    }

    private static int clamp(int scroll, int size) {
        return Math.max(0, Math.min(scroll, Math.max(0, size - ROWS)));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (minecraft != null && minecraft.level != null && minecraft.level.getRecipeManager().getRecipes().size() != lastRecipeCount) {
            reloadRecipes();
            updateButtons();
        }
    }

    @Override
    public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        UiStyle.panel(context, left, top, PANEL_W, PANEL_H);
        UiStyle.plate(context, left + 4, top + 4, PANEL_W - 8, 14);
        UiStyle.plate(context, left + 4, top + 237, PANEL_W - 8, 15);
        UiStyle.well(context, left + 8, top + 40, 180, 149);
        UiStyle.well(context, left + 205, top + 40, 180, 149);
        context.drawString(font, title, left + 8, top + 7, UiStyle.TEXT, true);

        drawTab(context, 0, Component.translatable("gui.recipe_disabler.tab.disabled"));
        drawTab(context, 1, Component.translatable("gui.recipe_disabler.tab.kept"));
        drawTab(context, 2, Component.translatable("gui.recipe_disabler.tab.custom"));

        drawList(context, filtered, left + LEFT_X, top + LIST_Y, leftScroll, selectedRecipe, mouseX, mouseY, true);
        drawList(context, currentTemplates(), left + RIGHT_X, top + LIST_Y, rightScroll, selectedTemplate,
                mouseX, mouseY, tab == 2);

        String counts = patternMatches >= 0
                ? Component.translatable("gui.recipe_disabler.matches", patternMatches).getString()
                : filtered.size() + " / " + recipeIds.size();
        int statusWidth = PANEL_W - 28 - font.width(counts);
        String shown = font.plainSubstrByWidth(status == null ? "" : status, statusWidth);
        context.drawString(font, shown, left + 8, top + 241, UiStyle.ACCENT, true);
        context.drawString(font, counts, left + PANEL_W - 8 - font.width(counts), top + 241,
                UiStyle.TEXT_MUTED, true);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int row = rowAt(mouseX, mouseY, LEFT_X, leftScroll, filtered.size());
        if (row >= 0) {
            List<Component> tooltip = tooltipFor(filtered.get(row));
            if (!tooltip.isEmpty()) context.renderComponentTooltip(font, tooltip, mouseX, mouseY);
            return;
        }
        if (tab == 2) {
            int customRow = rowAt(mouseX, mouseY, RIGHT_X, rightScroll, custom.size());
            if (customRow >= 0) {
                List<Component> tooltip = tooltipFor(custom.get(customRow));
                if (!tooltip.isEmpty()) context.renderComponentTooltip(font, tooltip, mouseX, mouseY);
            }
        }
    }

    private List<Component> tooltipFor(String id) {
        List<Component> lines = new ArrayList<>();
        RecipeHolder<?> entry = recipeMap.get(id);
        if (entry == null) return lines;
        Recipe<?> recipe = entry.value();
        lines.add(Component.literal(id).withStyle(ChatFormatting.GRAY));
        ResourceLocation type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        if (type != null) lines.add(Component.translatable("gui.recipe_disabler.tooltip.type", type.toString()));
        RegistryAccess registries = registries();
        if (registries != null) {
            ItemStack result = recipe.getResultItem(registries);
            if (!result.isEmpty()) {
                lines.add(Component.translatable("gui.recipe_disabler.tooltip.result", result.getCount(),
                        result.getHoverName().getString()));
            }
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            ItemStack[] stacks = ingredient.getItems();
            if (stacks.length == 0) continue;
            String name = stacks[0].getHoverName().getString() + (stacks.length > 1 ? " (+" + (stacks.length - 1) + ")" : "");
            counts.merge(name, 1, Integer::sum);
        }
        if (!counts.isEmpty()) {
            lines.add(Component.translatable("gui.recipe_disabler.tooltip.ingredients"));
            for (Map.Entry<String, Integer> count : counts.entrySet()) {
                lines.add(Component.literal(" " + count.getValue() + "x " + count.getKey())
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        return lines;
    }

    private void drawTab(GuiGraphics context, int index, Component label) {
        boolean active = tab == index;
        int x = left + RIGHT_X - 2 + index * (TAB_W + 4);
        int y = top + TAB_Y;
        UiStyle.button(context, x, y, TAB_W, TAB_H,
                active ? UiStyle.State.SELECTED : UiStyle.State.NORMAL);
        context.drawCenteredString(font, font.plainSubstrByWidth(label.getString(), TAB_W - 6),
                x + TAB_W / 2, y + 3,
                active ? UiStyle.TEXT : UiStyle.TEXT_MUTED);
    }

    private void drawList(GuiGraphics context, List<String> entries, int x, int y, int scroll,
                          String selected, int mouseX, int mouseY, boolean icons) {
        RegistryAccess registries = registries();
        for (int i = 0; i < ROWS; i++) {
            int index = scroll + i;
            if (index >= entries.size()) break;
            String entry = entries.get(index);
            int rowY = y + i * ROW_H;
            boolean hovered = mouseX >= x && mouseX < x + LIST_W && mouseY >= rowY && mouseY < rowY + ROW_H;
            boolean isSelected = entry.equals(selected);
            UiStyle.row(context, x, rowY, LIST_W, ROW_H, isSelected, hovered);
            int textX = x + 3;
            RecipeHolder<?> recipe = icons ? recipeMap.get(entry) : null;
            if (recipe != null && registries != null) {
                ItemStack result = recipe.value().getResultItem(registries);
                if (!result.isEmpty()) context.renderItem(result, x + 1, rowY + 1);
                textX = x + 20;
            }
            String label = recipe != null ? displayNameCached(entry) : entry;
            context.drawString(font, font.plainSubstrByWidth(label, LIST_W - (textX - x) - 2), textX,
                    rowY + 5, UiStyle.TEXT, false);
        }
        int max = entries.size() - ROWS;
        int handleY = max > 0 ? y + (int) ((LIST_H - SCROLLER_H) * (scroll / (double) max)) : y;
        UiStyle.scrollbar(context, x + SCROLLER_OFFSET, y, LIST_H, handleY, SCROLLER_H, max > 0);
    }

    private int rowAt(double mouseX, double mouseY, int x, int scroll, int size) {
        if (mouseX < left + x || mouseX >= left + x + LIST_W) return -1;
        if (mouseY < top + LIST_Y || mouseY >= top + LIST_Y + LIST_H) return -1;
        int index = scroll + (int) ((mouseY - top - LIST_Y) / ROW_H);
        return index < size ? index : -1;
    }

    private boolean onScroller(double mouseX, double mouseY, int x) {
        return mouseX >= left + x + SCROLLER_OFFSET && mouseX < left + x + SCROLLER_OFFSET + SCROLLER_W
                && mouseY >= top + LIST_Y && mouseY < top + LIST_Y + LIST_H;
    }

    private int scrollFromMouse(double mouseY, int size) {
        int max = Math.max(0, size - ROWS);
        double fraction = (mouseY - (top + LIST_Y) - SCROLLER_H / 2.0) / (LIST_H - SCROLLER_H);
        fraction = Math.max(0.0, Math.min(1.0, fraction));
        return (int) Math.round(fraction * max);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = 0; i < 3; i++) {
                int x = left + RIGHT_X - 2 + i * (TAB_W + 4);
                int y = top + TAB_Y;
                if (mouseX >= x && mouseX < x + TAB_W && mouseY >= y && mouseY < y + TAB_H) {
                    tab = i;
                    selectedTemplate = null;
                    rightScroll = 0;
                    updateButtons();
                    return true;
                }
            }
            if (onScroller(mouseX, mouseY, LEFT_X) && filtered.size() > ROWS) {
                dragging = 1;
                leftScroll = scrollFromMouse(mouseY, filtered.size());
                return true;
            }
            if (onScroller(mouseX, mouseY, RIGHT_X) && currentTemplates().size() > ROWS) {
                dragging = 2;
                rightScroll = scrollFromMouse(mouseY, currentTemplates().size());
                return true;
            }
            int leftRow = rowAt(mouseX, mouseY, LEFT_X, leftScroll, filtered.size());
            if (leftRow >= 0) {
                selectedRecipe = filtered.get(leftRow);
                updateButtons();
                return true;
            }
            List<String> templates = currentTemplates();
            int rightRow = rowAt(mouseX, mouseY, RIGHT_X, rightScroll, templates.size());
            if (rightRow >= 0) {
                selectedTemplate = templates.get(rightRow);
                updateButtons();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging == 1) {
            leftScroll = scrollFromMouse(mouseY, filtered.size());
            return true;
        }
        if (dragging == 2) {
            rightScroll = scrollFromMouse(mouseY, currentTemplates().size());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = 0;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int step = (int) -Math.signum(verticalAmount);
        if (mouseX >= left + RIGHT_X - 4) {
            rightScroll = clamp(rightScroll + step, currentTemplates().size());
        } else {
            leftScroll = clamp(leftScroll + step, filtered.size());
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN
                || keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            moveSelection(keyCode);
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && disableButton.active) {
            onDisable();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void moveSelection(int keyCode) {
        if (filtered.isEmpty()) return;
        int step = keyCode == GLFW.GLFW_KEY_UP ? -1 : keyCode == GLFW.GLFW_KEY_DOWN ? 1
                : keyCode == GLFW.GLFW_KEY_PAGE_UP ? -ROWS : ROWS;
        int current = selectedRecipe == null ? -1 : filtered.indexOf(selectedRecipe);
        int next = Math.max(0, Math.min(filtered.size() - 1, current + step));
        if (current == -1 && step < 0) next = 0;
        selectedRecipe = filtered.get(next);
        if (next < leftScroll) leftScroll = next;
        if (next >= leftScroll + ROWS) leftScroll = next - ROWS + 1;
        leftScroll = clamp(leftScroll, filtered.size());
        updateButtons();
    }
}
