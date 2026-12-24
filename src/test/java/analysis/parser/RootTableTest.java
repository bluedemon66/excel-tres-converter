package analysis.parser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import analysis.table.Table;
import logic.Core;

import static analysis.parser.ParserTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** 验证 root 的存储契约，以及解析器、Excel 文件与逻辑入口之间的交接。 */
class RootTableTest {
    @TempDir Path directory;

    @Test
    @DisplayName("ROOT01 最后一条根赋值没有换行时仍完整保存")
    void collectsRootThroughEofWithoutLeakingIntoSub() throws Exception {
        Path source = copyTresProject(directory, "single-row.tres");
        Files.writeString(source, Files.readString(source).stripTrailing(), StandardCharsets.UTF_8);

        Tresparser parser = parse(source);

        Table root = last(parser.getparse());
        assertEquals("_root", root.getextid());
        assertEquals(Table.getrootattr(), root.getattributescopy());
        assertEquals(2, root.rownum());
        assertEquals("script = ExtResource(\"table_script\")", root.getvalue(0, 0));
        assertEquals("Rows = Array[ExtResource(\"row_script\")]([SubResource(\"Card_1\")])", root.getvalue(1, 0));
        assertEquals(1, findTable(parser.getparse(), "row_script").rownum());
        assertEquals("\"First card\"", cell(findTable(parser.getparse(), "row_script"), 0, "Notes"));
    }

    @Test
    @DisplayName("ROOT02 空 root 在复制及 Excel 往返后仍只有 root:String 一列")
    void preservesEmptyRootSchemaThroughCopiesAndWorkbook() throws Exception {
        Path source = directory.resolve("empty-root.tres");
        Files.writeString(source, "[gd_resource type=\"Resource\" format=3]\n[resource]", StandardCharsets.UTF_8);
        ArrayList<Table> shared = new ArrayList<>();
        Tresparser parser = new Tresparser(source.toString(), shared);
        parser.WriteForward();
        assertEquals(3, shared.size());
        assertEquals(Table.getrootattr(), last(shared).getattributescopy());
        assertEquals(0, last(shared).rownum());
        Path excel = directory.resolve("empty-root.xlsx");

        new Excelparser(excel.toString(), shared).WriteForward();
        Excelparser reader = new Excelparser(excel.toString(), shared);
        reader.WriteBack();

        assertEquals(Table.getheadattr(), shared.get(0).getattributescopy());
        assertEquals(Table.gettailattr(), shared.get(1).getattributescopy());
        assertEquals(Table.getrootattr(), last(shared).getattributescopy());
        assertEquals(0, last(shared).rownum());
        parser.WriteBack();
        assertEquals("[gd_resource type=\"Resource\" format=3]\n\n[resource]\n", Files.readString(source));
    }

    @Test
    @DisplayName("ROOT03 TRES 经 Excel 往返后，根脚本和 Rows 引用保持完整")
    void roundTripsRootAndBusinessValuesThroughExcel() throws Exception {
        Path source = copyTresProject(directory, "two-rows.tres");
        ArrayList<Table> shared = new ArrayList<>();
        Tresparser parser = new Tresparser(source.toString(), shared, source.getParent().resolve("schema.json"));
        parser.WriteForward();
        List<String> originalRoot = rootStatements(last(shared));
        Path excel = directory.resolve("round-trip.xlsx");

        new Excelparser(excel.toString(), shared).WriteForward();
        new Excelparser(excel.toString(), shared).WriteBack();
        parser.WriteBack();
        Tresparser reloaded = parse(source);

        assertEquals(originalRoot, rootStatements(last(reloaded.getparse())));
        Table cards = findTable(reloaded.getparse(), "row_script");
        assertEquals(2, cards.rownum());
        assertEquals("\"Ember\"", cell(cards, 0, "DisplayName"));
        assertEquals("\"Dew\"", cell(cards, 1, "DisplayName"));
        assertFalse(Files.readString(source).contains("\nsubid ="));
    }

