package ci.butiki.commerce.media;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * Décode une image (JPEG, PNG, WebP) et la réencode en WebP à plusieurs largeurs. Les dimensions sont lues avant
 * de décoder : une « bombe de décompression » (quelques Ko annonçant des milliards de pixels) est refusée sans
 * occuper la mémoire.
 */
class ImageResizer {

    /** Image refusée : illisible, ou trop grande en pixels. */
    static class UnreadableImageException extends RuntimeException {
        UnreadableImageException(String message) {
            super(message);
        }
    }

    record Resized(int width, byte[] webp) {}

    record Result(int width, int height, List<Resized> sizes) {}

    private final long maxPixels;
    private final float quality;

    ImageResizer(long maxPixels, float quality) {
        this.maxPixels = maxPixels;
        this.quality = quality;
    }

    /**
     * Une version par largeur demandée qui ne dépasse pas l'original (jamais d'agrandissement) ; au moins une, à la
     * largeur de l'original s'il est plus petit que toutes.
     */
    Result resize(byte[] original, List<Integer> widths) {
        BufferedImage image = decode(original);
        int width = image.getWidth();
        int height = image.getHeight();
        List<Integer> targets = widths.stream().filter(w -> w <= width).sorted().toList();
        if (targets.isEmpty()) {
            targets = List.of(width);
        }
        var sizes = new ArrayList<Resized>();
        for (int target : targets) {
            int targetHeight = Math.max(1, Math.round((float) height * target / width));
            sizes.add(new Resized(target, encodeWebp(scale(image, target, targetHeight))));
        }
        return new Result(width, height, sizes);
    }

    private BufferedImage decode(byte[] bytes) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new UnreadableImageException("format non reconnu");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > maxPixels) {
                    throw new UnreadableImageException("trop de pixels : " + pixels);
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new UnreadableImageException("image illisible : " + e.getMessage());
        }
    }

    private static BufferedImage scale(BufferedImage source, int width, int height) {
        // Fond opaque : WebP avec transparence reste possible, mais les photos de produits n'en ont pas besoin.
        var target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, width, height);
            g.drawImage(source, 0, 0, width, height, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    private byte[] encodeWebp(BufferedImage image) {
        ImageWriter writer = ImageIO.getImageWritersByMIMEType("image/webp").next();
        var out = new ByteArrayOutputStream();
        try (var stream = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(stream);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionType(param.getCompressionTypes()[0]);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
