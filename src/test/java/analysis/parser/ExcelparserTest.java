package analysis.parser;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.lang3.tuple.Pair;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import analysis.table.Table;

import static analysis.parser.ParserTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** 使用 POI 独立生成输入文件，验证 Excelparser 的公开入口。 */
class ExcelparserTest {
    @TempDir(cleanup = CleanupMode.ON_SUCCESS)
    Path temporaryDirectory;

    @Test
    @DisplayName("E01 读取单个工作表的模式、身份和数据")
    void readsSingleSheetAndPreservesValues() throws IOException {
        Path source = writeCards("cards.xlsx", "row_script");

        Excelparser parser = new Excelparser(source.toString(), tables(cardTable("row_script")));

        List<Table> parsed = parser.getparse();
        assertEquals(1, parsed.size());
        Table cards = findTable(parsed, "row_script");
        assertEquals(1, cards.rownum());
        assertEquals(4, cards.columnnum());
        assertEquals("Card_1", cell(cards, 0, "subid"));
        assertEquals("1", cell(cards, 0, "Id"));
        assertEquals("Ember", cell(cards, 0, "DisplayName"));
        assertEquals("First card", cell(cards, 0, "Notes"));
    }

    @Test
    @DisplayName("E02 多工作表保留业务表以及末尾的 head、tail、root")
    void readsBusinessAndStatementSheetsInWorkbookOrder() throws IOException {
        Path source = temporaryDirectory.resolve("with-shell.xlsx");
        try (Workbook workbook = new XSSFWorkbook()) {
            writeSheet(workbook, "row_script", cardSchema(),
                    new String[]{"Card_1", "1", "Ember", "First card"});
            writeSheet(workbook, "_head", List.of(Pair.of("head", "String")),
                    new String[]{"[gd_resource type=\"Resource\" format=3]"});
            writeSheet(workbook, "_tail", List.of(Pair.of("tail", "String")),
                    new String[]{"[resource]"});
            writeSheet(workbook, "_root", List.of(Pair.of("root", "String")),
                    new String[]{"Rows = Array[ExtResource(\"row_script\")]([SubResource(\"Card_1\")])"});
            save(workbook, source);
        }

        Excelparser parser = new Excelparser(source.toString(), tables(
                cardTable("row_script"), statementTable("head"), statementTable("tail"), statementTable("root")));

        List<Table> parsed = parser.getparse();
        assertEquals(4, parsed.size());
        assertEquals("row_script", parsed.get(0).getextid());
        assertEquals("head", parsed.get(1).getattributescopy().get(0).getLeft());
        assertEquals("tail", parsed.get(2).getattributescopy().get(0).getLeft());
        assertEquals("root", parsed.get(3).getattributescopy().get(0).getLeft());
        assertEquals("[resource]", parsed.get(2).getvalue(0, 0));
        assertTrue(parsed.get(3).getvalue(0, 0).contains("SubResource(\"Card_1\")"));
    }

    @Test
    @DisplayName("E03 允许列换序，并维持字段与值的对应")
    void acceptsReorderedColumnsWithoutMixingValues() throws IOException {
        Path source = temporaryDirectory.resolve("reordered.xlsx");
        List<Pair<String, String>> reordered = List.of(
                Pair.of("DisplayName", "String"), Pair.of("subid", "String"),
                Pair.of("Notes", "String"), Pair.of("Id", "Integer"));
        try (Workbook workbook = new XSSFWorkbook()) {
            writeSheet(workbook, "row_script", reordered,
                    new String[]{"Ember", "Card_1", "First card", "1"});
            save(workbook, source);
        }

        Excelparser parser = new Excelparser(source.toString(), tables(cardTable("row_script")));

        Table cards = findTable(parser.getparse(), "row_script");
        assertEquals("Card_1", cell(cards, 0, "subid"));
        assertEquals("1", cell(cards, 0, "Id"));
        assertEquals("Ember", cell(cards, 0, "DisplayName"));
        assertEquals("First card", cell(cards, 0, "Notes"));
    }

    @Test
    @DisplayName("E04 Integer 列可以读取 Excel 的数值单元格")
    void readsNumericCellUsingDeclaredIntegerType() throws IOException {
        Path source = temporaryDirectory.resolve("numeric.xlsx");
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = writeSheet(workbook, "row_script", cardSchema(),
                    new String[]{"Card_1", "1", "Ember", "First card"});
            sheet.getRow(2).getCell(1).setCellValue(1.0);
            save(workbook, source);
        }

        Excelparser parser = new Excelparser(source.toString(), tables(cardTable("row_script")));

