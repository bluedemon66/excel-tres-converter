package analysis.parser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import org.apache.commons.lang3.tuple.Pair;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import analysis.schema.SchemaPool;
import analysis.stmt.tresstmt.Assignstmt;
import analysis.stmt.tresstmt.BaseStmt;
import analysis.stmt.tresstmt.Definestmt;
import analysis.stmt.tresstmt.Extstmt;
import analysis.stmt.tresstmt.Stmtselector;
import analysis.stmt.tresstmt.Substmt;
import analysis.table.Table;

/** 读取显式字段规范，提供 Table 列定义和 TRES 默认右值。 */
class Templategetter{
    private static final ThreadLocal<Path> schemaSource = new ThreadLocal<>();
    private static final Map<Table, Templategetter> tableTemplates = Collections.synchronizedMap(new WeakHashMap<>());
    private final JsonObject definition;

    public Templategetter(String scriptResourcePath) {
        this(schemaSource.get(), scriptResourcePath);
    }

    /** 在一次解析期间选择格式来源，结束后恢复调用前的来源。 */
    static void withSchema(Path source, Runnable work) {
        Path previous = schemaSource.get();
        try {
            if (source == null) schemaSource.remove();
            else schemaSource.set(source);
            work.run();
        } finally {
            if (previous == null) schemaSource.remove();
            else schemaSource.set(previous);
        }
    }

    static Path activeSchema() { return schemaSource.get(); }

    /** 默认值与具体 Table 关联，保持原 AddTableRow(tables) 接口。 */
    static Templategetter forTable(Table table) { return tableTemplates.get(table); }

    public Templategetter(Path schemaPath, String scriptResourcePath) {
        definition = findDefinition(schemaPath, scriptResourcePath);
        if (definition == null) {
            throw new IllegalArgumentException("No schema registered for script: " + scriptResourcePath);
        }
    }

    static JsonObject findDefinition(Path schemaPath, String scriptResourcePath) {
        if (schemaPath == null) {
            try {
                JsonObject userDefinition = SchemaPool.defaultPool().findTemplate(scriptResourcePath);
                if (userDefinition != null) return userDefinition;
            } catch (IOException error) {
                throw new UncheckedIOException("Failed to read user schema pool: " + error.getMessage(), error);
            }
        }
        try (Reader input = openSchema(schemaPath)) {
            JsonObject catalogue = JsonParser.parseReader(input).getAsJsonObject();
            String path = scriptResourcePath.startsWith("res://")
                    ? scriptResourcePath.substring("res://".length()) : scriptResourcePath;
            for (JsonElement entry : catalogue.getAsJsonArray("types")) {
                JsonObject candidate = entry.getAsJsonObject();
                if (candidate.get("path").getAsString().equals(path)) {
                    return candidate;
                }
            }
            return null;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read TRES schema: " + schemaPath, e);
        }
    }

    private static Reader openSchema(Path schemaPath) throws IOException {
        if (schemaPath != null) {
            return Files.newBufferedReader(schemaPath, StandardCharsets.UTF_8);
        }
        InputStream input = Templategetter.class.getResourceAsStream("/schema/tres-schema.json");
        if (input == null) {
            throw new IOException("Missing classpath resource: /schema/tres-schema.json");
        }
        return new InputStreamReader(input, StandardCharsets.UTF_8);
    }

    public String getjson(){
        return definition.toString();
    }

    public void SetTableAttr(Table table){
        ArrayList<Pair<String, String>> attributes = new ArrayList<>();
        attributes.add(Pair.of("subid", "String"));
        for (JsonElement entry : definition.getAsJsonArray("fields")) {
            JsonObject field = entry.getAsJsonObject();
            String type = switch (field.get("kind").getAsString()) {
                case "int", "enum" -> "Integer";
                case "float" -> "Double";
                case "string", "color", "ids", "bool", "array", "raw" -> "String";
                default -> throw new IllegalArgumentException("Unsupported schema kind: " + field.get("kind"));
            };
            attributes.add(Pair.of(field.get("key").getAsString(), type));
        }
        table.setattributes(attributes);
        tableTemplates.put(table, this);
    }

