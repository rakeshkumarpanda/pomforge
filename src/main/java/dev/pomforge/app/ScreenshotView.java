package dev.pomforge.app;

import dev.pomforge.model.PageElement;

import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Page screenshot with a box over each element. Clicking a box selects its row in the table. */
public class ScreenshotView extends JComponent implements Scrollable {
    private BufferedImage image;
    private List<PageElement> elements = new ArrayList<>();
    private PageElement selected;
    private double scale = 0.6;
    private int threshold = 70;
    private Consumer<PageElement> onSelect = e -> { };

    public ScreenshotView() {
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent ev) {
                PageElement hit = null;
                long bestArea = Long.MAX_VALUE;
                for (PageElement e : elements) {
                    Rectangle r = box(e);
                    long area = (long) r.width * r.height;
                    if (r.contains(ev.getPoint()) && area < bestArea) {
                        hit = e;
                        bestArea = area;
                    }
                }
                if (hit != null) {
                    setSelected(hit);
                    onSelect.accept(hit);
                }
            }
        });
        setToolTipText("");
    }

    public void setData(byte[] png, List<PageElement> elements, int threshold) {
        try {
            this.image = png == null ? null : ImageIO.read(new ByteArrayInputStream(png));
        } catch (Exception e) {
            this.image = null;
        }
        this.elements = elements;
        this.threshold = threshold;
        this.selected = null;
        fitWidth();
    }

    /** Scales the screenshot so its full width fits the visible area. */
    public void fitWidth() {
        if (image != null && getParent() instanceof javax.swing.JViewport vp && vp.getWidth() > 50) {
            scale = Math.max(0.2, Math.min(1.0, (vp.getWidth() - 4) / (double) image.getWidth()));
        }
        revalidate();
        repaint();
    }

    public void setOnSelect(Consumer<PageElement> c) {
        this.onSelect = c;
    }

    public void setScale(double s) {
        this.scale = Math.max(0.2, Math.min(2.0, s));
        revalidate();
        repaint();
    }

    public double getScale() {
        return scale;
    }

    public void setSelected(PageElement e) {
        this.selected = e;
        if (e != null) {
            Rectangle r = box(e);
            r.grow(40, 40);
            scrollRectToVisible(r);
        }
        repaint();
    }

    private Rectangle box(PageElement e) {
        var s = e.source;
        return new Rectangle((int) (s.x * scale), (int) (s.y * scale), Math.max(4, (int) (s.width * scale)), Math.max(4, (int) (s.height * scale)));
    }

    @Override
    public String getToolTipText(MouseEvent ev) {
        for (PageElement e : elements) {
            if (box(e).contains(ev.getPoint())) {
                return e.fieldName + "  (" + e.confidence() + ")  " + (e.primary == null ? "" : e.primary.spec.display());
            }
        }
        return null;
    }

    @Override
    public Dimension getPreferredSize() {
        if (image == null) return new Dimension(400, 300);
        return new Dimension((int) (image.getWidth() * scale), (int) (image.getHeight() * scale));
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (image == null) {
            g.setColor(Color.GRAY);
            g.drawString("The page screenshot appears here after a run.", 20, 30);
            g.dispose();
            return;
        }
        g.drawImage(image, 0, 0, (int) (image.getWidth() * scale), (int) (image.getHeight() * scale), null);
        for (PageElement e : elements) {
            if (e.source.width == 0 && e.source.height == 0) continue;
            Color c;
            if (!e.include || e.primary == null || !e.primary.passes()) c = new Color(150, 150, 150);
            else if (e.confidence() < threshold) c = new Color(230, 140, 0);
            else if (e.conditional) c = new Color(40, 120, 220);
            else c = new Color(30, 160, 80);
            Rectangle r = box(e);
            g.setStroke(new BasicStroke(e == selected ? 3f : 1.5f));
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), e == selected ? 70 : 25));
            g.fill(r);
            g.setColor(c);
            g.draw(r);
        }
        g.dispose();
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return new Dimension(600, 600);
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
        return 24;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
        return orientation == SwingConstants.VERTICAL ? visibleRect.height - 40 : visibleRect.width - 40;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return false;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return false;
    }
}
