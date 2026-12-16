package dev.pomforge.app;

import dev.pomforge.ai.AiProvider;
import dev.pomforge.ai.AnthropicProvider;
import dev.pomforge.ai.OfflineProvider;
import dev.pomforge.ai.OpenAiCompatibleProvider;
import dev.pomforge.model.PageElement;
import dev.pomforge.model.TargetLanguage;
import dev.pomforge.model.ValidatedLocator;
import dev.pomforge.pipeline.GenerationRequest;
import dev.pomforge.pipeline.GenerationResult;
import dev.pomforge.pipeline.OutputWriter;
import dev.pomforge.pipeline.Pipeline;
import dev.pomforge.pipeline.ReportWriter;
import dev.pomforge.verify.CheckResult;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultCellEditor;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JRadioButton;
import javax.swing.ButtonGroup;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The POMForge window: set up a run on the left, review elements, code and report on the right. */
public class MainWindow extends JFrame {
    private final AppSettings settings = AppSettings.load();
    private final Map<String, String> aiCache = AppSettings.loadCache();
    /** Held in memory only. Never written to disk. */
    private char[] claudeKey = new char[0];
    private char[] localKey = new char[0];

    private final JRadioButton urlMode = new JRadioButton("Live page", true);
    private final JRadioButton htmlMode = new JRadioButton("Saved HTML file");
    private final JTextField urlField = new JTextField("https://");
    private final JTextField htmlField = new JTextField();
    private final JTextField authField = new JTextField();
    private final JComboBox<TargetLanguage> languageBox = new JComboBox<>(TargetLanguage.values());
    private final DefaultListModel<Path> samples = new DefaultListModel<>();
    private final JTextField projectField = new JTextField();
    private final JTextField outputField = new JTextField();
    private final JTextField classField = new JTextField();
    private final JComboBox<String> providerBox = new JComboBox<>(new String[]{"Offline (no AI)", "Claude", "Local or OpenAI-compatible"});
    private final JCheckBox statesBox = new JCheckBox("Open tabs, menus and accordions to find hidden elements");
    private final JSpinner reloadsSpin = new JSpinner(new SpinnerNumberModel(2, 0, 5, 1));
    private final JSpinner thresholdSpin = new JSpinner(new SpinnerNumberModel(70, 0, 100, 5));
    private final JCheckBox gitBox = new JCheckBox("Save on a new Git branch");
    private final JButton generateButton = new JButton("Generate page object");

    private final ScreenshotView shot = new ScreenshotView();
    private final ElementTableModel tableModel = new ElementTableModel();
    private final JTable table = new JTable(tableModel);
    private final JTabbedPane codeTabs = new JTabbedPane();
    private final JTextArea reportArea = mono();
    private final JTextArea logArea = mono();
    private final JLabel statusLabel = new JLabel("Ready");
    private final JLabel summaryLabel = new JLabel(" ");
    private final JProgressBar progress = new JProgressBar();
    private final JButton applyButton = new JButton("Apply review changes");
    private final JButton saveButton = new JButton("Save files");
    private final JTabbedPane rightTabs = new JTabbedPane();

    private Pipeline pipeline;
    private GenerationResult result;
    private boolean dirty;

