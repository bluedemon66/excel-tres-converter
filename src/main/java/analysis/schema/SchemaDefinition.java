package analysis.schema;

import java.util.List;

/** 用户填写的一种资源类格式。默认值使用 TRES 右值文本。 */
public record SchemaDefinition(String className, String scriptPath, List<Field> fields) {
    public SchemaDefinition {
        if (fields != null) fields = List.copyOf(fields);
    }

    public record Field(String name, PropertyType type, String defaultValue) { }

    public enum PropertyType {
        INTEGER("Integer", "int"), DOUBLE("Double", "float"), STRING("String", "string"),
        BOOLEAN("Boolean", "bool"), COLOR("Color", "color"), ARRAY("Array", "array"),
        RAW("原始 TRES 值", "raw");

        private final String label;
        private final String kind;

        PropertyType(String label, String kind) {
            this.label = label;
            this.kind = kind;
        }

        public String kind() { return kind; }

        public static PropertyType fromKind(String kind) {
            for (PropertyType type : values()) if (type.kind.equals(kind)) return type;
            throw new IllegalArgumentException("未知属性类型：" + kind);
        }

        @Override public String toString() { return label; }
    }
}