        assertEquals("1", cell(findTable(parser.getparse(), "row_script"), 0, "Id"));
    }

    @Test
    @DisplayName("E05 未知属性列应报告格式错误")
    void rejectsUnknownColumnWithFormatError() throws IOException {
        Path source = temporaryDirectory.resolve("wrong-schema.xlsx");
        ArrayList<Pair<String, String>> wrongSchema = cardSchema();
        wrongSchema.set(1, Pair.of("UnknownId", "Integer"));
        try (Workbook workbook = new XSSFWorkbook()) {
            writeSheet(workbook, "row_script", wrongSchema,
                    new String[]{"Card_1", "1", "Ember", "First card"});
            save(workbook, source);
        }

        assertThrows(IllegalArgumentException.class,
                () -> new Excelparser(source.toString(), tables(cardTable("row_script"))),
                "输入格式不匹配时应报告格式错误");
    }

    @Test
    @DisplayName("E06 WriteBack 更新调用方的 Table 列表并保留全部数据")
    void writeBackTransfersParsedRowsToCaller() throws IOException {
        Path source = writeCards("import.xlsx", "row_script");
        byte[] original = Files.readAllBytes(source);
        ArrayList<Table> shared = tables(cardTable("row_script"));
        Excelparser parser = new Excelparser(source.toString(), shared);

        parser.WriteBack();

        assertEquals(1, shared.size());
        Table cards = findTable(shared, "row_script");
        assertEquals(1, cards.rownum());
        assertEquals("Card_1", cell(cards, 0, "subid"));
        assertEquals("Ember", cell(cards, 0, "DisplayName"));
        assertArrayEquals(original, Files.readAllBytes(source), "导入应保留源 Excel 内容");
    }

    @Test
    @DisplayName("E07 WriteForward 在目标路径建立可重新打开的 Excel")
    void writeForwardCreatesWorkbookAtDestination() throws IOException {
        Path destination = temporaryDirectory.resolve("new-export.xlsx");
        ArrayList<Table> sourceTables = tables(cardTable("row_script",
                new String[]{"Card_1", "1", "Ember", "First card"}));
        Excelparser parser = new Excelparser(destination.toString(), sourceTables);

        parser.WriteForward();

        assertTrue(Files.isRegularFile(destination), "导出结果应保存在构造时指定的路径");
        try (Workbook saved = WorkbookFactory.create(destination.toFile())) {
            assertEquals(1, saved.getNumberOfSheets());
            assertEquals("row_script", saved.getSheetAt(0).getSheetName());
            assertSavedCard(saved.getSheetAt(0), "Ember", "First card");
        }
    }

    @Test
    @DisplayName("E08 更新已有三张工作表时保留完整表头和目标数据")
    void writeForwardReplacesAllExistingSheetsAndPreservesHeaders() throws IOException {
        Path destination = temporaryDirectory.resolve("existing-export.xlsx");
        ArrayList<Table> sourceTables = new ArrayList<>();
        try (Workbook workbook = new XSSFWorkbook()) {
            for (String id : List.of("row_a", "row_b", "row_c")) {
                writeSheet(workbook, id, cardSchema(), new String[]{"Card_1", "1", "Old value", "Old note"});
                sourceTables.add(cardTable(id, new String[]{"Card_1", "1", "Updated card", "New note"}));
            }
            save(workbook, destination);
        }
        Excelparser parser = new Excelparser(destination.toString(), sourceTables);

        parser.WriteForward();

        try (Workbook saved = WorkbookFactory.create(destination.toFile())) {
            assertEquals(3, saved.getNumberOfSheets());
            for (String id : List.of("row_a", "row_b", "row_c")) {
                Sheet sheet = saved.getSheet(id);
                assertNotNull(sheet, "应保留目标工作表: " + id);
                assertSavedCard(sheet, "Updated card", "New note");
            }
        }
    }

    private Path writeCards(String filename, String sheetName) throws IOException {
        Path file = temporaryDirectory.resolve(filename);
        try (Workbook workbook = new XSSFWorkbook()) {
            writeSheet(workbook, sheetName, cardSchema(),
                    new String[]{"Card_1", "1", "Ember", "First card"});
            save(workbook, file);
        }
        return file;
    }

    private static Sheet writeSheet(Workbook workbook, String name,
            List<Pair<String, String>> schema, String[]... rows) {
        Sheet sheet = workbook.createSheet(name);
        Row names = sheet.createRow(0);
        Row types = sheet.createRow(1);
        for (int column = 0; column < schema.size(); column++) {
            names.createCell(column).setCellValue(schema.get(column).getLeft());
            types.createCell(column).setCellValue(schema.get(column).getRight());
        }
        for (int index = 0; index < rows.length; index++) {
            Row row = sheet.createRow(index + 2);
            for (int column = 0; column < rows[index].length; column++) {
                row.createCell(column).setCellValue(rows[index][column]);
            }
        }
        return sheet;
    }

    private static void save(Workbook workbook, Path destination) throws IOException {
        try (OutputStream output = Files.newOutputStream(destination)) {
            workbook.write(output);
        }
    }

    private static void assertSavedCard(Sheet sheet, String displayName, String notes) {
        List<Pair<String, String>> schema = cardSchema();
        java.util.Map<String, String> values = java.util.Map.of(
                "subid", "Card_1", "Id", "1", "DisplayName", displayName, "Notes", notes);
        java.util.Set<String> savedNames = new java.util.HashSet<>();
        for (int column = 0; column < schema.size(); column++) {
            assertNotNull(sheet.getRow(0).getCell(column), "每一列表头都应保留");
            String name = sheet.getRow(0).getCell(column).getStringCellValue();
            assertTrue(savedNames.add(name), "每个属性只占一列");
            assertTrue(schema.stream().anyMatch(attr -> attr.getLeft().equals(name)), "应保留已知列名");
            String type = schema.stream().filter(attr -> attr.getLeft().equals(name)).findFirst().orElseThrow().getRight();
            assertEquals(type, sheet.getRow(1).getCell(column).getStringCellValue());
            assertEquals(values.get(name), sheet.getRow(2).getCell(column).getStringCellValue());
        }
    }
}
