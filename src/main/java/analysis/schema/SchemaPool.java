package analysis.schema;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.google.gson.JsonObject;

/** 一个用户格式对应一个 JSON 文件。提供持久化、查看、删除与脚本匹配。 */
public final class SchemaPool {
    public static final String DIRECTORY_PROPERTY = "excel.tres.schemaPool";
    private final Path directory;

    public record Entry(String id, Path file, SchemaDefinition definition) {
        @Override public String toString() {
            return definition.className() + (definition.scriptPath().isEmpty() ? "" : " — " + definition.scriptPath());
        }
    }

    public SchemaPool(Path directory) { this.directory = directory.toAbsolutePath().normalize(); }

    public static SchemaPool defaultPool() {
        String configured = System.getProperty(DIRECTORY_PROPERTY);
        return new SchemaPool(configured == null || configured.isBlank()
                ? Path.of(System.getProperty("user.home"), ".excel-tres-converter", "schemas") : Path.of(configured));
    }

    public Path directory() { return directory; }

    public List<Entry> list() throws IOException {
        if (!Files.exists(directory)) return List.of();
        ArrayList<Entry> result = new ArrayList<>();
        try (var files = Files.list(directory)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList()) {
                try {
                    if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("格式应为普通文件。");
                    String filename = file.getFileName().toString();
                    String id = filename.substring(0, filename.length() - 5);
                    checkedFile(id);
                    result.add(new Entry(id, file, SchemaCodec.decode(Files.readString(file, StandardCharsets.UTF_8))));
                } catch (RuntimeException | IOException error) {
                    throw new IOException("读取格式失败：" + file.getFileName() + "；" + error.getMessage(), error);
                }
            }
        }
        result.sort(Comparator.comparing(e -> e.definition().className()));
        return List.copyOf(result);
    }

    public Entry add(SchemaDefinition input) throws IOException {
        SchemaDefinition definition = SchemaCodec.validate(input);
        for (Entry entry : list()) {
            SchemaDefinition existing = entry.definition();
            if ((!definition.scriptPath().isEmpty() && definition.scriptPath().equals(existing.scriptPath()))
                    || (definition.className().equals(existing.className()) && definition.scriptPath().equals(existing.scriptPath()))) {
                throw new IllegalArgumentException("格式已存在：" + existing.className() + "。可选中查看或删除后重新导入。");
            }
        }
        Files.createDirectories(directory);
        String id = UUID.randomUUID().toString();
        Path target = checkedFile(id);
        Path temporary = Files.createTempFile(directory, "schema-", ".tmp");
        try {
            Files.writeString(temporary, SchemaCodec.encode(definition), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException error) {
                Files.move(temporary, target);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
        return new Entry(id, target, definition);
    }

    public boolean delete(String id) throws IOException {
        Path file = checkedFile(id);
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS) && !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("格式文件应为普通文件。");
        }
        return Files.deleteIfExists(file);
    }

    public JsonObject findTemplate(String resourcePath) throws IOException {
        String path = SchemaCodec.normalizePath(resourcePath);
        List<Entry> entries = list();
        List<Entry> exact = entries.stream().filter(e -> !e.definition().scriptPath().isEmpty()
                && e.definition().scriptPath().equals(path)).toList();
        if (!exact.isEmpty()) return unique(exact, resourcePath);
        String filename = path.substring(path.lastIndexOf('/') + 1);
        int dot = filename.lastIndexOf('.');
        String simpleName = dot < 0 ? filename : filename.substring(0, dot);
        List<Entry> byName = entries.stream().filter(e -> e.definition().scriptPath().isEmpty())
                .filter(e -> e.definition().className().substring(e.definition().className().lastIndexOf('.') + 1)
                        .equals(simpleName)).toList();
        return byName.isEmpty() ? null : unique(byName, resourcePath);
    }

    private JsonObject unique(List<Entry> entries, String path) {
        if (entries.size() != 1) throw new IllegalArgumentException("多个格式匹配脚本 " + path + "，请补充明确的脚本路径。");
        return SchemaCodec.toTemplate(entries.get(0).definition());
    }

    private Path checkedFile(String id) {
        if (id == null || !UUID.fromString(id).toString().equals(id)) throw new IllegalArgumentException("格式编号无效。");
        Path file = directory.resolve(id + ".json").normalize();
        if (!file.getParent().equals(directory)) throw new IllegalArgumentException("格式路径无效。");
        return file;
    }
}
