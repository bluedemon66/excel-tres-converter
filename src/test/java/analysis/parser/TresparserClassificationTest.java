package analysis.parser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import analysis.table.Table;
import static analysis.parser.ParserTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** 按用户约定验证头、sub 赋值序列、尾的分类与状态转移。 */
class TresparserClassificationTest {
    private static final String LATE_EXT = "[ext_resource type=\"Texture2D\" path=\"res://icon.svg\" id=\"late_icon\"]";
    @TempDir Path directory;

    @Test
    @DisplayName("C01 没有 sub 时，resource 标记仍归 tail")
    void separatesRootMarkerWithoutSub() throws Exception {
        Path source = directory.resolve("empty.tres");
        Files.writeString(source, "[gd_resource type=\"Resource\" format=3]\n[resource]\n", StandardCharsets.UTF_8);

        Tresparser parser = new Tresparser(source.toString(), new ArrayList<>());

        assertEquals(List.of("[gd_resource type=\"Resource\" format=3]"), statements(head(parser)));
        assertEquals(List.of("[resource]"), statements(tail(parser)));
        assertEquals(0, root(parser).rownum());
    }

    @Test
    @DisplayName("C02 没有 sub 时，根赋值进入最后的 root 表")
    void separatesRootAssignmentsWithoutSub() throws Exception {
        Path source = directory.resolve("root-only.tres");
        Files.writeString(source, "[gd_resource type=\"Resource\" format=3]\n[resource]\nresource_name = \"Root only\"\n", StandardCharsets.UTF_8);

        Tresparser parser = new Tresparser(source.toString(), new ArrayList<>());

        assertEquals(List.of("[gd_resource type=\"Resource\" format=3]"), statements(head(parser)));
        assertEquals(List.of("[resource]"), statements(tail(parser)));
        assertEquals(List.of("resource_name = \"Root only\""), statements(root(parser)));
    }

    @Test
    @DisplayName("C03 两个 sub 之间的 ext 归头，两个 sub 的赋值各自完整保留")
    void movesInterleavedExtToHeadAndKeepsRowsSeparate() throws Exception {
        Path source = fixture("two-rows.tres");
        String text = Files.readString(source, StandardCharsets.UTF_8)
                .replace("[sub_resource type=\"Resource\" id=\"Card_2\"]", LATE_EXT + "\n\n[sub_resource type=\"Resource\" id=\"Card_2\"]");
        Files.writeString(source, text, StandardCharsets.UTF_8);
        byte[] before = Files.readAllBytes(source);

        Tresparser parser = parse(source);

        Table cards = findTable(parser.getparse(), "row_script");
        assertEquals(2, cards.rownum());
        assertEquals("\"Ember\"", cell(cards, 0, "DisplayName"));
        assertEquals("\"First card\"", cell(cards, 0, "Notes"));
        assertEquals("\"Dew\"", cell(cards, 1, "DisplayName"));
        assertEquals("\"Last card\"", cell(cards, 1, "Notes"));
        assertEquals(4, head(parser).rownum());
        assertEquals(LATE_EXT, statements(head(parser)).get(3));
        assertEquals(List.of("[resource]"), statements(tail(parser)));
        assertEquals(rootStatements(), statements(root(parser)));
        assertArrayEquals(before, Files.readAllBytes(source));
    }

    @Test
    @DisplayName("C04 尾段出现之后再遇 ext，ext 仍归头且保留尾段赋值")
    void movesExtAfterTailToHead() throws Exception {
        Path source = fixture("two-rows.tres");
        Files.writeString(source, Files.readString(source, StandardCharsets.UTF_8).stripTrailing()
                + "\n\n" + LATE_EXT + "\n", StandardCharsets.UTF_8);

        Tresparser parser = parse(source);

        assertTrue(statements(head(parser)).contains(LATE_EXT));
        assertEquals(List.of("[resource]"), statements(tail(parser)));
        assertEquals(rootStatements(), statements(root(parser)));
        assertEquals(2, findTable(parser.getparse(), "row_script").rownum());
    }

    @Test
    @DisplayName("C05 文件结束提交当前 sub，最后一条赋值保持完整")
    void commitsSubAtEofWithoutTrailingNewline() throws Exception {
        Path source = fixture("single-row.tres");
        String text = Files.readString(source, StandardCharsets.UTF_8);
        Files.writeString(source, text.substring(0, text.indexOf("[resource]")).stripTrailing(), StandardCharsets.UTF_8);

        Tresparser parser = parse(source);

        Table cards = findTable(parser.getparse(), "row_script");
        assertEquals(1, cards.rownum());
        assertEquals("Card_1", cell(cards, 0, "subid"));
        assertEquals("\"First card\"", cell(cards, 0, "Notes"));
        assertEquals(0, tail(parser).rownum());
        assertEquals(0, root(parser).rownum());
        assertEquals(Table.getrootattr(), root(parser).getattributescopy());
    }

    @Test
    @DisplayName("C06 ext 结束前一个 sub 后清空累计序列，下一行使用自己的值或默认值")
    void startsFreshAssignmentSequenceAfterExt() throws Exception {
        Path source = fixture("two-rows.tres");
        String text = Files.readString(source, StandardCharsets.UTF_8)
                .replace("[sub_resource type=\"Resource\" id=\"Card_2\"]", LATE_EXT + "\n\n[sub_resource type=\"Resource\" id=\"Card_2\"]")
                .replace("DisplayName = \"Dew\"", "").replace("Notes = \"Last card\"", "");
        Files.writeString(source, text, StandardCharsets.UTF_8);

        Tresparser parser = parse(source);

        Table cards = findTable(parser.getparse(), "row_script");
        assertEquals("\"Ember\"", cell(cards, 0, "DisplayName"));
        assertEquals("2", cell(cards, 1, "Id"));
        assertEquals("\"\"", cell(cards, 1, "DisplayName"));
        assertEquals("\"\"", cell(cards, 1, "Notes"));
        assertEquals(List.of("[resource]"), statements(tail(parser)));
        assertEquals(rootStatements(), statements(root(parser)));
    }

    private Path fixture(String name) throws Exception { return copyTresProject(directory, name); }
    private Tresparser parse(Path source) {
        return new Tresparser(source.toString(), new ArrayList<>(), source.getParent().resolve("schema.json"));
    }
    private static Table head(Tresparser parser) {
        return parser.getparse().get(parser.getparse().size() - 3);
    }
    private static Table tail(Tresparser parser) {
        return parser.getparse().get(parser.getparse().size() - 2);
    }
    private static Table root(Tresparser parser) {
        return parser.getparse().get(parser.getparse().size() - 1);
    }
    private static List<String> rootStatements() {
        return List.of("script = ExtResource(\"table_script\")",
                "Rows = Array[ExtResource(\"row_script\")]([SubResource(\"Card_1\"), SubResource(\"Card_2\")])");
    }
    private static List<String> statements(Table table) {
        ArrayList<String> result = new ArrayList<>();
        for (int row = 0; row < table.rownum(); row++) result.add(table.getvalue(row, 0));
        return result;
    }
}
