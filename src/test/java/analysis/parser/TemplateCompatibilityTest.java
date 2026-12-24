package analysis.parser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.apache.commons.lang3.tuple.Pair;

import analysis.schema.SchemaCodec;
import analysis.schema.SchemaDefinition;
import analysis.schema.SchemaDefinition.Field;
import analysis.schema.SchemaDefinition.PropertyType;
import analysis.stmt.tresstmt.Assignstmt;
import analysis.stmt.tresstmt.Definestmt;
import analysis.stmt.tresstmt.Substmt;
import analysis.table.Table;
import static analysis.parser.ParserTestSupport.cell;
import static org.junit.jupiter.api.Assertions.*;

/** 验证 JSON 适配保持原 HeadDefParser / AddTableRow 调用接口。 */
class TemplateCompatibilityTest {
    @TempDir Path directory;

    @Test
    void originalSignaturesProvideColumnsAndDefaults() throws Exception {
        Table table = createTable(schema("first.json", "7"));
        addRow(table);
        assertEquals("7", cell(table, 0, "Damage"));
        assertEquals("Item_1", cell(table, 0, "subid"));
        assertNull(Templategetter.activeSchema());
    }

    @Test
    void sameExternalIdKeepsDifferentTablesMetadataIndependent() throws Exception {
        Table first = createTable(schema("first.json", "7"));
        Table second = createTable(schema("second.json", "9"));
        addRow(first);
        addRow(second);
        assertEquals("7", cell(first, 0, "Damage"));
        assertEquals("9", cell(second, 0, "Damage"));
    }

    @Test
    void schemaSourceIsRestoredWhenAnOperationThrows() throws Exception {
        Path custom = schema("first.json", "7");
        assertThrows(IllegalStateException.class, () -> Templategetter.withSchema(custom, () -> {
            assertEquals(custom, Templategetter.activeSchema());
            throw new IllegalStateException("probe");
        }));
        assertNull(Templategetter.activeSchema());
    }

    @Test
    void explicitValuesWorkWithoutAHiddenTemplateBinding() {
        Table table = manualTable();
        sub(new Assignstmt("script = ExtResource(\"row\")"), new Assignstmt("Damage = 7"))
                .AddTableRow(new ArrayList<>(List.of(table)));
        assertEquals("7", cell(table, 0, "Damage"));
    }

    @Test
    void rejectsMultipleScriptsBeforeWritingToEitherTable() throws Exception {
        Table row = createTable(schema("row.json", "7"));
        Table root = createTable(schema("root.json", "9"));
        root.setextid("table");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
                sub(new Assignstmt("script = ExtResource(\"row\")"),
                        new Assignstmt("script = ExtResource(\"table\")"))
                        .AddTableRow(new ArrayList<>(List.of(row, root))));
        assertTrue(error.getMessage().contains("row"));
        assertTrue(error.getMessage().contains("table"));
        assertEquals(0, row.rownum());
        assertEquals(0, root.rownum());
    }

    @Test
    void missingDefaultIdentifiesTheFieldInsteadOfClaimingTheTableIsMissing() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
                sub(new Assignstmt("script = ExtResource(\"row\")"))
                        .AddTableRow(new ArrayList<>(List.of(manualTable()))));
        assertTrue(error.getMessage().contains("Damage"));
    }

    @Test
    void unconfiguredPlaceholderTableReportsMissingFormat() {
        Table placeholder = new Table();
        placeholder.setextid("row");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
                sub(new Assignstmt("script = ExtResource(\"row\")"), new Assignstmt("Damage = 7"))
                        .AddTableRow(new ArrayList<>(List.of(placeholder))));
        assertTrue(error.getMessage().contains("格式"));
    }

    @Test
    void actualFixtureSchemaAcceptsItsOwnSubAssignments() throws Exception {
        Path source = ParserTestSupport.copyTresProject(directory, "single-row.tres");
        AtomicReference<Table> result = new AtomicReference<>();
        Templategetter.withSchema(source.getParent().resolve("schema.json"), () -> {
            HeadDefParser header = new HeadDefParser(new Definestmt(
                    "[ext_resource type=\"Script\" path=\"res://CardRow.gd\" id=\"row_script\"]"));
            Table table = new Table();
            table.setextid("row_script");
            header.SetTableAttr(table);
            new SubDefParser(new Substmt("[sub_resource type=\"Resource\" id=\"Card_1\"]"),
                    new ArrayList<>(List.of(new Assignstmt("script = ExtResource(\"row_script\")"),
                            new Assignstmt("Id = 1"), new Assignstmt("DisplayName = \"Ember\""),
                            new Assignstmt("Notes = \"First card\""))))
                    .AddTableRow(new ArrayList<>(List.of(table)));
            result.set(table);
        });
        assertEquals(1, result.get().rownum());
        assertEquals("\"Ember\"", cell(result.get(), 0, "DisplayName"));
    }

    private Table manualTable() {
        Table table = new Table();
        table.setextid("row");
        table.setattributes(new ArrayList<>(List.of(Pair.of("subid", "String"), Pair.of("Damage", "Integer"))));
        return table;
    }

    private SubDefParser sub(Assignstmt... assignments) {
        return new SubDefParser(new Substmt("[sub_resource type=\"Resource\" id=\"Item_1\"]"),
                new ArrayList<>(List.of(assignments)));
    }

    private Path schema(String name, String defaultValue) throws Exception {
        Path file = directory.resolve(name);
        Files.writeString(file, SchemaCodec.encode(new SchemaDefinition("ItemRow", "ItemRow.cs",
                List.of(new Field("Damage", PropertyType.INTEGER, defaultValue)))), StandardCharsets.UTF_8);
        return file;
    }

    private Table createTable(Path schema) {
        AtomicReference<Table> result = new AtomicReference<>();
        Templategetter.withSchema(schema, () -> {
            HeadDefParser header = new HeadDefParser(new Definestmt(
                    "[ext_resource type=\"Script\" path=\"res://ItemRow.cs\" id=\"row\"]"));
            Table table = new Table();
            table.setextid("row");
            header.SetTableAttr(table);
            result.set(table);
        });
        return result.get();
    }

    private void addRow(Table table) {
        SubDefParser sub = new SubDefParser(new Substmt("[sub_resource type=\"Resource\" id=\"Item_1\"]"),
                new ArrayList<>(List.of(new Assignstmt("script = ExtResource(\"row\")"))));
        sub.AddTableRow(new ArrayList<>(List.of(table)));
    }
}