    @Test
    @DisplayName("ROOT04 Core 导出、修改根赋值、再导入到隔离 TRES")
    void coreImportsEditedRootFromWorkbook() throws Exception {
        Path source = directory.resolve("cards.tres");
        Files.writeString(source, """
                [gd_resource type="Resource" format=3]
                [ext_resource type="Script" path="res://script/cards/CardTable.cs" id="table_script"]
                [ext_resource type="Script" path="res://script/cards/CardRow.cs" id="row_script"]
                [sub_resource type="Resource" id="Card_1"]
                script = ExtResource("row_script")
                Id = 1
                DisplayName = "Ember"
                [resource]
                script = ExtResource("table_script")
                Rows = Array[ExtResource("row_script")]([SubResource("Card_1")])
                """, StandardCharsets.UTF_8);
        Path excel = directory.resolve("cards.xlsx");
        Core core = new Core();
        core.createxcle(source.toString(), excel.toString());
        try (var input = Files.newInputStream(excel); Workbook workbook = WorkbookFactory.create(input)) {
            assertEquals("_root", workbook.getSheetName(workbook.getNumberOfSheets() - 1));
            var root = workbook.getSheet("_root");
            assertEquals("root", root.getRow(0).getCell(0).getStringCellValue());
            assertEquals("String", root.getRow(1).getCell(0).getStringCellValue());
            root.createRow(root.getLastRowNum() + 1).createCell(0)
                    .setCellValue("resource_name = \"Changed root\"");
            try (var output = Files.newOutputStream(excel)) { workbook.write(output); }
        }

        core.wirtebacktres(excel.toString(), source.toString());

        Tresparser reloaded = new Tresparser(source.toString(), new ArrayList<>());
        assertEquals(List.of("script = ExtResource(\"table_script\")",
                "Rows = Array[ExtResource(\"row_script\")]([SubResource(\"Card_1\")])",
                "resource_name = \"Changed root\""), rootStatements(last(reloaded.getparse())));
        assertEquals(1, findTable(reloaded.getparse(), "row_script").rownum());
    }

    @Test
    @DisplayName("ROOT05 Excel 末尾三个工作表顺序错误时拒绝导入")
    void rejectsWorkbookWithRootMovedBeforeShell() throws Exception {
        Path source = directory.resolve("root-only.tres");
        Files.writeString(source, "[gd_resource type=\"Resource\" format=3]\n[resource]\nresource_name = \"Root\"\n");
        ArrayList<Table> schema = new Tresparser(source.toString(), new ArrayList<>()).getparse();
        Path excel = directory.resolve("reordered-root.xlsx");
        new Excelparser(excel.toString(), schema).WriteForward();
        try (var input = Files.newInputStream(excel); Workbook workbook = WorkbookFactory.create(input)) {
            workbook.setSheetOrder("_root", 0);
            try (var output = Files.newOutputStream(excel)) { workbook.write(output); }
        }
        byte[] original = Files.readAllBytes(source);

        assertThrows(IllegalArgumentException.class, () -> new Core().exceltotres(excel.toString(), source.toString()));

        assertArrayEquals(original, Files.readAllBytes(source));
    }

    @Test
    @DisplayName("ROOT06 旧的 head/tail 双表布局在写文件前报告错误")
    void rejectsLegacyLayoutWithoutChangingTres() throws Exception {
        Path source = directory.resolve("legacy.tres");
        Files.writeString(source, "[gd_resource type=\"Resource\" format=3]\n[resource]\n");
        byte[] original = Files.readAllBytes(source);
        Tresparser parser = new Tresparser(source.toString(), tables(statementTable("head"), statementTable("tail")));

        assertThrows(IllegalArgumentException.class, parser::WriteBack);

        assertArrayEquals(original, Files.readAllBytes(source));
    }

    private Tresparser parse(Path source) {
        return new Tresparser(source.toString(), new ArrayList<>(), source.getParent().resolve("schema.json"));
    }
    private static Table last(List<Table> tables) { return tables.get(tables.size() - 1); }
    private static List<String> rootStatements(Table root) {
        ArrayList<String> statements = new ArrayList<>();
        for (int row = 0; row < root.rownum(); row++) statements.add(root.getvalue(row, 0));
        return statements;
    }
}
