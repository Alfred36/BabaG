package dev.customimages.client;

import net.minecraft.client.Minecraft;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import dev.customimages.CustomImagesMod;
import dev.customimages.net.ListResponse;
import dev.customimages.net.PreviewResponse;

public class CustomImagesClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		CustomImagesMod.guiOpener = (hand, painting) ->
				Minecraft.getInstance().gui.setScreen(new ImportScreen(hand, painting));

		ClientPlayNetworking.registerGlobalReceiver(ListResponse.TYPE, (payload, context) -> {
			if (context.client().gui.screen() instanceof ImportScreen screen) {
				screen.onList(payload);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(PreviewResponse.TYPE, (payload, context) -> {
			if (context.client().gui.screen() instanceof ImportScreen screen) {
				screen.onPreview(payload);
			}
		});
	}
}
