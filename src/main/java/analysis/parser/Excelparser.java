package analysis.parser;
import java.util.ArrayList;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;

import org.apache.commons.lang3.tuple.Pair;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;

import analysis.stmt.tresstmt.Definestmt;
import analysis.table.Table;
import logger.BaseLogger;
public class Excelparser extends Abstractparser {
    private Workbook excel;//excel;
    private Path workbookPath;
    private ArrayList<Table> tables; //store the parsed tables
    private ArrayList<Table> oldtables; //store the old tables for check format;
    private ArrayList<Definestmt> headdefs; //store the parsed define statements
    private ArrayList<Definestmt> tailstmts; //store the parsed assign statements
    private BaseLogger logger; //logger for logging
    /*
     * Check the tables and the oldtables have the same format,if not throw exception;
     * @param tables the new tables to check
     * @param oldtables the old tables to compare against
     * @return old->new mapping if the format is valid, otherwise throw exception
     */
    public String toString(){
        return "Excelparser{" +
                "excel=" + excel +
                ", tables=" + tables +
                ", oldtables=" + oldtables +
                ", headdefs=" + headdefs +
                ", tailstmts=" + tailstmts +
                ", logger=" + logger +
                '}';
    }
    private boolean formatchecker(){
        // Implement format checking logic here
        //check with two tables;
        if (!tables.isEmpty() && hasShellLayout(oldtables) && !hasShellLayout(tables)) return false;
        for (Table newtable : tables) {
            boolean matchFound = false;
            for (Table oldtable : oldtables) {
                if (java.util.Objects.equals(newtable.getextid(), oldtable.getextid()) && newtable.sameformat(oldtable)) {
                    matchFound = true;
                    break;
                }
            }
            if (!matchFound) {
                logger.log(this.toString() ,"Excelparser","Format check failed for table: " + newtable.getextid());
                return false; // No matching format found for this new table
            }
        }
        logger.log(this.toString() ,"Excelparser","Format check passed for all tables.");
        return true;
    }
    private boolean hasShellLayout(ArrayList<Table> items) {
        int count=items.size();
        return count>=3 && items.get(count-3).getattributescopy().equals(Table.getheadattr())
                && items.get(count-2).getattributescopy().equals(Table.gettailattr())
                && items.get(count-1).getattributescopy().equals(Table.getrootattr());
    }
    /*
     * Parse one sheet and populate the tables and statements;
     */
    private Table parsesheet(Sheet sheet) {
        // Implement parsing logic here using the excel object
        //parse attr;
        Table resulttable=new Table();
        resulttable.setextid(sheet.getSheetName());
        //parse attr;
        ArrayList<Pair<String,String>> attrs=new ArrayList<>();
        Row attrrow = sheet.getRow(0);
        if (attrrow == null || sheet.getRow(1) == null) {
            throw new IllegalArgumentException("Sheet is empty.");
        }
        int rowsize=attrrow.getLastCellNum();

        for (int i = 0; i < rowsize; i++) {
            String attrname = attrrow.getCell(i).getStringCellValue();
            String attrtype = sheet.getRow(1).getCell(i).getStringCellValue();
            attrs.add(Pair.of(attrname, attrtype));
        }
        resulttable.setattributes(attrs);
        ArrayList<Pair<String,String>> orderedAttrs=resulttable.getattributescopy();
        int[] sourceColumns=new int[orderedAttrs.size()];
        for (int i=0;i<orderedAttrs.size();i++) sourceColumns[i]=attrs.indexOf(orderedAttrs.get(i));
        logger.log(this.toString() ,"Excelparser","Parsed attributes: " + attrs);

        //parse rows;
        int rownum = sheet.getLastRowNum();
        for (int i = 2; i <= rownum; i++) {
            Row row = sheet.getRow(i);
            if (row == null) {
                continue; // Skip empty rows
            }
            ArrayList<String> rowvalues = new ArrayList<>();
            for (int j = 0; j < rowsize; j++) {
                String cellValue = cellValue(row.getCell(sourceColumns[j]), orderedAttrs.get(j).getRight());
                rowvalues.add(cellValue);
            }
            if (rowvalues.stream().allMatch(String::isBlank)) continue;
            // Add the row to the table
            if (!resulttable.tryinsert(orderedAttrs, rowvalues)) {
                throw new IllegalArgumentException("单元格数据与列类型不符：" + sheet.getSheetName() + "，第 " + (i + 1) + " 行。");
            }
        }
        logger.log(this.toString() ,"Excelparser","Parsed rows finished " );
        return resulttable;
    }

