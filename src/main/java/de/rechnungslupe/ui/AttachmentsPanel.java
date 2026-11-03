package de.rechnungslupe.ui;

import de.rechnungslupe.preview.Attachments.Attachment;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/** Reiter „Anhänge“: zeigt die in die Rechnung eingebetteten Dateien (BT-125), PDFs und Bilder als Ansicht. */
final class AttachmentsPanel extends JPanel {

    private static final String CARD_MESSAGE = "message";
    private static final String CARD_PDF = "pdf";
    private static final String CARD_IMAGE = "image";
    private static final String[] ZOOM_LABELS = {"Seitenbreite", "75 %", "100 %", "125 %", "150 %", "200 %"};
    private static final double[] ZOOM_VALUES = {0, 0.75, 1.0, 1.25, 1.5, 2.0};

    private final Function<String, File> saveChooser;
    private final Consumer<String> status;
    private final Consumer<String> errors;

    private final JComboBox<Attachment> chooser = new JComboBox<>();
    private final JLabel info = new JLabel(" ");
    private final JComboBox<String> zoomBox = new JComboBox<>(ZOOM_LABELS);
    private final JButton saveButton = new JButton("Anhang speichern…");
    private final JButton openButton = new JButton("Extern öffnen");
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JLabel message = new JLabel("", SwingConstants.CENTER);
    private final JLabel imageLabel = new JLabel();
    private final JScrollPane pdfScroll = new JScrollPane();
    private final JScrollPane imageScroll = new JScrollPane(imageLabel);

    private PdfView pdfView;
    private BufferedImage image;
    private boolean updating;

