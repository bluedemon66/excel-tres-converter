package analysis.parser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import analysis.stmt.tresstmt.Definestmt;
import analysis.table.Table;

import static analysis.parser.ParserTestSupport.cell;
import static analysis.parser.ParserTestSupport.copyTresProject;
import static analysis.parser.ParserTestSupport.findTable;
import static org.junit.jupiter.api.Assertions.*;

class TemplategetterTest {
    @TempDir
    Path directory;

    @Test
    @DisplayName("S01 打包的卡牌规范提供完整字段、类型和默认值")
    void readsPackagedCardSchema() {
        Templategetter template = new Templategetter("res://script/cards/CardRow.cs");
        Table table = new Table();
        template.SetTableAttr(table);

        assertEquals(Map.of("subid", "String", "Id", "Integer", "DisplayName", "String",
                "TimeUse", "Integer", "Space", "Integer", "UseEnergyCost", "Integer",
                "BurnEnergyGain", "Integer", "AccentColor", "String", "SigilNames", "String"),
                table.getattributescopy().stream().collect(Collectors.toMap(
                        pair -> pair.getLeft(), pair -> pair.getRight())));
        assertEquals("1", template.getdefaultvalue("Space"));
        assertEquals("\"新卡牌\"", template.getdefaultvalue("DisplayName"));
    }

    @Test
    @DisplayName("S02 未登记的脚本报告具体资源路径")
    void rejectsUnregisteredScript() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new Templategetter("res://unknown/UnknownRow.cs"));
        assertTrue(error.getMessage().contains("res://unknown/UnknownRow.cs"));
    }

    @Test
    @DisplayName("S03 自定义规范让省略值从默认值恢复，末行支持文件结尾")
    void fillsOmittedFieldsFromInjectedSchema() throws Exception {
        Path source = copyTresProject(directory, "single-row.tres");
        String text = Files.readString(source, StandardCharsets.UTF_8)
                .replace("Id = 1\n", "").stripTrailing();
        Files.writeString(source, text, StandardCharsets.UTF_8);

        Tresparser parser = new Tresparser(source.toString(), new ArrayList<>(),
                source.getParent().resolve("schema.json"));

        Table cards = findTable(parser.getparse(), "row_script");
        assertEquals(1, cards.rownum());
        assertEquals("1", cell(cards, 0, "Id"));
        assertEquals("\"Ember\"", cell(cards, 0, "DisplayName"));
    }

    @Test
    @DisplayName("S04 非脚本外部资源保留在壳中")
    void acceptsNonScriptExternalResource() {
        HeadDefParser header = new HeadDefParser(new Definestmt(
                "[ext_resource type=\"Texture2D\" path=\"res://icon.svg\" id=\"icon\"]"));

        assertFalse(header.isscriptoriented());
        assertFalse(header.hasTemplate());
    }

    @Test
    @DisplayName("S05 根表脚本由壳保留，行类脚本提供业务字段")
    void distinguishesContainerFromRowSchema() {
        HeadDefParser container = new HeadDefParser(new Definestmt(
                "[ext_resource type=\"Script\" path=\"res://script/cards/CardTable.cs\" id=\"1_table\"]"));
        HeadDefParser row = new HeadDefParser(new Definestmt(
                "[ext_resource type=\"Script\" uid=\"uid://abc\" path=\"res://script/cards/CardRow.cs\" id=\"2_row\"]"));

        assertTrue(container.isscriptoriented());
        assertFalse(container.hasTemplate());
        assertTrue(row.hasTemplate());
        assertEquals("2_row", row.extstmt.getid());
    }

    @Test
    @DisplayName("S06 单独的 TRES 文件通过打包规范解析字段")
    void readsStandaloneResourceUsingPackagedSchema() throws Exception {
        Path source = directory.resolve("cards.tres");
        Files.writeString(source, """
                [gd_resource type="Resource" format=3]
                [ext_resource type="Script" path="res://script/cards/CardTable.cs" id="1_table"]
                [ext_resource type="Script" path="res://script/cards/CardRow.cs" id="2_row"]
                [sub_resource type="Resource" id="Card_1"]
                script = ExtResource("2_row")
                DisplayName = "Standalone"
                [resource]
                script = ExtResource("1_table")
                Rows = Array[ExtResource("2_row")]([SubResource("Card_1")])
                """, StandardCharsets.UTF_8);

        Tresparser parser = new Tresparser(source.toString(), new ArrayList<>());

        Table cards = findTable(parser.getparse(), "2_row");
        assertEquals(9, cards.columnnum());
        assertEquals("1", cell(cards, 0, "Id"));
        assertEquals("\"Standalone\"", cell(cards, 0, "DisplayName"));
        assertFalse(Files.exists(directory.resolve("project.godot")));
        assertFalse(Files.exists(directory.resolve("script/cards/CardRow.cs")));
    }
}
