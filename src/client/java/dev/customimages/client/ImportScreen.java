package dev.customimages.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import dev.customimages.image.ImageInfo;
import dev.customimages.net.ApplyRequest;
import dev.customimages.net.ListRequest;
import dev.customimages.net.ListResponse;
import dev.customimages.net.PreviewRequest;
import dev.customimages.net.PreviewResponse;

/**
 * Import screen: pick an image from the server's image folder, see a preview with the crop
 * rectangle, choose map / item frame picture / painting size, then confirm.
 */
public class ImportScreen extends Screen {
	private static final int[][] SIZES = { { 1, 1 }, { 2, 1 }, { 1, 2 }, { 2, 2 }, { 3, 2 }, { 2, 3 }, { 3, 3 }, { 4, 2 }, { 4, 3 }, { 4, 4 } };
	private static final int PAGE_SIZE = 7;
	private static final int PREVIEW_W = 150;
	private static final int PREVIEW_H = 96;

	private static final int WHITE = 0xFFFFFFFF;
	private static final int GREY = 0xFFAAAAAA;
	private static final int RED = 0xFFFF5555;
	private static final int YELLOW = 0xFFFFFF55;

	private record PreviewData(String name, int w, int h, int[] argb) {
	}

	private final InteractionHand hand;
	private final boolean painting;

	private List<ImageInfo> images = List.of();
	private int invalid;
	private boolean listLoaded;
	private boolean noServer;
	private boolean requested;

	private int page;
	private String selectedName;
	private int mode = ApplyRequest.MODE_MAP;
	private int sizeIndex;
	private int fit;
	private int focus = 1;

	private PreviewData preview;
	private String previewError = "";
	private int retryTicks;

	private int left;
	private int top;

	public ImportScreen(InteractionHand hand, boolean painting) {
		super(Minecraft.getInstance(), Minecraft.getInstance().font, Component.translatable("customimages.gui.title"));
		this.hand = hand;
		this.painting = painting;
	}

	// ------------------------------------------------------------------ network callbacks

	public void onList(ListResponse response) {
		this.images = response.images();
		this.invalid = response.invalid();
		this.listLoaded = true;
		if (selectedName != null && indexOf(selectedName) < 0) {
			selectedName = null;
			preview = null;
		}
		int pages = Math.max(1, (images.size() + PAGE_SIZE - 1) / PAGE_SIZE);
		page = Math.min(page, pages - 1);
		rebuildWidgets();
	}

	public void onPreview(PreviewResponse response) {
		if (selectedName == null || !selectedName.equals(response.name())) {
			return;
		}
		if (PreviewResponse.BUSY.equals(response.error())) {
			retryTicks = 8;
			return;
		}
		if (!response.error().isEmpty()) {
			previewError = response.error();
			preview = null;
			return;
		}
		previewError = "";
		int count = response.w() * response.h();
		int[] argb = new int[count];
		byte[] rgb = response.rgb();
		for (int i = 0; i < count; i++) {
			argb[i] = 0xFF000000
					| ((rgb[i * 3] & 0xFF) << 16)
					| ((rgb[i * 3 + 1] & 0xFF) << 8)
					| (rgb[i * 3 + 2] & 0xFF);
		}
		preview = new PreviewData(response.name(), response.w(), response.h(), argb);
	}

	// ------------------------------------------------------------------ setup

