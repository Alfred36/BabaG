package dev.customimages.image;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Server-side image index. Only files directly inside {@code config/customimages/} with a
 * validated name, a PNG/JPEG extension and sane size limits are ever exposed. Clients can only
 * refer to images by the names in this index, never by path.
 */
public final class ImageStore {
	private static final Logger LOGGER = LoggerFactory.getLogger("customimages");

	public static final long MAX_FILE_BYTES = 8L * 1024 * 1024;
	public static final int MAX_DIMENSION = 4096;
	public static final long MAX_PIXELS = 12_000_000L;
	public static final int MAX_LISTED = 512;
	public static final int PREVIEW_MAX_SIDE = 80;
	private static final long PIXEL_CACHE_LIMIT = 4_000_000L;

	private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N} _().\\-]{1,80}");

	/** Single background thread for decoding / scaling so the server tick is never blocked. */
	public static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "customimages-worker");
		t.setDaemon(true);
		return t;
	});

	public record Pixels(int w, int h, int[] argb) {
	}

	public record Preview(int w, int h, byte[] rgb) {
	}

	private record Entry(Path path, long size, long mtime, int w, int h) {
	}

	private static volatile Map<String, Entry> index = Map.of();
	private static volatile int invalid;
	private static volatile boolean scanned;

	private static final Map<String, Pixels> PIXEL_CACHE = new LinkedHashMap<>(4, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Pixels> eldest) {
			return size() > 2;
		}
	};
	private static final Map<String, Preview> PREVIEW_CACHE = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Preview> eldest) {
			return size() > 32;
		}
	};

	static {
		ImageIO.setUseCache(false);
	}

	private ImageStore() {
	}

	public static Path directory() {
		return FabricLoader.getInstance().getConfigDir().resolve("customimages");
	}

	/** Re-reads the image folder. Cheap: only image headers are inspected. */
	public static synchronized int rescan() {
		Path dir = directory().toAbsolutePath().normalize();
		try {
			Files.createDirectories(dir);
		} catch (IOException e) {
			LOGGER.warn("Could not create {}: {}", dir, e.toString());
		}

		Map<String, Entry> found = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		int bad = 0;
		try (Stream<Path> stream = Files.list(dir)) {
			Iterator<Path> it = stream.iterator();
			while (it.hasNext()) {
				Path p = it.next();
				Path fileName = p.getFileName();
				if (fileName == null) {
					continue;
				}
				String name = fileName.toString();
				String lower = name.toLowerCase(Locale.ROOT);
				if (!(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg"))) {
					continue;
				}
				try {
					Path norm = p.toAbsolutePath().normalize();
					if (!norm.startsWith(dir) || !NAME.matcher(name).matches()
							|| Files.isSymbolicLink(p) || !Files.isRegularFile(p)) {
						bad++;
						continue;
					}
					long size = Files.size(p);
					if (size <= 0 || size > MAX_FILE_BYTES) {
						bad++;
						continue;
					}
					int[] dim = readSize(p);
					if (dim == null || dim[0] < 1 || dim[1] < 1
							|| dim[0] > MAX_DIMENSION || dim[1] > MAX_DIMENSION
							|| (long) dim[0] * dim[1] > MAX_PIXELS) {
						bad++;
						continue;
					}
					found.put(name, new Entry(p, size, Files.getLastModifiedTime(p).toMillis(), dim[0], dim[1]));
				} catch (IOException | RuntimeException e) {
					bad++;
				}
			}
		} catch (IOException e) {
			LOGGER.warn("Could not list {}: {}", dir, e.toString());
		}

		index = found;
		invalid = bad;
		scanned = true;
		synchronized (PIXEL_CACHE) {
			PIXEL_CACHE.clear();
		}
		synchronized (PREVIEW_CACHE) {
			PREVIEW_CACHE.clear();
		}
		LOGGER.info("Custom Images: {} image(s) found, {} invalid file(s) skipped.", found.size(), bad);
		return found.size();
	}

	private static void ensureScanned() {
		if (!scanned) {
			rescan();
		}
	}

	public static List<ImageInfo> list() {
		ensureScanned();
		List<ImageInfo> out = new ArrayList<>();
		for (Map.Entry<String, Entry> e : index.entrySet()) {
			if (out.size() >= MAX_LISTED) {
				break;
			}
			out.add(new ImageInfo(e.getKey(), e.getValue().w(), e.getValue().h()));
		}
		return out;
	}

	public static int invalidCount() {
		ensureScanned();
		return invalid;
	}

	public static boolean has(String name) {
		ensureScanned();
		return name != null && index.containsKey(name);
	}

	private static int[] readSize(Path p) throws IOException {
		try (ImageInputStream in = ImageIO.createImageInputStream(p.toFile())) {
			if (in == null) {
				return null;
			}
			Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
			if (!readers.hasNext()) {
				return null;
			}
			ImageReader reader = readers.next();
			try {
				String format = reader.getFormatName().toLowerCase(Locale.ROOT);
				if (!(format.equals("png") || format.equals("jpeg") || format.equals("jpg"))) {
					return null;
				}
				reader.setInput(in, true, true);
				return new int[] { reader.getWidth(0), reader.getHeight(0) };
			} finally {
				reader.dispose();
			}
		}
	}

	private static Entry entry(String name) throws IOException {
		ensureScanned();
		Entry e = name == null ? null : index.get(name);
		if (e == null) {
			throw new IOException("Image not found: " + name);
		}
		if (Files.size(e.path()) != e.size() || Files.getLastModifiedTime(e.path()).toMillis() != e.mtime()) {
			throw new IOException("File changed on disk, please reload the list: " + name);
		}
		return e;
	}

	/** Decodes the full image. Run off the server thread when possible. */
	public static Pixels loadPixels(String name) throws IOException {
		Entry e = entry(name);
		String key = name + '|' + e.mtime() + '|' + e.size();
		synchronized (PIXEL_CACHE) {
			Pixels cached = PIXEL_CACHE.get(key);
			if (cached != null) {
				return cached;
			}
		}
		BufferedImage img;
		try {
			img = ImageIO.read(e.path().toFile());
		} catch (OutOfMemoryError oom) {
			throw new IOException("Image too large for the available memory", oom);
		} catch (RuntimeException ex) {
			throw new IOException("Image could not be decoded: " + ex.getMessage(), ex);
		}
		if (img == null) {
			throw new IOException("Unsupported or corrupt image: " + name);
		}
		int w = img.getWidth();
		int h = img.getHeight();
		if (w < 1 || h < 1 || w > MAX_DIMENSION || h > MAX_DIMENSION || (long) w * h > MAX_PIXELS) {
			throw new IOException("Image dimensions out of range: " + name);
		}
		int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
		img.flush();
		Pixels pixels = new Pixels(w, h, argb);
		if ((long) w * h <= PIXEL_CACHE_LIMIT) {
			synchronized (PIXEL_CACHE) {
				PIXEL_CACHE.put(key, pixels);
			}
		}
		return pixels;
	}

	/** Small RGB thumbnail (alpha composited on grey) for the import GUI. */
	public static Preview preview(String name) throws IOException {
		Entry e = entry(name);
		String key = name + '|' + e.mtime() + '|' + e.size();
		synchronized (PREVIEW_CACHE) {
			Preview cached = PREVIEW_CACHE.get(key);
			if (cached != null) {
				return cached;
			}
		}
		Pixels p = loadPixels(name);
		double s = Math.min(1.0, (double) PREVIEW_MAX_SIDE / Math.max(p.w(), p.h()));
		int tw = Math.max(1, (int) Math.round(p.w() * s));
		int th = Math.max(1, (int) Math.round(p.h() * s));
		int[] scaled = new int[tw * th];
		Resampler.resample(p.argb(), p.w(), p.h(), 0, 0, p.w(), p.h(), scaled, tw, 0, 0, tw, th);
		byte[] rgb = new byte[tw * th * 3];
		for (int i = 0; i < scaled.length; i++) {
			int c = scaled[i];
			int a = c >>> 24;
			int r = (((c >> 16) & 0xFF) * a + 0x55 * (255 - a)) / 255;
			int g = (((c >> 8) & 0xFF) * a + 0x55 * (255 - a)) / 255;
			int b = ((c & 0xFF) * a + 0x55 * (255 - a)) / 255;
			rgb[i * 3] = (byte) r;
			rgb[i * 3 + 1] = (byte) g;
			rgb[i * 3 + 2] = (byte) b;
		}
		Preview pv = new Preview(tw, th, rgb);
		synchronized (PREVIEW_CACHE) {
			PREVIEW_CACHE.put(key, pv);
		}
		return pv;
	}
}
