package com.dwurdy.straja.adapter.out.client;

import com.dwurdy.straja.compat.Net;
import com.dwurdy.straja.adapter.in.form.FormPayloads;
import com.dwurdy.straja.adapter.in.form.StrajaFormMenu;
import com.dwurdy.straja.adapter.out.theme.GuiTheme;
import com.dwurdy.straja.application.port.in.FormSessionUseCase.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Native client form: renders the server-provided view, sends payloads only. */
public class StrajaFormScreen extends AbstractContainerScreen<StrajaFormMenu> {
    private static final int SINGLE_LINE_HEIGHT = 20;
    private static final int MULTI_LINE_HEIGHT = 56;
    private static final int LABEL_HEIGHT = 11;
    private static final int FIELD_GAP = 8;
    private static final int FOOTER_HEIGHT = 28;

    // Multiline boxes carry their own scrollbar, so they can shrink hard.
    private static final int MIN_MULTI_LINE_HEIGHT = 14;
    private static final int SCREEN_MARGIN = 8;

    private final List<Input> inputs = new ArrayList<>();
    private final ItemStack headerIcon;
    private int promptHeight;
    private int multiLineHeight = MULTI_LINE_HEIGHT;
    private int fieldGap = FIELD_GAP;
    private boolean submitted;
    private boolean cancelSent;
    private Button submitButton;

    private record Input(Field field, AbstractWidget box, Supplier<String> value, int labelY) {}

