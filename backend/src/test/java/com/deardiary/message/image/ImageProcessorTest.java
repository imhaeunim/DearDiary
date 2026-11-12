package com.deardiary.message.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ImageProcessorTest {
	private final ImageProcessor processor = new ImageProcessor();

	@Test
	void resizesAndReencodesPng() throws Exception {
		var bytes = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(2000, 1000, BufferedImage.TYPE_INT_ARGB), "png", bytes);
		var image = processor.process(bytes.toByteArray());
		assertThat(image.width()).isEqualTo(1600);
		assertThat(image.height()).isEqualTo(800);
		assertThat(image.contentType()).isEqualTo("image/png");
		assertThat(image.bytes()).isNotEmpty();
	}

	@Test
	void rejectsInvalidOrOversizedFiles() {
		assertThatThrownBy(() -> processor.process(new byte[] {1, 2, 3})).isInstanceOf(ResponseStatusException.class);
		assertThatThrownBy(() -> processor.process(new byte[ImageProcessor.MAX_UPLOAD_BYTES + 1]))
			.isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void appliesPhoneJpegOrientationBeforeRemovingMetadata() throws Exception {
		var jpeg = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(10,20,BufferedImage.TYPE_INT_RGB), "jpeg", jpeg);
		byte[] original = jpeg.toByteArray();
		byte[] exif = { (byte)0xff,(byte)0xe1,0,34,'E','x','i','f',0,0,
			'I','I',42,0,8,0,0,0,1,0,18,1,3,0,1,0,0,0,6,0,0,0,0,0,0,0 };
		var withExif = new ByteArrayOutputStream();
		withExif.write(original,0,2); withExif.write(exif); withExif.write(original,2,original.length-2);
		var result = processor.process(withExif.toByteArray());
		assertThat(result.width()).isEqualTo(20);
		assertThat(result.height()).isEqualTo(10);
	}
}
