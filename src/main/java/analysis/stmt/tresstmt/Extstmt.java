package analysis.stmt.tresstmt;

public class Extstmt extends Definestmt {
    public Extstmt(String stmt) {
        super(stmt);
        if (!isext()) {
            throw new IllegalArgumentException("Ext statement must start with 'ext_resource'.");
        }
    }
    public String gettype(){
        return attribute("type");
    }
    public String getuid(){
        return attribute("uid");
    }
    public String getpath(){
        return attribute("path");
    }
    public String getid(){
        return attribute("id");
    }

}
