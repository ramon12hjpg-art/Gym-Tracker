import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Reduce las fotos del catálogo: ancho máximo y calidad JPEG.
 * Uso: java ImageShrink.java <entrada> <salida> <anchoMax> <calidad 0-1>
 * Recorre <entrada>/<ejercicio>/<n>.jpg y escribe <salida>/<ejercicio>/<n>.jpg.
 */
public class ImageShrink {
    public static void main(String[] args) throws Exception {
        File in = new File(args[0]);
        File out = new File(args[1]);
        int maxWidth = Integer.parseInt(args[2]);
        float quality = Float.parseFloat(args[3]);
        long total = 0;
        int count = 0;
        for (File dir : in.listFiles(File::isDirectory)) {
            for (File img : dir.listFiles((d, n) -> n.endsWith(".jpg"))) {
                BufferedImage src = ImageIO.read(img);
                if (src == null) throw new IllegalStateException("No se pudo leer " + img);
                int w = Math.min(maxWidth, src.getWidth());
                int h = Math.round(src.getHeight() * (w / (float) src.getWidth()));
                BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = dst.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.drawImage(src, 0, 0, w, h, null);
                g.dispose();
                File target = new File(new File(out, dir.getName()), img.getName());
                target.getParentFile().mkdirs();
                ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
                ImageWriteParam param = writer.getDefaultWriteParam();
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(quality);
                try (ImageOutputStream ios = ImageIO.createImageOutputStream(target)) {
                    writer.setOutput(ios);
                    writer.write(null, new IIOImage(dst, null, null), param);
                }
                writer.dispose();
                total += target.length();
                count++;
            }
        }
        System.out.printf("%d imágenes, %.1f MB%n", count, total / 1048576.0);
    }
}
