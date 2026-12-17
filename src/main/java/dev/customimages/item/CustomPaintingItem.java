package dev.customimages.item;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import dev.customimages.CustomImagesMod;
import dev.customimages.ImageRef;
import dev.customimages.ModComponents;
import dev.customimages.image.ImageStore;
import dev.customimages.image.MapConverter;
import dev.customimages.image.MapFactory;

/**
 * Custom Painting.
 * <ul>
 * <li>Empty: right-click in the air opens the import screen.</li>
 * <li>Assigned: right-click on a wall hangs the picture as a grid of invisible item frames, each
 * holding one locked vanilla map tile. The clicked spot becomes the bottom-left tile.</li>
 * </ul>
 */
public class CustomPaintingItem extends Item {
	public CustomPaintingItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (stack.has(ModComponents.IMAGE_REF)) {
			return InteractionResult.PASS;
		}
		if (level.isClientSide()) {
			CustomImagesMod.guiOpener.open(hand, true);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		ItemStack stack = context.getItemInHand();
		ImageRef ref = stack.get(ModComponents.IMAGE_REF);
		if (ref == null) {
			return InteractionResult.PASS;
		}
		Direction face = context.getClickedFace();
		if (face.getAxis().isVertical()) {
			return InteractionResult.FAIL;
		}
		if (!(context.getLevel() instanceof ServerLevel level)) {
			return InteractionResult.SUCCESS;
		}
		Player player = context.getPlayer();

		if (!ImageStore.has(ref.name())) {
			tell(player, Component.translatable("customimages.msg.not_found", ref.name()));
			return InteractionResult.FAIL;
		}

		// 1) Check that every tile has room and a supporting wall.
		BlockPos origin = context.getClickedPos().relative(face);
		Direction right = face.getCounterClockWise();
		List<ItemFrame> frames = new ArrayList<>();
		for (int row = 0; row < ref.h(); row++) {
			for (int col = 0; col < ref.w(); col++) {
				BlockPos pos = origin.relative(right, col).above(ref.h() - 1 - row);
				ItemFrame frame = new ItemFrame(level, pos, face);
				if (!frame.survives()) {
					tell(player, Component.translatable("customimages.msg.no_space", ref.w(), ref.h()));
					return InteractionResult.FAIL;
				}
				frames.add(frame);
			}
		}

		// 2) Convert the image into one map per tile.
		List<ItemStack> maps = new ArrayList<>();
		try {
			int width = ref.w() * MapConverter.TILE;
			int height = ref.h() * MapConverter.TILE;
			ImageStore.Pixels pixels = ImageStore.loadPixels(ref.name());
			byte[] canvas = MapConverter.quantize(
					MapConverter.compose(pixels, ref.w(), ref.h(), ref.fit(), ref.focus()), width, height);
			for (int row = 0; row < ref.h(); row++) {
				for (int col = 0; col < ref.w(); col++) {
					ItemStack map = MapFactory.create(level, MapConverter.tile(canvas, width, col, row),
							Component.literal(ref.name() + " [" + (col + 1) + "," + (row + 1) + "]"));
					if (map == null) {
						throw new IOException("map data could not be created");
					}
					maps.add(map);
				}
			}
		} catch (IOException | RuntimeException e) {
			CustomImagesMod.LOGGER.warn("Could not place painting {}: {}", ref.name(), e.toString());
			tell(player, Component.translatable("customimages.msg.load_failed", String.valueOf(e.getMessage())));
			return InteractionResult.FAIL;
		}

		// 3) Hang the frames.
		for (int i = 0; i < frames.size(); i++) {
			ItemFrame frame = frames.get(i);
			frame.setInvisible(true);
			frame.setItem(maps.get(i));
			level.addFreshEntity(frame);
		}
		if (player == null || !player.hasInfiniteMaterials()) {
			stack.shrink(1);
		}
		return InteractionResult.SUCCESS;
	}

	private static void tell(Player player, Component message) {
		if (player != null) {
			player.sendSystemMessage(message);
		}
	}
}
