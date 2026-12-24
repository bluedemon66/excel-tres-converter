package analysis.schema;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import analysis.schema.SchemaDefinition.Field;
import analysis.schema.SchemaDefinition.PropertyType;
import static org.junit.jupiter.api.Assertions.*;

class SchemaPoolTest {
    @TempDir Path directory;

    static SchemaDefinition definition(String name, String path) {
        return new SchemaDefinition(name, path, List.of(
                new Field("Id", PropertyType.INTEGER, "1"),
                new Field("名称", PropertyType.STRING, "\"新物品\"")));
    }

    @Test
    void persistsUtf8FormatAndReopensIt() throws Exception {
        SchemaPool pool = new SchemaPool(directory);
        SchemaPool.Entry saved = pool.add(definition("物品行", "res://script/ItemRow.cs"));

        assertTrue(Files.readString(saved.file(), StandardCharsets.UTF_8).contains("新物品"));
        SchemaPool.Entry reopened = new SchemaPool(directory).list().get(0);
        assertEquals(saved.id(), reopened.id());
        assertEquals(SchemaCodec.validate(definition("物品行", "script/ItemRow.cs")), reopened.definition());
        assertTrue(saved.file().getFileName().toString().matches("[a-f0-9-]+\\.json"));
    }

    @Test
    void leavesUnspecifiedDefaultsAbsentAndPreservesLiteralTypes() {
        SchemaDefinition input = new SchemaDefinition("StatsRow", "", List.of(
                new Field("Name", PropertyType.STRING, null),
                new Field("Enabled", PropertyType.BOOLEAN, "true"),
                new Field("Scale", PropertyType.DOUBLE, "0.5"),
                new Field("Tint", PropertyType.COLOR, "Color(1, 1, 1, 1)"),
                new Field("Items", PropertyType.ARRAY, "Array[int]([])"),
                new Field("Offset", PropertyType.RAW, "Vector2(0, 0)")));

        String encoded = SchemaCodec.encode(input);
        assertEquals(input, SchemaCodec.decode(encoded));
        assertFalse(SchemaCodec.toTemplate(input).getAsJsonArray("fields").get(0).getAsJsonObject().has("default"));
    }

    static Stream<Arguments> invalidInputs() {
        return Stream.of(
                Arguments.of(new SchemaDefinition("", "", List.of()), "类名"),
                Arguments.of(new SchemaDefinition("Row", "", List.of()), "属性"),
                Arguments.of(new SchemaDefinition("Row", "../Row.cs", List.of(new Field("Id", PropertyType.INTEGER, "1"))), "路径"),
                Arguments.of(new SchemaDefinition("Row", "", List.of(new Field("script", PropertyType.STRING, null))), "解析器"),
                Arguments.of(new SchemaDefinition("Row", "", List.of(new Field("Id", PropertyType.INTEGER, "1"), new Field("Id", PropertyType.INTEGER, "2"))), "重复"),
                Arguments.of(new SchemaDefinition("Row", "", List.of(new Field("Id", PropertyType.INTEGER, "abc"))), "默认值"),
                Arguments.of(new SchemaDefinition("Row", "", List.of(new Field("Name", PropertyType.STRING, "text"))), "默认值"),
                Arguments.of(new SchemaDefinition("Row", "", List.of(new Field("Scale", PropertyType.DOUBLE, "1d"))), "默认值"),
                Arguments.of(new SchemaDefinition("Row", "", List.of(new Field("Id", null, "1"))), "类型"));
    }

    @ParameterizedTest
    @MethodSource("invalidInputs")
    void rejectsInvalidInputBeforeCreatingFiles(SchemaDefinition input, String message) throws Exception {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> new SchemaPool(directory).add(input));
        assertTrue(error.getMessage().contains(message));
        try (var files = Files.list(directory)) { assertEquals(0, files.count()); }
    }

    @Test
    void rejectsDuplicatesWithoutReplacingSavedData() throws Exception {
        SchemaPool pool = new SchemaPool(directory);
        var saved = pool.add(definition("WeaponRow", "script/WeaponRow.cs"));
        byte[] before = Files.readAllBytes(saved.file());

        assertThrows(IllegalArgumentException.class, () -> pool.add(definition("OtherName", "res://script/WeaponRow.cs")));
        assertArrayEquals(before, Files.readAllBytes(saved.file()));
        assertEquals(1, pool.list().size());
    }

    @Test
    void prioritizesExactPathAndReportsAmbiguousClassNames() throws Exception {
        SchemaPool pool = new SchemaPool(directory);
        pool.add(definition("GameA.WeaponRow", ""));
        pool.add(definition("GameB.WeaponRow", ""));
        pool.add(definition("SpecificRow", "script/WeaponRow.cs"));

        assertEquals("SpecificRow", pool.findTemplate("res://script/WeaponRow.cs").get("name").getAsString());
        assertThrows(IllegalArgumentException.class, () -> pool.findTemplate("res://other/WeaponRow.cs"));
    }

    @Test
    void deletesOnlySelectedFormatAndPersistsDeletion() throws Exception {
        SchemaPool pool = new SchemaPool(directory);
        var selected = pool.add(definition("WeaponRow", ""));
        var other = pool.add(definition("PlayerRow", ""));
        byte[] untouched = Files.readAllBytes(other.file());

        assertTrue(pool.delete(selected.id()));
        assertFalse(pool.delete(selected.id()));
        assertEquals(List.of(other.id()), new SchemaPool(directory).list().stream().map(SchemaPool.Entry::id).toList());
        assertArrayEquals(untouched, Files.readAllBytes(other.file()));
        assertThrows(IllegalArgumentException.class, () -> pool.delete("../outside"));
    }

    @Test
    void reportsCorruptFileAndPreservesIt() throws Exception {
        Path damaged = directory.resolve(UUID.randomUUID() + ".json");
        Files.writeString(damaged, "broken", StandardCharsets.UTF_8);
        SchemaPool pool = new SchemaPool(directory);

        IOException error = assertThrows(IOException.class, pool::list);
        assertTrue(error.getMessage().contains(damaged.getFileName().toString()));
        assertThrows(IOException.class, () -> pool.add(definition("WeaponRow", "")));
        assertEquals("broken", Files.readString(damaged, StandardCharsets.UTF_8));
    }

    @Test
    void deletionRejectsAReplacedDirectory() throws Exception {
        SchemaPool pool = new SchemaPool(directory);
        var entry = pool.add(definition("WeaponRow", ""));
        Files.delete(entry.file());
        Files.createDirectory(entry.file());
        assertThrows(IOException.class, () -> pool.delete(entry.id()));
        assertTrue(Files.isDirectory(entry.file()));
    }
}
