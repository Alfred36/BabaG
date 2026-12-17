package dev.customimages.net;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.customimages.CustomImagesMod;
import dev.customimages.image.ImageInfo;
import dev.customimages.image.ImageStore;

/** Server -> client: names and sizes of the available images. No pixel data. */
public record ListResponse(List<ImageInfo> images, int invalid) implements CustomPacketPayload {
	public static final Type<ListResponse> TYPE = new Type<>(CustomImagesMod.id("list_response"));
	public static final StreamCodec<FriendlyByteBuf, ListResponse> CODEC = StreamCodec.ofMember(ListResponse::write, ListResponse::read);

	public void write(FriendlyByteBuf buf) {
		buf.writeVarInt(images.size());
		for (ImageInfo info : images) {
			buf.writeUtf(info.name(), 128);
			buf.writeVarInt(info.width());
			buf.writeVarInt(info.height());
		}
		buf.writeVarInt(invalid);
	}

	public static ListResponse read(FriendlyByteBuf buf) {
		int n = buf.readVarInt();
		if (n < 0 || n > ImageStore.MAX_LISTED) {
			throw new IllegalArgumentException("Too many images: " + n);
		}
		List<ImageInfo> list = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			list.add(new ImageInfo(buf.readUtf(128), buf.readVarInt(), buf.readVarInt()));
		}
		return new ListResponse(list, buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
