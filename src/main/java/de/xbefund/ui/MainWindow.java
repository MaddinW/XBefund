package de.xbefund.ui;

import de.xbefund.AppInfo;
import de.xbefund.AppPaths;
import de.xbefund.engine.InvoiceValidator;
import de.xbefund.engine.PeppolCheck;
import de.xbefund.model.Finding;
import de.xbefund.model.Severity;
import de.xbefund.model.ValidationResult;
import de.xbefund.model.Verdict;
import de.xbefund.preview.Attachments;
import de.xbefund.preview.Attachments.Attachment;
import de.xbefund.preview.InvoiceParser;
import de.xbefund.preview.InvoiceView;
import de.xbefund.preview.PreviewHtml;
import de.xbefund.preview.PreviewPdf;
import de.xbefund.report.HtmlReport;
import de.xbefund.report.PdfReport;
import de.xbefund.report.BatchExport;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileFilter;
import javax.swing.plaf.basic.BasicFileChooserUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.StyleSheet;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Hauptfenster: Dateiliste, Urteile beider Prüfer, Befundtabelle und XML-Ansicht. */
public final class MainWindow extends JFrame {

    private static final Color GREEN = new Color(46, 125, 50);
    private static final Color RED = new Color(198, 40, 40);
    private static final Color GRAY = new Color(117, 117, 117);
    private static final Color ORANGE = new Color(178, 106, 0);
    private static final Color BLUE = new Color(21, 101, 192);
    private static final Color HIGHLIGHT = new Color(255, 235, 150);
    private static final int DEFAULT_LIST_WIDTH = 260;
    private static final int ATTACHMENTS_TAB = 2;
    private static final String ATTACHMENTS_TITLE = "Anhänge";

    /** Eine Datei in der Liste samt Prüfergebnis. */
    private static final class Entry {
        final Path file;
        ValidationResult result;
        String error;
        String xmlText = "";
        byte[] xmlRaw;
        XmlLineIndex index = XmlLineIndex.build("");
        InvoiceView preview;
        String previewError;
        List<Attachment> attachments = List.of();

        Entry(Path file) {
            this.file = file;
        }

        boolean pending() {
            return result == null && error == null;
        }
    }

