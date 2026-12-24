package analysis.parser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import static analysis.parser.ParserTestSupport.cardTable;
import static analysis.parser.ParserTestSupport.cell;
import static analysis.parser.ParserTestSupport.copyTresProject;
import static analysis.parser.ParserTestSupport.findTable;
import static analysis.parser.ParserTestSupport.statementTable;
import static analysis.parser.ParserTestSupport.tables;
import analysis.table.Table;

/** 验证固定样例的解析与写回。 */
class TresparserTest {
    @TempDir(cleanup = CleanupMode.ON_SUCCESS)
    Path temporaryDirectory;

    @Test
    @DisplayName("R01 解析单个 sub_resource 并保留资源身份")
    void readsSingleSubresourceAndPreservesIdentity() throws IOException {
        Path source = copyTresProject(temporaryDirectory, "single-row.tres");

        Tresparser parser = new Tresparser(source.toString(), new ArrayList<>(), source.getParent().resolve("schema.json"));

        Table cards = findTable(parser.getparse(), "row_script");
        assertEquals(1, cards.rownum());
        assertEquals("Card_1", cell(cards, 0, "subid"));
        assertEquals("1", cell(cards, 0, "Id"));
        assertEquals("\"Ember\"", cell(cards, 0, "DisplayName"));
    }

    @Test
    @DisplayName("R02 同类资源合并到一个 Table,保留最后一条记录")
    void readsBothRowsIncludingLastSubresource() throws IOException {
        Path source = copyTresProject(temporaryDirectory, "two-rows.tres");

        Tresparser parser = new Tresparser(source.toString(), new ArrayList<>(), source.getParent().resolve("schema.json"));

        Table cards = findTable(parser.getparse(), "row_script");
        assertEquals(2, cards.rownum());
        assertEquals("Card_1", cell(cards, 0, "subid"));
        assertEquals("Card_2", cell(cards, 1, "subid"));
        assertEquals("\"Dew\"", cell(cards, 1, "DisplayName"));
        assertEquals("\"Last card\"", cell(cards, 1, "Notes"));
    }

    @Test
    @DisplayName("R03 末尾三个 Table 分别保留 head、tail 定义和 root 赋值")
    void preservesHeaderTailAndRootAsLastThreeTables() throws IOException {
        Path source = copyTresProject(temporaryDirectory, "single-row.tres");

        Tresparser parser = new Tresparser(source.toString(), new ArrayList<>(), source.getParent().resolve("schema.json"));

        List<Table> parsed = parser.getparse();
        assertTrue(parsed.size() >= 4, "应包含业务数据及三个末尾表");
        Table head = parsed.get(parsed.size() - 3);
        Table tail = parsed.get(parsed.size() - 2);
        Table root = parsed.get(parsed.size() - 1);
        assertEquals(1, head.columnnum());
        assertEquals(1, tail.columnnum());
        assertEquals(1, root.columnnum());
        assertEquals("head", head.getattributescopy().get(0).getLeft());
        assertEquals("tail", tail.getattributescopy().get(0).getLeft());
        assertEquals("root", root.getattributescopy().get(0).getLeft());
        assertEquals(List.of(
                "[gd_resource type=\"Resource\" format=3]",
                "[ext_resource type=\"Script\" path=\"res://CardTable.gd\" id=\"table_script\"]",
                "[ext_resource type=\"Script\" path=\"res://CardRow.gd\" id=\"row_script\"]"), statements(head));
        assertEquals(List.of("[resource]"), statements(tail));
        assertEquals(List.of(
                "script = ExtResource(\"table_script\")",
                "Rows = Array[ExtResource(\"row_script\")]([SubResource(\"Card_1\")])"), statements(root));
    }

    @Test
    @DisplayName("R04 字符串的空格、等号、引号、括号和转义均属于完整右值")
    void preservesCompleteStringLiterals() throws IOException {
        Path source = copyTresProject(temporaryDirectory, "special-values.tres");

        Tresparser parser = new Tresparser(source.toString(), new ArrayList<>(), source.getParent().resolve("schema.json"));

        Table cards = findTable(parser.getparse(), "row_script");
        assertEquals("\"Card with spaces\"", cell(cards, 0, "DisplayName"));
        assertEquals("\"Note = \\\"quote\\\" [tag]\\nNext line\"", cell(cards, 0, "Notes"));
    }

    @Test
    @DisplayName("R05 WriteForward 替换调用方列表并保留所有行")
    void writeForwardTransfersParsedTablesToCaller() throws IOException {
        Path source = copyTresProject(temporaryDirectory, "two-rows.tres");
        ArrayList<Table> shared = tables(cardTable("stale"));
        Tresparser parser = new Tresparser(source.toString(), shared, source.getParent().resolve("schema.json"));

        parser.WriteForward();

        assertTrue(shared.stream().noneMatch(table -> "stale".equals(table.getextid())));
        Table cards = findTable(shared, "row_script");
        assertEquals(2, cards.rownum());
        assertEquals("Card_2", cell(cards, 1, "subid"));
        assertEquals("\"Dew\"", cell(cards, 1, "DisplayName"));
    }

    @Test
    @DisplayName("R06 WriteBack 将调用方数据写回目标并保持引用结构")
    void writeBackPersistsCallerValuesAndPreservesReferences() throws IOException {
        Path destination = copyTresProject(temporaryDirectory, "single-row.tres");
        Table cards = cardTable("row_script", new String[]{"Card_1", "1", "\"Updated card\"", "\"New note\""});
        Table head = statementTable("head",
                "[gd_resource type=\"Resource\" format=3]",
                "[ext_resource type=\"Script\" path=\"res://CardTable.gd\" id=\"table_script\"]",
                "[ext_resource type=\"Script\" path=\"res://CardRow.gd\" id=\"row_script\"]");
        Table tail = statementTable("tail", "[resource]");
        Table root = statementTable("root",
                "script = ExtResource(\"table_script\")",
                "Rows = Array[ExtResource(\"row_script\")]([SubResource(\"Card_1\")])");
        Tresparser parser = new Tresparser(destination.toString(), tables(cards, head, tail, root), destination.getParent().resolve("schema.json"));

        parser.WriteBack();

        String saved = Files.readString(destination, StandardCharsets.UTF_8);
        assertTrue(saved.matches("(?s).*DisplayName\\s*=\\s*\"Updated card\".*"), "目标文件应使用传入的行值");
        assertTrue(saved.contains("id=\"Card_1\""));
        assertTrue(saved.contains("ExtResource(\"row_script\")"));
        assertTrue(saved.contains("SubResource(\"Card_1\")"));
        assertFalse(saved.matches("(?s).*\\nsubid\\s*=.*"), "资源身份应写入声明头");
    }

    @Test
    @DisplayName("R07 非 TRES 输入应报告格式错误")
    void rejectsInvalidResourceHeader() throws IOException {
        Path invalid = temporaryDirectory.resolve("invalid.tres");
        Files.writeString(invalid, "this is not a TRES resource\n", StandardCharsets.UTF_8);

        assertThrows(IllegalArgumentException.class,
                () -> new Tresparser(invalid.toString(), new ArrayList<>()),
                "非法格式应报告可识别的参数或格式错误");
    }

    private static List<String> statements(Table table) {
        List<String> result = new ArrayList<>();
        for (int row = 0; row < table.rownum(); row++) {
            result.add(table.getvalue(row, 0));
        }
        return result;
    }
}
