package dev.bundlebrowser.util;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;

public class BundleHelper {

    public static boolean isBundle(ItemStack stack) {
        return stack.getItem() instanceof BundleItem;
    }

    public static boolean isEmpty(ItemStack bundle) {
        if (!isBundle(bundle)) return true;
        BundleContents contents = bundle.get(DataComponents.BUNDLE_CONTENTS);
        return contents == null || contents.isEmpty();
    }

    /**
     * Bundle contents in the bundle's own order: the item at index N is the one that selecting
     * index N on the bundle and right-clicking it takes out, and index 0 is what a plain
     * right-click takes.
     */
    public static List<ItemStack> getContents(ItemStack bundle) {
        List<ItemStack> items = new ArrayList<>();
        if (!isBundle(bundle)) return items;

        BundleContents contents = bundle.get(DataComponents.BUNDLE_CONTENTS);
        if (contents == null) return items;

        contents.itemCopies().forEach(items::add);

        return items;
    }
}
