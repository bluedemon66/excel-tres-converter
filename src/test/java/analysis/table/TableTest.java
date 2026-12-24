package analysis.table;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.lang3.tuple.Pair;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Table 的行为测试。每个测试使用独立输入，预期来自表格的使用约定。
 */
class TableTest {

    @Test
    @DisplayName("T01 新表报告 0 行、1 列")
    void newTableReportsZeroRowsAndOneColumn() {
        // Arrange：创建一个新的测试对象。
        Table table = new Table();

        // Act + Assert：观察新表的行列数量。
        assertEquals(0, table.rownum(), "新表应有 0 行数据");
        assertEquals(1, table.columnnum(), "新表应包含默认的 subid 列");
    }

    @Test
    @DisplayName("T02 设置列以后，可以完整取回列名与类型")
    void configuredSchemaCanBeReadBack() {
        // Arrange：准备预先确定的列模式。
        ArrayList<Pair<String, String>> expected = cardSchema();
        Table table = new Table();

        // Act：设置列模式，再读取公开接口返回的列信息。
        table.setattributes(new ArrayList<>(expected));
        List<Pair<String, String>> actual = table.getattributescopy();

        // Assert：按列名和类型比较完整内容。
        assertEquals(expected.size(), actual.size(), "所有列都应被保留");
        assertTrue(actual.containsAll(expected), "返回结果应包含每个列名及其类型");
    }

    @Test
    @DisplayName("T03 插入一行合法数据后，可以按列位置读回原值")
    void insertingValidRowPreservesCellValues() {
        // Arrange
        Table table = emptyCardTable();

        // Act
        boolean inserted = table.tryinsert(cardSchema(), values("Card_1", "1", "Ember"));

        // Assert
        assertTrue(inserted, "与列模式一致的合法数据应插入成功");
        assertEquals(1, table.rownum(), "成功插入后应有 1 行");
        assertEquals(3, table.columnnum(), "列模式应保持为 3 列");
        assertEquals("Card_1", table.getvalue(0, 0));
        assertEquals("1", table.getvalue(0, 1));
        assertEquals("Ember", table.getvalue(0, 2));
    }

    @Test
    @DisplayName("T04 把 Integer 单元格修改为合法整数应成功")
    void validIntegerUpdateIsAccepted() {
        // Arrange
        Table table = singleCardTable();

        // Act
        boolean updated = table.tryset(0, 1, "2");

        // Assert
        assertTrue(updated, "Id 从 1 改为合法整数 2 应成功");
        assertEquals("2", table.getvalue(0, 1));
        assertEquals("Card_1", table.getvalue(0, 0), "资源身份应保持原值");
        assertEquals("Ember", table.getvalue(0, 2), "其他单元格应保持原值");
    }

    @Test
    @DisplayName("T05 非法整数修改被拒绝，并保留旧值")
    void invalidIntegerUpdateKeepsPreviousValue() {
        // Arrange
        Table table = singleCardTable();

        // Act
        boolean updated = table.tryset(0, 1, "not-an-int");

        // Assert
        assertFalse(updated, "Integer 列应拒绝非法整数文本");
        assertEquals("1", table.getvalue(0, 1), "被拒绝的修改应保留旧值");
    }

    @Test
    @DisplayName("T06 含有非法整数的新行被拒绝，并保留原表")
    void invalidIntegerInsertKeepsPreviousRows() {
        // Arrange
        Table table = singleCardTable();

        // Act
        boolean inserted = table.tryinsert(
                cardSchema(), values("Card_2", "not-an-int", "Dew"));

        // Assert
        assertFalse(inserted, "新行中的每个值也应符合列类型");
        assertEquals(1, table.rownum(), "被拒绝的插入应保留原行数");
        assertEquals("Card_1", table.getvalue(0, 0));
    }

    @Test
    @DisplayName("T07 值数量少于列数量时拒绝插入")
    void incompleteRowIsRejected() {
        // Arrange
        Table table = emptyCardTable();

        // Act：三列模式只提供两个值。
        boolean inserted = table.tryinsert(cardSchema(), values("Card_1", "1"));

        // Assert
        assertFalse(inserted, "一行数据应为每一列提供一个值");
        assertEquals(0, table.rownum(), "被拒绝的插入应保留原行数");
    }

    @Test
    @DisplayName("T08 复制表格应保留 extid、列模式和所有行值")
    void copyingTablePreservesSchemaAndRows() {
        // Arrange：使用独立的常量作为预期。
        Table source = singleCardTable();
        source.setextid("2_row");
        Table destination = new Table();

        // Act
        source.copytable(destination);

        // Assert
        assertEquals("2_row", destination.getextid());
        assertEquals(3, destination.columnnum(), "复制应保留三列模式");
        assertEquals(1, destination.rownum(), "复制应包含源表的数据行");
        assertEquals("Card_1", destination.getvalue(0, 0));
        assertEquals("1", destination.getvalue(0, 1));
        assertEquals("Ember", destination.getvalue(0, 2));
    }

    @Test
    @DisplayName("T09 列名及类型相同、顺序变化时格式仍匹配")
    void columnPermutationKeepsSameFormat() {
        // Arrange：项目约定 Excel 可以调整列的顺序。
        Table original = emptyCardTable();
        Table reordered = new Table();
        reordered.setattributes(new ArrayList<>(List.of(
                Pair.of("DisplayName", "String"),
                Pair.of("subid", "String"),
                Pair.of("Id", "Integer"))));

        // Act
        boolean same = original.sameformat(reordered);

        // Assert
        assertTrue(same, "列顺序变化后，列名与类型应仍能匹配");
    }

    @Test
    @DisplayName("T10 列数量不同的表格格式应不匹配")
    void differentColumnCountIsRejected() {
        // Arrange
        Table original = emptyCardTable();
        Table shorter = new Table();
        shorter.setattributes(new ArrayList<>(List.of(
                Pair.of("subid", "String"),
                Pair.of("Id", "Integer"))));

        // Act
        boolean same = original.sameformat(shorter);

        // Assert
        assertFalse(same, "缺少一列时应判定格式不匹配");
    }

    private static ArrayList<Pair<String, String>> cardSchema() {
        return new ArrayList<>(List.of(
                Pair.of("subid", "String"),
                Pair.of("Id", "Integer"),
                Pair.of("DisplayName", "String")));
    }

    private static Table emptyCardTable() {
        Table table = new Table();
        table.setattributes(cardSchema());
        return table;
    }

    private static Table singleCardTable() {
        Table table = emptyCardTable();
        assertTrue(table.tryinsert(cardSchema(), values("Card_1", "1", "Ember")),
                "测试前置条件：先准备一行合法数据");
        return table;
    }

    private static ArrayList<String> values(String... cells) {
        return new ArrayList<>(List.of(cells));
    }
}
