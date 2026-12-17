package dev.customimages;

import java.util.function.Function;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;

import dev.customimages.item.CustomMapItem;
import dev.customimages.item.CustomPaintingItem;

public final class ModItems {
	private ModItems() {
	}

	public static final Item CUSTOM_MAP = register("custom_map", CustomMapItem::new, new Item.Properties().stacksTo(16));
	public static final Item CUSTOM_PAINTING = register("custom_painting", CustomPaintingItem::new, new Item.Properties().stacksTo(16));

	private static Item register(String path, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, CustomImagesMod.id(path));
		Item item = factory.apply(properties.setId(key));
		return Registry.register(BuiltInRegistries.ITEM, key, item);
	}

	public static void initialize() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> {
			tab.accept(CUSTOM_MAP);
			tab.accept(CUSTOM_PAINTING);
		});
	}
}
