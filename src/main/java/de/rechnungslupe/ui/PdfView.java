package de.rechnungslupe.ui;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Zeigt die Seiten einer PDF untereinander. Gerendert wird nur, was im sichtbaren Bereich liegt,
 * im Hintergrund und mit begrenztem Zwischenspeicher, damit auch lange Anhänge nicht den Speicher füllen.
 */
final class PdfView extends JComponent implements Scrollable {

    /** Bildpunkte je PDF-Punkt bei 100 % (96 dpi gegenüber 72 Punkten je Zoll). */
    private static final double SCREEN_SCALE = 96.0 / 72.0;
    private static final int GAP = 12;
    private static final int CACHED_PAGES = 6;
    /** Obergrenze je Seite (Bildpunkte), schützt vor Anhängen mit riesigen Seitenmaßen. */
    private static final double MAX_PAGE_PIXELS = 40_000_000;

    private final PDDocument document;
    private final PDFRenderer renderer;
    private final double[] pageWidth;
    private final double[] pageHeight;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "pdf-anzeige");
        t.setDaemon(true);
        return t;
    });
    private final Map<Integer, BufferedImage> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, BufferedImage> eldest) {
            return size() > CACHED_PAGES;
        }
    };
    private final Set<Integer> rendering = new HashSet<>();
    private final Set<Integer> failed = new HashSet<>();

    /** 0 bedeutet: Seitenbreite; sonst Vergrößerung (1.0 = 100 %). */
    private double zoom;
    private int viewportWidth = 800;
    private double scale = SCREEN_SCALE;
    private boolean closed;

    PdfView(byte[] pdf) throws IOException {
        this.document = Loader.loadPDF(pdf);
        this.renderer = new PDFRenderer(document);
        int n = document.getNumberOfPages();
        pageWidth = new double[n];
        pageHeight = new double[n];
        for (int i = 0; i < n; i++) {
            PDPage page = document.getPage(i);
            PDRectangle box = page.getCropBox();
            boolean turned = page.getRotation() % 180 != 0;
            pageWidth[i] = turned ? box.getHeight() : box.getWidth();
            pageHeight[i] = turned ? box.getWidth() : box.getHeight();
        }
        setBackground(new Color(120, 120, 120));
        setOpaque(true);
        recalculate();
    }

    int pageCount() {
        return pageWidth.length;
    }

    /** 0 für „Seitenbreite“, sonst die Vergrößerung (1.0 = 100 %). */
    void setZoom(double zoom) {
        this.zoom = zoom;
        recalculate();
    }

    void setViewportWidth(int width) {
        if (width != viewportWidth) {
            viewportWidth = width;
            if (zoom == 0) {
                recalculate();
            }
        }
    }

    private void recalculate() {
        double widest = 1;
        for (double w : pageWidth) {
            widest = Math.max(widest, w);
        }
        scale = zoom == 0 ? Math.max(0.1, (viewportWidth - 2.0 * GAP) / widest) : zoom * SCREEN_SCALE;
        cache.clear();
        failed.clear();
        revalidate();
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        long widest = 0;
        long height = GAP;
        for (int i = 0; i < pageWidth.length; i++) {
            widest = Math.max(widest, (long) Math.ceil(pageWidth[i] * scale));
            height += (long) Math.ceil(pageHeight[i] * scale) + GAP;
        }
        return new Dimension((int) Math.min(Integer.MAX_VALUE / 2, widest + 2 * GAP), (int) Math.min(Integer.MAX_VALUE / 2, height));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setColor(getBackground());
            g2.fillRect(0, 0, getWidth(), getHeight());
            Rectangle clip = g2.getClipBounds();
            int y = GAP;
            for (int i = 0; i < pageWidth.length; i++) {
                int w = (int) Math.ceil(pageWidth[i] * scale);
                int h = (int) Math.ceil(pageHeight[i] * scale);
                if (y + h >= clip.y && y <= clip.y + clip.height) {
                    int x = Math.max(GAP, (getWidth() - w) / 2);
                    paintPage(g2, i, x, y, w, h);
                }
                y += h + GAP;
            }
        } finally {
            g2.dispose();
        }
    }

    private void paintPage(Graphics2D g2, int index, int x, int y, int w, int h) {
        g2.setColor(Color.WHITE);
        g2.fillRect(x, y, w, h);
        BufferedImage image = cache.get(index);
        if (image != null) {
            g2.drawImage(image, x, y, w, h, null);
        } else if (failed.contains(index)) {
            g2.setColor(Color.GRAY);
            g2.drawString("Seite " + (index + 1) + " kann nicht dargestellt werden.", x + 12, y + 24);
        } else {
            g2.setColor(Color.GRAY);
            g2.drawString("Seite " + (index + 1) + " wird dargestellt …", x + 12, y + 24);
            requestRender(index);
        }
        g2.setColor(new Color(90, 90, 90));
        g2.drawRect(x, y, w - 1, h - 1);
    }

    private void requestRender(int index) {
        if (closed || !rendering.add(index)) {
            return;
        }
        double requestedScale = scale;
        boolean tooLarge = pageWidth[index] * requestedScale * pageHeight[index] * requestedScale > MAX_PAGE_PIXELS;
        worker.submit(() -> {
            BufferedImage image = null;
            try {
                if (!tooLarge) {
                    image = renderer.renderImage(index, (float) requestedScale, ImageType.RGB);
                }
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                // die Seite bleibt als Platzhalter stehen
            }
            BufferedImage result = image;
            SwingUtilities.invokeLater(() -> {
                rendering.remove(index);
                if (closed) {
                    return;
                }
                if (requestedScale != scale) {
                    repaint();
                    return;
                }
                if (result == null) {
                    failed.add(index);
                } else {
                    cache.put(index, result);
                }
                repaint();
            });
        });
    }

    /** Gibt das Dokument frei; die Ansicht ist danach nicht mehr zu verwenden. */
    void close() {
        closed = true;
        worker.submit(() -> {
            try {
                document.close();
            } catch (IOException ignored) {
                // nichts mehr zu retten
            }
        });
        worker.shutdown();
    }

    // ---------------------------------------------------------------- Scrollable

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return new Dimension(800, 600);
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
        return 40;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
        return orientation == SwingConstants.VERTICAL ? Math.max(40, visibleRect.height - 40) : visibleRect.width;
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