    private final InvoiceValidator validator;
    private final AppInfo.Versions versions;
    private final AppPaths paths;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "pruefung");
        t.setDaemon(true);
        return t;
    });

    private final DefaultListModel<Entry> entries = new DefaultListModel<>();
    private final JList<Entry> fileList = new JList<>(entries);

    private final JLabel titleLabel = new JLabel(" ");
    private final JLabel formatLabel = new JLabel(" ");
    private final JLabel overallBadge = badge();
    private final JLabel mustangBadge = badge();
    private final JLabel kositBadge = badge();
    private final JLabel countLabel = new JLabel(" ");
    private final JTextArea hintArea = new JTextArea();

    private final FindingsTableModel tableModel = new FindingsTableModel();
    private final JTable table = new JTable(tableModel);
    private final TableRowSorter<FindingsTableModel> sorter = new TableRowSorter<>(tableModel);
    private final JComboBox<String> severityFilter = new JComboBox<>(new String[]{"Alle Schweregrade", "Fehler und Warnungen", "Nur Fehler"});
    private final JComboBox<String> sourceFilter = new JComboBox<>(new String[]{"Alle Prüfer", "Mustang", "KoSIT"});
    private final JTextField searchField = new JTextField(18);
    private final JTextArea detailArea = new JTextArea(5, 40);

    private final JTextArea xmlArea = new JTextArea();
    private final JTextArea lineNumbers = new JTextArea();
    private final JLabel statusLabel = new JLabel(" ");

    private final JButton exportButton = new JButton("Prüfbericht speichern…");
    private final JButton saveXmlButton = new JButton("XML speichern…");
    private final JButton pdfButton = new JButton("Vorschau als PDF…");
    private final JButton selectAllButton = new JButton("Alle geprüften auswählen");
    private final JButton batchButton = new JButton("Sammelausgabe…");
    private boolean batchBusy;

    private final JTabbedPane tabs = new JTabbedPane();
    private final JEditorPane previewPane = new JEditorPane();
    private final AttachmentsPanel attachmentsPanel = new AttachmentsPanel(
            name -> chooseSaveFile(name), text -> statusLabel.setText(text), text -> error(text));

    private JSplitPane horizontalSplit;
    private JSplitPane verticalSplit;
    private JSplitPane findingsSplit;
    private File lastDir = new File(System.getProperty("user.home"));

    public MainWindow(AppPaths paths) {
        super(AppInfo.NAME);
        this.paths = paths;
        this.versions = AppInfo.detect(paths);
        setTitle(AppInfo.NAME + " " + versions.app());
        this.validator = new InvoiceValidator(paths);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1280, 820);
        setLocationRelativeTo(null);

        add(buildToolbar(), BorderLayout.NORTH);
        add(buildCenter(), BorderLayout.CENTER);
        setJMenuBar(buildMenuBar());
        statusLabel.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        JLabel disclaimer = new JLabel(AppInfo.DISCLAIMER_SHORT);
        disclaimer.setToolTipText(AppInfo.DISCLAIMER);
        disclaimer.setForeground(new Color(85, 85, 85));
        disclaimer.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        // Eigene Zeile: Lange Statusmeldungen dürfen den Hinweis nicht verdrängen
        JPanel footer = new JPanel(new BorderLayout());
        footer.add(disclaimer, BorderLayout.NORTH);
        footer.add(statusLabel, BorderLayout.SOUTH);
        add(footer, BorderLayout.SOUTH);

        installDropTargets(getRootPane(), fileList, table, xmlArea, detailArea, previewPane);
        showEmpty();
    }

    @Override
    public void setVisible(boolean visible) {
        super.setVisible(visible);
        if (visible) {
            SwingUtilities.invokeLater(this::resetLayout);
        }
    }

    /** Stellt die Aufteilung von Dateiliste, Befunden und XML-Ansicht wieder her. */
    private void resetLayout() {
        horizontalSplit.setDividerLocation(DEFAULT_LIST_WIDTH);
        verticalSplit.setDividerLocation(0.55);
        // Erst nach dem neuen Layout der äußeren Aufteilung steht die Höhe des Befundbereichs fest
        SwingUtilities.invokeLater(() -> findingsSplit.setDividerLocation(0.6));
    }

    // ---------------------------------------------------------------- Aufbau

    private JMenuBar buildMenuBar() {
        int ctrl = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();

        JMenu file = new JMenu("Datei");
        file.setMnemonic(KeyEvent.VK_D);
        file.add(item("Rechnungen öffnen…", KeyStroke.getKeyStroke(KeyEvent.VK_O, ctrl), this::chooseFiles));
        file.add(item("Liste leeren", null, this::clearList));
        JMenuItem selectAll = item("Alle geprüften auswählen", null, this::selectAllChecked);
        file.add(selectAll);
        file.addSeparator();
        JMenuItem export = item("Prüfbericht speichern…", KeyStroke.getKeyStroke(KeyEvent.VK_S, ctrl), this::exportReport);
        JMenuItem xml = item("XML speichern…", null, this::saveXml);
        JMenuItem pdf = item("Rechnungsvorschau als PDF speichern…", KeyStroke.getKeyStroke(KeyEvent.VK_P, ctrl), this::exportPdf);
        file.add(export);
        file.add(pdf);
        file.add(xml);
        JMenuItem batch = item("Sammelausgabe…", null, this::exportSelected);
        file.add(batch);
        selectAllButton.addPropertyChangeListener("enabled", e -> selectAll.setEnabled(selectAllButton.isEnabled()));
        batchButton.addPropertyChangeListener("enabled", e -> batch.setEnabled(batchButton.isEnabled()));
        selectAll.setEnabled(selectAllButton.isEnabled());
        batch.setEnabled(batchButton.isEnabled());
        file.addSeparator();
        file.add(item("Beenden", null, () -> dispatchEvent(new java.awt.event.WindowEvent(this,
                java.awt.event.WindowEvent.WINDOW_CLOSING))));
        // Menüpunkte folgen dem Zustand der entsprechenden Schaltflächen
        exportButton.addPropertyChangeListener("enabled", e -> export.setEnabled(exportButton.isEnabled()));
        saveXmlButton.addPropertyChangeListener("enabled", e -> xml.setEnabled(saveXmlButton.isEnabled()));
        pdfButton.addPropertyChangeListener("enabled", e -> pdf.setEnabled(pdfButton.isEnabled()));
        pdf.setEnabled(false);

        JMenu view = new JMenu("Ansicht");
        view.setMnemonic(KeyEvent.VK_A);
        view.add(item("Prüfergebnis", KeyStroke.getKeyStroke(KeyEvent.VK_1, ctrl), () -> tabs.setSelectedIndex(0)));
        view.add(item("Rechnungsvorschau", KeyStroke.getKeyStroke(KeyEvent.VK_2, ctrl), () -> tabs.setSelectedIndex(1)));
        view.add(item("Anhänge", KeyStroke.getKeyStroke(KeyEvent.VK_3, ctrl), () -> tabs.setSelectedIndex(2)));
        view.addSeparator();
        view.add(item("Aufteilung zurücksetzen", KeyStroke.getKeyStroke(KeyEvent.VK_0, ctrl), this::resetLayout));

        JMenu info = new JMenu("Info");
        info.setMnemonic(KeyEvent.VK_I);
        info.add(item("Nach Updates suchen…", null, () -> {
            UpdateDialog dialog = new UpdateDialog(this, versions, paths);
            dialog.start();
            dialog.setVisible(true);
        }));
        info.addSeparator();
        info.add(item("Über " + AppInfo.NAME + "…", KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0),
                () -> new AboutDialog(this, versions, paths).setVisible(true)));

        JMenuBar bar = new JMenuBar();
        bar.add(file);
        bar.add(view);
        bar.add(info);
        return bar;
    }

    private static JMenuItem item(String text, KeyStroke key, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        if (key != null) {
            item.setAccelerator(key);
        }
        item.addActionListener(e -> action.run());
        return item;
    }

    private void clearList() {
        entries.clear();
        showEmpty();
    }

    private JToolBar buildToolbar() {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        JButton open = new JButton("Rechnungen öffnen…");
        open.addActionListener(e -> chooseFiles());
        JButton clear = new JButton("Liste leeren");
        clear.addActionListener(e -> clearList());
        exportButton.addActionListener(e -> exportReport());
        saveXmlButton.addActionListener(e -> saveXml());
        pdfButton.addActionListener(e -> exportPdf());
        pdfButton.setEnabled(false);
        bar.add(open);
        bar.add(clear);
        bar.addSeparator();
        bar.add(exportButton);
        bar.add(pdfButton);
        bar.add(saveXmlButton);
        bar.addSeparator();
        selectAllButton.addActionListener(e -> selectAllChecked());
        batchButton.addActionListener(e -> exportSelected());
        selectAllButton.setEnabled(false);
        batchButton.setEnabled(false);
        bar.add(selectAllButton);
        bar.add(batchButton);
        return bar;
    }

    private JComponent buildCenter() {
        fileList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        fileList.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_A,
                Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()), "selectChecked");
        fileList.getActionMap().put("selectChecked", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { selectAllChecked(); }
        });
        fileList.setCellRenderer(new FileCellRenderer());
        fileList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                show(currentEntry());
                updateBatchActions();
            }
        });
        fileList.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DELETE && fileList.getSelectedIndex() >= 0) {
                    int[] selected = fileList.getSelectedIndices();
                    int i = selected[0];
                    for (int n = selected.length - 1; n >= 0; n--) entries.remove(selected[n]);
                    if (entries.isEmpty()) {
                        showEmpty();
                    } else {
                        fileList.setSelectedIndex(Math.min(i, entries.size() - 1));
                    }
                    updateBatchActions();
                }
            }
        });
        JScrollPane listScroll = new JScrollPane(fileList);
        listScroll.setPreferredSize(new Dimension(DEFAULT_LIST_WIDTH, 100));
        listScroll.setBorder(BorderFactory.createTitledBorder("Dateien"));

        // Feste, kleine Mindestgrößen: Sonst meldet die rechte Seite die Breite ihres längsten Textes
        // (z. B. der Profil-URN) als Minimum, und der Trenner lässt sich nicht mehr nach rechts ziehen.
        listScroll.setMinimumSize(new Dimension(120, 0));
        JPanel right = new JPanel(new BorderLayout());
        right.setMinimumSize(new Dimension(400, 0));
        right.add(buildHeader(), BorderLayout.NORTH);
        JComponent findings = buildFindingsPanel();
        JComponent xml = buildXmlPanel();
        findings.setMinimumSize(new Dimension(0, 160));
        xml.setMinimumSize(new Dimension(0, 80));
        verticalSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, findings, xml);
        verticalSplit.setResizeWeight(0.55);
        verticalSplit.setBorder(null);
        verticalSplit.setContinuousLayout(true);

        tabs.addTab("Prüfergebnis", verticalSplit);
        tabs.addTab("Rechnungsvorschau", buildPreviewPanel());
        tabs.addTab(ATTACHMENTS_TITLE, attachmentsPanel);
        right.add(tabs, BorderLayout.CENTER);

        horizontalSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listScroll, right);
        horizontalSplit.setBorder(null);
        horizontalSplit.setContinuousLayout(true);
        horizontalSplit.setDividerLocation(DEFAULT_LIST_WIDTH);
        return horizontalSplit;
    }

    /** Für Oberflächentests. */
    JSplitPane horizontalSplit() {
        return horizontalSplit;
    }

    /** Für Oberflächentests: wählt den Reiter (0 Prüfergebnis, 1 Rechnungsvorschau). */
    void selectTab(int index) {
        tabs.setSelectedIndex(index);
    }

    /** Für Oberflächentests: scrollt die Rechnungsvorschau an einen Bruchteil ihrer Höhe. */
    void scrollPreview(double fraction) {
        JScrollBar bar = ((JScrollPane) previewPane.getParent().getParent()).getVerticalScrollBar();
        bar.setValue((int) ((bar.getMaximum() - bar.getVisibleAmount()) * fraction));
    }

    private JComponent buildPreviewPanel() {
        HTMLEditorKit kit = new HTMLEditorKit();
        StyleSheet css = new StyleSheet();
        css.addStyleSheet(kit.getStyleSheet());
        for (String rule : PreviewHtml.STYLESHEET.split("\n")) {
            css.addRule(rule);
        }
        kit.setStyleSheet(css);
        previewPane.setEditorKit(kit);
        previewPane.setEditable(false);
        previewPane.setMinimumSize(new Dimension(0, 0));
        JScrollPane scroll = new JScrollPane(previewPane);
        scroll.setMinimumSize(new Dimension(0, 80));
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        return scroll;
    }

    private void setPreview(String html) {
        previewPane.setText(html);
        previewPane.setCaretPosition(0);
    }

    private void setPreviewMessage(String message) {
        setPreview("<html><body><p class=\"sub\">" + message.replace("&", "&amp;").replace("<", "&lt;") + "</p></body></html>");
    }

    private JComponent buildHeader() {
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 17f));
        hintArea.setFont(formatLabel.getFont());
        hintArea.setEditable(false);
        hintArea.setOpaque(false);
        hintArea.setLineWrap(true);
        hintArea.setWrapStyleWord(true);
        hintArea.setForeground(new Color(85, 85, 85));
        hintArea.setBorder(null);

        JPanel badges = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        badges.add(overallBadge);
        badges.add(mustangBadge);
        badges.add(kositBadge);
        badges.add(countLabel);

        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(8, 10, 6, 10));
        for (JComponent c : new JComponent[]{titleLabel, formatLabel, badges, hintArea}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            p.add(c);
            p.add(Box.createVerticalStrut(4));
        }
        return p;
    }

    private JComponent buildFindingsPanel() {
        table.setRowSorter(sorter);
        sorter.setComparator(FindingsTableModel.COL_SEVERITY,
                (a, b) -> Integer.compare(((Finding) a).severity().ordinal(), ((Finding) b).severity().ordinal()));
        table.setDefaultRenderer(Finding.class, new SeverityRenderer());
        table.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        table.setRowHeight(table.getRowHeight() + 4);
        table.setPreferredScrollableViewportSize(new Dimension(700, 160));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(FindingsTableModel.COL_SEVERITY).setPreferredWidth(90);
        table.getColumnModel().getColumn(FindingsTableModel.COL_SOURCE).setPreferredWidth(130);
        table.getColumnModel().getColumn(FindingsTableModel.COL_RULE).setPreferredWidth(140);
        table.getColumnModel().getColumn(FindingsTableModel.COL_MESSAGE).setPreferredWidth(700);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onFindingSelected();
            }
        });

        severityFilter.addActionListener(e -> applyFilter());
        sourceFilter.addActionListener(e -> applyFilter());
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) {
                applyFilter();
            }

            public void removeUpdate(DocumentEvent e) {
                applyFilter();
            }

            public void changedUpdate(DocumentEvent e) {
                applyFilter();
            }
        });
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        filters.add(new JLabel("Anzeigen:"));
        filters.add(severityFilter);
        filters.add(sourceFilter);
        filters.add(new JLabel("Suche:"));
        filters.add(searchField);

        detailArea.setFont(formatLabel.getFont());
        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);
        JScrollPane detailScroll = new JScrollPane(detailArea);
        detailScroll.setBorder(BorderFactory.createTitledBorder("Details"));

        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setMinimumSize(new Dimension(0, 50));
        detailScroll.setMinimumSize(new Dimension(0, 50));
        findingsSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, detailScroll);
        findingsSplit.setResizeWeight(0.6);
        findingsSplit.setBorder(null);
        findingsSplit.setContinuousLayout(true);

        JPanel p = new JPanel(new BorderLayout());
        p.add(filters, BorderLayout.NORTH);
        p.add(findingsSplit, BorderLayout.CENTER);
        return p;
    }

    private JComponent buildXmlPanel() {
        Font mono = new Font(Font.MONOSPACED, Font.PLAIN, 12);
        xmlArea.setFont(mono);
        xmlArea.setEditable(false);
        lineNumbers.setFont(mono);
        lineNumbers.setEditable(false);
        lineNumbers.setBackground(new Color(240, 240, 240));
        lineNumbers.setForeground(GRAY);
        lineNumbers.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 6));
        JScrollPane scroll = new JScrollPane(xmlArea);
        scroll.setRowHeaderView(lineNumbers);
        scroll.setBorder(BorderFactory.createTitledBorder("Rechnungs-XML"));
        return scroll;
    }

    private static JLabel badge() {
        JLabel l = new JLabel(" ");
        l.setOpaque(true);
        l.setForeground(Color.WHITE);
        l.setFont(l.getFont().deriveFont(Font.BOLD));
        l.setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
        return l;
    }

    // ------------------------------------------------------------ Dateien

    private void chooseFiles() {
        JFileChooser fc = new JFileChooser(lastDir);
        fc.setMultiSelectionEnabled(true);
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Rechnungen (PDF, XML)", "pdf", "xml"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            lastDir = fc.getCurrentDirectory();
            addFiles(List.of(fc.getSelectedFiles()));
        }
    }

    /** Öffentlich, damit beim Programmstart übergebene Dateien geprüft werden können. */
    public void addFiles(List<File> files) {
        boolean first = entries.isEmpty();
        for (File f : files) {
            if (!f.isFile()) {
                continue;
            }
            Entry entry = new Entry(f.toPath());
            entries.addElement(entry);
            if (first) {
                fileList.setSelectedValue(entry, true);
                first = false;
            }
            statusLabel.setText("Prüfe " + f.getName() + " …");
            worker.submit(() -> run(entry));
        }
        updateBatchActions();
    }

    private void run(Entry entry) {
        try {
            ValidationResult r = validator.validate(entry.file);
            Path xml = r.extractedXml() != null ? r.extractedXml() : (r.format().startsWith("PDF") ? null : entry.file);
            if (xml != null) {
                entry.xmlRaw = Files.readAllBytes(xml);
                entry.xmlText = prettyIfNeeded(decode(entry.xmlRaw));
                entry.index = XmlLineIndex.build(entry.xmlText);
                entry.attachments = Attachments.parse(entry.xmlRaw);
                try {
                    entry.preview = InvoiceParser.parse(entry.xmlRaw);
                } catch (InvoiceParser.UnsupportedInvoiceException e) {
                    entry.previewError = e.getMessage();
                }
            } else {
                entry.previewError = "Die Datei enthält kein Rechnungs-XML. Eine Vorschau ist nicht möglich.";
            }
            entry.result = r;
        } catch (Exception e) {
            entry.error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        SwingUtilities.invokeLater(() -> {
            fileList.repaint();
            updateBatchActions();
            statusLabel.setText(entry.error != null ? "Fehler bei " + entry.file.getFileName()
                    : "Fertig: " + entry.file.getFileName());
            if (currentEntry() == entry) {
                show(entry);
            } else if (currentEntry() == null) {
                fileList.setSelectedValue(entry, true);
            }
        });
    }

    private static String decode(byte[] raw) {
        try {
            String s = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(raw)).toString();
            return s.startsWith("﻿") ? s.substring(1) : s;
        } catch (CharacterCodingException e) {
            return new String(raw, StandardCharsets.ISO_8859_1);
        }
    }

    /** XML in einer einzigen Zeile ist unlesbar und der Zeilensprung nutzlos: dann einrücken. */
    private static String prettyIfNeeded(String xml) {
        if (xml.lines().limit(6).count() > 5) {
            return xml;
        }
        try {
            Transformer t = TransformerFactory.newInstance(
                    "com.sun.org.apache.xalan.internal.xsltc.trax.TransformerFactoryImpl", null).newTransformer();
            t.setOutputProperty(OutputKeys.INDENT, "yes");
            t.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            StringWriter out = new StringWriter();
            t.transform(new StreamSource(new StringReader(xml)), new StreamResult(out));
            return out.toString();
        } catch (Exception e) {
            return xml;
        }
    }

    // ------------------------------------------------------------ Anzeige

    private void showEmpty() {
        titleLabel.setText("Keine Rechnung geladen");
        formatLabel.setText("Rechnungen (PDF oder XML) hierher ziehen oder über „Rechnungen öffnen…“ wählen.");
        setBadge(overallBadge, "Gesamt", null);
        setBadge(mustangBadge, "Mustang", null);
        setBadge(kositBadge, "KoSIT", null);
        countLabel.setText(" ");
        hintArea.setText("");
        tableModel.setFindings(List.of());
        detailArea.setText("");
        setXml("", null);
        setPreviewMessage("Keine Rechnung geladen.");
        setAttachments(List.of());
        exportButton.setEnabled(false);
        saveXmlButton.setEnabled(false);
        pdfButton.setEnabled(false);
        updateBatchActions();
        statusLabel.setText("Bereit · " + versions.summary());
    }

    private void show(Entry entry) {
        if (entry == null) {
            showEmpty();
            return;
        }
        titleLabel.setText(entry.file.getFileName().toString());
        exportButton.setEnabled(entry.result != null);
        saveXmlButton.setEnabled(entry.xmlRaw != null);
        pdfButton.setEnabled(entry.preview != null);

        if (entry.pending()) {
            setPreviewMessage("Wird geprüft …");
            setAttachments(List.of());
            formatLabel.setText("Wird geprüft …");
            setBadge(overallBadge, "Gesamt", null);
            setBadge(mustangBadge, "Mustang", null);
            setBadge(kositBadge, "KoSIT", null);
            countLabel.setText(" ");
            hintArea.setText("");
            tableModel.setFindings(List.of());
            detailArea.setText("");
            setXml("", null);
            return;
        }
        if (entry.error != null) {
            setPreviewMessage("Die Prüfung ist fehlgeschlagen, deshalb gibt es keine Vorschau.");
            setAttachments(List.of());
            formatLabel.setText("Die Prüfung ist fehlgeschlagen.");
            setBadge(overallBadge, "Gesamt", null);
            setBadge(mustangBadge, "Mustang", null);
            setBadge(kositBadge, "KoSIT", null);
            countLabel.setText(" ");
            hintArea.setText(entry.error);
            tableModel.setFindings(List.of());
            detailArea.setText("");
            setXml("", null);
            return;
        }

        ValidationResult r = entry.result;
        formatLabel.setText("Format: " + r.format() + (r.profile().isBlank() ? "" : "   ·   Profil: " + r.profile()));
        formatLabel.setToolTipText(formatLabel.getText());
        setBadge(overallBadge, "Gesamt", r.valid() ? Verdict.VALID : Verdict.INVALID);
        setBadge(mustangBadge, "Mustang", r.mustang());
        setBadge(kositBadge, "KoSIT", r.kosit());
        countLabel.setText("  Fehler: " + (r.count(Severity.ERROR) + r.count(Severity.FATAL))
                + "   Warnungen: " + r.count(Severity.WARNING) + "   Hinweise: " + r.count(Severity.INFO));
        hintArea.setText(hint(r));
        tableModel.setFindings(r.findings());
        applyFilter();
        detailArea.setText("");
        setXml(entry.xmlText, entry);
        if (entry.preview != null) {
            setPreview(PreviewHtml.render(entry.preview, entry.file.getFileName().toString()));
        } else {
            setPreviewMessage(entry.previewError == null ? "Keine Vorschau verfügbar." : entry.previewError);
        }
        setAttachments(entry.attachments);
        selectFirstError();
    }

    private void setAttachments(List<Attachment> attachments) {
        attachmentsPanel.setAttachments(attachments);
        tabs.setTitleAt(ATTACHMENTS_TAB, attachments.isEmpty() ? ATTACHMENTS_TITLE
                : ATTACHMENTS_TITLE + " (" + attachments.size() + ")");
    }

    private static String hint(ValidationResult r) {
        if (r.findings().stream().anyMatch(f -> f.ruleId().equals(PeppolCheck.RULE))) {
            return PeppolCheck.MESSAGE;
        }
        boolean xrechnung = r.profile().toLowerCase(Locale.ROOT).contains("xrechnung");
        if (xrechnung && r.kosit() != Verdict.NOT_APPLICABLE) {
            String text = "Für XRechnung ist das Urteil des KoSIT-Validators maßgeblich. Mustang prüft zusätzlich nach "
                    + "ZUGFeRD-/EN-16931-Regeln und kann bei XRechnung-Extension-Rechnungen abweichen.";
            boolean kositErrors = r.findings().stream()
                    .anyMatch(f -> f.source() == de.xbefund.model.Source.KOSIT && f.severity().isError());
            if (r.kosit() == Verdict.VALID && kositErrors) {
                text += " KoSIT hat die Datei trotz Fehlermeldungen als „akzeptabel“ bewertet (Bewertung laut KoSIT-Bericht).";
            }
            return text;
        }
        if (r.format().startsWith("PDF")) {
            return "Für ZUGFeRD/Factur-X ist das Urteil von Mustang maßgeblich. KoSIT prüft nur XRechnung und "
                    + "EN 16931 (CII/UBL); für andere Profile ist es nicht anwendbar.";
        }
        return "";
    }

    private void setBadge(JLabel label, String name, Verdict v) {
        label.setText(v == null ? name + ": –" : name + ": " + v.label());
        label.setBackground(v == null ? new Color(189, 189, 189) : switch (v) {
            case VALID -> GREEN;
            case INVALID -> RED;
            case NOT_APPLICABLE -> GRAY;
        });
    }

    private void setXml(String text, Entry entry) {
        xmlArea.getHighlighter().removeAllHighlights();
        xmlArea.setText(text);
        xmlArea.setCaretPosition(0);
        int lines = text.isEmpty() ? 0 : (int) text.lines().count();
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= lines; i++) {
            sb.append(String.format("%5d", i)).append('\n');
        }
        lineNumbers.setText(sb.toString());
    }

    private void selectFirstError() {
        for (int viewRow = 0; viewRow < table.getRowCount(); viewRow++) {
            Finding f = tableModel.get(table.convertRowIndexToModel(viewRow));
            if (f.severity().isError()) {
                table.setRowSelectionInterval(viewRow, viewRow);
                return;
            }
        }
    }

    // -------------------------------------------------- Filter und Sprung

    private void applyFilter() {
        List<RowFilter<FindingsTableModel, Integer>> filters = new ArrayList<>();
        int sev = severityFilter.getSelectedIndex();
        int src = sourceFilter.getSelectedIndex();
        String q = searchField.getText().trim().toLowerCase(Locale.ROOT);
        filters.add(new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends FindingsTableModel, ? extends Integer> e) {
                Finding f = e.getModel().get(e.getIdentifier());
                if (sev == 1 && f.severity().ordinal() < Severity.WARNING.ordinal()) {
                    return false;
                }
                if (sev == 2 && !f.severity().isError()) {
                    return false;
                }
                if (src == 1 && f.source() != de.xbefund.model.Source.MUSTANG) {
                    return false;
                }
                if (src == 2 && f.source() != de.xbefund.model.Source.KOSIT) {
                    return false;
                }
                return q.isEmpty() || (f.ruleId() + " " + f.message()).toLowerCase(Locale.ROOT).contains(q);
            }
        });
        sorter.setRowFilter(RowFilter.andFilter(filters));
        if (sorter.getSortKeys().isEmpty()) {
            sorter.setSortKeys(List.of(new RowSorter.SortKey(FindingsTableModel.COL_SEVERITY, SortOrder.DESCENDING)));
        }
    }

    private void onFindingSelected() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            detailArea.setText("");
            return;
        }
        Finding f = tableModel.get(table.convertRowIndexToModel(viewRow));
        StringBuilder sb = new StringBuilder();
        sb.append('[').append(f.source().label()).append("] ").append(f.ruleId()).append('\n').append(f.message());
        if (!f.location().isBlank()) {
            sb.append("\n\nFundstelle: ").append(f.location());
        }
        detailArea.setText(sb.toString());
        detailArea.setCaretPosition(0);

        Entry entry = currentEntry();
        if (entry != null) {
            OptionalInt line = entry.index.lineFor(f.location());
            if (line.isPresent()) {
                jumpToLine(line.getAsInt());
            } else {
                xmlArea.getHighlighter().removeAllHighlights();
            }
        }
    }

    private void jumpToLine(int line) {
        try {
            int start = xmlArea.getLineStartOffset(line - 1);
            int end = xmlArea.getLineEndOffset(line - 1);
            xmlArea.getHighlighter().removeAllHighlights();
            xmlArea.getHighlighter().addHighlight(start, end, new DefaultHighlighter.DefaultHighlightPainter(HIGHLIGHT));
            xmlArea.setCaretPosition(start);
            Rectangle2D r = xmlArea.modelToView2D(start);
            JViewport vp = (JViewport) xmlArea.getParent();
            if (r != null) {
                int y = Math.max(0, (int) r.getY() - vp.getHeight() / 2);
                vp.setViewPosition(new Point(0, y));
            }
        } catch (BadLocationException ignored) {
            // Zeile außerhalb des Textes: nichts markieren
        }
    }

    // ---------------------------------------------------------- Aktionen

    private Entry currentEntry() {
        return InvoiceSelection.current(fileList);
    }

    private void selectAllChecked() {
        InvoiceSelection.selectChecked(fileList, entry -> !entry.pending());
    }

    private void updateBatchActions() {
        selectAllButton.setEnabled(java.util.Collections.list(entries.elements()).stream().anyMatch(e -> !e.pending()));
        List<Entry> selected = fileList.getSelectedValuesList();
        batchButton.setEnabled(!batchBusy && !selected.isEmpty() && selected.stream().noneMatch(entry -> entry.pending()));
        batchButton.setToolTipText(selected.size() + " ausgewählt · Prüfbericht (HTML) und Vorschau (PDF)");
    }

    private Path chooseOutputDirectory() {
        File initial = lastDir.isDirectory() ? lastDir : new File(System.getProperty("user.home"));
        JFileChooser chooser = new JFileChooser(initial.getParentFile() == null ? initial : initial.getParentFile());
        chooser.setDialogTitle("Zielordner für die Sammelausgabe");
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setApproveButtonText("Auswählen");
        chooser.setSelectedFile(initial);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return null;
        File directory = chooser.getSelectedFile();
        lastDir = directory;
        return directory.toPath();
    }

    private void exportSelected() {
        if (!batchButton.isEnabled()) return;
        List<BatchExport.Item> selected = fileList.getSelectedValuesList().stream()
                .map(e -> new BatchExport.Item(e.file, e.result, e.preview, e.error, e.previewError)).toList();
        BatchExportRequest.choose(selected, this::chooseOutputDirectory).ifPresent(request -> {
            batchBusy = true;
            updateBatchActions();
            statusLabel.setText("Sammelausgabe wird erzeugt …");
            new SwingWorker<BatchExport.Summary, String>() {
                @Override
                protected BatchExport.Summary doInBackground() throws Exception {
                    return BatchExport.write(request.items(), request.directory(), versions, text -> publish(text));
                }

                @Override
                protected void process(List<String> messages) {
                    statusLabel.setText(messages.get(messages.size() - 1));
                }

                @Override
                protected void done() {
                    batchBusy = false;
                    updateBatchActions();
                    try {
                        BatchExport.Summary summary = get();
                        showBatchSummary(summary, request.directory());
                    } catch (Exception e) {
                        Throwable cause = e.getCause() == null ? e : e.getCause();
                        showBatchSummary(new BatchExport.Summary(request.items().size(), 0,
                                request.items().stream().map(item -> new BatchExport.Failure(item.file().getFileName().toString(),
                                        "Zielordner konnte nicht verarbeitet werden: " + cause.getMessage())).toList(), List.of()), request.directory());
                    }
                }
            }.execute();
        });
    }

    private void showBatchSummary(BatchExport.Summary summary, Path directory) {
        statusLabel.setText("Sammelausgabe: " + summary.successful() + " erfolgreich, " + summary.failed() + " fehlgeschlagen / unvollständig");
        JTextArea text = new JTextArea(summary.message() + "\n\nZielordner: " + directory, 14, 65);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setCaretPosition(0);
        JOptionPane.showMessageDialog(this, new JScrollPane(text), "Sammelausgabe",
                summary.failed() == 0 ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
    }

    private void exportReport() {
        Entry entry = currentEntry();
        if (entry == null || entry.result == null) {
            return;
        }
        String base = entry.file.getFileName().toString().replaceFirst("\\.[^.]+$", "");
        File target = chooseReportFile(base + "-Pruefbericht.pdf");
        if (target == null) {
            return;
        }
        ValidationResult result = entry.result;
        boolean pdf = ReportFormat.of(target.getName()) == ReportFormat.PDF;
        statusLabel.setText("Prüfbericht wird erzeugt …");
        exportButton.setEnabled(false);
        // FOP braucht beim ersten Aufruf einige Sekunden: nicht auf dem Oberflächen-Thread
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                if (pdf) {
                    PdfReport.write(result, versions, target.toPath());
                } else {
                    Files.writeString(target.toPath(), HtmlReport.build(result, versions), StandardCharsets.UTF_8);
                }
                return null;
            }

            @Override
            protected void done() {
                Entry current = currentEntry();
                exportButton.setEnabled(current != null && current.result != null);
                try {
                    get();
                    statusLabel.setText("Prüfbericht gespeichert: " + target);
                    if (JOptionPane.showConfirmDialog(MainWindow.this, "Prüfbericht gespeichert. Jetzt öffnen?", "Prüfbericht",
                            JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION && Desktop.isDesktopSupported()) {
                        if (pdf) {
                            Desktop.getDesktop().open(target);
                        } else {
                            Desktop.getDesktop().browse(target.toURI());
                        }
                    }
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    statusLabel.setText("Prüfbericht konnte nicht gespeichert werden");
                    error("Der Prüfbericht konnte nicht gespeichert werden:\n" + cause.getMessage());
                }
            }
        }.execute();
    }

    private void exportPdf() {
        Entry entry = currentEntry();
        if (entry == null || entry.preview == null) {
            return;
        }
        String base = entry.file.getFileName().toString().replaceFirst("\\.[^.]+$", "");
        File target = chooseSaveFile(base + "-Vorschau.pdf");
        if (target == null) {
            return;
        }
        InvoiceView view = entry.preview;
        String fileName = entry.file.getFileName().toString();
        statusLabel.setText("PDF wird erzeugt …");
        pdfButton.setEnabled(false);
        // FOP braucht beim ersten Aufruf einige Sekunden: nicht auf dem Oberflächen-Thread
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                PreviewPdf.write(view, fileName, AppInfo.NAME + " " + versions.app(), target.toPath());
                return null;
            }

            @Override
            protected void done() {
                Entry current = currentEntry();
                pdfButton.setEnabled(current != null && current.preview != null);
                try {
                    get();
                    statusLabel.setText("PDF gespeichert: " + target);
                    if (JOptionPane.showConfirmDialog(MainWindow.this, "PDF gespeichert. Jetzt öffnen?", "Rechnungsvorschau",
                            JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION && Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().open(target);
                    }
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    statusLabel.setText("PDF konnte nicht erzeugt werden");
                    error("Das PDF konnte nicht erzeugt werden:\n" + cause.getMessage());
                }
            }
        }.execute();
    }

    private void saveXml() {
        Entry entry = currentEntry();
        if (entry == null || entry.xmlRaw == null) {
            return;
        }
        String base = entry.file.getFileName().toString().replaceFirst("\\.[^.]+$", "");
        File target = chooseSaveFile(base + ".xml");
        if (target == null) {
            return;
        }
        try {
            Files.write(target.toPath(), entry.xmlRaw);
            statusLabel.setText("XML gespeichert: " + target);
        } catch (IOException e) {
            error("XML konnte nicht gespeichert werden:\n" + e.getMessage());
        }
    }

    private File chooseSaveFile(String suggestedName) {
        JFileChooser fc = new JFileChooser(lastDir);
        fc.setSelectedFile(new File(lastDir, suggestedName));
        return showSaveDialog(fc, f -> f);
    }

    /** Speichern-Dialog mit den Dateitypen PDF (vorausgewählt) und HTML. */
    private File chooseReportFile(String suggestedName) {
        JFileChooser fc = new JFileChooser(lastDir);
        Map<FileFilter, ReportFormat> formats = new LinkedHashMap<>();
        for (ReportFormat f : ReportFormat.values()) {
            formats.put(f.filter(), f);
        }
        fc.setAcceptAllFileFilterUsed(false);
        formats.keySet().forEach(fc::addChoosableFileFilter);
        fc.setFileFilter(formats.keySet().iterator().next());
        fc.setSelectedFile(new File(lastDir, suggestedName));
        fc.addPropertyChangeListener(JFileChooser.FILE_FILTER_CHANGED_PROPERTY, e -> {
            // Der Wechsel verwirft die Auswahl; den eingetippten Namen kennt nur noch das Textfeld
            String typed = fc.getUI() instanceof BasicFileChooserUI ui ? ui.getFileName() : null;
            String name = new File(typed == null || typed.isBlank() ? suggestedName : typed).getName();
            SwingUtilities.invokeLater(() ->
                    fc.setSelectedFile(new File(fc.getCurrentDirectory(), formats.get(fc.getFileFilter()).rename(name))));
        });
        return showSaveDialog(fc, f -> formats.get(fc.getFileFilter()).complete(f));
    }

    private File showSaveDialog(JFileChooser fc, UnaryOperator<File> complete) {
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        lastDir = fc.getCurrentDirectory();
        File f = complete.apply(fc.getSelectedFile());
        if (f.exists() && JOptionPane.showConfirmDialog(this, f.getName() + " existiert bereits. Überschreiben?",
                "Speichern", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return null;
        }
        return f;
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this, message, AppInfo.NAME, JOptionPane.ERROR_MESSAGE);
    }

    // ------------------------------------------------------- Drag & Drop

    private void installDropTargets(JComponent... components) {
        DropTargetAdapter adapter = new DropTargetAdapter() {
            @Override
            public void dragEnter(DropTargetDragEvent e) {
                if (e.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    e.acceptDrag(DnDConstants.ACTION_COPY);
                } else {
                    e.rejectDrag();
                }
            }

            @Override
            @SuppressWarnings("unchecked")
            public void drop(DropTargetDropEvent e) {
                try {
                    if (!e.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                        e.rejectDrop();
                        return;
                    }
                    e.acceptDrop(DnDConstants.ACTION_COPY);
                    List<File> files = (List<File>) e.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    e.dropComplete(true);
                    addFiles(files);
                } catch (Exception ex) {
                    e.dropComplete(false);
                }
            }
        };
        for (JComponent c : components) {
            new DropTarget(c, DnDConstants.ACTION_COPY, adapter, true);
        }
    }

    // ------------------------------------------------------- Renderer

    private static final class FileCellRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
            Entry e = (Entry) value;
            String mark;
            Color color;
            if (e.pending()) {
                mark = "…";
                color = GRAY;
            } else if (e.error != null) {
                mark = "!";
                color = ORANGE;
            } else if (e.result.valid()) {
                mark = "✔";
                color = GREEN;
            } else {
                mark = "✖";
                color = RED;
            }
            JLabel l = (JLabel) super.getListCellRendererComponent(list, mark + "  " + e.file.getFileName(), index, selected, focus);
            if (!selected) {
                l.setForeground(color);
            }
            l.setToolTipText(e.file.toString());
            return l;
        }
    }

    private static final class SeverityRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int col) {
            Finding f = (Finding) value;
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, FindingsTableModel.severityLabel(f), selected, focus, row, col);
            if (!selected) {
                l.setForeground(switch (f.severity()) {
                    case ERROR, FATAL -> RED;
                    case WARNING -> ORANGE;
                    case INFO -> BLUE;
                });
            }
            l.setFont(l.getFont().deriveFont(Font.BOLD));
            return l;
        }
    }

    // ---------------------------------------------------------- Start

    public static void start(AppPaths paths, List<File> initialFiles) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Standard-Look-and-Feel genügt
            }
            MainWindow w = new MainWindow(paths);
            w.setVisible(true);
            if (!initialFiles.isEmpty()) {
                w.addFiles(initialFiles);
            }
        });
    }
}
