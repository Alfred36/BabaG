package dev.customimages.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import dev.customimages.CustomImagesMod;

/** Empty Custom Map. Right-click opens the import screen where an image is assigned. */
public class CustomMapItem extends Item {
	public CustomMapItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide()) {
			CustomImagesMod.guiOpener.open(hand, false);
		}
		return InteractionResult.SUCCESS;
	}
}
