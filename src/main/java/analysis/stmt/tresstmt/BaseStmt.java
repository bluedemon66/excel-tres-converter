package analysis.stmt.tresstmt;

public class BaseStmt {
    private String stmt;
    private int length;
    public BaseStmt(String stmt) {
        this.stmt = stmt;
        this.length = stmt.length();
    }
    public String getstmt() {
        return stmt;
    }
}