    public String getdefaultvalue(String name) {
        for (JsonElement entry : definition.getAsJsonArray("fields")) {
            JsonObject field = entry.getAsJsonObject();
            if (field.get("key").getAsString().equals(name)) {
                if (!field.has("default") || field.get("default").isJsonNull()) {
                    throw new IllegalArgumentException("TRES 中省略了属性 " + name
                            + "，请在导入格式时填写该属性的默认值。");
                }
                return field.get("default").getAsString();
            }
        }
        throw new IllegalArgumentException("No default registered for field: " + name);
    }
}
/** 根据 ext_resource 的脚本路径选择字段规范。 */
class HeadDefParser{
    private Templategetter templategetter;
    Extstmt extstmt;

    public HeadDefParser(Definestmt definestmt, Path schemaPath){
        if (definestmt.isext()){
            this.extstmt=new Extstmt(definestmt.getstmt());
            if (isscriptoriented() && Templategetter.findDefinition(schemaPath, extstmt.getpath()) != null) {
                templategetter = new Templategetter(schemaPath, extstmt.getpath());
            }
        }
    }

    public HeadDefParser(Definestmt definestmt) {
        this(definestmt, Templategetter.activeSchema());
    }

    public boolean hasTemplate() {
        return templategetter != null;
    }

    public Templategetter gettemplate() {
        return templategetter;
    }
    public void SetTableAttr(Table table){
        //parse the json and set the table attributes
        if (templategetter != null) templategetter.SetTableAttr(table);
    }
    public boolean isscriptoriented(){
        return extstmt.gettype().equals("Script");
    }

}
/*deal with stmts like [sub_resource type="Resource" id="Card_1"]
script = ExtResource("2_row")
DisplayName = "烬火"
TimeUse = 4
UseEnergyCost = 2
BurnEnergyGain = 3
AccentColor = Color(0.93, 0.29, 0.18, 1) */
class SubDefParser{
    Substmt substmt;
    private ArrayList<Assignstmt> onesubqueue;
    public SubDefParser(Definestmt definestmt,ArrayList<Assignstmt> onesubqueue){
        //parse the definestmt and get the templategetter
        if (definestmt.issub()){
            this.substmt=(Substmt)definestmt;
            if (!substmt.gettype().equals("Resource")){
                throw new IllegalArgumentException("Sub statement must be of type 'Resource'.");
            }
        }else{
            throw new IllegalArgumentException("Sub statement must start with 'sub_resource'.");
        }
        this.onesubqueue = onesubqueue;

    }
    public void AddTableRow(ArrayList<Table> tables){
        Map<String, String> inputs = new java.util.LinkedHashMap<>();
        Assignstmt script = null;
        for (Assignstmt statement : onesubqueue) {

            if (statement.getLeft().equals("script")) {
                if (script != null) {
                    throw new IllegalArgumentException("子资源 " + substmt.getid()
                            + " 的赋值队列含多个 script：" + script.getRight()
                            + " -> " + statement.getRight()
                            + "。请在下一个定义语句处结束当前 sub 的赋值队列。");
                }
                script = statement;
            }
            if (inputs.putIfAbsent(statement.getLeft(), statement.getRight()) != null) {
                throw new IllegalArgumentException("子资源 " + substmt.getid()
                        + " 含重复属性：" + statement.getLeft());
            }
        }
        if (script == null) {
            throw new IllegalArgumentException("子资源缺少 script 赋值：" + substmt.getid());
        }
        String reference = script.getRight();
        int open = reference.indexOf('(');
        if (open < 0 || !reference.substring(0, open).strip().equals("ExtResource") || !reference.endsWith(")")) {
            throw new IllegalArgumentException("子资源 " + substmt.getid() + " 的脚本引用格式错误：" + reference);
        }
        String extid;
        try {
            JsonElement argument = JsonParser.parseString(reference.substring(open + 1, reference.length() - 1));
            if (!argument.isJsonPrimitive() || !argument.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Script resource ID must be a string.");
            }
            extid = argument.getAsString();
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("子资源 " + substmt.getid() + " 的脚本引用格式错误：" + reference, error);
        }

        Table matched = null;
        for (Table table : tables) {
            if (extid.equals(table.getextid())) {
                if (matched != null) throw new IllegalArgumentException("多个 Table 使用同一外部资源编号：" + extid);
                matched = table;
            }
        }
        if (matched == null) {
            throw new IllegalArgumentException("外部资源 " + extid + " 对应的 Table 缺失，子资源：" + substmt.getid());
        }
        Templategetter template = Templategetter.forTable(matched);
        ArrayList<Pair<String, String>> attributes = matched.getattributescopy();
        if (template == null && attributes.stream().noneMatch(attribute -> !attribute.getLeft().equals("subid"))) {
            throw new IllegalArgumentException("外部资源 " + extid + " 尚未配置格式，请先导入格式。");
        }
        inputs.put("subid", substmt.getid());
        ArrayList<String> values = new ArrayList<>();
        for (Pair<String, String> attribute : attributes) {
            String name = attribute.getLeft();
            if (inputs.containsKey(name)) {
                values.add(inputs.get(name));
            } else if (template != null) {
                values.add(template.getdefaultvalue(name));
            } else {
                throw new IllegalArgumentException("子资源 " + substmt.getid() + " 的属性 " + name
                        + " 缺少赋值，且当前 Table 未关联默认值格式。");
            }
        }
        if (!matched.tryinsert(attributes, values)) {
            throw new IllegalArgumentException("Row values do not match schema: " + substmt.getid());
        }
    }
    public boolean isresourcworiented(){
        return substmt.gettype().equals("Resource");
    }

}
public class Tresparser extends Abstractparser {
    private String tres;   //read from xx.tres file which can read as txt;
    private ArrayList<BaseStmt> stmts; //store the parsed statements
    private ArrayList<BaseStmt> headdefs; //store the original header statements
    private ArrayList<BaseStmt> taildefs; //store the original root statements
    private Path schemaPath;
    private Path resourcePath;
    private ArrayList<Table> tables; //store the parsed tables,phase 1 assume just one table;
    private ArrayList<Table> goaltables; //store the goal tables for check format;
    public String toString(){
        return "Tresparser{" +
                "tres='" + tres + '\'' +
                ", stmts=" + stmts +
                ", headdefs=" + headdefs +
                ", taildefs=" + taildefs +
                ", tables=" + tables +
                ", goaltables=" + goaltables +
                '}';
    }
    private void parse() {
        // Implement parsing logic here using the tres object
        ArrayList<Assignstmt> onesubqueue=new ArrayList<>();

        int lastsub=-1;
        boolean seenSub=false;
        ArrayList<Assignstmt> rootassigns=new ArrayList<>();
        for (int i=0;i<stmts.size();i++){

            BaseStmt stmt=stmts.get(i);
            if (Stmtselector.isAssignStmt(stmt.getstmt())){

                Assignstmt assignstmt=Stmtselector.selectAssignStmt(stmt.getstmt());
                onesubqueue.add(assignstmt);
                stmts.set(i, assignstmt);
            }else{

                Definestmt definestmt=Stmtselector.selectDefinestmt(stmt.getstmt());
                boolean isroot=definestmt.getstmt().equals("[resource]");
                if (definestmt.issub()){
                    seenSub=true;

                    if (lastsub==-1){
                        lastsub=i;
                    }else{
                        //write the onesubqueue to the table as a row;
                        SubDefParser subDefParser=new SubDefParser((Substmt)stmts.get(lastsub),onesubqueue);
                        if (subDefParser.isresourcworiented()){
                            subDefParser.AddTableRow(tables);
                        }
                        lastsub=i;
                        onesubqueue.clear();
                    }
                }else{
                    if (lastsub!=-1){
                        SubDefParser subDefParser=new SubDefParser((Substmt)stmts.get(lastsub),onesubqueue);
                        if (subDefParser.isresourcworiented()){
                            subDefParser.AddTableRow(tables);
                        }
                        lastsub=-1;
                        onesubqueue.clear();
                    }
                    if (!seenSub && !isroot){

                        headdefs.add(definestmt);
                        if (definestmt.isext()){

                            HeadDefParser headDefParser=new HeadDefParser(definestmt);
                            if (headDefParser.isscriptoriented()){
                                Extstmt extstmt=(Extstmt)definestmt;
                                Table newtable=new Table();

                                newtable.setextid(extstmt.getid());
                                headDefParser.SetTableAttr(newtable);

                                tables.add(newtable);
                            }
                        }
                    }else{
                        if (definestmt.isext()){ //ext is head;

                            HeadDefParser headDefParser=new HeadDefParser(definestmt);
                            if (headDefParser.isscriptoriented()){
                                Table newtable=new Table();
                                Extstmt extstmt=(Extstmt)definestmt;

                                newtable.setextid(extstmt.getid());
                                headDefParser.SetTableAttr(newtable);
                                tables.add(newtable);
                            }
                            headdefs.add(definestmt);
                        }else{
                            taildefs.add(definestmt);
                        }

                    }
                }
                stmts.set(i, definestmt);
                if (isroot){
                    int k=i+1;
                    while (k<stmts.size() && Stmtselector.isAssignStmt(stmts.get(k).getstmt())){
                        Assignstmt rootassign=Stmtselector.selectAssignStmt(stmts.get(k).getstmt());
                        rootassigns.add(rootassign);
                        stmts.set(k, rootassign);
                        k++;
                    }
                    i=k-1;
                }
            }
            //write the last onesubqueue to the table as a row;

        }
        if (onesubqueue.size()>0 && lastsub!=-1){
            SubDefParser subDefParser=new SubDefParser((Substmt)stmts.get(lastsub),onesubqueue);
            if (subDefParser.isresourcworiented()){
                subDefParser.AddTableRow(tables);

            }
            onesubqueue.clear();
        }

        //最后三张表固定为 head、tail、root。
        Table headtable=new Table();
        headtable.setattributes(Table.getheadattr());
        headtable.setextid("_head");
        for (BaseStmt Stmt : headdefs){
            headtable.tryinsert(Table.getheadattr(),new ArrayList<String>(){{add(Stmt.getstmt());}});
        }
        tables.add(headtable);

        Table tailtable=new Table();
        tailtable.setattributes(Table.gettailattr());
        tailtable.setextid("_tail");
        for (BaseStmt Stmt : taildefs){
            tailtable.tryinsert(Table.gettailattr(),new ArrayList<String>(){{add(Stmt.getstmt());}});
        }
        tables.add(tailtable);
        //assume there is tail so can write the last onesubqueue to the table as a row;

        Table roottable=new Table();
        roottable.setattributes(Table.getrootattr());
        roottable.setextid("_root");
        for (Assignstmt statement : rootassigns){
            roottable.tryinsert(Table.getrootattr(), new ArrayList<>(java.util.List.of(statement.getstmt())));
        }
        tables.add(roottable);
    }
    @Override
    public void WriteForward() {
        // Implement write-forward logic here using the tres object
        goaltables.clear();
        for (Table table : tables) {
            Table news=new Table();
            table.copytable(news);
            goaltables.add(news);
        }
    }
    public Tresparser(String path, ArrayList<Table> goaltables) {
        this(path, goaltables, null);
    }

