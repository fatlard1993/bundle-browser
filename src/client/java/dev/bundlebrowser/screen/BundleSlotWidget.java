package dev.bundlebrowser.screen;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * One item cell in the bundle grid. A button rather than a bare widget, so Enter or Space on the
 * focused cell takes the item out exactly as a click does: 26.4 reaches this screen by keyboard
 * (Ctrl+Enter on a bundle is a right-click), and a cell only the mouse could press left a keyboard
 * player in a screen they could open and not use.
 */
public class BundleSlotWidget extends AbstractButton {
    public static final int SLOT_SIZE = 18;

    private final ItemStack itemStack;
    private final int index;
    private final int column;
    private final int row;
    private final int columns;
    private final int rows;
    private final Consumer<BundleSlotWidget> onClick;

    public BundleSlotWidget(int x, int y, ItemStack itemStack, int index, int columns, int rows,
            Consumer<BundleSlotWidget> onClick) {
        super(x, y, SLOT_SIZE, SLOT_SIZE, itemStack.getHoverName());
        this.itemStack = itemStack;
        this.index = index;
        this.columns = Math.max(1, columns);
        this.rows = Math.max(1, rows);
        this.column = index % this.columns;
        this.row = index / this.columns;
        this.onClick = onClick;
        this.active = !itemStack.isEmpty();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor context) {
        Minecraft client = Minecraft.getInstance();

        context.fill(getX(), getY(), getX() + width, getY() + height, 0xFF8B8B8B);
        context.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, 0xFF373737);

        if (!itemStack.isEmpty()) {
            context.item(itemStack, getX() + 1, getY() + 1);
            context.itemDecorations(client.font, itemStack, getX() + 1, getY() + 1);
        }

        // Hover for the mouse, focus for the keyboard: 26.4 hides the cursor while keys move focus
        if (isHighlighted()) {
            context.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, 0x80FFFFFF);
        }
    }

    @Override
    public void onPress(InputWithModifiers input) {
        // Mouse clicks reach here only through isValidClickButton (left), keys only on a selection
        // key (Enter, Space); both already played the button sound on the way in
        if (onClick != null && !itemStack.isEmpty()) {
            this.onClick.accept(this);
        }
    }

    public void renderTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        if (itemStack.isEmpty()) return;
        if (Minecraft.getInstance().getLastInputType().isKeyboard()) {
            // No cursor to follow: put it beside the focused cell, where vanilla puts a slot's
            if (isFocused()) {
                context.setTooltipForNextFrame(Minecraft.getInstance().font, itemStack, getX() + width, getY());
            }
        } else if (isHovered()) {
            context.setTooltipForNextFrame(Minecraft.getInstance().font, itemStack, mouseX, mouseY);
        }
    }

    public ItemStack getItemStack() {
        return itemStack;
    }

    public int getIndex() {
        return index;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput builder) {
        if (itemStack.isEmpty()) return;
        int count = itemStack.getCount();
        builder.add(NarratedElementType.TITLE, count == 1
                ? itemStack.getHoverName()
                : Component.translatable("narration.count_and_item", count, itemStack.getHoverName()));
        builder.add(NarratedElementType.POSITION,
                Component.translatable("narrator.position.grid", column + 1, columns, row + 1, rows));
        builder.add(NarratedElementType.USAGE, Component.translatable(isFocused()
                ? "bundlebrowser.narration.usage.focused"
                : "bundlebrowser.narration.usage.hovered"));
    }
}
