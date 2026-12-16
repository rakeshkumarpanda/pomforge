package dev.pomforge.prune;

import dev.pomforge.model.CapturedElement;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Set;

/** Paints over input fields and any element whose text holds personal data, then shrinks the image. */
public final class ScreenshotMasker {

    private static final Set<String> INPUT_ROLES = Set.of("textbox", "searchbox", "combobox", "spinbutton");

    private ScreenshotMasker() {
    }

    public static boolean needsMask(CapturedElement e) {
        if ("textarea".equals(e.tag)) return true;
        if ("input".equals(e.tag)) {
            String t = e.attr("type");
            return !Set.of("button", "submit", "reset", "checkbox", "radio", "image", "range", "color").contains(t);
        }
        return INPUT_ROLES.contains(e.role) || Masker.containsSensitive(e.text);
    }

    /**
     * Returns a masked JPEG no wider than maxWidth. Input fields are filled with grey so
     * typed values never leave the machine.
     */
    public static byte[] maskAndShrink(byte[] png, List<CapturedElement> elements, int maxWidth, int maxHeight) throws IOException {
        BufferedImage src = ImageIO.read(new ByteArrayInputStream(png));
        if (src == null) throw new IOException("Screenshot could not be read");
        BufferedImage img = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.setColor(new Color(200, 200, 200));
        for (CapturedElement e : elements) {
            if (!e.framePath.isEmpty()) continue; // frame coordinates are relative to the frame
            if (needsMask(e)) g.fillRect(e.x, e.y, Math.max(e.width, 1), Math.max(e.height, 1));
        }
        g.dispose();
        double scale = Math.min(1.0, (double) maxWidth / img.getWidth());
        int w = (int) Math.round(img.getWidth() * scale);
        int h = (int) Math.min(Math.round(img.getHeight() * scale), maxHeight);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = out.createGraphics();
        g2.drawImage(img, 0, 0, w, (int) Math.round(img.getHeight() * scale), null);
        g2.dispose();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(out, "jpg", bos);
        return bos.toByteArray();
    }
}
