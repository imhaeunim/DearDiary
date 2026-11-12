package com.deardiary.message.image;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.Semaphore;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Validates decoded image dimensions before allocating a raster and strips metadata by re-encoding. */
@Component
public class ImageProcessor {
	public static final int MAX_UPLOAD_BYTES = 5 * 1024 * 1024;
	private static final long MAX_PIXELS = 25_000_000L;
	private static final int MAX_EDGE = 1600;
	private final Semaphore processingSlots = new Semaphore(2);

	public ProcessedImage process(byte[] input) {
		if (input == null || input.length == 0 || input.length > MAX_UPLOAD_BYTES) throw invalid();
		if (!processingSlots.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Image processing is busy");
		try { return processAllowed(input); }
		finally { processingSlots.release(); }
	}

	private ProcessedImage processAllowed(byte[] input) {
		try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(input))) {
			if (stream == null) throw invalid();
			Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
			if (!readers.hasNext()) throw invalid();
			ImageReader reader = readers.next();
			try {
				reader.setInput(stream, true, true);
				String format = reader.getFormatName();
				if (!format.equalsIgnoreCase("jpeg") && !format.equalsIgnoreCase("png")) throw invalid();
				int width = reader.getWidth(0), height = reader.getHeight(0);
				if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) throw invalid();
				BufferedImage source = reader.read(0);
				if (source == null) throw invalid();
				int orientation = format.equalsIgnoreCase("jpeg") ? jpegOrientation(input) : 1;
				boolean swapped = orientation >= 5 && orientation <= 8;
				int orientedWidth = swapped ? height : width, orientedHeight = swapped ? width : height;
				double scale = Math.min(1.0, (double) MAX_EDGE / Math.max(orientedWidth, orientedHeight));
				int targetWidth = Math.max(1, (int) Math.round(orientedWidth * scale));
				int targetHeight = Math.max(1, (int) Math.round(orientedHeight * scale));
				boolean png = format.equalsIgnoreCase("png");
				BufferedImage output = new BufferedImage(targetWidth, targetHeight,
					png ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
				Graphics2D graphics = output.createGraphics();
				try {
					graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
					graphics.scale((double) targetWidth / orientedWidth, (double) targetHeight / orientedHeight);
					graphics.drawImage(source, orientationTransform(orientation, width, height), null);
				} finally { graphics.dispose(); }
				ByteArrayOutputStream bytes = new ByteArrayOutputStream();
				if (!ImageIO.write(output, png ? "png" : "jpeg", bytes)) throw invalid();
				return new ProcessedImage(bytes.toByteArray(), png ? "image/png" : "image/jpeg", targetWidth, targetHeight);
			} finally { reader.dispose(); }
		} catch (IOException | IllegalArgumentException ex) {
			throw invalid();
		}
	}

	private AffineTransform orientationTransform(int orientation, int width, int height) {
		return switch (orientation) {
			case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
			case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
			case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
			case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
			case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
			case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
			case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);
			default -> new AffineTransform();
		};
	}

	private int jpegOrientation(byte[] bytes) {
		try {
			int pos = 2;
			while (pos + 4 <= bytes.length && (bytes[pos] & 255) == 255) {
				int marker = bytes[pos + 1] & 255;
				if (marker == 0xda || marker == 0xd9) break;
				int length = ((bytes[pos + 2] & 255) << 8) | (bytes[pos + 3] & 255);
				int end = pos + 2 + length;
				if (length < 2 || end > bytes.length) break;
				if (marker == 0xe1 && length >= 16 && bytes[pos + 4] == 'E' && bytes[pos + 5] == 'x'
					&& bytes[pos + 6] == 'i' && bytes[pos + 7] == 'f' && bytes[pos + 8] == 0 && bytes[pos + 9] == 0) {
					int tiff = pos + 10;
					ByteOrder order = bytes[tiff] == 'I' && bytes[tiff + 1] == 'I' ? ByteOrder.LITTLE_ENDIAN
						: bytes[tiff] == 'M' && bytes[tiff + 1] == 'M' ? ByteOrder.BIG_ENDIAN : null;
					if (order == null) return 1;
					ByteBuffer buffer = ByteBuffer.wrap(bytes).order(order);
					long ifdLong = tiff + Integer.toUnsignedLong(buffer.getInt(tiff + 4));
					if (ifdLong < tiff || ifdLong + 2 > end) return 1;
					int ifd = (int) ifdLong, count = Short.toUnsignedInt(buffer.getShort(ifd));
					for (int i = 0; i < count; i++) {
						int entry = ifd + 2 + i * 12;
						if (entry + 12 > end) break;
						if (Short.toUnsignedInt(buffer.getShort(entry)) == 0x0112 && buffer.getShort(entry + 2) == 3
							&& buffer.getInt(entry + 4) == 1) {
							int value = Short.toUnsignedInt(buffer.getShort(entry + 8));
							return value >= 1 && value <= 8 ? value : 1;
						}
					}
				}
				pos = end;
			}
		} catch (IndexOutOfBoundsException ignored) { return 1; }
		return 1;
	}

	private ResponseStatusException invalid() {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image: use JPEG or PNG up to 5 MiB");
	}

	public record ProcessedImage(byte[] bytes, String contentType, int width, int height) {}
}