    public Tresparser(String path, ArrayList<Table> goaltables, Path schemaPath) {
        super(path, goaltables);
        this.goaltables = goaltables;
        this.schemaPath = schemaPath;
        this.resourcePath = Path.of(path).toAbsolutePath().normalize();
        try {
            tres = Files.readString(Path.of(path), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read TRES: " + path, e);
        }
        stmts = new ArrayList<>();
        for (String line : tres.split("\\r\\n|\\n|\\r")) {
            if (!line.isBlank()) {
                stmts.add(new BaseStmt(line.strip()));
            }
        }
        headdefs = new ArrayList<>();
        taildefs = new ArrayList<>();
        tables = new ArrayList<>();
        Templategetter.withSchema(schemaPath, this::parse);
    }
    @Override
    public ArrayList<Table> getparse() {
        // Implement parsing logic here using the tres object
        return tables;
    }

    /*
     *from tables to tres;
     */
    @Override
    public void WriteBack() {
        ArrayList<Table> source = goaltables.isEmpty() ? tables : goaltables;
        if (source.size() < 3) throw new IllegalArgumentException("Expected head, tail and root as the last three tables.");
        int shellStart = source.size() - 3;
        Table headtable = statementTable(source.get(shellStart), "head");
        Table tailtable = statementTable(source.get(shellStart + 1), "tail");
        Table roottable = statementTable(source.get(shellStart + 2), "root");
        StringBuilder output = new StringBuilder();
        headdefs.clear();
        taildefs.clear();
        appendStatements(output, headtable, headdefs);
        output.append('\n');
        for (int i = 0; i < shellStart; i++) {
            Table table = source.get(i);
            ArrayList<Pair<String, String>> attributes = table.getattributescopy();
            int idColumn = -1;
            for (int column = 0; column < attributes.size(); column++) {
                if (attributes.get(column).getLeft().equals("subid")) idColumn = column;
            }
            if (table.rownum() > 0 && (idColumn < 0 || table.getextid() == null)) {
                throw new IllegalArgumentException("Resource rows require subid and a script external ID.");
            }
            for (int row = 0; row < table.rownum(); row++) {
                String id = table.getvalue(row, idColumn);
                if (id == null || id.isBlank()) throw new IllegalArgumentException("Resource subid is empty.");
                output.append("[sub_resource type=\"Resource\" id=")
                        .append(new com.google.gson.JsonPrimitive(id)).append("]\n");
                output.append("script = ExtResource(")
                        .append(new com.google.gson.JsonPrimitive(table.getextid())).append(")\n");
                for (int column = 0; column < attributes.size(); column++) {
                    String name = attributes.get(column).getLeft();
                    if (!name.equals("subid")) output.append(name).append(" = ")
                            .append(table.getvalue(row, column)).append('\n');
                }
                output.append('\n');
            }
        }
        appendStatements(output, tailtable, taildefs);
        for (int row = 0; row < roottable.rownum(); row++) {
            String statement = roottable.getvalue(row, 0);
            if (statement != null && !statement.isBlank()) {
                Stmtselector.selectAssignStmt(statement);
                output.append(statement).append('\n');
            }
        }
        Path temporary = null;
        try {
            temporary = Files.createTempFile(resourcePath.getParent(), "tres-write-", ".tmp");
            Files.writeString(temporary, output, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, resourcePath, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException error) {
                Files.move(temporary, resourcePath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException error) {
            throw new UncheckedIOException("Failed to save TRES: " + resourcePath, error);
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); }
                catch (IOException error) { throw new UncheckedIOException("Failed to clean temporary TRES.", error); }
            }
        }
    }

    private Table statementTable(Table table, String column) {
        var attributes = table.getattributescopy();
        if (attributes.size() != 1 || !attributes.get(0).equals(Pair.of(column, "String"))) {
            throw new IllegalArgumentException("Expected a single String column named " + column
                    + " in the last three tables: head, tail, root.");
        }
        return table;
    }

    private void appendStatements(StringBuilder output, Table table, ArrayList<BaseStmt> statements) {
        for (int row = 0; row < table.rownum(); row++) {
            String statement = table.getvalue(row, 0);
            statements.add(new BaseStmt(statement));
            output.append(statement).append('\n');
        }
    }
    public ArrayList<BaseStmt> getheaddefs(){
        return headdefs;
    }
    public ArrayList<BaseStmt> gettaildefs(){
        return taildefs;
    }
}
