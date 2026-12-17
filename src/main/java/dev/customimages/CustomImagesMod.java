package dev.customimages;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import dev.customimages.image.ImageStore;
import dev.customimages.net.ServerNet;

public class CustomImagesMod implements ModInitializer {
	public static final String MOD_ID = "customimages";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Opens the import screen. Set by the client entrypoint; does nothing on a dedicated server. */
	@FunctionalInterface
	public interface GuiOpener {
		void open(InteractionHand hand, boolean painting);
	}

	public static volatile GuiOpener guiOpener = (hand, painting) -> {
	};

	@Override
	public void onInitialize() {
		ModComponents.initialize();
		ModItems.initialize();
		ServerNet.registerPayloads();
		ServerNet.registerHandlers();
		ServerLifecycleEvents.SERVER_STARTED.register(server -> ImageStore.rescan());
		LOGGER.info("Custom Images loaded. Put PNG/JPG files into {}", ImageStore.directory());
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
