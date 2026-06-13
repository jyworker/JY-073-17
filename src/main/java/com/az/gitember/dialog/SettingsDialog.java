package com.az.gitember.dialog;

import com.az.gitember.data.Settings;
import com.az.gitember.service.Context;
import com.az.gitember.service.ModelScenario;
import com.az.gitember.service.OllamaManager;
import com.az.gitember.service.OllamaModelConfig;
import com.az.gitember.service.OllamaMultiModelManager;
import com.az.gitember.ui.SyntaxStyleUtil;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.az.gitember.ui.misc.Util;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.awt.event.ItemListener;
import java.util.*;
import java.util.List;

public class SettingsDialog extends JDialog {

    private final JComboBox<String> themeCombo;
    private final JSpinner          fontSizeSpinner;
    private final JTextArea         ignoreExtArea;

    private final JCheckBox         leakDetectorCheck;
    private final JCheckBox         branchCompareDescCheck;
    private final JCheckBox         codeReviewCheck;

    private JTable                   modelTable;
    private ModelTableModel          modelTableModel;
    private final Map<ModelScenario, JComboBox<String>> scenarioBindCombos = new EnumMap<>(ModelScenario.class);

    private final Map<String, OllamaModelConfig> workingConfigs = new LinkedHashMap<>();
    private final Map<ModelScenario, String> workingBindings = new EnumMap<>(ModelScenario.class);

    public SettingsDialog(Frame owner) {
        super(owner, "Settings", true);
        setSize(640, 520);
        setLocationRelativeTo(owner);
        setResizable(true);

        Settings settings = Context.getSettings();
        String currentTheme = settings != null && "dark".equalsIgnoreCase(settings.getTheme()) ? "Dark" : "Light";
        int currentFontSize = settings != null ? settings.getFontSize() : 13;
        if (currentFontSize <= 0) currentFontSize = 13;
        boolean currentLeakDetector = settings == null || !Boolean.FALSE.equals(settings.getEnableLeakDetector());
        boolean currentBranchCompareDesc = settings != null && Boolean.TRUE.equals(settings.getEnableBranchCompareDescription());
        boolean currentCodeReview = settings != null && Boolean.TRUE.equals(settings.getEnableCodeReview());

        // ── Load multi-model working copies ─────────────────────────────────
        OllamaMultiModelManager mmm = OllamaMultiModelManager.getInstance();
        for (Map.Entry<String, OllamaModelConfig> e : mmm.getAllModelConfigs().entrySet()) {
            workingConfigs.put(e.getKey(), copyConfig(e.getValue()));
        }
        for (ModelScenario sc : ModelScenario.values()) {
            workingBindings.put(sc, mmm.getBoundConfigId(sc));
        }

        // ── Common settings ─────────────────────────────────────────────────
        String currentIgnore = settings != null
                ? String.join(", ", settings.getIgnoreCompareFiles())
                : String.join(", ", Settings.DEFAULT_IGNORE_COMPARE_FILES);
        ignoreExtArea = new JTextArea(currentIgnore, 3, 30);
        ignoreExtArea.setLineWrap(true);
        ignoreExtArea.setWrapStyleWord(true);
        ignoreExtArea.setFont(ignoreExtArea.getFont().deriveFont(Font.PLAIN, SyntaxStyleUtil.monoFont().getSize()-2));

        themeCombo = new JComboBox<>(new String[]{"Light", "Dark"});
        themeCombo.setSelectedItem(currentTheme);
        fontSizeSpinner = new JSpinner(new SpinnerNumberModel(currentFontSize, 8, 36, 1));

        leakDetectorCheck = new JCheckBox("", currentLeakDetector);
        leakDetectorCheck.setToolTipText("Scan staged files for secrets words before each commit");
        branchCompareDescCheck = new JCheckBox("", currentBranchCompareDesc);
        branchCompareDescCheck.setToolTipText("Show AI descriptions when comparing branches");
        codeReviewCheck = new JCheckBox("", currentCodeReview);
        codeReviewCheck.setToolTipText("Enable AI-powered code review on commits and diffs");

        ItemListener aiToggleListener = e -> ensureOllamaOrRevert((JCheckBox) e.getItemSelectable());
        leakDetectorCheck.addItemListener(aiToggleListener);
        branchCompareDescCheck.addItemListener(aiToggleListener);
        codeReviewCheck.addItemListener(aiToggleListener);

        // ── Tabs ────────────────────────────────────────────────────────────
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("General", buildGeneralTab());
        tabs.addTab("AI Models", buildAiModelsTab());
        tabs.addTab("AI Features", buildAiFeaturesTab());

        // ── Buttons ─────────────────────────────────────────────────────────
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton okBtn = new JButton("OK");
        JButton cancelBtn = new JButton("Cancel");
        buttonPanel.add(okBtn);
        buttonPanel.add(cancelBtn);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(tabs, BorderLayout.CENTER);
        getContentPane().add(buttonPanel, BorderLayout.SOUTH);

        okBtn.addActionListener(e -> applyAndClose());
        cancelBtn.addActionListener(e -> dispose());
        getRootPane().setDefaultButton(okBtn);
        Util.bindEscapeToDispose(this);
    }

