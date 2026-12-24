package logic;
import java.util.ArrayList;

import analysis.parser.Excelparser;
import analysis.parser.Tresparser;
import analysis.table.Table;

public class Core {
    private Excelparser excelparser;
    private Tresparser tresparser;
    private ArrayList<Table> midtables;
    public Core(){
        // Initialize the parsers and midtables
        this.midtables = new ArrayList<>();
        excelparser = null;
        tresparser = null;
    }
    public void createxcle(String trespath, String createpath) {
        trestoexcel(trespath, createpath);
    }
    public void wirtebacktres(String excelpath, String createpath) {
        exceltotres(excelpath, createpath);
    }
    public void trestoexcel(String trespath, String excelpath) {
        // Implement logic to convert TRES to Excel
        tresparser = new Tresparser(trespath, midtables);
        tresparser.WriteForward();           //update midtables with the parsed tables from TRES
        excelparser = new Excelparser(excelpath, midtables);
        excelparser.WriteForward();
    }
    public void exceltotres(String excelpath, String trespath) {
        // Implement logic to convert Excel to TRES
        tresparser = new Tresparser(trespath, midtables);
        tresparser.WriteForward();          //先取得已有 TRES 的业务格式及 head/tail/root 布局
        excelparser = new Excelparser(excelpath, midtables);
        excelparser.WriteBack();           //update midtables with the parsed tables from Excel
        tresparser.WriteBack();
    }

}
