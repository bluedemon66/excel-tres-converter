package analysis.parser;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import logic.Core;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static analysis.parser.ParserTestSupport.cell;
import static analysis.parser.ParserTestSupport.copyTresProject;
import static analysis.parser.ParserTestSupport.findTable;
import static org.junit.jupiter.api.Assertions.*;

class ConversionIT {
    @TempDir Path directory;

    @Test
    void editsOneCellAndPreservesOtherRowsAndReferences() throws Exception {
        Path resource = copyTresProject(directory, "two-rows.tres");
        Path workbook = directory.resolve("cards.xlsx");
        byte[] original = Files.readAllBytes(resource);
        new Core().trestoexcel(resource.toString(), workbook.toString());
        assertArrayEquals(original, Files.readAllBytes(resource));

        try (var input = Files.newInputStream(workbook);
             var book = WorkbookFactory.create(input)) {
            var sheet = book.getSheet("row_script");
            int nameColumn = -1;
            for (var column : sheet.getRow(0)) {
                if ("DisplayName".equals(column.getStringCellValue())) {
                    nameColumn = column.getColumnIndex();
                }
            }
            assertTrue(nameColumn >= 0, "Missing DisplayName column");
            var name = sheet.getRow(2).getCell(nameColumn);
            assertEquals("\"Ember\"", name.getStringCellValue());
            name.setCellValue("\"微光\"");
            try (var output = Files.newOutputStream(workbook)) {
                book.write(output);
            }
        }

        new Core().exceltotres(workbook.toString(), resource.toString());
        var tables = new Tresparser(resource.toString(), new ArrayList<>()).getparse();
        var cards = findTable(tables, "row_script");
        assertEquals(2, cards.rownum());
        assertEquals("\"微光\"", cell(cards, 0, "DisplayName"));
        assertEquals("\"Dew\"", cell(cards, 1, "DisplayName"));
        assertEquals("Card_1", cell(cards, 0, "subid"));
        assertEquals("Card_2", cell(cards, 1, "subid"));
        assertEquals("Rows = Array[ExtResource(\"row_script\")]([SubResource(\"Card_1\"), SubResource(\"Card_2\")])",
                findTable(tables, "_root").getvalue(1, 0));
    }

    @Test
    void preservesQuotedStringsAndEscapesThroughExcel() throws Exception {
        Path resource = copyTresProject(directory, "special-values.tres");
        Path workbook = directory.resolve("escaped.xlsx");
        new Core().trestoexcel(resource.toString(), workbook.toString());
        new Core().exceltotres(workbook.toString(), resource.toString());

        var tables = new Tresparser(resource.toString(), new ArrayList<>()).getparse();
        var card = findTable(tables, "row_script");
        assertEquals("\"Card with spaces\"", cell(card, 0, "DisplayName"));
        assertEquals("\"Note = \\\"quote\\\" [tag]\\nNext line\"", cell(card, 0, "Notes"));
    }
}
