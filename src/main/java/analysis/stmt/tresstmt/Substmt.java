package analysis.stmt.tresstmt;

/*deal with stmt like [sub_resource type="Resource" id="Card_1"] */
public class Substmt extends Definestmt{
    public Substmt(String stmt) {
        super(stmt);
        if (!issub()) {
            throw new IllegalArgumentException("Sub statement must start with 'sub_resource'.");
        }
    }
    public String gettype(){
        return attribute("type");
    }
    public String getid(){
        return attribute("id");
    }

}
