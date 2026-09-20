import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Regenerates the Desktop Doctor app icon: a white stethoscope glyph on a
 * rounded, blue gradient square. Run with a plain JDK (11+), no build step:
 *
 *   java tools/icon/GenerateIcon.java
 *
 * Writes PNGs to src/main/resources/icons/ (used for the JavaFX window/
 * taskbar icon) and a multi-resolution app.ico to packaging/windows/ (used
 * by jpackage for the Windows executable's icon).
 */
public class GenerateIcon {

    private static final int[] PNG_SIZES = {16, 32, 48, 64, 128, 256};
    private static final int[] ICO_SIZES = {16, 32, 48, 256};

    public static void main(String[] args) throws IOException {
        Path repoRoot = Path.of(".").toAbsolutePath().normalize();
        Path pngDir = repoRoot.resolve("src/main/resources/icons");
        Path icoDir = repoRoot.resolve("packaging/windows");
        Files.createDirectories(pngDir);
        Files.createDirectories(icoDir);

        List<BufferedImage> icoImages = new ArrayList<>();
        for (int size : PNG_SIZES) {
            BufferedImage image = renderIcon(size);
            Files.createDirectories(pngDir);
            ImageIO.write(image, "png", pngDir.resolve("app-" + size + ".png").toFile());
        }
        for (int size : ICO_SIZES) {
            icoImages.add(renderIcon(size));
        }
        writeIco(icoImages, icoDir.resolve("app.ico"));

        System.out.println("Wrote PNGs to " + pngDir);
        System.out.println("Wrote app.ico to " + icoDir);
    }

    /** Draws the glyph natively at the target size (not resampled from a bitmap), for crisp small sizes. */
    private static BufferedImage renderIcon(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        double scale = size / 256.0;
        g.scale(scale, scale);

        // Background: rounded square, blue gradient (matches the app's header/primary-button color).
        RoundRectangle2D background = new RoundRectangle2D.Double(0, 0, 256, 256, 56, 56);
        g.setPaint(new GradientPaint(0, 0, new Color(0x2563EB), 0, 256, new Color(0x1D4ED8)));
        g.fill(background);

        // Stethoscope glyph, white, centered.
        g.setColor(Color.WHITE);

        // Tubing: an S-curve from the earpiece down to the chest piece.
        Path2D.Double tube = new Path2D.Double();
        tube.moveTo(78, 56);
        tube.curveTo(78, 96, 84, 110, 100, 122);
        tube.curveTo(128, 143, 150, 128, 160, 150);
        tube.curveTo(168, 168, 160, 182, 166, 196);
        g.setStroke(new BasicStroke(15f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(tube);

        // Earpiece (top end of the tube).
        g.fill(new Ellipse2D.Double(78 - 11, 56 - 11, 22, 22));

        // Chest piece (diaphragm): outer disc + inner ring detail.
        double chestX = 168, chestY = 205, chestR = 34;
        g.fill(new Ellipse2D.Double(chestX - chestR, chestY - chestR, chestR * 2, chestR * 2));
        g.setColor(new Color(0x1D4ED8));
        double innerR = 15;
        g.fill(new Ellipse2D.Double(chestX - innerR, chestY - innerR, innerR * 2, innerR * 2));

        g.dispose();
        return image;
    }

    /** Minimal Windows ICO writer using the Vista+ format: each directory entry embeds a plain PNG. */
    private static void writeIco(List<BufferedImage> images, Path out) throws IOException {
        List<byte[]> pngBytesList = new ArrayList<>();
        for (BufferedImage image : images) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            ImageIO.write(image, "png", buffer);
            pngBytesList.add(buffer.toByteArray());
        }

        int headerSize = 6 + 16 * images.size();
        int totalSize = headerSize;
        for (byte[] pngBytes : pngBytesList) {
            totalSize += pngBytes.length;
        }

        ByteBuffer buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort((short) 0);   // reserved
        buf.putShort((short) 1);   // type: icon
        buf.putShort((short) images.size());

        int offset = headerSize;
        for (int i = 0; i < images.size(); i++) {
            BufferedImage image = images.get(i);
            byte[] pngBytes = pngBytesList.get(i);
            int dim = image.getWidth(); // square
            buf.put((byte) (dim >= 256 ? 0 : dim));
            buf.put((byte) (dim >= 256 ? 0 : dim));
            buf.put((byte) 0);  // no palette
            buf.put((byte) 0);  // reserved
            buf.putShort((short) 1);  // color planes
            buf.putShort((short) 32); // bits per pixel
            buf.putInt(pngBytes.length);
            buf.putInt(offset);
            offset += pngBytes.length;
        }
        for (byte[] pngBytes : pngBytesList) {
            buf.put(pngBytes);
        }

        Files.write(out, buf.array());
    }
}
