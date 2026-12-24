package io;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import analysis.schema.SchemaDefinition;
import analysis.schema.SchemaDefinition.Field;
import analysis.schema.SchemaDefinition.PropertyType;
import analysis.schema.SchemaPool;
import analysis.parser.Tresparser;
import analysis.table.Table;
import static org.junit.jupiter.api.Assertions.*;

class SchemaImportPanelTest {
    @TempDir Path directory;

    @Test
    void savesCurrentCellEditShowsJsonAndReloadsIt() throws Exception {
        SchemaPool pool = new SchemaPool(directory);
        onEdt(() -> {
            SchemaImportPanel panel = new SchemaImportPanel(pool, entry -> true);
            component(panel, "schema.className", JTextField.class).setText("WeaponRow");
            JTable table = component(panel, "schema.fields", JTable.class);
            table.setValueAt("Id", 0, 0);
            table.setValueAt(PropertyType.INTEGER, 0, 1);
            table.setValueAt("1", 0, 2);
            component(panel, "schema.addField", JButton.class).doClick();
            assertTrue(table.editCellAt(1, 0));
            ((JTextField) table.getEditorComponent()).setText("DisplayName");

            component(panel, "schema.save", JButton.class).doClick();

            assertEquals(1, component(panel, "schema.entries", JList.class).getModel().getSize());
            assertTrue(component(panel, "schema.preview", JTextArea.class).getText().contains("DisplayName"));
            assertTrue(component(panel, "schema.status", JLabel.class).getText().contains("已导入"));
            assertEquals(2, new SchemaPool(directory).list().get(0).definition().fields().size());
            SchemaImportPanel reopened = new SchemaImportPanel(new SchemaPool(directory), entry -> true);
            assertEquals(1, component(reopened, "schema.entries", JList.class).getModel().getSize());

            Path source = directory.resolve("weapons.tres");
            Files.writeString(source, """
                    [gd_resource type="Resource" format=3]
                    [ext_resource type="Script" path="res://weapons/WeaponRow.cs" id="row"]
                    [sub_resource type="Resource" id="Weapon_1"]
                    script = ExtResource("row")
                    DisplayName = "青铜剑"
                    [resource]
                    """, StandardCharsets.UTF_8);
            String previous = System.getProperty(SchemaPool.DIRECTORY_PROPERTY);
            try {
                System.setProperty(SchemaPool.DIRECTORY_PROPERTY, directory.toString());
                Table parsed = new Tresparser(source.toString(), new ArrayList<>()).getparse().stream()
                        .filter(value -> "row".equals(value.getextid())).findFirst().orElseThrow();
                assertEquals(1, parsed.rownum());
                int nameColumn = java.util.stream.IntStream.range(0, parsed.columnnum())
                        .filter(index -> parsed.getattributescopy().get(index).getLeft().equals("DisplayName"))
                        .findFirst().orElseThrow();
                assertEquals("\"青铜剑\"", parsed.getvalue(0, nameColumn));
            } finally {
                if (previous == null) System.clearProperty(SchemaPool.DIRECTORY_PROPERTY);
                else System.setProperty(SchemaPool.DIRECTORY_PROPERTY, previous);
            }
        });
    }

    @Test
    void validationErrorKeepsInputAndCreatesNoFormat() throws Exception {
        SchemaPool pool = new SchemaPool(directory);
        onEdt(() -> {
            SchemaImportPanel panel = new SchemaImportPanel(pool, entry -> true);
            component(panel, "schema.className", JTextField.class).setText("WeaponRow");
            JTable table = component(panel, "schema.fields", JTable.class);
            table.setValueAt("Id", 0, 0);
            component(panel, "schema.addField", JButton.class).doClick();
            table.setValueAt("Id", 1, 0);

            component(panel, "schema.save", JButton.class).doClick();

            assertTrue(component(panel, "schema.status", JLabel.class).getText().contains("重复"));
            assertEquals("WeaponRow", component(panel, "schema.className", JTextField.class).getText());
            assertTrue(pool.list().isEmpty());
        });
    }

    @Test
    void cancellationPreservesFormatAndConfirmationDeletesIt() throws Exception {
        SchemaPool pool = new SchemaPool(directory);
        pool.add(new SchemaDefinition("WeaponRow", "", List.of(new Field("Id", PropertyType.INTEGER, "1"))));
        onEdt(() -> {
            SchemaImportPanel cancelled = new SchemaImportPanel(pool, entry -> false);
            component(cancelled, "schema.entries", JList.class).setSelectedIndex(0);
            component(cancelled, "schema.delete", JButton.class).doClick();
            assertEquals(1, pool.list().size());

            SchemaImportPanel confirmed = new SchemaImportPanel(pool, entry -> true);
            component(confirmed, "schema.entries", JList.class).setSelectedIndex(0);
            component(confirmed, "schema.delete", JButton.class).doClick();
            assertTrue(pool.list().isEmpty());
            assertEquals(0, component(confirmed, "schema.entries", JList.class).getModel().getSize());
            assertTrue(component(confirmed, "schema.status", JLabel.class).getText().contains("已删除"));
        });
    }

    private static <T extends Component> T component(Container parent, String name, Class<T> type) {
        for (Component child : parent.getComponents()) {
            if (name.equals(child.getName())) return type.cast(child);
            if (child instanceof Container nested) {
                T found = find(nested, name, type);
                if (found != null) return found;
            }
        }
        throw new AssertionError("Missing UI component: " + name);
    }

    private static <T extends Component> T find(Container parent, String name, Class<T> type) {
        for (Component child : parent.getComponents()) {
            if (name.equals(child.getName())) return type.cast(child);
            if (child instanceof Container nested) {
                T found = find(nested, name, type);
                if (found != null) return found;
            }
        }
        return null;
    }

    @FunctionalInterface private interface CheckedAction { void run() throws Exception; }

    private static void onEdt(CheckedAction action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try { action.run(); } catch (Throwable error) { failure.set(error); }
        });
        if (failure.get() instanceof Exception error) throw error;
        if (failure.get() instanceof Error error) throw error;
    }
}
