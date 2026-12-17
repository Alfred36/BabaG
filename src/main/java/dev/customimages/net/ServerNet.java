package dev.customimages.net;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import dev.customimages.ImageRef;
import dev.customimages.ModComponents;
import dev.customimages.ModItems;
import dev.customimages.image.ImageStore;
import dev.customimages.image.MapConverter;
import dev.customimages.image.MapFactory;

/** Registers all payloads and the server-side logic. Every incoming value is validated here. */
public final class ServerNet {
	private static final Map<UUID, Long> LIST_COOLDOWN = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> PREVIEW_COOLDOWN = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> APPLY_COOLDOWN = new ConcurrentHashMap<>();

	private ServerNet() {
	}

	public static void registerPayloads() {
		PayloadTypeRegistry.serverboundPlay().register(ListRequest.TYPE, ListRequest.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PreviewRequest.TYPE, PreviewRequest.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ApplyRequest.TYPE, ApplyRequest.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ListResponse.TYPE, ListResponse.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PreviewResponse.TYPE, PreviewResponse.CODEC);
	}

	public static void registerHandlers() {
		ServerPlayNetworking.registerGlobalReceiver(ListRequest.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (payload.rescan() && cooldownOk(LIST_COOLDOWN, player, 1500)) {
				ImageStore.rescan();
			}
			ServerPlayNetworking.send(player, new ListResponse(ImageStore.list(), ImageStore.invalidCount()));
		});

		ServerPlayNetworking.registerGlobalReceiver(PreviewRequest.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = context.server();
			String name = payload.name();
			if (!cooldownOk(PREVIEW_COOLDOWN, player, 150)) {
				// Too many requests: tell the client to retry shortly.
				ServerPlayNetworking.send(player, new PreviewResponse(name, 0, 0, new byte[0], PreviewResponse.BUSY));
				return;
			}
			if (!ImageStore.has(name)) {
				ServerPlayNetworking.send(player, new PreviewResponse(name, 0, 0, new byte[0], "not found"));
				return;
			}
			ImageStore.WORKER.execute(() -> {
				PreviewResponse response;
				try {
					ImageStore.Preview preview = ImageStore.preview(name);
					response = new PreviewResponse(name, preview.w(), preview.h(), preview.rgb(), "");
				} catch (IOException | RuntimeException | OutOfMemoryError e) {
					response = new PreviewResponse(name, 0, 0, new byte[0], shorten(e.getMessage()));
				}
				PreviewResponse finalResponse = response;
				server.execute(() -> {
					try {
						ServerPlayNetworking.send(player, finalResponse);
					} catch (RuntimeException ignored) {
						// player left in the meantime
					}
				});
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(ApplyRequest.TYPE, (payload, context) ->
				handleApply(context.player(), context.server(), payload));
	}

	private static void handleApply(ServerPlayer player, MinecraftServer server, ApplyRequest req) {
		if (!cooldownOk(APPLY_COOLDOWN, player, 400)) {
			return;
		}
		int mode = req.mode();
		if (mode < ApplyRequest.MODE_MAP || mode > ApplyRequest.MODE_PAINTING
				|| req.w() < 1 || req.w() > ImageRef.MAX_TILES || req.h() < 1 || req.h() > ImageRef.MAX_TILES
				|| req.fit() < 0 || req.fit() > 1 || req.focus() < 0 || req.focus() > 2) {
			return;
		}
		InteractionHand hand = req.offHand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		ItemStack held = player.getItemInHand(hand);
		boolean painting = mode == ApplyRequest.MODE_PAINTING;
		boolean validItem = painting
				? held.is(ModItems.CUSTOM_PAINTING) && !held.has(ModComponents.IMAGE_REF)
				: held.is(ModItems.CUSTOM_MAP);
		if (!validItem) {
			player.sendSystemMessage(Component.translatable("customimages.msg.wrong_item"));
			return;
		}
		String name = req.name();
		if (!ImageStore.has(name)) {
			player.sendSystemMessage(Component.translatable("customimages.msg.not_found", name));
			return;
		}

		if (painting) {
			ItemStack one = held.split(1);
			one.set(ModComponents.IMAGE_REF, new ImageRef(name, req.w(), req.h(), req.fit(), req.focus()));
			one.set(DataComponents.ITEM_NAME, Component.literal(name + " (" + req.w() + "x" + req.h() + ")"));
			one.set(DataComponents.MAX_STACK_SIZE, 1);
			give(player, one);
			player.sendSystemMessage(Component.translatable("customimages.msg.painting_ready", name));
			return;
		}

		int fit = req.fit();
		int focus = req.focus();
		boolean frameMode = mode == ApplyRequest.MODE_FRAME;
		CompletableFuture.supplyAsync(() -> {
			try {
				ImageStore.Pixels pixels = ImageStore.loadPixels(name);
				return MapConverter.quantize(MapConverter.compose(pixels, 1, 1, fit, focus),
						MapConverter.TILE, MapConverter.TILE);
			} catch (IOException e) {
				throw new IllegalStateException(e.getMessage(), e);
			}
		}, ImageStore.WORKER).whenComplete((colors, error) -> server.execute(() -> {
			if (error != null) {
				Throwable cause = error.getCause() != null ? error.getCause() : error;
				player.sendSystemMessage(Component.translatable("customimages.msg.load_failed", shorten(cause.getMessage())));
				return;
			}
			ItemStack current = player.getItemInHand(hand);
			if (!current.is(ModItems.CUSTOM_MAP) || !(player.level() instanceof ServerLevel level)) {
				return;
			}
			Component title = frameMode
					? Component.translatable("customimages.item.frame_picture", name)
					: Component.literal(name);
			ItemStack map = MapFactory.create(level, colors, title);
			if (map == null) {
				player.sendSystemMessage(Component.translatable("customimages.msg.load_failed", "map data"));
				return;
			}
			current.shrink(1);
			give(player, map);
			player.sendSystemMessage(Component.translatable("customimages.msg.map_ready", name));
		}));
	}

	private static void give(ServerPlayer player, ItemStack stack) {
		if (!player.addItem(stack) && player.level() instanceof ServerLevel level) {
			ItemEntity drop = new ItemEntity(level, player.getX(), player.getY() + 0.5, player.getZ(), stack);
			level.addFreshEntity(drop);
		}
	}

	private static boolean cooldownOk(Map<UUID, Long> map, ServerPlayer player, long millis) {
		long now = System.nanoTime() / 1_000_000L;
		Long last = map.put(player.getUUID(), now);
		return last == null || now - last >= millis;
	}

	private static String shorten(String message) {
		if (message == null) {
			return "error";
		}
		return message.length() > 200 ? message.substring(0, 200) : message;
	}
}
