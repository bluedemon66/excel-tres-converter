package analysis.parser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.lang3.tuple.Pair;

import analysis.table.Table;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** 为两个解析器测试准备固定输入，通过 Table 的公开接口读取结果。 */
final class ParserTestSupport {
    private ParserTestSupport() {
    }

    static ArrayList<Pair<String, String>> cardSchema() {
        return new ArrayList<>(List.of(
                Pair.of("subid", "String"),
                Pair.of("Id", "Integer"),
                Pair.of("DisplayName", "String"),
                Pair.of("Notes", "String")));
    }

    static Table cardTable(String extid, String[]... rows) {
        Table table = new Table();
        table.setattributes(cardSchema());
        table.setextid(extid);
        for (String[] row : rows) {
            ArrayList<Pair<String, String>> ordered = table.getattributescopy();
            ArrayList<String> values = new ArrayList<>();
            for (Pair<String, String> column : ordered) {
                values.add(row[cardSchema().indexOf(column)]);
            }
            assertTrue(table.tryinsert(ordered, values),
                    "测试前置条件：合法行应可以写入 Table");
        }
        return table;
    }

    static Table statementTable(String kind, String... statements) {
        Table table = new Table();
        ArrayList<Pair<String, String>> schema = new ArrayList<>(List.of(Pair.of(kind, "String")));
        table.setattributes(schema);
        table.setextid("_" + kind);
        for (String statement : statements) {
            assertTrue(table.tryinsert(new ArrayList<>(schema),
                    new ArrayList<>(List.of(statement))));
        }
        return table;
    }

    static ArrayList<Table> tables(Table... entries) {
        return new ArrayList<>(List.of(entries));
    }

    static Table findTable(List<Table> tables, String extid) {
        return tables.stream().filter(table -> extid.equals(table.getextid())).findFirst()
                .orElseThrow(() -> new AssertionError("缺少预期的 Table: " + extid));
    }

    static String cell(Table table, int row, String columnName) {
        List<Pair<String, String>> schema = table.getattributescopy();
        for (int column = 0; column < schema.size(); column++) {
            if (columnName.equals(schema.get(column).getLeft())) {
                return table.getvalue(row, column);
            }
        }
        return fail("缺少预期列: " + columnName);
    }

    static Path copyTresProject(Path directory, String resource) throws IOException {
        Path root = Files.createDirectories(directory.resolve("godot-fixture"));
        for (String file : List.of("project.godot", "CardRow.gd", "CardTable.gd", "schema.json",
                "single-row.tres", "two-rows.tres", "special-values.tres")) {
            try (InputStream input = ParserTestSupport.class.getResourceAsStream(
                    "/analysis/parser/godot/" + file)) {
                if (input == null) {
                    throw new IOException("缺少测试资源: " + file);
                }
                Files.copy(input, root.resolve(file));
            }
        }
        return root.resolve(resource);
    }
}