    // ── Tab builders ────────────────────────────────────────────────────────

    private JPanel buildGeneralTab() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(15, 15, 10, 15));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0; gbc.gridy = 0;
        form.add(new JLabel("Theme:"), gbc);
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1.0;
        form.add(themeCombo, gbc);

        gbc.gridx = 0; gbc.gridy = 1; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
        form.add(new JLabel("Font size:"), gbc);
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1.0;
        form.add(fontSizeSpinner, gbc);

        gbc.gridx = 0; gbc.gridy = 2; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        form.add(new JLabel("Ignore extensions\n(folder compare):"), gbc);

        JScrollPane ignoreScroll = new JScrollPane(ignoreExtArea);
        ignoreScroll.setPreferredSize(new Dimension(0, 64));
        gbc.gridx = 1; gbc.gridy = 2; gbc.fill = GridBagConstraints.BOTH;
        gbc.weightx = 1.0; gbc.weighty = 1.0;
        form.add(ignoreScroll, gbc);
        gbc.weighty = 0;

        JButton resetBtn = new JButton("Reset to defaults");
        resetBtn.setFont(resetBtn.getFont().deriveFont(Font.PLAIN, 11f));
        resetBtn.addActionListener(e -> ignoreExtArea.setText(
                String.join(", ", Settings.DEFAULT_IGNORE_COMPARE_FILES)));
        gbc.gridx = 1; gbc.gridy = 3; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.EAST;
        form.add(resetBtn, gbc);

        return form;
    }

    private JPanel buildAiModelsTab() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel topLabel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topLabel.add(new JLabel("<html><b>Configured Ollama Models</b> — add, edit or remove models and assign them to scenarios."));
        panel.add(topLabel, BorderLayout.NORTH);

        modelTableModel = new ModelTableModel();
        modelTable = new JTable(modelTableModel);
        modelTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        modelTable.getColumnModel().getColumn(0).setPreferredWidth(100);
        modelTable.getColumnModel().getColumn(1).setPreferredWidth(160);
        modelTable.getColumnModel().getColumn(2).setPreferredWidth(180);
        modelTable.getColumnModel().getColumn(3).setPreferredWidth(50);
        modelTable.setRowHeight(modelTable.getRowHeight() + 2);

        JScrollPane tableScroll = new JScrollPane(modelTable);
        tableScroll.setPreferredSize(new Dimension(0, 160));

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 5));
        JButton addBtn = new JButton("Add…");
        JButton editBtn = new JButton("Edit…");
        JButton removeBtn = new JButton("Remove");
        btnPanel.add(addBtn);
        btnPanel.add(editBtn);
        btnPanel.add(removeBtn);

        addBtn.addActionListener(e -> {
            OllamaModelConfig newCfg = showModelEditor(null);
            if (newCfg != null) {
                workingConfigs.put(newCfg.getId(), newCfg);
                modelTableModel.fireTableDataChanged();
                refreshScenarioComboModels();
            }
        });
        editBtn.addActionListener(e -> {
            int row = modelTable.getSelectedRow();
            if (row < 0) return;
            String id = (String) modelTableModel.getValueAt(row, 0);
            OllamaModelConfig edited = showModelEditor(workingConfigs.get(id));
            if (edited != null) {
                if (!edited.getId().equals(id)) {
                    workingConfigs.remove(id);
                    for (Map.Entry<ModelScenario, String> be : workingBindings.entrySet()) {
                        if (id.equals(be.getValue())) be.setValue(edited.getId());
                    }
                }
                workingConfigs.put(edited.getId(), edited);
                modelTableModel.fireTableDataChanged();
                refreshScenarioComboModels();
            }
        });
        removeBtn.addActionListener(e -> {
            int row = modelTable.getSelectedRow();
            if (row < 0) return;
            String id = (String) modelTableModel.getValueAt(row, 0);
            if ("default".equals(id)) {
                JOptionPane.showMessageDialog(this,
                        "The 'default' configuration cannot be removed.",
                        "Cannot Remove", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (JOptionPane.showConfirmDialog(this,
                    "Remove model configuration '" + id + "'?",
                    "Confirm", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                workingConfigs.remove(id);
                for (ModelScenario sc : ModelScenario.values()) {
                    if (id.equals(workingBindings.get(sc))) workingBindings.put(sc, "default");
                }
                modelTableModel.fireTableDataChanged();
                refreshScenarioComboModels();
            }
        });

        JPanel tablePanel = new JPanel(new BorderLayout(0, 4));
        tablePanel.add(tableScroll, BorderLayout.CENTER);
        tablePanel.add(btnPanel, BorderLayout.SOUTH);

        JPanel bindingPanel = new JPanel(new GridBagLayout());
        bindingPanel.setBorder(BorderFactory.createTitledBorder("Scenario → Model Assignment"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 8, 4, 8);
        gbc.anchor = GridBagConstraints.WEST;

        int y = 0;
        scenarioBindCombos.clear();
        for (ModelScenario sc : ModelScenario.values()) {
            gbc.gridx = 0; gbc.gridy = y; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
            JLabel lbl = new JLabel(sc.getDisplayName() + ":");
            lbl.setToolTipText(sc.getDescription());
            bindingPanel.add(lbl, gbc);

            JComboBox<String> combo = new JComboBox<>(workingConfigs.keySet().toArray(new String[0]));
            combo.setSelectedItem(workingBindings.get(sc));
            combo.addActionListener(e -> workingBindings.put(sc, (String) combo.getSelectedItem()));
            scenarioBindCombos.put(sc, combo);

            gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1.0;
            bindingPanel.add(combo, gbc);
            y++;
        }

        JPanel centerPanel = new JPanel(new BorderLayout(0, 10));
        centerPanel.add(tablePanel, BorderLayout.CENTER);
        centerPanel.add(bindingPanel, BorderLayout.SOUTH);

        panel.add(centerPanel, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildAiFeaturesTab() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(15, 15, 10, 15));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0; gbc.gridy = 0; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
        form.add(new JLabel("Enable secret detector (AI experimental):"), gbc);
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1.0;
        form.add(leakDetectorCheck, gbc);

        gbc.gridx = 0; gbc.gridy = 1; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
        form.add(new JLabel("Branch compare description (AI experimental):"), gbc);
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1.0;
        form.add(branchCompareDescCheck, gbc);

        gbc.gridx = 0; gbc.gridy = 2; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
        form.add(new JLabel("AI Code Review (experimental):"), gbc);
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1.0;
        form.add(codeReviewCheck, gbc);

        JLabel hint = new JLabel("<html><i>All AI features require a local Ollama installation.<br>" +
                "Models and scenario assignments are configured on the 'AI Models' tab.</i></html>");
        hint.setForeground(UIManager.getColor("Label.disabledForeground"));
        gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 2;
        form.add(hint, gbc);

        return form;
    }

    // ── Model editor dialog ─────────────────────────────────────────────────

    private OllamaModelConfig showModelEditor(OllamaModelConfig existing) {
        JDialog dlg = new JDialog(this, existing == null ? "Add Model" : "Edit Model", true);
        dlg.setSize(440, 320);
        dlg.setLocationRelativeTo(this);

        boolean isNew = existing == null;
        OllamaModelConfig cfg = isNew ? new OllamaModelConfig() : copyConfig(existing);

        JTextField idField = new JTextField(cfg.getId() == null ? "" : cfg.getId());
        idField.setEditable(isNew || "default".equals(cfg.getId()) == false);
        JTextField nameField = new JTextField(cfg.getDisplayName() == null ? "" : cfg.getDisplayName());
        JTextField modelField = new JTextField(cfg.getModelName() == null ? "" : cfg.getModelName());
        JTextField urlField = new JTextField(cfg.getBaseUrl());
        JSpinner timeoutSpinner = new JSpinner(new SpinnerNumberModel(cfg.getTimeoutMinutes(), 1, 60, 1));
        JSpinner tempSpinner = new JSpinner(new SpinnerNumberModel(
                cfg.getTemperature() < 0 ? -1.0 : cfg.getTemperature(), -1.0, 2.0, 0.1));
        JTextArea notesArea = new JTextArea(cfg.getNotes() == null ? "" : cfg.getNotes(), 3, 20);
        notesArea.setLineWrap(true);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(3, 4, 3, 4);
        gbc.anchor = GridBagConstraints.WEST;

        addField(form, gbc, 0, "ID *:", idField);
        addField(form, gbc, 1, "Display name:", nameField);
        addField(form, gbc, 2, "Model name *:", modelField);
        addField(form, gbc, 3, "Base URL:", urlField);
        addField(form, gbc, 4, "Timeout (min):", timeoutSpinner);
        addField(form, gbc, 5, "Temperature (-1 = default):", tempSpinner);

        gbc.gridx = 0; gbc.gridy = 6; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        form.add(new JLabel("Notes:"), gbc);
        gbc.gridx = 1; gbc.fill = GridBagConstraints.BOTH; gbc.weightx = 1.0; gbc.weighty = 1.0;
        form.add(new JScrollPane(notesArea), gbc);
        gbc.weighty = 0;

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton okBtn = new JButton("OK");
        JButton cancelBtn = new JButton("Cancel");
        btnPanel.add(okBtn);
        btnPanel.add(cancelBtn);

        dlg.getContentPane().setLayout(new BorderLayout());
        dlg.getContentPane().add(form, BorderLayout.CENTER);
        dlg.getContentPane().add(btnPanel, BorderLayout.SOUTH);

        final OllamaModelConfig[] result = new OllamaModelConfig[1];
        okBtn.addActionListener(ev -> {
            String id = idField.getText().trim();
            String model = modelField.getText().trim();
            if (id.isEmpty() || model.isEmpty()) {
                JOptionPane.showMessageDialog(dlg, "ID and Model name are required.",
                        "Validation Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            cfg.setId(id);
            cfg.setDisplayName(nameField.getText().trim());
            cfg.setModelName(model);
            cfg.setBaseUrl(urlField.getText().trim());
            cfg.setTimeoutMinutes((Integer) timeoutSpinner.getValue());
            cfg.setTemperature((Double) tempSpinner.getValue());
            cfg.setNotes(notesArea.getText().trim());
            result[0] = cfg;
            dlg.dispose();
        });
        cancelBtn.addActionListener(ev -> dlg.dispose());

        dlg.getRootPane().setDefaultButton(okBtn);
        dlg.setVisible(true);
        return result[0];
    }

    private static void addField(JPanel form, GridBagConstraints gbc, int y, String label, JComponent comp) {
        gbc.gridx = 0; gbc.gridy = y; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
        form.add(new JLabel(label), gbc);
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1.0;
        form.add(comp, gbc);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private static OllamaModelConfig copyConfig(OllamaModelConfig src) {
        OllamaModelConfig c = new OllamaModelConfig();
        c.setId(src.getId());
        c.setDisplayName(src.getDisplayName());
        c.setModelName(src.getModelName());
        c.setBaseUrl(src.getBaseUrl());
        c.setTimeoutMinutes(src.getTimeoutMinutes());
        c.setTemperature(src.getTemperature());
        c.setNotes(src.getNotes());
        return c;
    }

    private void refreshScenarioComboModels() {
        String[] ids = workingConfigs.keySet().toArray(new String[0]);
        for (Map.Entry<ModelScenario, JComboBox<String>> e : scenarioBindCombos.entrySet()) {
            String current = workingBindings.get(e.getKey());
            JComboBox<String> combo = e.getValue();
            combo.setModel(new DefaultComboBoxModel<>(ids));
            if (workingConfigs.containsKey(current)) {
                combo.setSelectedItem(current);
            } else {
                combo.setSelectedItem("default");
                workingBindings.put(e.getKey(), "default");
            }
        }
    }

    // ── Apply & close ────────────────────────────────────────────────────────

    private void applyAndClose() {
        Settings settings = Context.getSettings();
        if (settings == null) { dispose(); return; }

        String selectedTheme = (String) themeCombo.getSelectedItem();
        int selectedFontSize = (int) fontSizeSpinner.getValue();

        boolean themeChanged = !selectedTheme.equalsIgnoreCase(
                "dark".equalsIgnoreCase(settings.getTheme()) ? "Dark" : "Light");
        boolean fontChanged = selectedFontSize != settings.getFontSize();

        settings.setTheme("Dark".equals(selectedTheme) ? "dark" : "light");
        settings.setFontSize(selectedFontSize);

        TreeSet<String> ignore = new TreeSet<>();
        for (String tok : ignoreExtArea.getText().split("[,\\s]+")) {
            String ext = tok.trim().toLowerCase().replaceAll("^\\.", "");
            if (!ext.isEmpty()) ignore.add(ext);
        }
        settings.setIgnoreCompareFiles(ignore);

        settings.setEnableLeakDetector(leakDetectorCheck.isSelected());
        settings.setEnableBranchCompareDescription(branchCompareDescCheck.isSelected());
        settings.setEnableCodeReview(codeReviewCheck.isSelected());

        if (!workingConfigs.containsKey("default")) {
            workingConfigs.put("default", new OllamaModelConfig("default", "Default (llama3.2)", "llama3.2"));
        }
        for (ModelScenario sc : ModelScenario.values()) {
            if (!workingConfigs.containsKey(workingBindings.get(sc))) {
                workingBindings.put(sc, "default");
            }
        }
        OllamaMultiModelManager.getInstance().applyRegistry(workingConfigs, workingBindings);

        if (themeChanged) {
            try {
                if ("Dark".equals(selectedTheme)) FlatDarkLaf.setup();
                else FlatLightLaf.setup();
            } catch (Exception ignored) {}
        }
        if (fontChanged) applyFontSizeInternal(selectedFontSize);
        if (themeChanged || fontChanged) {
            for (Window w : Window.getWindows()) SwingUtilities.updateComponentTreeUI(w);
        }

        dispose();
    }

    private void applyFontSizeInternal(int size) {
        Font defaultFont = UIManager.getFont("defaultFont");
        if (defaultFont == null) {
            defaultFont = new Font(Font.SANS_SERIF, Font.PLAIN, size);
        } else {
            defaultFont = defaultFont.deriveFont((float) size);
        }
        UIManager.put("defaultFont", defaultFont);
    }

    private void ensureOllamaOrRevert(JCheckBox checkbox) {
        if (!checkbox.isSelected()) return;
        if (OllamaManager.getStatus() != OllamaManager.Status.NOT_INSTALLED) return;

        int choice = JOptionPane.showConfirmDialog(
                this,
                "This AI feature requires Ollama, which is not installed.\n\n" +
                "Gitember will download and install Ollama automatically.\n" +
                "This may take several minutes depending on your internet speed.\n\n" +
                "Download and install Ollama now?",
                "Ollama Required",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE);

        if (choice != JOptionPane.YES_OPTION) {
            checkbox.setSelected(false);
            return;
        }

        JDialog progressDialog = new JDialog(this, "Installing Ollama", true);
        JLabel statusLabel  = new JLabel("Preparing download…");
        JProgressBar bar    = new JProgressBar(0, 100);
        bar.setStringPainted(true);
        bar.setIndeterminate(true);

        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));
        p.add(statusLabel, BorderLayout.NORTH);
        p.add(bar,         BorderLayout.CENTER);
        progressDialog.getContentPane().add(p);
        progressDialog.pack();
        progressDialog.setMinimumSize(new Dimension(340, 100));
        progressDialog.setLocationRelativeTo(this);
        progressDialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);

        new SwingWorker<Void, String>() {
            private long total = -1;
            @Override
            protected Void doInBackground() throws Exception {
                publish("Downloading Ollama…");
                OllamaManager.download(
                        bytes -> {
                            if (total > 0) {
                                int pct = (int) (bytes * 100 / total);
                                SwingUtilities.invokeLater(() -> {
                                    bar.setIndeterminate(false);
                                    bar.setValue(pct);
                                    bar.setString(pct + "%");
                                });
                            }
                        },
                        t -> total = t
                );
                publish("Starting Ollama…");
                OllamaManager.startServerAndWait(30_000);
                return null;
            }
            @Override
            protected void process(java.util.List<String> chunks) {
                if (!chunks.isEmpty()) statusLabel.setText(chunks.get(chunks.size() - 1));
            }
            @Override
            protected void done() {
                progressDialog.dispose();
                try { get(); }
                catch (Exception ex) {
                    JOptionPane.showMessageDialog(SettingsDialog.this,
                            "Ollama installation failed:\n" + ex.getMessage(),
                            "Error", JOptionPane.ERROR_MESSAGE);
                    checkbox.setSelected(false);
                }
            }
        }.execute();

        progressDialog.setVisible(true);
    }

    public static void applyFontSize(int size) {
        Font defaultFont = UIManager.getFont("defaultFont");
        if (defaultFont == null) {
            defaultFont = new Font(Font.SANS_SERIF, Font.PLAIN, size);
        } else {
            defaultFont = defaultFont.deriveFont((float) size);
        }
        UIManager.put("defaultFont", defaultFont);
        for (Window w : Window.getWindows()) {
            SwingUtilities.updateComponentTreeUI(w);
        }
    }

    // ── Table model ──────────────────────────────────────────────────────────

    private class ModelTableModel extends AbstractTableModel {
        private final String[] columns = {"ID", "Display Name", "Model", "Timeout"};

        @Override public int getColumnCount() { return columns.length; }
        @Override public String getColumnName(int col) { return columns[col]; }

        @Override public int getRowCount() { return workingConfigs.size(); }

        @Override public Object getValueAt(int row, int col) {
            List<OllamaModelConfig> list = new ArrayList<>(workingConfigs.values());
            OllamaModelConfig c = list.get(row);
            switch (col) {
                case 0: return c.getId();
                case 1: return c.getDisplayName();
                case 2: return c.getModelName();
                case 3: return c.getTimeoutMinutes() + " min";
                default: return null;
            }
        }
    }
}
