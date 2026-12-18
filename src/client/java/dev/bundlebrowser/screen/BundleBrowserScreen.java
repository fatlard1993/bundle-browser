package dev.bundlebrowser.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bundlebrowser.BundleBrowserClient;
import dev.bundlebrowser.util.BundleHelper;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSelectBundleItemPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;

/** Grid view of a bundle's contents, styled like a chest screen. */
public class BundleBrowserScreen extends Screen {
    private static final int SLOT_SIZE = BundleSlotWidget.SLOT_SIZE;
    private static final int BORDER_LEFT = 7;
    private static final int BORDER_TOP = 17;
    private static final int TITLE_Y = 6;
    private static final int MAX_COLUMNS = 9;

    private final int bundleSlotId;
    private final AbstractContainerScreen<?> parentScreen;
    private final AbstractContainerMenu screenHandler;
    private final int syncId;

    private List<ItemStack> contents;
    private List<BundleSlotWidget> slotWidgets;

    private int containerX;
    private int containerY;
    private int containerWidth;
    private int containerHeight;
    private int columns;
    private int rows;

    private BundleSlotWidget hoveredSlot;

    // Log render failures once per session, not once per frame
    private static boolean renderFailureLogged = false;

    public BundleBrowserScreen(ItemStack bundleStack, int bundleSlotId, AbstractContainerScreen<?> parentScreen) {
        super(Component.translatable("bundlebrowser.screen.title"));
        this.bundleSlotId = bundleSlotId;
        this.parentScreen = parentScreen;
        this.screenHandler = parentScreen.getMenu();
        this.syncId = screenHandler.containerId;
        this.slotWidgets = new ArrayList<>();
        this.contents = BundleHelper.getContents(bundleStack);
    }