    public StrajaFormScreen(StrajaFormMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, StrajaFormMenu.textComponent(menu.view().title()));
        this.imageWidth = 240;
        this.imageHeight = GuiTheme.GUI_HEIGHT;
        this.headerIcon = iconStack();
    }

    /** Tier-1 item icon for the header (act_input → carbon_paper); empty if unregistered. */
    private static ItemStack iconStack() {
        String itemId = GuiTheme.iconItemFallback(GuiTheme.ICON_INPUT);
        if (itemId == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.get(new ResourceLocation(itemId));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    @Override
    protected void init() {
        // The prompt sits in the body band, so its wrapped height is part of
        // the window size; the panel must still fit the actual screen — a
        // 4-field multiline form (REPORT_SUBMIT) would otherwise push the
        // footer buttons below the viewport on GUI scale ≥3.
        int contentWidth = imageWidth - GuiTheme.MARGIN * 2;
        this.promptHeight = font
                .split(StrajaFormMenu.textComponent(getMenu().view().prompt()), contentWidth)
                .size() * font.lineHeight;
        int fieldCount = 0;
        int multiCount = 0;
        int singleCount = 0;
        for (Field field : getMenu().view().fields()) {
            fieldCount++;
            if (field.multiline()) multiCount++; else singleCount++;
        }
        int budget = height - SCREEN_MARGIN * 2 - GuiTheme.BODY_Y - promptHeight - 8
                - FOOTER_HEIGHT - 4;
        this.fieldGap = FIELD_GAP;
        this.multiLineHeight = fitMultiLine(budget, fieldCount, multiCount,
                singleCount * SINGLE_LINE_HEIGHT);
        // If minimum-height multiline boxes still overflow, tighten the field
        // gap before accepting the overflow (footer stays clickable either way).
        if (fieldsHeight(fieldCount, multiCount, singleCount) > budget) {
            this.fieldGap = 4;
            this.multiLineHeight = fitMultiLine(budget, fieldCount, multiCount,
                    singleCount * SINGLE_LINE_HEIGHT);
        }
        this.imageHeight = Math.min(
                GuiTheme.BODY_Y + promptHeight + 8
                        + fieldsHeight(fieldCount, multiCount, singleCount) + FOOTER_HEIGHT + 4,
                height - SCREEN_MARGIN * 2);
        super.init();
        // A resized window builds the boxes again: keep what was already typed.
        Map<String, String> typed = new LinkedHashMap<>();
        for (Input input : inputs) typed.put(input.field().id(), input.value().get());
        inputs.clear();
        int x = leftPos + GuiTheme.MARGIN;
        int y = topPos + GuiTheme.BODY_Y + promptHeight + 8;
        int width = imageWidth - GuiTheme.MARGIN * 2;
        for (Field field : getMenu().view().fields()) {
            int labelY = y - topPos;
            String text = typed.getOrDefault(field.id(), field.prefill());
            if (field.multiline()) {
                MultiLineEditBox box = new MultiLineEditBox(font, x, y + LABEL_HEIGHT, width,
                        multiLineHeight, Component.empty(),
                        Component.literal(field.label()));
                box.setCharacterLimit(field.maxLength());
                if (!text.isBlank()) box.setValue(text);
                addRenderableWidget(box);
                inputs.add(new Input(field, box, box::getValue, labelY));
                y += LABEL_HEIGHT + multiLineHeight + fieldGap;
            } else {
                EditBox box = new EditBox(font, x, y + LABEL_HEIGHT, width, SINGLE_LINE_HEIGHT,
                        Component.literal(field.label()));
                box.setMaxLength(field.maxLength());
                if (!text.isBlank()) box.setValue(text);
                addRenderableWidget(box);
                inputs.add(new Input(field, box, box::getValue, labelY));
                y += LABEL_HEIGHT + SINGLE_LINE_HEIGHT + fieldGap;
            }
        }
        int footerY = topPos + imageHeight - FOOTER_HEIGHT;
        this.submitButton = addRenderableWidget(Button.builder(Component.translatable("straja.form.submit"), b -> submit())
                .bounds(x, footerY, 80, 20).build());
        refreshSubmitState();
        addRenderableWidget(Button.builder(Component.translatable("straja.form.cancel"), b -> onClose())
                .bounds(x + 88, footerY, 80, 20).build());
        // The player can type at once, without a click into the first box.
        if (!inputs.isEmpty()) setInitialFocus(inputs.get(0).box());
    }

    /**
     * Container screens close on the inventory key, E by default, and a text box
     * does not claim letter keys. A form keeps that key: only Escape and the
     * Cancel button may throw typed text away.
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode != GLFW.GLFW_KEY_ESCAPE && !inputs.isEmpty()
                && minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            if (getFocused() != null) getFocused().keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        // Enter sends the form, except where it starts a new line or presses a button.
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                && getFocused() instanceof EditBox) {
            refreshSubmitState();
            if (submitButton.active && !submitted) submit();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Multiline box height that fits the field budget (boxes scroll internally). */
    private int fitMultiLine(int budget, int fieldCount, int multiCount, int singleHeight) {
        if (multiCount == 0) return MULTI_LINE_HEIGHT;
        int fixed = fieldCount * (LABEL_HEIGHT + fieldGap) + singleHeight;
        return Math.min(MULTI_LINE_HEIGHT,
                Math.max(MIN_MULTI_LINE_HEIGHT, (budget - fixed) / multiCount));
    }

    private int fieldsHeight(int fieldCount, int multiCount, int singleCount) {
        return fieldCount * (LABEL_HEIGHT + fieldGap)
                + multiCount * multiLineHeight + singleCount * SINGLE_LINE_HEIGHT;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        // Text boxes blink their cursor only when the screen ticks them on 1.20.1.
        for (Input input : inputs) {
            if (input.box() instanceof EditBox box) box.tick();
            else if (input.box() instanceof MultiLineEditBox box) box.tick();
        }
        refreshSubmitState();
    }

    private void refreshSubmitState() {
        if (submitButton == null) return;
        submitButton.active = inputs.stream().allMatch(input -> {
            if (!input.field().required()) return true;
            String value = input.value().get();
            return value != null && !value.isBlank();
        });
    }

    private void submit() {
        Map<String, String> values = new LinkedHashMap<>();
        for (Input input : inputs) {
            String value = input.value().get();
            if (value == null || value.isBlank()) {
                if (input.field().required()) return;
                value = "";
            }
            values.put(input.field().id(), value);
        }
        submitted = true;
        Net.sendToServer(
                new FormPayloads.Submit(getMenu().view().sessionId(), values));
    }

    @Override
    public void onClose() {
        if (!submitted && !cancelSent) {
            cancelSent = true;
            Net.sendToServer(
                    new FormPayloads.Cancel(getMenu().view().sessionId()));
        }
        super.onClose();
    }

    /** 1.20.1 container screens darken the world behind them only when asked. */
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight,
                0xFF_000000 | GuiTheme.COLOR_NIGHT);
        graphics.renderOutline(leftPos, topPos, imageWidth, imageHeight,
                0xFF_000000 | GuiTheme.COLOR_LEATHER);
        graphics.fill(leftPos + GuiTheme.MARGIN, topPos + GuiTheme.RULE_Y,
                leftPos + imageWidth - GuiTheme.MARGIN, topPos + GuiTheme.RULE_Y + 1,
                0xFF_000000 | GuiTheme.COLOR_LEATHER);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!headerIcon.isEmpty()) {
            graphics.renderItem(headerIcon, GuiTheme.MARGIN, GuiTheme.HEADER_Y);
        }
        String fittedTitle = font.plainSubstrByWidth(title.getString(),
                imageWidth - GuiTheme.TITLE_X - GuiTheme.MARGIN);
        graphics.drawString(font, fittedTitle, GuiTheme.TITLE_X, GuiTheme.HEADER_Y + 2,
                0xFF_000000 | GuiTheme.COLOR_PAPER_BRIGHT, false);
        graphics.drawWordWrap(font, StrajaFormMenu.textComponent(getMenu().view().prompt()),
                GuiTheme.MARGIN, GuiTheme.BODY_Y, imageWidth - GuiTheme.MARGIN * 2,
                0xFF_000000 | GuiTheme.COLOR_PAPER_DIM);
        for (Input input : inputs) {
            String label = font.plainSubstrByWidth(input.field().label(),
                    imageWidth - GuiTheme.MARGIN * 2);
            graphics.drawString(font, label, GuiTheme.MARGIN, input.labelY(),
                    0xFF_000000 | GuiTheme.COLOR_PAPER_DIM, false);
        }
    }
}
