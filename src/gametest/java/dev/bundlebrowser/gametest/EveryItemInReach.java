package dev.bundlebrowser.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bundlebrowser.screen.BundleBrowserScreen;
import dev.bundlebrowser.screen.BundleSlotWidget;
import java.util.ArrayList;
import java.util.List;
import justfatlard.pandorical.gametest.ServerSmoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.InputType;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarrationThunk;
import net.minecraft.client.gui.narration.NarrationTrigger;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.GameType;

/**
 * A bundle holds up to 64 different things, one of each: the grid shows every one of them on
 * screen, and the arrow keys reach the last row.
 */
public final class EveryItemInReach implements FabricClientGameTest {
	/** The inventory menu's slot for the first hotbar square. */
	private static final int HOTBAR_FIRST = 36;
	private static final int KINDS = 64;
	/** SDL's keycode for the down arrow, which a screen's arrow navigation reads. */
	private static final int DOWN_KEYCODE = 0x40000051;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ServerSmoke.full()) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			world.getServer().runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.setGameMode(GameType.SURVIVAL);
				player.getInventory().clearContent();
				List<ItemStack> kinds = new ArrayList<>();
				for (var item : BuiltInRegistries.ITEM) {
					if (kinds.size() == KINDS) break;
					ItemStack one = new ItemStack(item);
					if (!one.isEmpty() && one.getMaxStackSize() == 64) kinds.add(one);
				}
				ItemStack bundle = new ItemStack(Items.BUNDLE);
				bundle.set(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY.copyWithContents(kinds.stream()));
				player.getInventory().setItem(0, bundle);
				player.inventoryMenu.broadcastChanges();
			});
			context.waitTicks(10);

			context.setScreen(() -> new InventoryScreen(context.computeOnClient(c -> c.player)));
			context.waitForScreen(InventoryScreen.class);
			context.runOnClient(c -> {
				InventoryScreen parent = (InventoryScreen) c.gui.screen();
				c.setScreenAndShow(new BundleBrowserScreen(c.player.inventoryMenu.getSlot(HOTBAR_FIRST).getItem(), HOTBAR_FIRST, parent));
			});
			context.waitForScreen(BundleBrowserScreen.class);

			String shown = context.computeOnClient(c -> {
				Screen screen = c.gui.screen();
				List<BundleSlotWidget> cells = cells(screen);
				if (cells.size() != KINDS) return "the grid shows " + cells.size() + " of the bundle's " + KINDS + " kinds";
				for (BundleSlotWidget cell : cells) {
					if (cell.getY() < 0 || cell.getY() + BundleSlotWidget.SLOT_SIZE > screen.height) {
						return "cell " + cell.getIndex() + " is off the screen at y " + cell.getY() + " of " + screen.height;
					}
				}
				return "";
			});
			check(shown.isEmpty(), shown);

			// The keyboard's way to the last row: down seven times from the first cell
			String last = context.computeOnClient(c -> {
				Screen screen = c.gui.screen();
				c.setLastInputType(InputType.KEYBOARD_SELECTION);
				screen.clearFocus();
				ComponentPath.path(cells(screen).get(0), screen).applyFocus(true);
				for (int row = 1; row < 8; row++) {
					screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, DOWN_KEYCODE, 0, false));
				}
				GuiEventListener focused = screen.getFocused();
				if (!(focused instanceof BundleSlotWidget cell)) return "no cell has focus after moving down: " + focused;
				List<String> spoken = new ArrayList<>();
				cell.updateNarration(collector(spoken));
				return String.join(" | ", spoken);
			});
			check(last.contains("Column 1 of 9, row 8 of 8"), "the arrow keys did not reach the last row: " + last);

			context.setScreen(() -> null);
		}
		context.waitTicks(10);
	}

	private static List<BundleSlotWidget> cells(Screen screen) {
		List<BundleSlotWidget> cells = new ArrayList<>();
		for (GuiEventListener child : screen.children()) {
			if (child instanceof BundleSlotWidget cell) cells.add(cell);
		}
		return cells;
	}

	private static NarrationElementOutput collector(List<String> out) {
		return new NarrationElementOutput() {
			@Override
			public void add(NarratedElementType type, NarrationThunk<?> contents) {
				contents.getText(out::add);
			}

			@Override
			public NarrationElementOutput nest() {
				return this;
			}

			@Override
			public NarrationTrigger narrationTrigger() {
				return NarrationTrigger.KEYBOARD;
			}
		};
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}
}