    AttachmentsPanel(Function<String, File> saveChooser, Consumer<String> status, Consumer<String> errors) {
        super(new BorderLayout());
        this.saveChooser = saveChooser;
        this.status = status;
        this.errors = errors;

        chooser.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                String text = value instanceof Attachment a ? a.label() + "  (" + formatSize(a.data().length) + ")" : "";
                return super.getListCellRendererComponent(list, text, index, selected, focus);
            }
        });
        chooser.addActionListener(e -> {
            if (!updating) {
                showSelected();
            }
        });
        zoomBox.addActionListener(e -> applyZoom());
        saveButton.addActionListener(e -> save());
        openButton.addActionListener(e -> openExternally());

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        bar.add(new JLabel("Anhang:"));
        bar.add(chooser);
        bar.add(new JLabel("Ansicht:"));
        bar.add(zoomBox);
        bar.add(saveButton);
        bar.add(openButton);
        info.setBorder(BorderFactory.createEmptyBorder(0, 12, 6, 12));
        info.setForeground(new Color(85, 85, 85));
        JPanel north = new JPanel(new BorderLayout());
        north.add(bar, BorderLayout.NORTH);
        north.add(info, BorderLayout.CENTER);

        message.setForeground(new Color(117, 117, 117));
        message.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        pdfScroll.setBorder(BorderFactory.createEmptyBorder());
        pdfScroll.getVerticalScrollBar().setUnitIncrement(40);
        pdfScroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (pdfView != null) {
                    pdfView.setViewportWidth(pdfScroll.getViewport().getWidth());
                }
                if (image != null) {
                    scaleImage();
                }
            }
        });
        imageScroll.setBorder(BorderFactory.createEmptyBorder());
        imageScroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (image != null) {
                    scaleImage();
                }
            }
        });
        content.add(message, CARD_MESSAGE);
        content.add(pdfScroll, CARD_PDF);
        content.add(imageScroll, CARD_IMAGE);

        add(north, BorderLayout.NORTH);
        add(content, BorderLayout.CENTER);
        setAttachments(List.of());
    }

    /** Zeigt die Anhänge einer Rechnung; ein leerer Aufruf räumt die Ansicht auf. */
    void setAttachments(List<Attachment> attachments) {
        updating = true;
        chooser.removeAllItems();
        for (Attachment a : attachments) {
            chooser.addItem(a);
        }
        updating = false;
        boolean any = !attachments.isEmpty();
        chooser.setEnabled(any);
        zoomBox.setEnabled(any);
        if (any) {
            chooser.setSelectedIndex(0);
            showSelected();
        } else {
            showNothing("Diese Rechnung enthält keine eingebetteten Anhänge.");
        }
    }

    private Attachment selected() {
        return (Attachment) chooser.getSelectedItem();
    }

    private void showSelected() {
        Attachment a = selected();
        if (a == null) {
            showNothing("Diese Rechnung enthält keine eingebetteten Anhänge.");
            return;
        }
        releaseViews();
        StringBuilder sb = new StringBuilder();
        if (!a.description().isBlank()) {
            sb.append(a.description()).append("   ·   ");
        }
        sb.append(a.mimeType().isBlank() ? "Typ unbekannt" : a.mimeType()).append("   ·   ").append(formatSize(a.data().length));
        info.setText(sb.toString());
        saveButton.setEnabled(a.error() == null);
        openButton.setEnabled(a.error() == null && (a.isPdf() || a.isImage()));

        if (a.error() != null) {
            showMessage(a.error());
        } else if (a.isPdf()) {
            showPdf(a);
        } else if (a.isImage()) {
            showImage(a);
        } else {
            showMessage("Für diesen Dateityp (" + (a.mimeType().isBlank() ? "unbekannt" : a.mimeType())
                    + ") gibt es keine Ansicht. Der Anhang lässt sich speichern.");
        }
    }

    private void showPdf(Attachment a) {
        try {
            pdfView = new PdfView(a.data());
        } catch (IOException | RuntimeException e) {
            showMessage("Die PDF kann nicht dargestellt werden: " + e.getMessage()
                    + "\nDer Anhang lässt sich trotzdem speichern.");
            return;
        }
        pdfScroll.setViewportView(pdfView);
        pdfView.setViewportWidth(Math.max(200, pdfScroll.getViewport().getWidth()));
        applyZoom();
        pdfScroll.getVerticalScrollBar().setValue(0);
        info.setText(info.getText() + "   ·   " + pdfView.pageCount() + (pdfView.pageCount() == 1 ? " Seite" : " Seiten"));
        cards.show(content, CARD_PDF);
    }

    private void showImage(Attachment a) {
        try {
            image = ImageIO.read(new ByteArrayInputStream(a.data()));
        } catch (IOException | RuntimeException e) {
            image = null;
        }
        if (image == null) {
            showMessage("Das Bild kann nicht dargestellt werden. Der Anhang lässt sich trotzdem speichern.");
            return;
        }
        scaleImage();
        cards.show(content, CARD_IMAGE);
    }

    private void scaleImage() {
        double zoom = ZOOM_VALUES[Math.max(0, zoomBox.getSelectedIndex())];
        double factor = zoom;
        if (zoom == 0) {
            int available = Math.max(100, imageScroll.getViewport().getWidth() - 4);
            factor = Math.min(1.0, (double) available / image.getWidth());
        }
        int w = Math.max(1, (int) Math.round(image.getWidth() * factor));
        int h = Math.max(1, (int) Math.round(image.getHeight() * factor));
        Image scaled = factor == 1.0 ? image : image.getScaledInstance(w, h, Image.SCALE_SMOOTH);
        imageLabel.setIcon(new ImageIcon(scaled));
    }

    private void applyZoom() {
        if (pdfView != null) {
            pdfView.setZoom(ZOOM_VALUES[Math.max(0, zoomBox.getSelectedIndex())]);
        }
        if (image != null) {
            scaleImage();
        }
    }

    private void showNothing(String text) {
        releaseViews();
        info.setText(" ");
        saveButton.setEnabled(false);
        openButton.setEnabled(false);
        showMessage(text);
    }

    private void showMessage(String text) {
        message.setText("<html><body style='text-align:center'>" + text.replace("&", "&amp;").replace("<", "&lt;")
                .replace("\n", "<br>") + "</body></html>");
        cards.show(content, CARD_MESSAGE);
    }

    private void releaseViews() {
        if (pdfView != null) {
            pdfView.close();
            pdfView = null;
            pdfScroll.setViewportView(null);
        }
        image = null;
        imageLabel.setIcon(null);
    }

    // ---------------------------------------------------------- Aktionen

    private void save() {
        Attachment a = selected();
        if (a == null || a.error() != null) {
            return;
        }
        File target = saveChooser.apply(a.safeFilename());
        if (target == null) {
            return;
        }
        try {
            Files.write(target.toPath(), a.data());
            status.accept("Anhang gespeichert: " + target);
        } catch (IOException e) {
            errors.accept("Anhang konnte nicht gespeichert werden:\n" + e.getMessage());
        }
    }

    /** Nur PDF und Bilder werden an das Betriebssystem übergeben; andere Anhänge könnten ausführbar sein. */
    private void openExternally() {
        Attachment a = selected();
        if (a == null || a.error() != null || !(a.isPdf() || a.isImage()) || !Desktop.isDesktopSupported()) {
            return;
        }
        try {
            Path dir = Files.createTempDirectory("rechnungslupe-anhang");
            String name = a.safeFilename();
            String lower = name.toLowerCase(Locale.ROOT);
            if (a.isPdf() && !lower.endsWith(".pdf")) {
                name += ".pdf";
            }
            Path file = dir.resolve(name);
            Files.write(file, a.data());
            file.toFile().deleteOnExit();
            dir.toFile().deleteOnExit();
            Desktop.getDesktop().open(file.toFile());
        } catch (IOException | RuntimeException e) {
            errors.accept("Der Anhang konnte nicht geöffnet werden:\n" + e.getMessage());
        }
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " Byte";
        }
        if (bytes < 1024 * 1024) {
            return String.format(Locale.GERMANY, "%.0f KB", bytes / 1024.0);
        }
        return String.format(Locale.GERMANY, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
