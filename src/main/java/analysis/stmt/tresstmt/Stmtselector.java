package analysis.stmt.tresstmt;
public class Stmtselector {
    public static boolean isDefinestmt(String stmt) {
        return stmt.startsWith("[") && stmt.endsWith("]");
    }
    public static boolean isAssignStmt(String stmt) {
        return !isDefinestmt(stmt);
    }
    public static Definestmt selectDefinestmt(String stmt) {
        if (!isDefinestmt(stmt)) {
            throw new IllegalArgumentException("Not a valid define statement.");
        }
        Definestmt declaration = new Definestmt(stmt);
        if (declaration.isext()) return new Extstmt(stmt);
        if (declaration.issub()) return new Substmt(stmt);
        return declaration;
    }
    public static Assignstmt selectAssignStmt(String stmt) {
        if (isDefinestmt(stmt)) {
            throw new IllegalArgumentException("Not a valid assign statement: " + stmt);
        }
        return new Assignstmt(stmt);
    }

}