    @Override
    protected void init() {
        super.init();
        slotWidgets.clear();
        hoveredSlot = null;

        // Menu shape can change under us (resize re-runs init, server can swap menus);
        // an unexpected shape must close the screen, never crash the client
        ItemStack currentBundle;
        try {
            if (bundleSlotId < 0 || bundleSlotId >= screenHandler.slots.size()) {
                onClose();
                return;
            }
            currentBundle = screenHandler.getSlot(bundleSlotId).getItem();
        } catch (Exception e) {
            BundleBrowserClient.LOGGER.error("Bundle browser could not read its slot, closing", e);
            onClose();
            return;
        }
        if (!BundleHelper.isBundle(currentBundle) || BundleHelper.isEmpty(currentBundle)) {
            onClose();
            return;
        }
        contents = BundleHelper.getContents(currentBundle);
        int itemCount = contents.size();

        // Like a chest: up to 9 columns, and as many rows as the items need. A bundle holds up to
        // 64 different things, which is 8 rows
        columns = Math.max(1, Math.min(MAX_COLUMNS, itemCount));
        rows = Math.max(1, (itemCount + columns - 1) / columns);

        containerWidth = BORDER_LEFT * 2 + columns * SLOT_SIZE + 4;
        containerHeight = BORDER_TOP + rows * SLOT_SIZE + 14 + 28; // Extra space for button

        containerX = (width - containerWidth) / 2;
        // Never above the top edge, where the title and first row would be out of reach
        containerY = Math.max(0, (height - containerHeight) / 2);

        int slotStartX = containerX + BORDER_LEFT + 1;
        int slotStartY = containerY + BORDER_TOP + 1;

        for (int i = 0; i < contents.size(); i++) {
            int col = i % columns;
            int row = i / columns;
            int x = slotStartX + col * SLOT_SIZE;
            int y = slotStartY + row * SLOT_SIZE;

            BundleSlotWidget slot = new BundleSlotWidget(x, y, contents.get(i), i, columns, rows, this::onSlotClicked);
            slotWidgets.add(slot);
            addRenderableWidget(slot);
        }

        int buttonWidth = 60;
        int buttonY = containerY + BORDER_TOP + rows * SLOT_SIZE + 10;
        addRenderableWidget(Button.builder(
                Component.translatable("bundlebrowser.screen.empty"),
                this::onEmptyButtonClicked
        ).bounds(
                containerX + (containerWidth - buttonWidth) / 2,
                buttonY,
                buttonWidth,
                20
        ).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        // Rendering must never take the client down: log once, close, let the parent recover
        try {
            // Don't call renderBackground here: it causes double blur
            context.fill(0, 0, width, height, 0xC0101010);

            drawContainerBackground(context);

            context.text(
                    font,
                    title,
                    containerX + 8,
                    containerY + TITLE_Y,
                    // ARGB: GuiGraphicsExtractor.text early-returns when ARGB.alpha() is 0,
                    // so a bare 0xRRGGBB draws nothing at all
                    0xFF404040,
                    false
            );

            // The cell under the mouse, or the one keys moved focus to: isHighlighted is whichever
            // the last input was, so a keyboard player sees the tooltip of the cell they're on
            hoveredSlot = null;
            for (BundleSlotWidget slot : slotWidgets) {
                if (slot.isHighlighted()) {
                    hoveredSlot = slot;
                    break;
                }
            }

            super.extractRenderState(context);

            // Render tooltip last (on top of everything)
            if (hoveredSlot != null) {
                hoveredSlot.renderTooltip(context, mouseX, mouseY);
            }
        } catch (Exception e) {
            if (!renderFailureLogged) {
                renderFailureLogged = true;
                BundleBrowserClient.LOGGER.error("Bundle browser failed to render, closing", e);
            }
            onClose();
        }
    }

    private void drawContainerBackground(GuiGraphicsExtractor context) {
        // Main panel
        context.fill(containerX, containerY, containerX + containerWidth, containerY + containerHeight, 0xFFC6C6C6);

        // Top border (lighter - 3D effect)
        context.fill(containerX, containerY, containerX + containerWidth, containerY + 2, 0xFFFFFFFF);
        context.fill(containerX, containerY, containerX + 2, containerY + containerHeight, 0xFFFFFFFF);

        // Bottom border (darker - 3D effect)
        context.fill(containerX, containerY + containerHeight - 2, containerX + containerWidth, containerY + containerHeight, 0xFF555555);
        context.fill(containerX + containerWidth - 2, containerY, containerX + containerWidth, containerY + containerHeight, 0xFF555555);

        // Slot area background (darker inset)
        int slotsX = containerX + BORDER_LEFT;
        int slotsY = containerY + BORDER_TOP;
        int slotsWidth = columns * SLOT_SIZE + 2;
        int slotsHeight = rows * SLOT_SIZE + 2;

        // Inset for slot area
        context.fill(slotsX, slotsY, slotsX + slotsWidth, slotsY + slotsHeight, 0xFF373737);
        context.fill(slotsX + 1, slotsY + 1, slotsX + slotsWidth - 1, slotsY + slotsHeight - 1, 0xFF8B8B8B);
    }

    /**
     * Taking out spans a few frames via nested client.execute calls, so the player
     * can change screens in between. Checking containerId is not enough to detect that: the
     * creative screen's ItemPickerMenu reuses containerId 0, the same id as InventoryMenu,
     * so vanilla's mismatched-container guard passes and our clicks would land on a
     * client-side fake menu our slot indices were never computed against. Only menu
     * identity is a safe check.
     */
    private boolean menuStillActive(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || client.gameMode == null) return false;
        if (player.containerMenu != screenHandler) {
            BundleBrowserClient.LOGGER.debug("Container changed mid-operation, abandoning bundle operation");
            return false;
        }
        return true;
    }

