package analysis.stmt.tresstmt;

public class Assignstmt extends BaseStmt {
    private String left;
    private String right;
    public Assignstmt(String stmt) {
        super(stmt);
        if (!stmt.contains("=") || stmt.indexOf("=") == 0 || stmt.indexOf("=") == stmt.length() - 1) {
            throw new IllegalArgumentException("Assign statement must contain an '=' sign.");
        }
        int eqIndex = stmt.indexOf("=");
        left = stmt.substring(0, eqIndex).trim();
        right = stmt.substring(eqIndex + 1).trim();
    }
    public String getLeft() {
        return left;
    }
    public String getRight() {
        return right;
    }
}
