package dev.bundlebrowser.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bundlebrowser.screen.BundleBrowserScreen;
import dev.bundlebrowser.screen.BundleSlotWidget;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import justfatlard.pandorical.gametest.ServerSmoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.InputType;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarrationThunk;
import net.minecraft.client.gui.narration.NarrationTrigger;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.GameType;

/**
 * A keyboard player can use the grid. 26.4 makes Ctrl+Enter on a slot a right-click, which opens the
 * grid; Enter on the cell keys landed on then takes that item out, and the narrator reads where the
 * cell is.
 */
public final class KeyboardTakesOut implements FabricClientGameTest {
	/** The inventory menu's slot for the first hotbar square. */
	private static final int HOTBAR_FIRST = 36;
	/** SDL's keycode for Enter, and its left-control modifier bit, which hasControlDown tests. */
	private static final int ENTER_KEYCODE = 13;
	private static final int LEFT_CONTROL = 0x0040;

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
				ItemStack bundle = new ItemStack(Items.BUNDLE);
				bundle.set(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY.copyWithContents(
					Stream.of(new ItemStack(Items.DIRT), new ItemStack(Items.STONE), new ItemStack(Items.SAND))));
				player.getInventory().setItem(0, bundle);
				player.inventoryMenu.broadcastChanges();
			});
			context.waitTicks(10);

			context.setScreen(() -> new InventoryScreen(context.computeOnClient(c -> c.player)));
			context.waitForScreen(InventoryScreen.class);
			context.runOnClient(c -> {
				Screen screen = c.gui.screen();
				for (GuiEventListener child : screen.children()) {
					if (child instanceof SlotGroup group) {
						for (SlotWidget slot : group.children()) {
							if (slot.slot().index == HOTBAR_FIRST) {
								screen.clearFocus();
								ComponentPath.path(slot, group, screen).applyFocus(true);
								return;
							}
						}
					}
				}
				throw new AssertionError("no slot widget for the first hotbar square");
			});

			// The right-click a keyboard gives: Ctrl+Enter on the focused bundle. Sent as the keyboard
			// handler sends it, since the harness's own key presses carry no modifiers
			context.runOnClient(c -> {
				c.setLastInputType(InputType.KEYBOARD_SELECTION);
				c.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_RETURN, ENTER_KEYCODE, LEFT_CONTROL, false));
			});
			context.waitForScreen(BundleBrowserScreen.class);

			// Opened by keyboard, the first cell has focus: it is the one Enter will take out
			String[] firstAndNarration = context.computeOnClient(c -> {
				GuiEventListener focused = c.gui.screen().getFocused();
				if (!(focused instanceof BundleSlotWidget cell)) {
					throw new AssertionError("no cell has keyboard focus in the grid: " + focused);
				}
				List<String> spoken = new ArrayList<>();
				cell.updateNarration(collector(spoken));
				return new String[]{cell.getItemStack().getItem().toString(), String.join(" | ", spoken)};
			});
			String narration = firstAndNarration[1];
			check(narration.contains("Column 1 of 3, row 1 of 1"),
				"the focused cell does not say where it is: " + narration);
			check(narration.contains("Press Enter"),
				"the focused cell does not say Enter takes it out: " + narration);

			int before = context.computeOnClient(c -> System.identityHashCode(c.gui.screen()));
			// Enter, as the keyboard handler hands it to the screen
			boolean taken = context.computeOnClient(c -> {
				c.setLastInputType(InputType.KEYBOARD_SELECTION);
				return c.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_RETURN, ENTER_KEYCODE, 0, false));
			});
			check(taken, "Enter on the focused cell was not taken by the grid");

			String first = firstAndNarration[0];
			boolean out = false;
			for (int tick = 0; tick < 100 && !out; tick++) {
				out = world.getServer().computeOnServer(s -> {
					ServerPlayer player = connection.getServerPlayer();
					for (int i = 1; i < player.getInventory().getContainerSize(); i++) {
						ItemStack stack = player.getInventory().getItem(i);
						if (!stack.isEmpty() && stack.getItem().toString().equals(first)) return true;
					}
					return false;
				});
				if (!out) context.waitTick();
			}
			if (!out) {
				String screen = context.computeOnClient(c -> String.valueOf(c.gui.screen())
					+ (System.identityHashCode(c.gui.screen()) == before ? " (the same one)" : " (a new one)")
					+ ", client bundle " + c.player.inventoryMenu.getSlot(HOTBAR_FIRST).getItem().get(DataComponents.BUNDLE_CONTENTS)
					+ ", carried " + c.player.containerMenu.getCarried()
					+ ", menu is inventory " + (c.player.containerMenu == c.player.inventoryMenu));
				String held = world.getServer().computeOnServer(s -> {
					StringBuilder all = new StringBuilder();
					ServerPlayer player = connection.getServerPlayer();
					for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
						ItemStack stack = player.getInventory().getItem(i);
						if (!stack.isEmpty()) all.append(i).append('=').append(stack).append(' ');
					}
					return all.toString();
				});
				throw new AssertionError("Enter on the focused cell did not take " + first + " out; screen " + screen + "; inventory " + held);
			}
			int left = world.getServer().computeOnServer(s -> {
				BundleContents contents = connection.getServerPlayer().getInventory().getItem(0)
					.get(DataComponents.BUNDLE_CONTENTS);
				return contents == null ? -1 : contents.size();
			});
			check(left == 2, "the bundle should hold the other two, holds " + left);

			context.setScreen(() -> null);
		}
		context.waitTicks(10);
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
