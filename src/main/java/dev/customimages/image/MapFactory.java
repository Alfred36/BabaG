package dev.customimages.image;

import java.lang.reflect.Field;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import dev.customimages.CustomImagesMod;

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
		lock(data);
		// The map is brand new and not yet tracked by any player, so the first update sent to a
		// player contains the full colour array. Marking it dirty makes sure it gets saved.
		data.setDirty();
		stack.set(DataComponents.ITEM_NAME, name);
		return stack;
	}

	/**
	 * A locked map is never redrawn from the world terrain. The field is final in this version,
	 * so it is set via reflection (the game is unobfuscated, the field name is stable).
	 */
	private static void lock(MapItemSavedData data) {
		try {
			Field field = MapItemSavedData.class.getDeclaredField("locked");
			field.setAccessible(true);
			field.setBoolean(data, true);
		} catch (ReflectiveOperationException | RuntimeException e) {
			CustomImagesMod.LOGGER.warn("Could not lock custom map data: {}", e.toString());
		}
	}
}
