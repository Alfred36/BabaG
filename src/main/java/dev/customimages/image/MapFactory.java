package dev.customimages.image;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Creates a normal, locked vanilla filled map whose colours are the given bytes.
 * Because the data lives in vanilla map storage, saving, syncing to other players,
 * item frame rendering and cloning all work exactly like for normal maps.
 */
public final class MapFactory {
	private MapFactory() {
	}

	/** @return the filled map item, or null if the map data could not be created */
	public static ItemStack create(ServerLevel level, byte[] colors, Component name) {
		ItemStack stack = MapItem.create(level, 0, 0, (byte) 0, false, false);
		MapItemSavedData data = MapItem.getSavedData(stack, level);
		if (data == null) {
			return null;
		}
		System.arraycopy(colors, 0, data.colors, 0, Math.min(colors.length, data.colors.length));
		data.locked = true;
		data.setColorsDirty(0, 0);
		data.setColorsDirty(MapConverter.TILE - 1, MapConverter.TILE - 1);
		data.setDirty();
		stack.set(DataComponents.ITEM_NAME, name);
		return stack;
	}
}
