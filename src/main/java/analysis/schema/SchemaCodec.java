package analysis.schema;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import analysis.schema.SchemaDefinition.Field;

/** 负责用户输入校验和 JSON 转换，供界面与格式池共同使用。 */
public final class SchemaCodec {
    private static final Pattern IDENTIFIER = Pattern.compile("[\\p{L}_][\\p{L}\\p{N}_]*");
    private static final Pattern DECIMAL = Pattern.compile("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?");
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private SchemaCodec() { }

    public static SchemaDefinition validate(SchemaDefinition input) {
        if (input == null) throw new IllegalArgumentException("请填写格式。");
        String className = clean(input.className());
        if (className.isEmpty()) throw new IllegalArgumentException("请填写类名。");
        for (String part : className.split("\\.", -1)) {
            if (!IDENTIFIER.matcher(part).matches()) throw new IllegalArgumentException("类名应为标识符，可包含命名空间。");
        }
        String scriptPath = normalizePath(input.scriptPath());
        if (!scriptPath.isEmpty() && !(scriptPath.endsWith(".cs") || scriptPath.endsWith(".gd"))) {
            throw new IllegalArgumentException("脚本路径应指向 .cs 或 .gd 文件。");
        }
        if (input.fields() == null || input.fields().isEmpty()) throw new IllegalArgumentException("请至少填写一个属性。");
        Set<String> names = new HashSet<>();
        ArrayList<Field> fields = new ArrayList<>();
        for (Field field : input.fields()) {
            String name = clean(field.name());
            if (!IDENTIFIER.matcher(name).matches()) throw new IllegalArgumentException("属性名无效：" + name);
            if (name.equals("script") || name.equals("subid")) throw new IllegalArgumentException("属性名由解析器管理：" + name);
            if (!names.add(name)) throw new IllegalArgumentException("属性名重复：" + name);
            if (field.type() == null) throw new IllegalArgumentException("请选择属性类型：" + name);
            String value = clean(field.defaultValue());
            if (!value.isEmpty()) validateDefault(field, value);
            fields.add(new Field(name, field.type(), value.isEmpty() ? null : value));
        }
        return new SchemaDefinition(className, scriptPath, fields);
    }

    private static void validateDefault(Field field, String value) {
        try {
            switch (field.type()) {
                case INTEGER -> Integer.parseInt(value);
                case DOUBLE -> {
                    if (!DECIMAL.matcher(value).matches() || !Double.isFinite(Double.parseDouble(value))) {
                        throw new IllegalArgumentException();
                    }
                }
                case BOOLEAN -> {
                    if (!value.equals("true") && !value.equals("false")) throw new IllegalArgumentException();
                }
                case STRING -> {
                    if (!(value.startsWith("\"") && value.endsWith("\""))) throw new IllegalArgumentException();
                    JsonElement parsed = JsonParser.parseString(value);
                    if (!parsed.isJsonPrimitive() || !parsed.getAsJsonPrimitive().isString()) throw new IllegalArgumentException();
                }
                default -> { /* 复合类型和原始值保留 TRES 文本。 */ }
            }
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("默认值与属性类型不符：" + field.name(), error);
        }
    }

    public static String normalizePath(String input) {
        String path = clean(input).replace('\\', '/');
        if (path.startsWith("res://")) path = path.substring(6);
        if (!path.isEmpty()) {
            if (path.startsWith("/") || path.contains(":")) throw new IllegalArgumentException("请填写 res:// 路径或项目内相对路径。");
            for (String part : path.split("/", -1)) {
                if (part.isBlank() || part.equals(".") || part.equals("..")) throw new IllegalArgumentException("脚本路径包含无效片段。");
            }
        }
        return path;
    }

    public static JsonObject toTemplate(SchemaDefinition input) {
        SchemaDefinition definition = validate(input);
        JsonObject result = new JsonObject();
        result.addProperty("name", definition.className());
        result.addProperty("rowType", definition.className());
        if (!definition.scriptPath().isEmpty()) result.addProperty("path", definition.scriptPath());
        JsonArray fields = new JsonArray();
        for (Field field : definition.fields()) {
            JsonObject item = new JsonObject();
            item.addProperty("key", field.name());
            item.addProperty("kind", field.type().kind());
            if (field.defaultValue() != null) item.addProperty("default", field.defaultValue());
            fields.add(item);
        }
        result.add("fields", fields);
        return result;
    }

    public static String encode(SchemaDefinition definition) {
        JsonObject document = new JsonObject();
        document.addProperty("version", "2");
        JsonArray types = new JsonArray();
        types.add(toTemplate(definition));
        document.add("types", types);
        return JSON.toJson(document) + "\n";
    }

    public static SchemaDefinition decode(String json) {
        JsonObject document = JsonParser.parseString(json).getAsJsonObject();
        if (!"2".equals(text(document, "version"))) throw new IllegalArgumentException("格式文件版本应为 2。");
        JsonArray types = document.getAsJsonArray("types");
        if (types == null || types.size() != 1) throw new IllegalArgumentException("每个格式文件应包含一个类。");
        JsonObject type = types.get(0).getAsJsonObject();
        ArrayList<Field> fields = new ArrayList<>();
        for (JsonElement entry : type.getAsJsonArray("fields")) {
            JsonObject field = entry.getAsJsonObject();
            fields.add(new Field(text(field, "key"), SchemaDefinition.PropertyType.fromKind(text(field, "kind")),
                    field.has("default") ? text(field, "default") : null));
        }
        return validate(new SchemaDefinition(text(type, "name"), type.has("path") ? text(type, "path") : "", fields));
    }

    private static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("格式文件缺少字符串字段：" + key);
        }
        return value.getAsString();
    }

    private static String clean(String value) { return value == null ? "" : value.strip(); }
}
