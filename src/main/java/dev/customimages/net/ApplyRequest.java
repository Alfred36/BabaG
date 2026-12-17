package dev.customimages.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.customimages.CustomImagesMod;

/**
 * Client -> server: assign an image to the Custom Map / Custom Painting the player is holding.
 * Everything in here is validated again on the server.
 *
 * @param mode 0 = map, 1 = item frame picture (also a map), 2 = painting
 */
public record ApplyRequest(String name, int mode, int w, int h, int fit, int focus, boolean offHand) implements CustomPacketPayload {
	public static final int MODE_MAP = 0;
	public static final int MODE_FRAME = 1;
	public static final int MODE_PAINTING = 2;

	public static final Type<ApplyRequest> TYPE = new Type<>(CustomImagesMod.id("apply_request"));
	public static final StreamCodec<FriendlyByteBuf, ApplyRequest> CODEC = StreamCodec.ofMember(ApplyRequest::write, ApplyRequest::read);

	public void write(FriendlyByteBuf buf) {
		buf.writeUtf(name, 128);
		buf.writeVarInt(mode);
		buf.writeVarInt(w);
		buf.writeVarInt(h);
		buf.writeVarInt(fit);
		buf.writeVarInt(focus);
		buf.writeBoolean(offHand);
	}

	public static ApplyRequest read(FriendlyByteBuf buf) {
		return new ApplyRequest(buf.readUtf(128), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
				buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
