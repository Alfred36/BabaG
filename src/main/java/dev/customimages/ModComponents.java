package dev.customimages;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ModComponents {
	private ModComponents() {
	}

	/** Present on a Custom Painting once an image has been assigned to it. */
	public static final DataComponentType<ImageRef> IMAGE_REF = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			CustomImagesMod.id("image_ref"),
			DataComponentType.<ImageRef>builder()
					.persistent(ImageRef.CODEC)
					.networkSynchronized(ImageRef.STREAM_CODEC)
					.build()
	);

	public static void initialize() {
		// Loading this class registers the component.
	}
}
