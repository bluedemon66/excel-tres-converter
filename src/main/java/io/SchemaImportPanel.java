package io;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.IOException;
import java.util.ArrayList;
import java.util.function.Predicate;

import javax.swing.BorderFactory;
import javax.swing.DefaultCellEditor;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

import analysis.schema.SchemaCodec;
import analysis.schema.SchemaDefinition;
import analysis.schema.SchemaDefinition.Field;
import analysis.schema.SchemaDefinition.PropertyType;
import analysis.schema.SchemaPool;

/** 编辑输入并调用 analysis.schema；右侧显示已持久保存的用户格式。 */
public final class SchemaImportPanel extends JPanel {
    private final SchemaPool pool;
    private final Predicate<SchemaPool.Entry> confirmDelete;
    private final JTextField className = named(new JTextField(), "schema.className");
    private final JTextField scriptPath = named(new JTextField(), "schema.scriptPath");
    private final DefaultTableModel fields = new DefaultTableModel(
            new Object[]{"属性名", "属性类型", "默认值（TRES，可空）"}, 0) {
        @Override public Class<?> getColumnClass(int column) { return column == 1 ? PropertyType.class : String.class; }
    };
    private final JTable fieldTable = named(new JTable(fields), "schema.fields");
    private final DefaultListModel<SchemaPool.Entry> entries = new DefaultListModel<>();
    private final JList<SchemaPool.Entry> entryList = named(new JList<>(entries), "schema.entries");
    private final JTextArea preview = named(new JTextArea(), "schema.preview");
    private final JLabel status = named(new JLabel(" "), "schema.status");

    public SchemaImportPanel(SchemaPool pool) { this(pool, null); }

    SchemaImportPanel(SchemaPool pool, Predicate<SchemaPool.Entry> confirmDelete) {
        super(new BorderLayout(10, 10));
        this.pool = pool;
        this.confirmDelete = confirmDelete == null ? entry -> JOptionPane.showConfirmDialog(this,
                "删除格式“" + entry.definition().className() + "”？", "删除格式",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION : confirmDelete;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        setPreferredSize(new Dimension(1020, 650));
        add(new JLabel("填写类名和属性后保存；右侧可查看 JSON、删除已导入格式。"), BorderLayout.NORTH);

        JPanel form = new JPanel(new BorderLayout(8, 8));
        form.setBorder(BorderFactory.createTitledBorder("导入格式"));
        JPanel inputs = new JPanel(new GridLayout(2, 2, 8, 8));
        inputs.add(new JLabel("类名")); inputs.add(className);
        inputs.add(new JLabel("脚本路径（可选）")); inputs.add(scriptPath);
        scriptPath.setToolTipText("例如 res://script/items/WeaponRow.cs；留空时按类名匹配脚本文件名。");
        form.add(inputs, BorderLayout.NORTH);
        fieldTable.getColumnModel().getColumn(1).setCellEditor(new DefaultCellEditor(new JComboBox<>(PropertyType.values())));
        fieldTable.setRowHeight(26);
        fields.addRow(new Object[]{"", PropertyType.STRING, ""});
        JScrollPane fieldScroll = new JScrollPane(fieldTable);
        fieldScroll.setColumnHeaderView(fieldTable.getTableHeader());
        form.add(fieldScroll, BorderLayout.CENTER);
        JPanel editActions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton addField = named(new JButton("添加属性"), "schema.addField");
        addField.addActionListener(event -> fields.addRow(new Object[]{"", PropertyType.STRING, ""}));
        JButton removeField = named(new JButton("删除所选属性"), "schema.removeField");
        removeField.addActionListener(event -> {
            if (fieldTable.isEditing()) fieldTable.getCellEditor().cancelCellEditing();
            int[] selected = fieldTable.getSelectedRows();
            for (int i = selected.length - 1; i >= 0; i--) fields.removeRow(selected[i]);
        });
        JButton save = named(new JButton("保存到 JSON 池"), "schema.save");
        save.addActionListener(event -> save());
        editActions.add(addField); editActions.add(removeField); editActions.add(save);
        form.add(editActions, BorderLayout.SOUTH);

        JPanel browser = new JPanel(new BorderLayout(8, 8));
        browser.setBorder(BorderFactory.createTitledBorder("用户格式池"));
        entryList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        entryList.addListSelectionListener(event -> {
            SchemaPool.Entry selected = entryList.getSelectedValue();
            preview.setText(selected == null ? "" : selected.file() + "\n\n" + SchemaCodec.encode(selected.definition()));
            preview.setCaretPosition(0);
        });
        preview.setEditable(false);
        JSplitPane details = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(entryList), new JScrollPane(preview));
        details.setResizeWeight(0.35);
        browser.add(details, BorderLayout.CENTER);
        JButton delete = named(new JButton("删除所选格式"), "schema.delete");
        delete.addActionListener(event -> delete());
        browser.add(delete, BorderLayout.SOUTH);

        JSplitPane columns = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, form, browser);
        columns.setResizeWeight(0.55);
        form.setMinimumSize(new Dimension(440, 250));
        browser.setMinimumSize(new Dimension(300, 250));
        add(columns, BorderLayout.CENTER);
        JPanel footer = new JPanel(new GridLayout(4, 1, 0, 4));
        footer.add(new JLabel("JSON 池：" + pool.directory()));
        footer.add(status);
        footer.add(new JLabel("P.S. 默认值留空时，该属性须在 TRES 中显式写出。字符串默认值示例：\"\"、\"新记录\"。"));
        footer.add(new JLabel("类名按脚本文件名匹配；填写脚本路径可精确指定目标。"));
        add(footer, BorderLayout.SOUTH);
        refresh();
    }

    private void save() {
        if (fieldTable.isEditing() && !fieldTable.getCellEditor().stopCellEditing()) return;
        try {
            ArrayList<Field> input = new ArrayList<>();
            for (int row = 0; row < fields.getRowCount(); row++) {
                String name = text(fields.getValueAt(row, 0));
                String value = text(fields.getValueAt(row, 2));
                if (name.isBlank() && value.isBlank()) continue;
                input.add(new Field(name, (PropertyType) fields.getValueAt(row, 1), value));
            }
            SchemaPool.Entry added = pool.add(new SchemaDefinition(className.getText(), scriptPath.getText(), input));
            refresh();
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).id().equals(added.id())) entryList.setSelectedIndex(i);
            }
            message("已导入格式：" + added.definition().className(), false);
        } catch (IOException | IllegalArgumentException error) {
            message(error.getMessage(), true);
        }
    }

    private void delete() {
        SchemaPool.Entry selected = entryList.getSelectedValue();
        if (selected == null) { message("请选择要删除的格式。", true); return; }
        if (!confirmDelete.test(selected)) return;
        try {
            boolean removed = pool.delete(selected.id());
            refresh();
            message(removed ? "已删除格式：" + selected.definition().className() : "格式已不存在，列表已刷新。", false);
        } catch (IOException | IllegalArgumentException error) {
            message(error.getMessage(), true);
        }
    }

    private void refresh() {
        try {
            var saved = pool.list();
            entries.clear();
            for (SchemaPool.Entry entry : saved) entries.addElement(entry);
        } catch (IOException error) {
            message(error.getMessage(), true);
        }
    }

    private void message(String value, boolean error) {
        status.setText(value);
        status.setForeground(error ? new Color(170, 20, 20) : new Color(20, 110, 45));
    }

    private static String text(Object value) { return value == null ? "" : value.toString(); }
    private static <T extends javax.swing.JComponent> T named(T component, String name) {
        component.setName(name);
        return component;
    }
}
