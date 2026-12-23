package ma.ensa.stageensa.accounts;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import ma.ensa.stageensa.shared.error.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * Photo de profil : format contrôlé sur le contenu, dimensions lues avant le décodage, puis image redessinée.
 * Le fichier d'origine n'est pas conservé, donc ses métadonnées (position GPS, appareil) disparaissent.
 */
final class ProfilePhoto {

    static final int MAX_BYTES = 2 * 1024 * 1024;
    static final int SIDE = 320;
    private static final long MAX_PIXELS = 25_000_000;

    private ProfilePhoto() {
    }

    static byte[] normalize(byte[] source) {
        BufferedImage image = decode(source);
        int side = Math.min(image.getWidth(), image.getHeight());
        int x = (image.getWidth() - side) / 2;
        int y = (image.getHeight() - side) / 2;
        BufferedImage square = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = square.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, SIDE, SIDE);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(image, 0, 0, SIDE, SIDE, x, y, x + side, y + side, null);
        } finally {
            g.dispose();
        }
        return jpeg(square);
    }

    private static BufferedImage decode(byte[] source) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (readers.hasNext()) {
                ImageReader reader = readers.next();
                try {
                    String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                    reader.setInput(in, true, true);
                    if ((format.equals("jpeg") || format.equals("png"))
                            && (long) reader.getWidth(0) * reader.getHeight(0) <= MAX_PIXELS) {
                        return reader.read(0);
                    }
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Contenu illisible : même réponse qu'un format refusé.
        }
        String message = "La photo doit être une image JPEG ou PNG lisible, de 25 mégapixels au plus.";
        throw new BusinessException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "IMAGE_REQUIRED", message,
                List.of(new BusinessException.FieldError("file", message)), Map.of());
    }

    private static byte[] jpeg(BufferedImage image) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (var target = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(target);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.88f);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw new IllegalStateException("Enregistrement de la photo impossible", e);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
