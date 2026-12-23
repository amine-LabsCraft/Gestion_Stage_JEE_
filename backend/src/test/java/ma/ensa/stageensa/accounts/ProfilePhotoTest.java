package ma.ensa.stageensa.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ProfilePhotoTest {

    static byte[] image(String format, int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(new Color(6, 75, 145));
        g.fillRect(0, 0, width, height);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    @Test
    void recadreEtReencodeEnJpeg() throws Exception {
        for (String format : new String[] {"png", "jpg"}) {
            byte[] result = ProfilePhoto.normalize(image(format, 640, 400));
            BufferedImage photo = ImageIO.read(new ByteArrayInputStream(result));
            assertThat(photo.getWidth()).isEqualTo(ProfilePhoto.SIDE);
            assertThat(photo.getHeight()).isEqualTo(ProfilePhoto.SIDE);
            assertThat(result[0]).isEqualTo((byte) 0xFF);
        }
    }

    @Test
    void ecarteLesDonneesAjouteesAuFichier() throws Exception {
        byte[] original = image("jpg", 400, 400);
        byte[] marker = "GPS 32.88 -6.90".getBytes(StandardCharsets.US_ASCII);
        byte[] tagged = new byte[original.length + marker.length + 4];
        // Segment APP1 (celui des métadonnées EXIF) juste après l'en-tête JPEG.
        System.arraycopy(original, 0, tagged, 0, 2);
        tagged[2] = (byte) 0xFF;
        tagged[3] = (byte) 0xE1;
        tagged[4] = 0;
        tagged[5] = (byte) (marker.length + 2);
        System.arraycopy(marker, 0, tagged, 6, marker.length);
        System.arraycopy(original, 2, tagged, 6 + marker.length, original.length - 2);
        assertThat(new String(tagged, StandardCharsets.ISO_8859_1)).contains("GPS 32.88");
        assertThat(new String(ProfilePhoto.normalize(tagged), StandardCharsets.ISO_8859_1)).doesNotContain("GPS");
    }

    @Test
    void refuseLesAutresFormatsEtLesImagesDemesurees() throws Exception {
        byte[] truncated = java.util.Arrays.copyOf(image("png", 200, 200), 60);
        for (byte[] bad : new byte[][] {"%PDF-1.7".getBytes(StandardCharsets.US_ASCII), image("gif", 50, 50), truncated,
                "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(StandardCharsets.UTF_8), image("png", 6000, 5000)}) {
            assertThatThrownBy(() -> ProfilePhoto.normalize(bad)).hasFieldOrPropertyWithValue("code", "IMAGE_REQUIRED");
        }
    }
}
