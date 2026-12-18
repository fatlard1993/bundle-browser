package dev.bundlebrowser.gametest;

import dev.bundlebrowser.screen.BundleBrowserScreen;
import dev.bundlebrowser.screen.BundleSlotWidget;
import java.util.ArrayList;
import java.util.List;
import justfatlard.pandorical.gametest.ServerSmoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.GameType;

/**
 * The 60th of a full bundle's 64 kinds comes out with only three free squares in the inventory,
 * and the other 63 stay in the bundle in the order they were. Empty All then fills the squares
 * left and stops, with nothing on the cursor.
 */
public final class FarItemTakesOut implements FabricClientGameTest {
	/** The inventory menu's slot for the first hotbar square. */
	private static final int HOTBAR_FIRST = 36;
	private static final int KINDS = 64;
	private static final int TARGET = 59;
	private static final int FREE = 3;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ServerSmoke.full()) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			List<String> before = world.getServer().computeOnServer(s -> {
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
				// Eggs stack to 16, so none of them is one of the kinds in the bundle
				for (int i = 1; i < Inventory.INVENTORY_SIZE - FREE; i++) {
					player.getInventory().setItem(i, new ItemStack(Items.EGG, 16));
				}
				player.inventoryMenu.broadcastChanges();
				return names(bundle.get(DataComponents.BUNDLE_CONTENTS));
			});
			check(before.size() == KINDS, "the bundle was made with " + before.size() + " kinds, not " + KINDS);
			String wanted = before.get(TARGET);
			context.waitTicks(10);

			context.setScreen(() -> new InventoryScreen(context.computeOnClient(c -> c.player)));
			context.waitForScreen(InventoryScreen.class);
			context.runOnClient(c -> {
				InventoryScreen parent = (InventoryScreen) c.gui.screen();
				c.setScreenAndShow(new BundleBrowserScreen(c.player.inventoryMenu.getSlot(HOTBAR_FIRST).getItem(), HOTBAR_FIRST, parent));
			});
			context.waitForScreen(BundleBrowserScreen.class);

			// A left click on the cell, handed to it as a click that has passed the screen's hit test
			String clicked = context.computeOnClient(c -> {
				for (GuiEventListener child : c.gui.screen().children()) {
					if (child instanceof BundleSlotWidget cell && cell.getIndex() == TARGET) {
						String shows = cell.getItemStack().getItem().toString();
						if (!shows.equals(wanted)) return "cell " + TARGET + " shows " + shows + ", the bundle's is " + wanted;
						cell.onPress(new MouseButtonEvent(cell.getX() + 1, cell.getY() + 1, new MouseButtonInfo(0, 0)));
						return "";
					}
				}
				return "no cell " + TARGET + " in the grid";
			});
			check(clicked.isEmpty(), clicked);

			boolean out = false;
			for (int tick = 0; tick < 100 && !out; tick++) {
				out = world.getServer().computeOnServer(s -> {
					ServerPlayer player = connection.getServerPlayer();
					for (int i = 1; i < player.getInventory().getContainerSize(); i++) {
						if (player.getInventory().getItem(i).getItem().toString().equals(wanted)) return true;
					}
					return false;
				});
				if (!out) context.waitTick();
			}
			context.waitTicks(10);
			String held = world.getServer().computeOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				return names(player.getInventory().getItem(0).get(DataComponents.BUNDLE_CONTENTS))
					+ ", carried " + player.containerMenu.getCarried();
			});
			check(out, "the bundle's " + (TARGET + 1) + "th kind, " + wanted + ", did not come out with "
				+ FREE + " squares free; bundle " + held);

			List<String> after = world.getServer().computeOnServer(s -> names(
				connection.getServerPlayer().getInventory().getItem(0).get(DataComponents.BUNDLE_CONTENTS)));
			List<String> expected = new ArrayList<>(before);
			expected.remove(TARGET);
			check(after.equals(expected), "the bundle should hold the other 63 in their order, holds " + after);
			boolean empty = world.getServer().computeOnServer(s -> connection.getServerPlayer().containerMenu.getCarried().isEmpty());
			check(empty, "something is left on the cursor: " + held);

			// The grid comes back after a take-out; Empty All fills the two squares left and stops
			context.waitForScreen(BundleBrowserScreen.class);
			context.runOnClient(c -> {
				for (GuiEventListener child : c.gui.screen().children()) {
					if (child instanceof Button button && !(child instanceof BundleSlotWidget)) {
						button.onPress(new MouseButtonEvent(button.getX() + 1, button.getY() + 1, new MouseButtonInfo(0, 0)));
						return;
					}
				}
				throw new AssertionError("no Empty All button in the grid");
			});
			int left = -1;
			for (int tick = 0; tick < 100 && left != KINDS - FREE; tick++) {
				context.waitTick();
				left = world.getServer().computeOnServer(s -> names(
					connection.getServerPlayer().getInventory().getItem(0).get(DataComponents.BUNDLE_CONTENTS)).size());
			}
			context.waitTicks(10);
			left = world.getServer().computeOnServer(s -> names(
				connection.getServerPlayer().getInventory().getItem(0).get(DataComponents.BUNDLE_CONTENTS)).size());
			check(left == KINDS - FREE, "Empty All with two squares free should leave " + (KINDS - FREE) + " in the bundle, left " + left);
			boolean stillEmpty = world.getServer().computeOnServer(s -> connection.getServerPlayer().containerMenu.getCarried().isEmpty());
			check(stillEmpty, "Empty All left something on the cursor");

			context.setScreen(() -> null);
		}
		context.waitTicks(10);
	}

	private static List<String> names(BundleContents contents) {
		List<String> names = new ArrayList<>();
		if (contents != null) contents.itemCopies().forEach(stack -> names.add(stack.getItem().toString()));
		return names;
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}
}
