package dev.customimages.image;

import net.minecraft.world.level.material.MapColor;

/**
 * Converts ARGB pixel data into Minecraft map colour bytes (the vanilla 248 colour palette)
 * with Floyd-Steinberg dithering.
 */
public final class MapConverter {
	public static final int TILE = 128;
	public static final int FIT_COVER = 0;
	public static final int FIT_CONTAIN = 1;

	private MapConverter() {
	}

	/** Lazily built palette so that a problem with the palette never breaks mod loading. */
	private static final class Palette {
		static final int[] R;
		static final int[] G;
		static final int[] B;
		static final byte[] ID;

		static {
			int[] r = new int[256];
			int[] g = new int[256];
			int[] b = new int[256];
			byte[] ids = new byte[256];
			int count = 0;

			// Base colour GRASS (id 1) has the colour 0x7FB238; packed id 6 is its full-brightness shade.
			// That lets us detect at runtime whether getColorFromPackedId returns ARGB or ABGR.
			boolean abgr = false;
			try {
				abgr = (MapColor.getColorFromPackedId(6) & 0xFFFFFF) == 0x38B27F;
			} catch (RuntimeException ignored) {
				// keep ARGB
			}

			for (int id = 4; id < 256; id++) {
				int c;
				try {
					c = MapColor.getColorFromPackedId(id);
				} catch (RuntimeException e) {
					break;
				}
				if ((c >>> 24) == 0) {
					continue;
				}
				int cr;
				int cg;
				int cb;
				if (abgr) {
					cr = c & 0xFF;
					cg = (c >> 8) & 0xFF;
					cb = (c >> 16) & 0xFF;
				} else {
					cr = (c >> 16) & 0xFF;
					cg = (c >> 8) & 0xFF;
					cb = c & 0xFF;
				}
				r[count] = cr;
				g[count] = cg;
				b[count] = cb;
				ids[count] = (byte) id;
				count++;
			}
			if (count == 0) {
				throw new IllegalStateException("Map colour palette is empty");
			}
			R = java.util.Arrays.copyOf(r, count);
			G = java.util.Arrays.copyOf(g, count);
			B = java.util.Arrays.copyOf(b, count);
			ID = java.util.Arrays.copyOf(ids, count);
		}
	}

	/**
	 * Places the image on a canvas of (tilesW*128) x (tilesH*128) pixels.
	 *
	 * @param fit   FIT_COVER crops to fill, FIT_CONTAIN letterboxes (transparent bars)
	 * @param focus 0 = start (left/top), 1 = centre, 2 = end (right/bottom) for the cropped axis
	 */
	public static int[] compose(ImageStore.Pixels p, int tilesW, int tilesH, int fit, int focus) {
		int w = tilesW * TILE;
		int h = tilesH * TILE;
		int[] out = new int[w * h];
		double iw = p.w();
		double ih = p.h();
		if (fit == FIT_COVER) {
			double tr = (double) w / h;
			double ir = iw / ih;
			double cw;
			double ch;
			if (ir > tr) {
				ch = ih;
				cw = ih * tr;
			} else {
				cw = iw;
				ch = iw / tr;
			}
			double ox = (iw - cw) * focus / 2.0;
			double oy = (ih - ch) * focus / 2.0;
			Resampler.resample(p.argb(), p.w(), p.h(), ox, oy, cw, ch, out, w, 0, 0, w, h);
		} else {
			double s = Math.min(w / iw, h / ih);
			int dw = Math.max(1, Math.min(w, (int) Math.round(iw * s)));
			int dh = Math.max(1, Math.min(h, (int) Math.round(ih * s)));
			int dx = (w - dw) / 2;
			int dy = (h - dh) / 2;
			Resampler.resample(p.argb(), p.w(), p.h(), 0, 0, iw, ih, out, w, dx, dy, dw, dh);
		}
		return out;
	}

	/** Quantises ARGB pixels to map colour bytes (0 = transparent). */
	public static byte[] quantize(int[] argb, int w, int h) {
		int[] pr = Palette.R;
		int[] pg = Palette.G;
		int[] pb = Palette.B;
		byte[] pid = Palette.ID;
		int pn = pid.length;

		byte[] out = new byte[w * h];
		float[] er = new float[w * h];
		float[] eg = new float[w * h];
		float[] eb = new float[w * h];

		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int i = y * w + x;
				int c = argb[i];
				if ((c >>> 24) < 128) {
					out[i] = 0;
					continue;
				}
				float r = clamp(((c >> 16) & 0xFF) + er[i]);
				float g = clamp(((c >> 8) & 0xFF) + eg[i]);
				float b = clamp((c & 0xFF) + eb[i]);

				int best = 0;
				float bestD = Float.MAX_VALUE;
				for (int k = 0; k < pn; k++) {
					float dr = r - pr[k];
					float dg = g - pg[k];
					float db = b - pb[k];
					float d = dr * dr * 2f + dg * dg * 4f + db * db * 3f;
					if (d < bestD) {
						bestD = d;
						best = k;
					}
				}
				out[i] = pid[best];

				float qr = r - pr[best];
				float qg = g - pg[best];
				float qb = b - pb[best];
				spread(er, eg, eb, w, h, x + 1, y, qr, qg, qb, 7f / 16f);
				spread(er, eg, eb, w, h, x - 1, y + 1, qr, qg, qb, 3f / 16f);
				spread(er, eg, eb, w, h, x, y + 1, qr, qg, qb, 5f / 16f);
				spread(er, eg, eb, w, h, x + 1, y + 1, qr, qg, qb, 1f / 16f);
			}
		}
		return out;
	}

	private static void spread(float[] er, float[] eg, float[] eb, int w, int h, int x, int y,
			float qr, float qg, float qb, float f) {
		if (x < 0 || y < 0 || x >= w || y >= h) {
			return;
		}
		int i = y * w + x;
		er[i] += qr * f;
		eg[i] += qg * f;
		eb[i] += qb * f;
	}

	private static float clamp(float v) {
		return v < 0f ? 0f : Math.min(v, 255f);
	}

	/** Cuts the 128x128 tile (tx, ty) out of a quantised canvas that is {@code canvasWidth} wide. */
	public static byte[] tile(byte[] canvas, int canvasWidth, int tx, int ty) {
		byte[] out = new byte[TILE * TILE];
		for (int y = 0; y < TILE; y++) {
			System.arraycopy(canvas, (ty * TILE + y) * canvasWidth + tx * TILE, out, y * TILE, TILE);
		}
		return out;
	}
}
