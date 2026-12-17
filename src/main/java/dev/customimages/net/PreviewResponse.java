package dev.customimages.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.customimages.CustomImagesMod;
import dev.customimages.image.ImageStore;

/** Server -> client: small RGB thumbnail, or an error text if the image could not be loaded. */
public record PreviewResponse(String name, int w, int h, byte[] rgb, String error) implements CustomPacketPayload {
	public static final Type<PreviewResponse> TYPE = new Type<>(CustomImagesMod.id("preview_response"));
	public static final StreamCodec<FriendlyByteBuf, PreviewResponse> CODEC = StreamCodec.ofMember(PreviewResponse::write, PreviewResponse::read);
	/** Error value meaning "asked too fast, try again in a moment". */
	public static final String BUSY = "busy";
	private static final int MAX_RGB = ImageStore.PREVIEW_MAX_SIDE * ImageStore.PREVIEW_MAX_SIDE * 3;

	public void write(FriendlyByteBuf buf) {
		buf.writeUtf(name, 128);
		buf.writeVarInt(w);
		buf.writeVarInt(h);
		buf.writeByteArray(rgb);
		buf.writeUtf(error, 256);
	}

	public static PreviewResponse read(FriendlyByteBuf buf) {
		String name = buf.readUtf(128);
		int w = buf.readVarInt();
		int h = buf.readVarInt();
		byte[] rgb = buf.readByteArray(MAX_RGB);
		String error = buf.readUtf(256);
		if (error.isEmpty() && (w < 1 || h < 1 || w > ImageStore.PREVIEW_MAX_SIDE || h > ImageStore.PREVIEW_MAX_SIDE
				|| rgb.length != w * h * 3)) {
			throw new IllegalArgumentException("Invalid preview data");
		}
		return new PreviewResponse(name, w, h, rgb, error);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
