package dev.customimages;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Item data of an assigned Custom Painting: which server image, how many map tiles it spans
 * and how it is cropped. The actual pixels are only turned into maps when the painting is placed.
 *
 * @param fit   0 = crop to fill, 1 = fit inside (letterbox)
 * @param focus 0 = start, 1 = centre, 2 = end of the cropped axis
 */
public record ImageRef(String name, int w, int h, int fit, int focus) {
	public static final int MAX_TILES = 4;

	public static final Codec<ImageRef> CODEC = RecordCodecBuilder.create(builder -> builder.group(
			Codec.STRING.fieldOf("name").forGetter(ImageRef::name),
			Codec.intRange(1, MAX_TILES).fieldOf("w").forGetter(ImageRef::w),
			Codec.intRange(1, MAX_TILES).fieldOf("h").forGetter(ImageRef::h),
			Codec.intRange(0, 1).optionalFieldOf("fit", 0).forGetter(ImageRef::fit),
			Codec.intRange(0, 2).optionalFieldOf("focus", 1).forGetter(ImageRef::focus)
	).apply(builder, ImageRef::new));

	public static final StreamCodec<FriendlyByteBuf, ImageRef> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, ImageRef::name,
			ByteBufCodecs.VAR_INT, ImageRef::w,
			ByteBufCodecs.VAR_INT, ImageRef::h,
			ByteBufCodecs.VAR_INT, ImageRef::fit,
			ByteBufCodecs.VAR_INT, ImageRef::focus,
			ImageRef::new
	);
}
