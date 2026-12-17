package dev.customimages.image;

/**
 * Pure-Java image resampling (box filter when shrinking, bilinear when enlarging).
 * Deliberately avoids java.awt.Graphics2D so that no AWT toolkit is ever initialised
 * inside the Minecraft process (important on macOS).
 * All pixels are ARGB ints, colour channels are weighted by alpha while averaging.
 */
public final class Resampler {
	private Resampler() {
	}

	/**
	 * Samples the source rectangle (sx, sy, sWidth, sHeight) of {@code src} into the
	 * destination rectangle (dx, dy, dw, dh) of {@code dst}.
	 */
	public static void resample(int[] src, int sw, int sh,
			double sx, double sy, double sWidth, double sHeight,
			int[] dst, int dstStride, int dx, int dy, int dw, int dh) {
		for (int y = 0; y < dh; y++) {
			double y0 = sy + y * sHeight / dh;
			double y1 = sy + (y + 1) * sHeight / dh;
			for (int x = 0; x < dw; x++) {
				double x0 = sx + x * sWidth / dw;
				double x1 = sx + (x + 1) * sWidth / dw;
				int px;
				if (x1 - x0 >= 1.0 && y1 - y0 >= 1.0) {
					px = box(src, sw, sh, x0, y0, x1, y1);
				} else {
					px = bilinear(src, sw, sh, (x0 + x1) / 2.0 - 0.5, (y0 + y1) / 2.0 - 0.5);
				}
				dst[(dy + y) * dstStride + dx + x] = px;
			}
		}
	}

	private static int box(int[] src, int sw, int sh, double x0, double y0, double x1, double y1) {
		int ix0 = Math.max(0, (int) Math.floor(x0));
		int iy0 = Math.max(0, (int) Math.floor(y0));
		int ix1 = Math.min(sw, (int) Math.ceil(x1));
		int iy1 = Math.min(sh, (int) Math.ceil(y1));
		long sa = 0, sr = 0, sg = 0, sb = 0;
		int n = 0;
		for (int yy = iy0; yy < iy1; yy++) {
			int row = yy * sw;
			for (int xx = ix0; xx < ix1; xx++) {
				int c = src[row + xx];
				int a = c >>> 24;
				sa += a;
				sr += (long) ((c >> 16) & 0xFF) * a;
				sg += (long) ((c >> 8) & 0xFF) * a;
				sb += (long) (c & 0xFF) * a;
				n++;
			}
		}
		if (n == 0 || sa == 0) {
			return 0;
		}
		int a = (int) (sa / n);
		return (a << 24) | ((int) (sr / sa) << 16) | ((int) (sg / sa) << 8) | (int) (sb / sa);
	}

	private static int bilinear(int[] src, int sw, int sh, double fx, double fy) {
		int x0 = (int) Math.floor(fx);
		int y0 = (int) Math.floor(fy);
		double tx = fx - x0;
		double ty = fy - y0;
		double sa = 0, sr = 0, sg = 0, sb = 0;
		for (int j = 0; j < 2; j++) {
			for (int i = 0; i < 2; i++) {
				int xx = Math.min(sw - 1, Math.max(0, x0 + i));
				int yy = Math.min(sh - 1, Math.max(0, y0 + j));
				double w = (i == 0 ? 1 - tx : tx) * (j == 0 ? 1 - ty : ty);
				int c = src[yy * sw + xx];
				int a = c >>> 24;
				double wa = w * a;
				sa += wa;
				sr += wa * ((c >> 16) & 0xFF);
				sg += wa * ((c >> 8) & 0xFF);
				sb += wa * (c & 0xFF);
			}
		}
		if (sa <= 0.0) {
			return 0;
		}
		int a = (int) Math.round(sa);
		int r = (int) Math.round(sr / sa);
		int g = (int) Math.round(sg / sa);
		int b = (int) Math.round(sb / sa);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}
}