    /**
     * Matches on the slot's backing inventory, so it works across all container types. Only its
     * main and hotbar squares: the player's own inventory screen also shows the armour and offhand
     * squares, which are the same inventory, so the first empty one was the helmet's, which takes
     * no sand, and the item taken out stayed on the cursor.
     */
    private int findEmptyPlayerSlot(LocalPlayer player) {
        for (int i = 0; i < screenHandler.slots.size(); i++) {
            Slot slot = screenHandler.getSlot(i);
            if (i != bundleSlotId && slot.container == player.getInventory()
                    && slot.getContainerSlot() < Inventory.INVENTORY_SIZE && slot.getItem().isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    private void onSlotClicked(BundleSlotWidget slot) {
        takeOut(slot.getIndex());
    }

    /**
     * Takes the item at {@code index} out in one click, the way vanilla's scroll-wheel selection
     * does: select it on the bundle, then right-click the bundle, which removes the selected item
     * onto the cursor. Then it goes in a free inventory square, or stays on the cursor if there is none.
     */
    private void takeOut(int index) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || client.gameMode == null) return;

        client.execute(() -> {
            client.setScreenAndShow(parentScreen);
            client.execute(() -> {
                if (!menuStillActive(client)) return;
                ClientPacketListener connection = client.getConnection();
                ItemStack bundle = screenHandler.getSlot(bundleSlotId).getItem();
                BundleContents contents = bundle.get(DataComponents.BUNDLE_CONTENTS);
                // A right-click with something on the cursor puts it in rather than taking out
                if (connection == null || !BundleHelper.isBundle(bundle) || contents == null
                        || index >= contents.size() || !screenHandler.getCarried().isEmpty()) {
                    reopenBrowser(client);
                    return;
                }

                // Selecting is a toggle (picking the selected item again clears it), and -1 always
                // clears, so clearing first makes the second packet select the index whatever was
                // selected before. Both sides change, as vanilla's BundleMouseActions does, so the
                // client predicts the same item the server takes out
                select(connection, bundle, -1);
                select(connection, bundle, index);
                client.gameMode.handleContainerInput(syncId, bundleSlotId, 1, ContainerInput.PICKUP, player);

                client.execute(() -> {
                    if (!menuStillActive(client)) return;
                    int emptySlot = findEmptyPlayerSlot(player);
                    if (emptySlot == -1) {
                        BundleBrowserClient.LOGGER.debug("No free inventory square, leaving the item on the cursor");
                        return;
                    }
                    client.gameMode.handleContainerInput(syncId, emptySlot, 0, ContainerInput.PICKUP, player);
                    reopenBrowser(client);
                });
            });
        });
    }

    private void select(ClientPacketListener connection, ItemStack bundle, int index) {
        BundleItem.toggleSelectedItem(bundle, index);
        connection.send(new ServerboundSelectBundleItemPacket(bundleSlotId, index));
    }

    private void reopenBrowser(Minecraft client) {
        client.execute(() -> {
            // Never stomp a screen the user navigated to mid-chain (e.g. the creative screen)
            if (client.gui.screen() != parentScreen || !menuStillActive(client)) return;
            ItemStack bundle = screenHandler.getSlot(bundleSlotId).getItem();
            if (BundleHelper.isBundle(bundle) && !BundleHelper.isEmpty(bundle)) {
                client.setScreenAndShow(new BundleBrowserScreen(bundle, bundleSlotId, parentScreen));
            }
        });
    }

    private void onEmptyButtonClicked(Button button) {
        extractAllItems();
    }

    private void extractAllItems() {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || client.gameMode == null) return;

        final int count = contents.size();

        client.execute(() -> {
            client.setScreenAndShow(parentScreen);

            extractNextItem(client, player, count);
        });
    }

    private void extractNextItem(Minecraft client, LocalPlayer player, int remaining) {
        if (remaining <= 0) return;
        if (!menuStillActive(client)) return;

        client.execute(() -> {
            if (!menuStillActive(client)) return;
            // Right-click to extract
            client.gameMode.handleContainerInput(syncId, bundleSlotId, 1, ContainerInput.PICKUP, player);

            client.execute(() -> {
                if (!menuStillActive(client)) return;
                int emptySlot = findEmptyPlayerSlot(player);
                if (emptySlot == -1) {
                    // No room: put cursor item back in bundle and stop
                    BundleBrowserClient.LOGGER.debug("Inventory full during Empty All, stopping");
                    client.gameMode.handleContainerInput(syncId, bundleSlotId, 0, ContainerInput.PICKUP, player);
                    return;
                }

                // Place cursor item in empty slot
                client.gameMode.handleContainerInput(syncId, emptySlot, 0, ContainerInput.PICKUP, player);

                if (remaining > 1) {
                    extractNextItem(client, player, remaining - 1);
                }
            });
        });
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreenAndShow(parentScreen);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        if (input.key() == InputConstants.KEY_ESCAPE || (minecraft != null && minecraft.options.keyInventory.matches(input))) {
            onClose();
            return true;
        }
        return super.keyPressed(input);
    }
}
