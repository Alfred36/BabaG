package dev.customimages.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.customimages.CustomImagesMod;

/** Client -> server: send me a thumbnail of this image (looked up by name, never by path). */
public record PreviewRequest(String name) implements CustomPacketPayload {
	public static final Type<PreviewRequest> TYPE = new Type<>(CustomImagesMod.id("preview_request"));
	public static final StreamCodec<FriendlyByteBuf, PreviewRequest> CODEC = StreamCodec.ofMember(PreviewRequest::write, PreviewRequest::read);

	public void write(FriendlyByteBuf buf) {
		buf.writeUtf(name, 128);
	}

	public static PreviewRequest read(FriendlyByteBuf buf) {
		return new PreviewRequest(buf.readUtf(128));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
