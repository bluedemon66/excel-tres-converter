package analysis.parser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import analysis.schema.SchemaDefinition;
import analysis.schema.SchemaDefinition.Field;
import analysis.schema.SchemaDefinition.PropertyType;
import analysis.schema.SchemaPool;
import analysis.table.Table;
import static analysis.parser.ParserTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SchemaPoolParserTest {
    @TempDir Path directory;
    private SchemaPool pool;
    private String previous;

    @BeforeEach
    void useIsolatedPool() {
        previous = System.getProperty(SchemaPool.DIRECTORY_PROPERTY);
        pool = new SchemaPool(directory.resolve("pool"));
        System.setProperty(SchemaPool.DIRECTORY_PROPERTY, pool.directory().toString());
    }

    @AfterEach
    void restorePool() {
        if (previous == null) System.clearProperty(SchemaPool.DIRECTORY_PROPERTY);
        else System.setProperty(SchemaPool.DIRECTORY_PROPERTY, previous);
    }

    private SchemaDefinition weapon(String defaultValue) {
        return new SchemaDefinition("WeaponRow", "", List.of(
                new Field("Damage", PropertyType.INTEGER, defaultValue),
                new Field("Name", PropertyType.STRING, null)));
    }

    private Path tres(boolean explicitDamage) throws Exception {
        Path source = directory.resolve("weapons.tres");
        Files.writeString(source, """
                [gd_resource type="Resource" format=3]
                [ext_resource type="Script" path="res://weapons/WeaponRow.cs" id="row"]
                [sub_resource type="Resource" id="Weapon_1"]
                script = ExtResource("row")
                Name = "Sword"
                """ + (explicitDamage ? "Damage = 7\n" : "") + "[resource]\n", StandardCharsets.UTF_8);
        return source;
    }

    @Test
    void newlyImportedClassParsesWithoutBuiltInRegistration() throws Exception {
        pool.add(weapon("3"));
        Path source = tres(true);
        byte[] original = Files.readAllBytes(source);

        Table table = findTable(new Tresparser(source.toString(), new ArrayList<>()).getparse(), "row");

        assertEquals("7", cell(table, 0, "Damage"));
        assertEquals("\"Sword\"", cell(table, 0, "Name"));
        assertArrayEquals(original, Files.readAllBytes(source));
    }

    @Test
    void usesProvidedDefaultAndExplainsMissingDefault() throws Exception {
        var saved = pool.add(weapon("3"));
        Path source = tres(false);
        Table table = findTable(new Tresparser(source.toString(), new ArrayList<>()).getparse(), "row");
        assertEquals("3", cell(table, 0, "Damage"));

        pool.delete(saved.id());
        pool.add(weapon(null));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new Tresparser(source.toString(), new ArrayList<>()));
        assertTrue(error.getMessage().contains("Damage"));
        assertTrue(error.getMessage().contains("默认值"));
    }

    @Test
    void deletionTakesEffectOnTheNextRead() throws Exception {
        var saved = pool.add(weapon("3"));
        assertNotNull(new Templategetter("res://weapons/WeaponRow.cs"));
        pool.delete(saved.id());
        assertThrows(IllegalArgumentException.class, () -> new Templategetter("res://weapons/WeaponRow.cs"));
    }

    @Test
    void userFormatOverridesBuiltInAndDeletionRestoresIt() throws Exception {
        var saved = pool.add(new SchemaDefinition("CardRow", "", List.of(new Field("Damage", PropertyType.INTEGER, "1"))));
        Table custom = new Table();
        new Templategetter("res://script/cards/CardRow.cs").SetTableAttr(custom);
        assertEquals(2, custom.columnnum());

        pool.delete(saved.id());
        Table builtIn = new Table();
        new Templategetter("res://script/cards/CardRow.cs").SetTableAttr(builtIn);
        assertEquals(9, builtIn.columnnum());
    }

    @Test
    void explicitSchemaPathKeepsFixtureDefinitionsIndependent() throws Exception {
        pool.add(new SchemaDefinition("CardRow", "", List.of(new Field("WrongField", PropertyType.STRING, null))));
        Path source = copyTresProject(directory, "single-row.tres");
        Table table = findTable(new Tresparser(source.toString(), new ArrayList<>(),
                source.getParent().resolve("schema.json")).getparse(), "row_script");
        assertEquals(4, table.columnnum());
        assertEquals("1", cell(table, 0, "Id"));
    }
}