	@Override
	protected void init() {
		try {
			noServer = !ClientPlayNetworking.canSend(ListRequest.TYPE);
		} catch (RuntimeException e) {
			noServer = true;
		}
		if (!requested && !noServer) {
			requested = true;
			ClientPlayNetworking.send(new ListRequest(false));
		}

		left = this.width / 2 - 155;
		top = Math.max(8, (this.height - 225) / 2);

		// image list
		int start = page * PAGE_SIZE;
		for (int i = 0; i < PAGE_SIZE; i++) {
			int index = start + i;
			if (index >= images.size()) {
				break;
			}
			ImageInfo info = images.get(index);
			Button button = Button.builder(Component.literal(truncate(info.name(), 138)), b -> select(info.name()))
					.bounds(left, top + 16 + i * 20, 150, 18).build();
			button.active = !info.name().equals(selectedName);
			this.addRenderableWidget(button);
		}

		// navigation + reload
		Button prev = Button.builder(Component.literal("<"), b -> changePage(-1)).bounds(left, top + 160, 30, 18).build();
		prev.active = page > 0;
		this.addRenderableWidget(prev);
		Button next = Button.builder(Component.literal(">"), b -> changePage(1)).bounds(left + 34, top + 160, 30, 18).build();
		next.active = (page + 1) * PAGE_SIZE < images.size();
		this.addRenderableWidget(next);
		Button reload = Button.builder(Component.translatable("customimages.gui.reload"), b -> {
			if (!noServer) {
				ClientPlayNetworking.send(new ListRequest(true));
			}
		}).bounds(left + 68, top + 160, 82, 18).build();
		reload.active = !noServer;
		this.addRenderableWidget(reload);

		int rx = left + 160;

		// mode (map / frame) or painting size
		Component modeLabel;
		if (painting) {
			int[] size = SIZES[sizeIndex];
			modeLabel = Component.translatable("customimages.gui.size", size[0], size[1]);
		} else {
			modeLabel = Component.translatable(mode == ApplyRequest.MODE_MAP
					? "customimages.gui.mode.map" : "customimages.gui.mode.frame");
		}
		this.addRenderableWidget(Button.builder(modeLabel, b -> {
			if (painting) {
				sizeIndex = (sizeIndex + 1) % SIZES.length;
			} else {
				mode = mode == ApplyRequest.MODE_MAP ? ApplyRequest.MODE_FRAME : ApplyRequest.MODE_MAP;
			}
			rebuildWidgets();
		}).bounds(rx, top + 130, 150, 18).build());

		// crop options
		this.addRenderableWidget(Button.builder(
				Component.translatable(fit == 0 ? "customimages.gui.fit.cover" : "customimages.gui.fit.contain"), b -> {
					fit = 1 - fit;
					rebuildWidgets();
				}).bounds(rx, top + 152, 73, 18).build());
		Button focusButton = Button.builder(
				Component.translatable("customimages.gui.focus", Component.translatable("customimages.gui.focus." + focus)), b -> {
					focus = (focus + 1) % 3;
					rebuildWidgets();
				}).bounds(rx + 77, top + 152, 73, 18).build();
		focusButton.active = fit == 0;
		this.addRenderableWidget(focusButton);

		// confirm / cancel
		Button apply = Button.builder(Component.translatable("customimages.gui.apply"), b -> apply())
				.bounds(rx, top + 178, 73, 20).build();
		apply.active = selectedName != null && !noServer;
		this.addRenderableWidget(apply);
		this.addRenderableWidget(Button.builder(Component.translatable("customimages.gui.cancel"), b -> this.onClose())
				.bounds(rx + 77, top + 178, 73, 20).build());
	}

	private void changePage(int delta) {
		page = Math.max(0, page + delta);
		rebuildWidgets();
	}

	private void select(String name) {
		selectedName = name;
		preview = null;
		previewError = "";
		retryTicks = 0;
		ClientPlayNetworking.send(new PreviewRequest(name));
		rebuildWidgets();
	}

	private void apply() {
		if (selectedName == null) {
			return;
		}
		int sendMode = painting ? ApplyRequest.MODE_PAINTING : mode;
		int w = painting ? SIZES[sizeIndex][0] : 1;
		int h = painting ? SIZES[sizeIndex][1] : 1;
		ClientPlayNetworking.send(new ApplyRequest(selectedName, sendMode, w, h, fit, focus, hand == InteractionHand.OFF_HAND));
		this.onClose();
	}

	@Override
	public void tick() {
		super.tick();
		if (retryTicks > 0 && --retryTicks == 0 && selectedName != null) {
			ClientPlayNetworking.send(new PreviewRequest(selectedName));
		}
	}

	// ------------------------------------------------------------------ helpers

	private int indexOf(String name) {
		for (int i = 0; i < images.size(); i++) {
			if (images.get(i).name().equals(name)) {
				return i;
			}
		}
		return -1;
	}

	private String truncate(String text, int maxWidth) {
		if (this.font.width(text) <= maxWidth) {
			return text;
		}
		String ellipsis = "...";
		int end = text.length();
		while (end > 1 && this.font.width(text.substring(0, end) + ellipsis) > maxWidth) {
			end--;
		}
		return text.substring(0, end) + ellipsis;
	}