    public MainWindow(String version) {
        super("POMForge " + version);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                exit();
            }
        });
        setJMenuBar(menu(version));
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(setupPanel()), rightPanel());
        split.setDividerLocation(470);
        getContentPane().add(split, BorderLayout.CENTER);
        getContentPane().add(statusBar(), BorderLayout.SOUTH);
        loadSettings();
        setSize(new Dimension(1400, 900));
        setLocationRelativeTo(null);
    }

    // ------------------------------------------------------------------ layout

    private JMenuBar menu(String version) {
        JMenuBar bar = new JMenuBar();
        JMenu file = new JMenu("File");
        JMenuItem ai = new JMenuItem("AI settings...");
        ai.addActionListener(e -> showAiSettings());
        JMenuItem clear = new JMenuItem("Clear local data (settings and AI cache)");
        clear.addActionListener(e -> clearData());
        JMenuItem quit = new JMenuItem("Exit");
        quit.addActionListener(e -> exit());
        JMenuItem check = new JMenuItem("Check an existing page object against this page...");
        check.addActionListener(e -> checkExisting());
        file.add(check);
        file.addSeparator();
        file.add(ai);
        file.add(clear);
        file.addSeparator();
        file.add(quit);
        JMenu help = new JMenu("Help");
        JMenuItem about = new JMenuItem("About POMForge");
        about.addActionListener(e -> JOptionPane.showMessageDialog(this,
                "POMForge " + version + "\nGenerates validated Playwright page objects in Java, Python, JavaScript and TypeScript.\n\n"
                        + "Local data folder: " + AppSettings.dataDir() + "\nLicence: Apache 2.0",
                "About POMForge", JOptionPane.INFORMATION_MESSAGE));
        JMenuItem docs = new JMenuItem("Open user guide");
        docs.addActionListener(e -> openLink("https://github.com/rakeshkumarpanda/pomforge#readme"));
        help.add(docs);
        help.add(about);
        bar.add(file);
        bar.add(help);
        return bar;
    }

    /** Panel that follows the scroll pane width, so long hints wrap instead of being cut off. */
    private static final class WidthTrackingPanel extends JPanel implements javax.swing.Scrollable {
        WidthTrackingPanel() {
            super(new GridBagLayout());
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) {
            return r.height - 32;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    private JComponent setupPanel() {
        JPanel p = new WidthTrackingPanel();
        p.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(3, 0, 3, 0);

        p.add(heading("1. Page"), c);
        ButtonGroup g = new ButtonGroup();
        g.add(urlMode);
        g.add(htmlMode);
        JPanel modes = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        modes.add(urlMode);
        modes.add(Box.createHorizontalStrut(12));
        modes.add(htmlMode);
        c.gridy++;
        p.add(modes, c);
        c.gridy++;
        p.add(labeled("Page URL", urlField), c);
        c.gridy++;
        p.add(labeled("Saved HTML", withBrowse(htmlField, false, new FileNameExtensionFilter("HTML", "html", "htm"))), c);
        c.gridy++;
        p.add(labeled("Login state (optional)", withBrowse(authField, false, new FileNameExtensionFilter("Playwright storage state", "json"))), c);
        c.gridy++;
        p.add(hint("A Playwright storageState file for pages behind login. It is read on this computer only."), c);
        urlMode.addActionListener(e -> syncModes());
        htmlMode.addActionListener(e -> syncModes());

        c.gridy++;
        p.add(heading("2. Your framework"), c);
        c.gridy++;
        p.add(labeled("Output language", languageBox), c);
        JList<Path> sampleList = new JList<>(samples);
        sampleList.setVisibleRowCount(3);
        sampleList.setCellRenderer((list, value, index, sel, focus) -> {
            JLabel l = new JLabel(value.getFileName().toString());
            l.setToolTipText(value.toString());
            l.setOpaque(true);
            l.setBackground(sel ? UIManager.getColor("List.selectionBackground") : list.getBackground());
            l.setForeground(sel ? UIManager.getColor("List.selectionForeground") : list.getForeground());
            return l;
        });
        JButton add = new JButton("Add...");
        add.addActionListener(e -> addSamples());
        JButton remove = new JButton("Remove");
        remove.addActionListener(e -> sampleList.getSelectedValuesList().forEach(samples::removeElement));
        JPanel sampleButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        sampleButtons.add(add);
        sampleButtons.add(remove);
        JPanel samplePanel = new JPanel(new BorderLayout(0, 4));
        JScrollPane sampleScroll = new JScrollPane(sampleList);
        sampleScroll.setPreferredSize(new Dimension(200, 72));
        sampleScroll.setMinimumSize(new Dimension(100, 72));
        samplePanel.add(sampleScroll, BorderLayout.CENTER);
        samplePanel.add(sampleButtons, BorderLayout.SOUTH);
        c.gridy++;
        p.add(labeled("Sample page objects", samplePanel), c);
        c.gridy++;
        p.add(hint("Add 2 or 3 of your own page objects. POMForge copies their naming, base class, waits and return types."), c);
        c.gridy++;
        p.add(labeled("Project folder (optional)", withBrowse(projectField, true, null)), c);
        c.gridy++;
        p.add(hint("Used to find your base class and to warn about duplicate page objects."), c);
        c.gridy++;
        p.add(labeled("Class name (optional)", classField), c);

        c.gridy++;
        p.add(heading("3. Output and AI"), c);
        c.gridy++;
        p.add(labeled("Save files to", withBrowse(outputField, true, null)), c);
        JButton aiSettings = new JButton("Settings...");
        aiSettings.addActionListener(e -> showAiSettings());
        JPanel aiRow = new JPanel(new BorderLayout(6, 0));
        aiRow.add(providerBox, BorderLayout.CENTER);
        aiRow.add(aiSettings, BorderLayout.EAST);
        c.gridy++;
        p.add(labeled("AI provider", aiRow), c);
        c.gridy++;
        p.add(hint("Offline mode names elements from their labels. Claude or a local model gives better names. Input values, emails and tokens are masked before anything is sent."), c);

        c.gridy++;
        p.add(heading("4. Checks"), c);
        c.gridy++;
        p.add(statesBox, c);
        JPanel nums = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        nums.add(new JLabel("Reloads for stability check"));
        nums.add(reloadsSpin);
        nums.add(Box.createHorizontalStrut(10));
        nums.add(new JLabel("Review below score"));
        nums.add(thresholdSpin);
        c.gridy++;
        p.add(nums, c);
        c.gridy++;
        p.add(gitBox, c);

        c.gridy++;
        c.insets = new Insets(16, 0, 0, 0);
        generateButton.putClientProperty("JButton.buttonType", "default");
        generateButton.setFont(generateButton.getFont().deriveFont(Font.BOLD, generateButton.getFont().getSize() + 2f));
        generateButton.addActionListener(e -> generate());
        p.add(generateButton, c);
        c.gridy++;
        c.weighty = 1;
        p.add(Box.createVerticalGlue(), c);
        getRootPane().setDefaultButton(generateButton);
        return p;
    }

    private JComponent rightPanel() {
        // Review tab: screenshot on the left, element table on the right
        table.setRowHeight(26);
        table.setAutoCreateRowSorter(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(ElementTableModel.INCLUDE).setMaxWidth(45);
        table.getColumnModel().getColumn(ElementTableModel.SCORE).setMaxWidth(60);
        table.getColumnModel().getColumn(ElementTableModel.KIND).setPreferredWidth(80);
        table.getColumnModel().getColumn(ElementTableModel.NAME).setPreferredWidth(170);
        table.getColumnModel().getColumn(ElementTableModel.LOCATOR).setPreferredWidth(320);
        table.getColumnModel().getColumn(ElementTableModel.NOTES).setPreferredWidth(260);
        JComboBox<ValidatedLocator> locatorEditor = new JComboBox<>();
        table.getColumnModel().getColumn(ElementTableModel.LOCATOR).setCellEditor(new DefaultCellEditor(locatorEditor) {
            @Override
            public Component getTableCellEditorComponent(JTable t, Object value, boolean isSelected, int row, int column) {
                PageElement e = tableModel.row(row);
                locatorEditor.setModel(new DefaultComboBoxModel<>(ElementTableModel.passing(e).toArray(new ValidatedLocator[0])));
                locatorEditor.setSelectedItem(e.primary);
                return super.getTableCellEditorComponent(t, value, isSelected, row, column);
            }
        });
        locatorEditor.setRenderer((list, value, index, sel, focus) -> {
            JLabel l = new JLabel(value == null ? "" : value.spec.display() + "   (" + value.confidence + ")");
            l.setOpaque(true);
            l.setBackground(sel ? UIManager.getColor("List.selectionBackground") : list.getBackground());
            l.setForeground(sel ? UIManager.getColor("List.selectionForeground") : list.getForeground());
            return l;
        });
        DefaultTableCellRenderer rowColors = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
                Object shown = value instanceof ValidatedLocator v ? v.spec.display() : value;
                Component comp = super.getTableCellRendererComponent(t, shown, sel, focus, row, col);
                PageElement e = tableModel.row(row);
                if (!sel) {
                    if (e.primary == null || !e.primary.passes()) comp.setForeground(Color.GRAY);
                    else if (e.confidence() < (Integer) thresholdSpin.getValue()) comp.setForeground(new Color(200, 110, 0));
                    else if (e.conditional) comp.setForeground(new Color(40, 110, 210));
                    else comp.setForeground(t.getForeground());
                }
                if (value instanceof ValidatedLocator v) setToolTipText(v.spec.display() + (v.notes.isEmpty() ? "" : "  " + String.join(", ", v.notes)));
                else setToolTipText(value == null ? null : value.toString());
                return comp;
            }
        };
        for (int col : new int[]{ElementTableModel.NAME, ElementTableModel.KIND, ElementTableModel.LOCATOR, ElementTableModel.SCORE, ElementTableModel.NOTES}) {
            table.getColumnModel().getColumn(col).setCellRenderer(rowColors);
        }
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && table.getSelectedRow() >= 0) shot.setSelected(tableModel.row(table.getSelectedRow()));
        });
        shot.setOnSelect(el -> {
            int i = tableModel.indexOf(el);
            if (i >= 0) {
                table.setRowSelectionInterval(i, i);
                table.scrollRectToVisible(table.getCellRect(i, 0, true));
            }
        });
        tableModel.setOnEdit(() -> {
            dirty = true;
            applyButton.setEnabled(true);
            shot.repaint();
        });

        JPanel shotPanel = new JPanel(new BorderLayout());
        JPanel zoom = new JPanel();
        zoom.setLayout(new BoxLayout(zoom, BoxLayout.Y_AXIS));
        JPanel zoomRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        JPanel legendRow = new JPanel(new java.awt.GridLayout(2, 2, 6, 0));
        zoomRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        legendRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        zoom.add(zoomRow);
        zoom.add(legendRow);
        JButton minus = new JButton("-");
        JButton plus = new JButton("+");
        minus.addActionListener(e -> shot.setScale(shot.getScale() - 0.1));
        plus.addActionListener(e -> shot.setScale(shot.getScale() + 0.1));
        JButton fit = new JButton("Fit");
        fit.addActionListener(e -> shot.fitWidth());
        zoomRow.add(new JLabel("Zoom"));
        zoomRow.add(minus);
        zoomRow.add(plus);
        zoomRow.add(fit);
        legendRow.add(legend(new Color(30, 160, 80), "verified"));
        legendRow.add(legend(new Color(230, 140, 0), "needs review"));
        legendRow.add(legend(new Color(40, 120, 220), "conditional"));
        legendRow.add(legend(new Color(150, 150, 150), "left out"));
        shotPanel.add(zoom, BorderLayout.NORTH);
        shotPanel.add(new JScrollPane(shot), BorderLayout.CENTER);

        JPanel tablePanel = new JPanel(new BorderLayout(0, 4));
        tablePanel.add(summaryLabel, BorderLayout.NORTH);
        tablePanel.add(new JScrollPane(table), BorderLayout.CENTER);
        JLabel tip = new JLabel("Untick to leave an element out. Double-click a name to rename it, or a locator to pick another verified one.");
        tip.setFont(tip.getFont().deriveFont(Font.ITALIC));
        tablePanel.add(tip, BorderLayout.SOUTH);

        JSplitPane review = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, shotPanel, tablePanel);
        review.setResizeWeight(0.45);

        rightTabs.addTab("Review", review);
        rightTabs.addTab("Code", codeTabs);
        rightTabs.addTab("Report", new JScrollPane(reportArea));
        rightTabs.addTab("Log", new JScrollPane(logArea));
        return rightTabs;
    }

    private JComponent statusBar() {
        JPanel bar = new JPanel(new BorderLayout(8, 0));
        bar.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        progress.setVisible(false);
        progress.setPreferredSize(new Dimension(160, 16));
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        left.add(progress);
        left.add(statusLabel);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        applyButton.setEnabled(false);
        saveButton.setEnabled(false);
        applyButton.addActionListener(e -> applyReview());
        saveButton.addActionListener(e -> save());
        right.add(applyButton);
        right.add(saveButton);
        bar.add(left, BorderLayout.CENTER);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    // ------------------------------------------------------------------ actions

    private void generate() {
        GenerationRequest req;
        try {
            req = buildRequest();
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Check the setup", JOptionPane.WARNING_MESSAGE);
            return;
        }
        saveSettings();
        setBusy(true, "Working...");
        logArea.setText("");
        rightTabs.setSelectedIndex(3);
        SwingWorker<GenerationResult, String> worker = new SwingWorker<>() {
            @Override
            protected GenerationResult doInBackground() throws Exception {
                if (pipeline == null) pipeline = new Pipeline(this::publishLine, aiCache);
                else pipeline.setLog(this::publishLine);
                return pipeline.run(req);
            }

            private void publishLine(String s) {
                publish(s);
            }

            @Override
            protected void process(List<String> chunks) {
                for (String s : chunks) {
                    logArea.append(s + "\n");
                    statusLabel.setText(s);
                }
            }

            @Override
            protected void done() {
                setBusy(false, "Ready");
                try {
                    result = get();
                    AppSettings.saveCache(aiCache);
                    showResult();
                    rightTabs.setSelectedIndex(0);
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    logArea.append("ERROR: " + cause.getMessage() + "\n");
                    statusLabel.setText("Run failed. See the Log tab.");
                    JOptionPane.showMessageDialog(MainWindow.this, friendly(cause), "Run failed", JOptionPane.ERROR_MESSAGE);
                }
            }
        };
        worker.execute();
    }

    private void applyReview() {
        if (result == null || pipeline == null) return;
        if (table.isEditing()) table.getCellEditor().stopCellEditing();
        setBusy(true, "Regenerating and re-running checks...");
        SwingWorker<Void, Void> w = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                pipeline.regenerate(result, true);
                return null;
            }

            @Override
            protected void done() {
                setBusy(false, "Review changes applied");
                dirty = false;
                showResult();
            }
        };
        w.execute();
    }

    private void save() {
        if (result == null) return;
        if (dirty) {
            int a = JOptionPane.showConfirmDialog(this, "You have review changes that are not applied yet. Apply them first?",
                    "Unapplied changes", JOptionPane.YES_NO_CANCEL_OPTION);
            if (a == JOptionPane.CANCEL_OPTION || a == JOptionPane.CLOSED_OPTION) return;
            if (a == JOptionPane.YES_OPTION) {
                applyReview();
                return;
            }
        }
        String out = outputField.getText().trim();
        if (out.isEmpty()) {
            JFileChooser fc = new JFileChooser();
            fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            out = fc.getSelectedFile().getAbsolutePath();
            outputField.setText(out);
        }
        boolean failed = result.checks.stream().anyMatch(c -> c.status == CheckResult.Status.FAILED && !c.gate.equals("Duplicates"));
        if (failed && JOptionPane.showConfirmDialog(this, "Some quality gates failed. Save anyway?", "Gates failed",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try {
            List<Path> files = OutputWriter.write(result, Path.of(out), (Integer) thresholdSpin.getValue(), gitBox.isSelected());
            saveSettings();
            StringBuilder sb = new StringBuilder("Saved:\n");
            files.forEach(f -> sb.append(f.getFileName()).append('\n'));
            int open = JOptionPane.showOptionDialog(this, sb.toString(), "Files saved", JOptionPane.DEFAULT_OPTION,
                    JOptionPane.INFORMATION_MESSAGE, null, new String[]{"Open folder", "Close"}, "Close");
            if (open == 0 && Desktop.isDesktopSupported()) Desktop.getDesktop().open(new File(out));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Could not save: " + ex.getMessage(), "Save failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    private GenerationRequest buildRequest() {
        GenerationRequest r = new GenerationRequest();
        if (urlMode.isSelected()) {
            String url = urlField.getText().trim();
            if (!url.matches("(?i)https?://.+|file:.+")) throw new IllegalArgumentException("Enter a page URL that starts with http:// or https://");
            r.url = url;
        } else {
            Path html = Path.of(htmlField.getText().trim());
            if (!Files.isRegularFile(html)) throw new IllegalArgumentException("Choose a saved HTML file");
            try {
                r.savedHtml = Files.readString(html);
            } catch (Exception e) {
                throw new IllegalArgumentException("The HTML file could not be read: " + e.getMessage());
            }
            r.url = html.toUri().toString();
        }
        if (!authField.getText().isBlank()) {
            Path a = Path.of(authField.getText().trim());
            if (!Files.isRegularFile(a)) throw new IllegalArgumentException("The login state file does not exist");
            r.storageState = a;
        }
        r.language = (TargetLanguage) languageBox.getSelectedItem();
        for (int i = 0; i < samples.size(); i++) r.samples.add(samples.get(i));
        if (!projectField.getText().isBlank()) r.projectRoot = Path.of(projectField.getText().trim());
        r.className = classField.getText().trim();
        r.captureStates = statesBox.isSelected();
        r.reloads = (Integer) reloadsSpin.getValue();
        r.reviewThreshold = (Integer) thresholdSpin.getValue();
        r.testIdAttribute = settings.testIdAttribute;
        r.provider = provider();
        return r;
    }

    private AiProvider provider() {
        return switch (providerBox.getSelectedIndex()) {
            case 1 -> {
                String key = new String(claudeKey);
                if (key.isBlank() && System.getenv("ANTHROPIC_API_KEY") == null) {
                    throw new IllegalArgumentException("Claude needs an API key. Open AI settings and paste it there. It is kept in memory only.");
                }
                yield new AnthropicProvider(key, settings.claudeModel);
            }
            case 2 -> new OpenAiCompatibleProvider(settings.localBaseUrl, new String(localKey), settings.localModel, settings.localSendImage);
            default -> new OfflineProvider();
        };
    }

    private void showResult() {
        GenerationResult r = result;
        int threshold = (Integer) thresholdSpin.getValue();
        tableModel.setRows(r.elements, r.model.lang());
        shot.setData(r.capture.screenshotPng, r.elements, threshold);
        long verified = r.verifiedCount();
        long review = r.model.elements.stream().filter(e -> e.confidence() < threshold).count();
        String gates = r.checks.stream().map(c -> c.gate + " " + c.status.name().toLowerCase(Locale.ROOT)).reduce((a, b) -> a + ", " + b).orElse("");
        summaryLabel.setText("<html><b>" + r.model.className + "</b>: " + r.model.elements.size() + " elements in the page object, "
                + verified + " verified, " + review + " to review. Gates: " + gates + ". Cost $"
                + String.format(Locale.ROOT, "%.4f", r.costUsd) + ".</html>");
        codeTabs.removeAll();
        for (var f : r.files.entrySet()) {
            JTextArea area = mono();
            area.setText(f.getValue());
            area.setCaretPosition(0);
            JButton copy = new JButton("Copy");
            copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(f.getValue()), null));
            JPanel panel = new JPanel(new BorderLayout());
            JPanel top = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            top.add(copy);
            panel.add(top, BorderLayout.NORTH);
            panel.add(new JScrollPane(area), BorderLayout.CENTER);
            codeTabs.addTab(f.getKey(), panel);
        }
        reportArea.setText(ReportWriter.markdown(r, threshold));
        reportArea.setCaretPosition(0);
        applyButton.setEnabled(false);
        saveButton.setEnabled(true);
        statusLabel.setText("Done in " + String.format(Locale.ROOT, "%.1f", r.totalMs() / 1000.0) + " s. Review the elements, then save.");
    }

    private void setBusy(boolean busy, String text) {
        progress.setIndeterminate(busy);
        progress.setVisible(busy);
        generateButton.setEnabled(!busy);
        saveButton.setEnabled(!busy && result != null);
        applyButton.setEnabled(!busy && dirty);
        statusLabel.setText(text);
    }

    private void addSamples() {
        JFileChooser fc = new JFileChooser();
        fc.setMultiSelectionEnabled(true);
        fc.setFileFilter(new FileNameExtensionFilter("Page objects (.java, .py, .js, .ts)", "java", "py", "js", "ts", "mjs", "cjs"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        for (File f : fc.getSelectedFiles()) {
            Path p = f.toPath();
            if (!samples.contains(p)) samples.addElement(p);
            TargetLanguage l = TargetLanguage.fromFileName(f.getName());
            if (l != null) languageBox.setSelectedItem(l);
        }
    }

    private void checkExisting() {
        if (result == null || pipeline == null || progress.isVisible()) {
            JOptionPane.showMessageDialog(this, "Generate from the page first. The check runs your existing page object against that page.",
                    "Check existing page object", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("Page objects (.java, .py, .js, .ts)", "java", "py", "js", "ts", "mjs", "cjs"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path file = fc.getSelectedFile().toPath();
        TargetLanguage lang = TargetLanguage.fromFileName(file.getFileName().toString());
        if (lang == null) lang = (TargetLanguage) languageBox.getSelectedItem();
        final TargetLanguage language = lang;
        setBusy(true, "Checking " + file.getFileName() + "...");
        SwingWorker<dev.pomforge.maintain.DiffChecker.Result, Void> w = new SwingWorker<>() {
            @Override
            protected dev.pomforge.maintain.DiffChecker.Result doInBackground() throws Exception {
                return pipeline.checkExisting(result, java.nio.file.Files.readString(file), language);
            }

            @Override
            protected void done() {
                setBusy(false, "Check finished");
                try {
                    var r = get();
                    if (r == null) return;
                    reportArea.setText(r.report);
                    reportArea.setCaretPosition(0);
                    rightTabs.setSelectedIndex(2);
                    long broken = r.findings.stream().filter(f -> !f.ok).count();
                    if (broken > 0 && !r.fixedSource.isEmpty()) {
                        int a = JOptionPane.showConfirmDialog(MainWindow.this, broken + " locator(s) no longer match one element. "
                                        + "Save a fixed copy next to the original? The original file is not changed.",
                                "Check existing page object", JOptionPane.YES_NO_OPTION);
                        if (a == JOptionPane.YES_OPTION) {
                            String name = file.getFileName().toString();
                            int dot = name.lastIndexOf('.');
                            Path out = file.resolveSibling(name.substring(0, dot) + ".fixed" + name.substring(dot));
                            java.nio.file.Files.writeString(out, r.fixedSource);
                            statusLabel.setText("Saved " + out);
                        }
                    }
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(MainWindow.this, "The check failed: " + ex.getMessage(), "Check existing page object", JOptionPane.ERROR_MESSAGE);
                }
            }
        };
        w.execute();
    }

    private void showAiSettings() {
        JTextField model = new JTextField(settings.claudeModel);
        javax.swing.JPasswordField key = new javax.swing.JPasswordField(new String(claudeKey));
        JTextField baseUrl = new JTextField(settings.localBaseUrl);
        JTextField localModel = new JTextField(settings.localModel);
        javax.swing.JPasswordField lkey = new javax.swing.JPasswordField(new String(localKey));
        JCheckBox image = new JCheckBox("Send the masked screenshot (needs a vision model)", settings.localSendImage);
        JTextField testId = new JTextField(settings.testIdAttribute);
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.add(heading("Claude"));
        p.add(labeled("Model", model));
        p.add(labeled("API key (kept in memory, never saved)", key));
        p.add(Box.createVerticalStrut(8));
        p.add(heading("Local or OpenAI-compatible server"));
        p.add(labeled("Base URL, for example http://localhost:11434/v1 for Ollama", baseUrl));
        p.add(labeled("Model", localModel));
        p.add(labeled("API key if the server needs one (memory only)", lkey));
        p.add(image);
        p.add(Box.createVerticalStrut(8));
        p.add(heading("Locators"));
        p.add(labeled("Test id attribute", testId));
        if (JOptionPane.showConfirmDialog(this, p, "AI settings", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            settings.claudeModel = model.getText().trim().isEmpty() ? AnthropicProvider.DEFAULT_MODEL : model.getText().trim();
            claudeKey = key.getPassword();
            settings.localBaseUrl = baseUrl.getText().trim();
            settings.localModel = localModel.getText().trim();
            localKey = lkey.getPassword();
            settings.localSendImage = image.isSelected();
            settings.testIdAttribute = testId.getText().trim().isEmpty() ? "data-testid" : testId.getText().trim();
            saveSettings();
        }
    }

    private void clearData() {
        if (JOptionPane.showConfirmDialog(this, "Delete saved settings and the AI cache from " + AppSettings.dataDir() + "?",
                "Clear local data", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try {
            AppSettings.clearAll();
            aiCache.clear();
            statusLabel.setText("Local data cleared");
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Could not clear: " + e.getMessage());
        }
    }

    private void exit() {
        saveSettings();
        if (pipeline != null) {
            try {
                pipeline.close();
            } catch (RuntimeException ignored) {
                // closing anyway
            }
        }
        dispose();
        System.exit(0);
    }

    private void loadSettings() {
        providerBox.setSelectedIndex(switch (settings.provider) {
            case "claude" -> 1;
            case "local" -> 2;
            default -> 0;
        });
        try {
            languageBox.setSelectedItem(TargetLanguage.valueOf(settings.language));
        } catch (IllegalArgumentException ignored) {
            languageBox.setSelectedItem(TargetLanguage.JAVA);
        }
        outputField.setText(settings.outputDir);
        projectField.setText(settings.projectDir);
        reloadsSpin.setValue(settings.reloads);
        thresholdSpin.setValue(settings.threshold);
        statesBox.setSelected(settings.captureStates);
        gitBox.setSelected(settings.gitBranch);
        syncModes();
    }

    private void saveSettings() {
        settings.provider = switch (providerBox.getSelectedIndex()) {
            case 1 -> "claude";
            case 2 -> "local";
            default -> "offline";
        };
        settings.language = ((TargetLanguage) languageBox.getSelectedItem()).name();
        settings.outputDir = outputField.getText().trim();
        settings.projectDir = projectField.getText().trim();
        settings.reloads = (Integer) reloadsSpin.getValue();
        settings.threshold = (Integer) thresholdSpin.getValue();
        settings.captureStates = statesBox.isSelected();
        settings.gitBranch = gitBox.isSelected();
        settings.save();
    }

    private void syncModes() {
        urlField.setEnabled(urlMode.isSelected());
        htmlField.setEnabled(htmlMode.isSelected());
    }

    // ------------------------------------------------------------------ helpers

    static String friendly(Throwable t) {
        String m = String.valueOf(t.getMessage());
        if (m.contains("ERR_NAME_NOT_RESOLVED") || m.contains("ERR_CONNECTION")) return "The page could not be opened. Check the URL and your network.\n\n" + firstLine(m);
        if (m.contains("Timeout")) return "The page took too long to load.\n\n" + firstLine(m);
        return firstLine(m);
    }

    private static String firstLine(String m) {
        int i = m.indexOf('\n');
        return i > 0 && i < 300 ? m.substring(0, i) : (m.length() > 600 ? m.substring(0, 600) : m);
    }

    private void openLink(String url) {
        try {
            Desktop.getDesktop().browse(java.net.URI.create(url));
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, url);
        }
    }

    private static JTextArea mono() {
        JTextArea a = new JTextArea();
        a.setEditable(false);
        a.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        a.setTabSize(4);
        return a;
    }

    private static JLabel heading(String s) {
        JLabel l = new JLabel(s);
        l.setFont(l.getFont().deriveFont(Font.BOLD, l.getFont().getSize() + 2f));
        l.setBorder(BorderFactory.createEmptyBorder(10, 0, 2, 0));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private static JLabel hint(String s) {
        JLabel l = new JLabel("<html>" + s + "</html>");
        l.setPreferredSize(new Dimension(300, l.getPreferredSize().height * Math.max(1, s.length() / 52 + 1)));
        l.setForeground(UIManager.getColor("Label.disabledForeground"));
        return l;
    }

    private static JPanel labeled(String label, JComponent field) {
        JPanel p = new JPanel(new BorderLayout(0, 2)) {
            @Override
            public Dimension getMinimumSize() {
                return new Dimension(100, getPreferredSize().height);
            }
        };
        p.add(new JLabel(label), BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    private static JLabel legend(Color c, String text) {
        JLabel l = new JLabel("■ " + text);
        l.setForeground(c);
        return l;
    }

    private JPanel withBrowse(JTextField field, boolean directories, FileNameExtensionFilter filter) {
        JButton b = new JButton("Browse...");
        b.addActionListener(e -> {
            JFileChooser fc = new JFileChooser(field.getText().isBlank() ? null : new File(field.getText()));
            fc.setFileSelectionMode(directories ? JFileChooser.DIRECTORIES_ONLY : JFileChooser.FILES_ONLY);
            if (filter != null) fc.setFileFilter(filter);
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) field.setText(fc.getSelectedFile().getAbsolutePath());
        });
        JPanel p = new JPanel(new BorderLayout(6, 0));
        p.add(field, BorderLayout.CENTER);
        p.add(b, BorderLayout.EAST);
        return p;
    }

    /** For tests: fills the setup form and starts a run, as a user would by typing and clicking. */
    void startRunForTest(String url, TargetLanguage lang, List<Path> sampleFiles, Path outDir) {
        urlMode.setSelected(true);
        syncModes();
        urlField.setText(url);
        languageBox.setSelectedItem(lang);
        samples.clear();
        sampleFiles.forEach(samples::addElement);
        outputField.setText(outDir.toString());
        providerBox.setSelectedIndex(0);
        generateButton.doClick();
    }

    /** For tests: the latest result, or null while running. */
    GenerationResult resultForTest() {
        return generateButton.isEnabled() ? result : null;
    }

    JTabbedPane tabsForTest() {
        return rightTabs;
    }

    /** For tests: the list of samples shown in the window. */
    List<Path> sampleList() {
        List<Path> out = new ArrayList<>();
        for (int i = 0; i < samples.size(); i++) out.add(samples.get(i));
        return out;
    }

    static void show(String version) {
        SwingUtilities.invokeLater(() -> new MainWindow(version).setVisible(true));
    }
}