    private String cellValue(Cell cell, String type) {
        if (cell == null || cell.getCellType() == CellType.BLANK) return "";
        if (cell.getCellType() == CellType.FORMULA || cell.getCellType() == CellType.ERROR) {
            throw new IllegalArgumentException("请使用明确的单元格值：" + cell.getAddress());
        }
        if (cell.getCellType() == CellType.NUMERIC && !type.equals("String")) {
            return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        if (cell.getCellType() == CellType.BOOLEAN) return Boolean.toString(cell.getBooleanCellValue());
        return new DataFormatter(java.util.Locale.ROOT).formatCellValue(cell);
    }
    private void parse() {
        // Implement parsing logic here using the excel object
        for (int i = 0; i < excel.getNumberOfSheets(); i++) {
            logger.log(this.toString() ,"Excelparser","Parsing sheet: " + excel.getSheetName(i));
            Sheet sheet = excel.getSheetAt(i);
            tables.add(parsesheet(sheet));
        }
    }
    public Excelparser(String path,ArrayList<Table> oldtables) {

        super(path,oldtables);
        tables=new ArrayList<>();
        this.oldtables = oldtables;
        this.workbookPath=Path.of(path).toAbsolutePath().normalize();
        this.logger = new BaseLogger("excel_log.txt");
        if (Files.exists(workbookPath)) try (var input=Files.newInputStream(workbookPath)) {
            // Load the Excel file using Apache POI
            excel = org.apache.poi.ss.usermodel.WorkbookFactory.create(input);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read Excel: " + workbookPath, e);
        } else excel = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
        logger.log(this.toString() ,"Excelparser","Parsing excel file at path: " + path);

        parse();
        if (!formatchecker()){
            logger.log(this.toString() ,"Excelparser","Format check failed for the parsed tables.");
            throw new IllegalArgumentException("The format of the tables is not valid.");
        }
    }

    /*
     * Get the parsed tables;
     * @return the parsed tables
     */
    @Override
    public ArrayList<Table> getparse() {
        // Implement parsing logic here using the excel object
        return tables;
    }

    private void TableToSheet(Table table, Sheet sheet) {
        // Implement logic to write a Table object to a Sheet
        // Write attributes
        ArrayList<Pair<String, String>> attrs = table.getattributescopy();

        Row names=sheet.createRow(0);
        Row types=sheet.createRow(1);
        for (int i = 0; i < attrs.size(); i++) {
            Pair<String, String> attr = attrs.get(i);
            names.createCell(i).setCellValue(attr.getLeft());
            types.createCell(i).setCellValue(attr.getRight());
        }
        logger.log(this.toString() ,"Excelparser","Writing attributes to sheet: " + attrs);
        // Write rows
        for (int i = 0; i < table.rownum(); i++) {
            Row row = sheet.createRow(i + 2);
            for (int j = 0; j < table.columnnum(); j++) {
                row.createCell(j).setCellValue(table.getvalue(i, j));
            }
        }
        logger.log(this.toString() ,"Excelparser","Writing rows to sheet finished for table: " + table.getextid());
    }
    @Override
    public void WriteForward() {
        // Implement write-forward logic here using the excel object
        //from old to excel

        //clear the excel first;
        for (int i = excel.getNumberOfSheets()-1; i >= 0; i--) {
            excel.removeSheetAt(i);
        }
        logger.log(this.toString() ,"Excelparser","Cleared existing sheets in the Excel workbook.");
        // Write each table to a new sheet in the Excel workbook
        for (Table table : oldtables) {
            Sheet sheet = excel.createSheet(table.getextid());
            TableToSheet(table, sheet);
            logger.log(this.toString() ,"Excelparser","Written table to sheet: " + table.getextid());
        }
        try (var output=Files.newOutputStream(workbookPath)) {
            excel.write(output);
        } catch (IOException error) {
            throw new UncheckedIOException("Failed to save Excel: " + workbookPath, error);
        }

    }

    /*
     *from excel to tables;
     */
    @Override
    public void WriteBack() {
        // Implement write-back logic here using the excel object
        //from excel to old,tables -> oldtables
        oldtables.clear();
        logger.log(this.toString() ,"Excelparser","Cleared oldtables for write-back.");
        for (Table table : tables) {
            Table newTable = new Table();
            table.copytable(newTable);
            oldtables.add(newTable);
            logger.log(this.toString() ,"Excelparser","Copied table to oldtables: " + newTable.getextid());
        }
    }

}
