package dev.customimages.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.customimages.CustomImagesMod;

/** Client -> server: send me the list of importable images (optionally re-scanning the folder). */
public record ListRequest(boolean rescan) implements CustomPacketPayload {
	public static final Type<ListRequest> TYPE = new Type<>(CustomImagesMod.id("list_request"));
	public static final StreamCodec<FriendlyByteBuf, ListRequest> CODEC = StreamCodec.ofMember(ListRequest::write, ListRequest::read);

	public void write(FriendlyByteBuf buf) {
		buf.writeBoolean(rescan);
	}

	public static ListRequest read(FriendlyByteBuf buf) {
		return new ListRequest(buf.readBoolean());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
