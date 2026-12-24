package analysis.stmt.tresstmt;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Definestmt extends BaseStmt{
    public Definestmt(String stmt) {
        super(stmt);

        if ((Character)stmt.charAt(0) != '[' || (Character)stmt.charAt(stmt.length() - 1) != ']') {
            throw new IllegalArgumentException("bad input" + stmt);
        }
    }
    /**
     * @return true if this statement is a sub-statement, false otherwise
     */
    public boolean issub(){
        return getstmt().startsWith("[sub_resource ");
    }
    public boolean isext(){
        String template="[ext_resource";
        return this.getstmt().startsWith(template);
    }

    protected String attribute(String name) {
        Matcher match = Pattern.compile("(?:^|\\s)" + Pattern.quote(name) + "=\"([^\"]*)\"")
                .matcher(getstmt());
        if (!match.find()) {
            throw new IllegalArgumentException("Missing header attribute " + name + ": " + getstmt());
        }
        return match.group(1);
    }

}
