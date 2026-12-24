package analysis.parser;
import analysis.table.Table;
import java.util.ArrayList;
public class Abstractparser {
    private String path;
    private ArrayList<Table> tables;
    private ArrayList<Table> goaloroldtables;
    private void parse() {
        // Implement parsing logic here
    }
    public Abstractparser(String path,ArrayList<Table> goaloroldtables) {
        this.path = path;
        this.goaloroldtables = goaloroldtables;
    }
    public ArrayList<Table> getparse() {
        // Implement parsing logic here
        return new ArrayList<Table>();
    }

    /*
     * Write the parsed tables forward to the next stage;
     */
    public void WriteForward(){
        // Implement write-forward logic here
        //no need to write forward for now, because the next stage is just a check of the tables;
    }

    /*
     * against the information stream;
     */
    public void WriteBack() {
        // Implement write-back logic here
    }
    public void printtables() {
        // Implement logic to print the parsed tables
        for (Table table : tables) {
            System.out.println("Table ID: " + table.getextid());
            System.out.println("Attributes: " + table.getattributescopy());
            System.out.println("Rows: ");
            for (int i = 0; i < table.rownum(); i++) {
                ArrayList<String> rowValues = new ArrayList<>();
                for (int j = 0; j < table.columnnum(); j++) {
                    rowValues.add(table.getvalue(i, j));
                }
                System.out.println(rowValues);
            }
            System.out.println("-------------------------");
        }
    }

}