	private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
		g.text(this.font, s, x, y, color, true);
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);

		text(g, Component.translatable("customimages.gui.title").getString(), left, top, WHITE);

		int px = left + 160;
		int py = top + 16;
		g.fill(px - 1, py - 1, px + PREVIEW_W + 1, py + PREVIEW_H + 1, 0xFF000000);
		g.fill(px, py, px + PREVIEW_W, py + PREVIEW_H, 0xFF2B2B2B);

		ImageInfo info = selectedName == null ? null : images.get(Math.max(0, indexOf(selectedName)));
		if (preview != null && info != null) {
			drawPreview(g, px, py, info);
		} else if (noServer) {
			text(g, Component.translatable("customimages.gui.no_server").getString(), px + 4, py + 4, RED);
		} else if (!previewError.isEmpty()) {
			text(g, truncate(Component.translatable("customimages.msg.load_failed", previewError).getString(), PREVIEW_W - 8), px + 4, py + 4, RED);
		} else if (selectedName != null) {
			text(g, Component.translatable("customimages.gui.loading").getString(), px + 4, py + 4, GREY);
		} else if (listLoaded && images.isEmpty()) {
			text(g, truncate(Component.translatable("customimages.gui.empty").getString(), PREVIEW_W - 8), px + 4, py + 4, GREY);
		} else {
			text(g, Component.translatable("customimages.gui.select").getString(), px + 4, py + 4, GREY);
		}

		if (info != null) {
			text(g, truncate(info.name(), PREVIEW_W), px, py + PREVIEW_H + 4, WHITE);
			text(g, info.width() + " x " + info.height() + " px", px, py + PREVIEW_H + 14, GREY);
		}

		int statusY = top + 204;
		if (invalid > 0) {
			text(g, Component.translatable("customimages.gui.invalid", invalid).getString(), left, statusY, YELLOW);
		}
		if (listLoaded && images.isEmpty() && !noServer) {
			text(g, truncate(Component.translatable("customimages.gui.folder_hint").getString(), 310), left, statusY + 11, GREY);
		}
	}

	private void drawPreview(GuiGraphicsExtractor g, int px, int py, ImageInfo info) {
		PreviewData pv = preview;
		double scale = Math.min((double) (PREVIEW_W - 4) / pv.w(), (double) (PREVIEW_H - 4) / pv.h());
		int dw = Math.max(1, (int) Math.round(pv.w() * scale));
		int dh = Math.max(1, (int) Math.round(pv.h() * scale));
		int ox = px + (PREVIEW_W - dw) / 2;
		int oy = py + (PREVIEW_H - dh) / 2;

		for (int row = 0; row < pv.h(); row++) {
			int y0 = oy + (int) Math.round(row * scale);
			int y1 = oy + (int) Math.round((row + 1) * scale);
			if (y1 <= y0) {
				continue;
			}
			int col = 0;
			while (col < pv.w()) {
				int color = pv.argb()[row * pv.w() + col];
				int end = col + 1;
				while (end < pv.w() && pv.argb()[row * pv.w() + end] == color) {
					end++;
				}
				int x0 = ox + (int) Math.round(col * scale);
				int x1 = ox + (int) Math.round(end * scale);
				if (x1 > x0) {
					g.fill(x0, y0, x1, y1, color);
				}
				col = end;
			}
		}

		if (fit == 0) {
			// Show the part of the image that will end up on the map / painting.
			int tilesW = painting ? SIZES[sizeIndex][0] : 1;
			int tilesH = painting ? SIZES[sizeIndex][1] : 1;
			double targetRatio = (double) tilesW / tilesH;
			double iw = info.width();
			double ih = info.height();
			double cw;
			double ch;
			if (iw / ih > targetRatio) {
				ch = ih;
				cw = ih * targetRatio;
			} else {
				cw = iw;
				ch = iw / targetRatio;
			}
			double cx = (iw - cw) * focus / 2.0;
			double cy = (ih - ch) * focus / 2.0;
			double sx = dw / iw;
			double sy = dh / ih;
			int x0 = ox + (int) Math.round(cx * sx);
			int y0 = oy + (int) Math.round(cy * sy);
			int x1 = ox + (int) Math.round((cx + cw) * sx);
			int y1 = oy + (int) Math.round((cy + ch) * sy);
			g.fill(x0, y0, x1, y0 + 1, YELLOW);
			g.fill(x0, y1 - 1, x1, y1, YELLOW);
			g.fill(x0, y0, x0 + 1, y1, YELLOW);
			g.fill(x1 - 1, y0, x1, y1, YELLOW);
		}
	}
}
