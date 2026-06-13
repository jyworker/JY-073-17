package com.az.gitember.dialog;

import com.az.gitember.service.ModelPerfStats;
import com.az.gitember.service.ModelScenario;
import com.az.gitember.service.OllamaModelConfig;
import com.az.gitember.service.OllamaMultiModelManager;
import com.az.gitember.ui.misc.Util;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.swing.UIManager;

/**
 * Dialog showing a side-by-side performance comparison of all configured
 * Ollama models – call count, success rate, latency (avg / P50 / P95),
 * tokens per second, and average total tokens per call.
 *
 * <p>Data is sourced live from {@link OllamaMultiModelManager}. The user can
 * refresh the view or reset all collected statistics.</p>
 */
public class OllamaModelPerfDialog extends JDialog {

    private final PerfTableModel tableModel;
    private final JTable table;
    private final Map<ModelScenario, JComboBox<String>> scenarioBindCombos = new EnumMap<>(ModelScenario.class);

    public OllamaModelPerfDialog(Frame owner) {
        super(owner, "AI Model Performance & Configuration", false);
        setSize(880, 560);
        setLocationRelativeTo(owner);
        setResizable(true);

        tableModel = new PerfTableModel();
        table = new JTable(tableModel);
        table.setAutoCreateRowSorter(true);
        table.setRowHeight(table.getRowHeight() + 4);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        DefaultTableCellRenderer right = new DefaultTableCellRenderer();
        right.setHorizontalAlignment(SwingConstants.RIGHT);
        for (int i = 1; i < tableModel.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(right);
        }
        table.getColumnModel().getColumn(0).setPreferredWidth(180);
        for (int i = 1; i < tableModel.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(80);
        }

        JLabel header = new JLabel("<html><b>Ollama Model Performance</b> — rolling statistics collected from real AI calls.");
        header.setBorder(BorderFactory.createEmptyBorder(8, 10, 6, 10));

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));

        JPanel bindingPanel = buildScenarioBindingPanel();

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        JButton refreshBtn = new JButton("Refresh");
        JButton applyBtn = new JButton("Apply Bindings");
        JButton resetBtn = new JButton("Reset Statistics");
        JButton openSettingsBtn = new JButton("Configure Models…");
        JButton closeBtn = new JButton("Close");

        refreshBtn.addActionListener(e -> refresh());
        applyBtn.addActionListener(e -> applyBindings());
        resetBtn.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this,
                    "Clear all collected performance statistics?",
                    "Confirm Reset",
                    JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                OllamaMultiModelManager.getInstance().resetAllPerfStats();
                refresh();
            }
        });
        openSettingsBtn.addActionListener(e -> {
            SettingsDialog dlg = new SettingsDialog((Frame) getOwner());
            dlg.setVisible(true);
            refresh();
            refreshBindingCombos();
        });
        closeBtn.addActionListener(e -> dispose());

        btnPanel.add(refreshBtn);
        btnPanel.add(applyBtn);
        btnPanel.add(resetBtn);
        btnPanel.add(openSettingsBtn);
        btnPanel.add(closeBtn);

        JPanel centerPanel = new JPanel(new BorderLayout(0, 10));
        centerPanel.add(scroll, BorderLayout.CENTER);
        centerPanel.add(bindingPanel, BorderLayout.SOUTH);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(header, BorderLayout.NORTH);
        getContentPane().add(centerPanel, BorderLayout.CENTER);
        getContentPane().add(btnPanel, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(closeBtn);
        Util.bindEscapeToDispose(this);

        refresh();
        refreshBindingCombos();
    }

    private JPanel buildScenarioBindingPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEtchedBorder(),
                "Hot-Swap: Scenario → Model Assignment"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 8, 4, 8);
        gbc.anchor = GridBagConstraints.WEST;

        OllamaMultiModelManager mmm = OllamaMultiModelManager.getInstance();
        Map<String, OllamaModelConfig> configs = mmm.getAllModelConfigs();
        String[] modelIds = configs.keySet().toArray(new String[0]);

        int y = 0;
        for (ModelScenario sc : ModelScenario.values()) {
            gbc.gridx = 0; gbc.gridy = y; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
            JLabel lbl = new JLabel(sc.getDisplayName() + ":");
            lbl.setToolTipText(sc.getDescription());
            panel.add(lbl, gbc);

            JComboBox<String> combo = new JComboBox<>(modelIds);
            combo.setSelectedItem(mmm.getBoundConfigId(sc));
            combo.setToolTipText("Choose which model handles " + sc.getDisplayName());
            scenarioBindCombos.put(sc, combo);

            gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1.0;
            panel.add(combo, gbc);

            JLabel statusLbl = new JLabel();
            statusLbl.setFont(statusLbl.getFont().deriveFont(Font.ITALIC, 11f));
            statusLbl.setForeground(UIManager.getColor("Label.disabledForeground"));
            updateScenarioStatusLabel(statusLbl, sc);
            gbc.gridx = 2; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
            panel.add(statusLbl, gbc);

            y++;
        }
        return panel;
    }

    private void updateScenarioStatusLabel(JLabel label, ModelScenario sc) {
        OllamaMultiModelManager mmm = OllamaMultiModelManager.getInstance();
        String currentId = mmm.getBoundConfigId(sc);
        ModelPerfStats stats = mmm.getPerfStats(currentId);
        if (stats.getTotalCalls() > 0) {
            label.setText(String.format("  (active · %d calls · %.0f ms avg)",
                    stats.getTotalCalls(), stats.getAverageLatencyMs()));
        } else {
            label.setText("  (active · no calls yet)");
        }
    }

    private void refreshBindingCombos() {
        OllamaMultiModelManager mmm = OllamaMultiModelManager.getInstance();
        Map<String, OllamaModelConfig> configs = mmm.getAllModelConfigs();
        String[] modelIds = configs.keySet().toArray(new String[0]);

        for (Map.Entry<ModelScenario, JComboBox<String>> e : scenarioBindCombos.entrySet()) {
            JComboBox<String> combo = e.getValue();
            String current = mmm.getBoundConfigId(e.getKey());
            combo.setModel(new DefaultComboBoxModel<>(modelIds));
            if (configs.containsKey(current)) {
                combo.setSelectedItem(current);
            } else {
                combo.setSelectedItem("default");
            }
        }
    }

    private void applyBindings() {
        OllamaMultiModelManager mmm = OllamaMultiModelManager.getInstance();
        Map<String, OllamaModelConfig> configs = mmm.getAllModelConfigs();
        Map<ModelScenario, String> newBindings = new EnumMap<>(ModelScenario.class);

        for (Map.Entry<ModelScenario, JComboBox<String>> e : scenarioBindCombos.entrySet()) {
            String selected = (String) e.getValue().getSelectedItem();
            if (configs.containsKey(selected)) {
                newBindings.put(e.getKey(), selected);
            } else {
                newBindings.put(e.getKey(), "default");
            }
        }

        mmm.applyRegistry(configs, newBindings);
        refresh();
        refreshBindingCombos();
        JOptionPane.showMessageDialog(this,
                "Model bindings updated. New calls will use the selected models immediately.",
                "Bindings Applied",
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void refresh() {
        tableModel.refresh();
    }

    // ── Table model ──────────────────────────────────────────────────────────

    private static class PerfTableModel extends AbstractTableModel {

        private static final String[] COLS = {
                "Model", "Calls", "Success %",
                "Avg ms", "P50 ms", "P95 ms",
                "Tok/s", "Avg Tokens"
        };

        private List<Row> rows = new ArrayList<>();

        static class Row {
            final String label;
            final long calls;
            final double successPct;
            final double avgMs;
            final long p50Ms;
            final long p95Ms;
            final double tokPerSec;
            final double avgTokens;

            Row(String label, ModelPerfStats s) {
                this.label = label;
                this.calls = s.getTotalCalls();
                this.successPct = s.getSuccessRate() * 100.0;
                this.avgMs = s.getAverageLatencyMs();
                this.p50Ms = s.getP50LatencyMs();
                this.p95Ms = s.getP95LatencyMs();
                this.tokPerSec = s.getAverageTokensPerSecond();
                this.avgTokens = s.getAverageTotalTokens();
            }
        }

        void refresh() {
            OllamaMultiModelManager mmm = OllamaMultiModelManager.getInstance();
            Map<String, OllamaModelConfig> configs = mmm.getAllModelConfigs();
            Map<String, ModelPerfStats> stats = mmm.getAllPerfStats();

            rows = new ArrayList<>();
            for (Map.Entry<String, ModelPerfStats> e : stats.entrySet()) {
                OllamaModelConfig cfg = configs.get(e.getKey());
                String label = cfg != null
                        ? cfg.getDisplayName() + " (" + cfg.getModelName() + ")"
                        : e.getKey();
                rows.add(new Row(label, e.getValue()));
            }
            rows.sort(Comparator.comparingLong((Row r) -> r.calls).reversed());
            fireTableDataChanged();
        }

        @Override public int getColumnCount() { return COLS.length; }
        @Override public String getColumnName(int col) { return COLS[col]; }
        @Override public int getRowCount() { return rows.size(); }

        @Override public Object getValueAt(int row, int col) {
            Row r = rows.get(row);
            switch (col) {
                case 0: return r.label;
                case 1: return r.calls;
                case 2: return String.format("%.1f %%", r.successPct);
                case 3: return r.calls == 0 ? "-" : String.format("%.0f", r.avgMs);
                case 4: return r.calls == 0 ? "-" : String.valueOf(r.p50Ms);
                case 5: return r.calls == 0 ? "-" : String.valueOf(r.p95Ms);
                case 6: return r.calls == 0 ? "-" : String.format("%.1f", r.tokPerSec);
                case 7: return r.calls == 0 ? "-" : String.format("%.0f", r.avgTokens);
                default: return null;
            }
        }
    }
}
