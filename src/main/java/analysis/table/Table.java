package analysis.table;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import org.apache.commons.lang3.tuple.Pair;
class Dirorderattr{ //{[c,int],[b,string],[a,double]} ->sort in dir -> {[a,double],[b,string],[c,int]} attributesindirorder={2,1,0}
    private ArrayList<Integer> attributesindirorder;

    private ArrayList<Pair<String, String>> attributes; //name type

    public Dirorderattr( ArrayList<Integer> attributesindirorder, ArrayList<Pair<String, String>> attributes) {
        this.attributesindirorder = attributesindirorder;
        this.attributes = attributes;
    }
    /*
     * Compare two values based on their types.
     * @param op1 The first value.
     * @param op2 The second value.
     * @return true op1>op2 in dir order, false otherwise.
     */
    private boolean cmp(String op1,String op2){
        return op1.compareTo(op2)>0;
    }

    private void switchs(int index1,int index2){
        int tmp1=attributesindirorder.get(index1);
        int tmp2=attributesindirorder.get(index2);
        attributesindirorder.set(index1, tmp2);
        attributesindirorder.set(index2, tmp1);

    }
    public void add(Pair<String, String> attr) {
        if (attributes.size() != attributesindirorder.size()) {
            throw new IllegalStateException("Attributes and attributesindirorder sizes do not match." + attributes.size() + " vs " + attributesindirorder.size()  );
        }
        if (attributes.size() == 0) {
            attributes.add(attr);
            attributesindirorder.add(0);
            return;
        }
        String op1=attr.getLeft();
        int highestindex=attributes.size()-1;
        int lowindex=0;
        int midindex=(lowindex+highestindex)/2;
        while (lowindex<=highestindex){
            midindex=(lowindex+highestindex)/2;

            int midattrindex=attributesindirorder.get(midindex);

            String op2=attributes.get(midattrindex).getLeft();
            if (cmp(op1,op2)){
                lowindex=midindex+1;
            }else{
                highestindex=midindex-1;
            }
        }
        attributes.add(attr);
        attributesindirorder.add(lowindex, attributes.size()-1);
    }
    private void sortdirorder(){// from attr->dirorderattr;
        for (int i=0;i<attributesindirorder.size();i++){
            int attrindex=attributesindirorder.get(i);
            String op1=attributes.get(attrindex).getLeft();
            for (int j=i+1;j<attributesindirorder.size();j++){
                int attrindex2=attributesindirorder.get(j);
                String op2=attributes.get(attrindex2).getLeft();
                if (cmp(op1,op2)){
                    switchs(i,j);
                    op1=op2;
                }
            }
        }

    }
    /*
     * Reorder the attributes according to the newattrs.and update the attributesindirorder accordingly.
     * @param newattrs The new attributes in the desired order.
     * @return true if just have different order, false if the newattrs is not a subset of the current attributes.
     */
    /*
    public boolean resetattr(ArrayList<Pair<String, String>> newattrs) {
        //reorder the attributes according to the newattrs
        attributes.clear();
        attributesindirorder.clear();
        ArrayList<Pair<String, String>> newattributes = new ArrayList<>();
        for (Pair<String, String> newattr : newattrs) {
            for (Pair<String, String> attr : attributes) {
                if (newattr.getLeft().equals(attr.getLeft())) {
                    newattributes.add(attr);
                    break;
                }
            }
        }
        for (int i = 0; i < newattributes.size(); i++) {
            attributesindirorder.add(i, i);
        }
        attributes = newattributes;
        sortdirorder();// update the attributesindirorder according to the new order
        return !newattributes.equals(attributes);
    }
        */
    public int size() {
        return attributes.size();
    }
    public boolean checkvalid(int index,String value){
        if (index<0||index>=attributes.size()){
            return false;
        }
        String type=attributes.get(index).getRight();
        switch (type) {
            case "String":
                return true;
            case "Integer":
                try {
                    Integer.parseInt(value);
                    return true;
                } catch (NumberFormatException e) {
                    return false;
                }
            case "Double":
                try {
                    Double.parseDouble(value);
                    return true;
                } catch (NumberFormatException e) {
                    return false;
                }
            default:
                return false;
        }
    }
    public void setdirattr(ArrayList<Pair<String, String>> newattrs) {
        attributes = newattrs;
        attributesindirorder.clear();
        for (int i = 0; i < newattrs.size(); i++) {
            attributesindirorder.add(i, i);
        }
        sortdirorder();
    }
    public boolean isvalidattr(ArrayList<Pair<String,String>> cmpattr){
        //check if cmpattr is a subset of attributes
        for (Pair<String,String> attr:cmpattr){
            boolean found=false;
            for (Pair<String,String> myattr:attributes){
                if (attr.getLeft().equals(myattr.getLeft()) && attr.getRight().equals(myattr.getRight())){
                    found=true;
                    break;
                }
            }
            if (!found){
                return false;
            }
        }
        return true;
    }
    public Pair<String, String> get(int index) {
        if (index < 0 || index >= attributes.size()) {
            throw new IndexOutOfBoundsException("Index out of bounds: " + index);
        }
        return attributes.get(attributesindirorder.get(index));
    }
    public Dirorderattr copydirorderattr(){
        Dirorderattr newdirorderattr=new Dirorderattr(new ArrayList<Integer>(), new ArrayList<Pair<String, String>>());
        for (int i=0;i<attributes.size();i++){
            Pair<String,String> attr=attributes.get(i);
            newdirorderattr.add(attr);
        }
        return newdirorderattr;
    }
}

class Row{
    private Dirorderattr attributes;  //if belong same table,share in that table;
    private ArrayList<String> rowvalues;

    public Row(Dirorderattr attributes, ArrayList<String> rowvalues) {
        this.attributes = attributes;
        this.rowvalues = rowvalues;
        if (rowvalues.size() != attributes.size()) {
            throw new IllegalArgumentException("Row values size does not match attributes size.");
        }
        for (int i=0;i<rowvalues.size();i++){
            if (!checkvalid(i,rowvalues.get(i))){
                throw new IllegalArgumentException("Invalid value for the attribute at index " + i);
            }
        }

    }
    private boolean checkvalid(int index,String value){
        return attributes.checkvalid(index, value);
    }
    public boolean tryset(int index,String value){
        if (!checkvalid(index, value)) {
            return false;
        }
        if (index<0||index>=attributes.size()){
            return false;
        }
        rowvalues.set(index, value);
        return true;
    }
    public int size() {
        return rowvalues.size();
    }
    public String getvalue(int index) {
        if (index < 0 || index >= attributes.size()) {
            throw new IndexOutOfBoundsException("Index out of bounds: " + index);
        }
        return rowvalues.get(index);
    }
}

public class Table {
    private String extid; //store the extid of the table
    private Dirorderattr attributes; //store the attributes in order
    private ArrayList<Row> rows; //store the rows of the table
    public Table() {
        attributes = new Dirorderattr(new ArrayList<Integer>(), new ArrayList<Pair<String, String>>());
        attributes.add(Pair.of("subid", "String"));
        rows = new ArrayList<>();
    }
    public void addattr(String name, String type) {
        attributes.add(Pair.of(name, type));
    }
    public void setattributes(ArrayList<Pair<String, String>> newattrs) {
        attributes.setdirattr(newattrs);
    }

    public boolean sameformat(Table other) {
        if (this.attributes.size() != other.attributes.size()) {
            return false;
        }
        for (int i = 0; i < this.attributes.size(); i++) {
            Pair<String, String> attr1 = this.attributes.get(i);
            Pair<String, String> attr2 = other.attributes.get(i);
            if (!attr1.equals(attr2)) {
                return false;
            }
        }
        return true;
    }

    /*
     * Check if the given attributes are valid for this table.(check name and type)
     * @param cmpattr The attributes to check.
     * @return true if all attributes are same, false otherwise.
     */
    public boolean isvalidattr(ArrayList<Pair<String,String>> cmpattr){
        //check if cmpattr is a subset of attributes
        return attributes.isvalidattr(cmpattr);
    }
    public boolean tryinsert(ArrayList<Pair<String,String>> newattrs,ArrayList<String> newrow){
        if (!isvalidattr(newattrs)){
            return false;
        }
        attributes.setdirattr(newattrs);
        try{
            Row row=new Row(attributes, newrow);
            rows.add(row);
        }catch (IllegalArgumentException e){
            return false;
        }

        return true;
    }
    public boolean tryset(int rowindex,int colindex,String value){
        if (rowindex<0||rowindex>=rows.size()){
            return false;
        }
        Row row=rows.get(rowindex);
        return row.tryset(colindex, value);
    }
    public String getvalue(int rowindex,int colindex){
        if (rowindex<0||rowindex>=rows.size()){
            return null;
        }
        Row row=rows.get(rowindex);
        if (colindex<0||colindex>=row.size()){
            return null;
        }
        return row.getvalue(colindex);
    }
    public void setextid(String extid){
        this.extid=extid;
    }
    public String getextid(){
        return this.extid;
    }
    public ArrayList<Pair<String,String>> getattributescopy(){
        ArrayList<Pair<String,String>> attrs=new ArrayList<>();
        for (int i=0;i<attributes.size();i++){
            attrs.add(attributes.get(i));
        }
        return attrs;
    }
    public static  ArrayList<Pair<String,String>> getheadattr(){
        ArrayList<Pair<String,String>> headattr=new ArrayList<>();
        headattr.add(Pair.of("head", "String"));
        return headattr;
    }
    public static  ArrayList<Pair<String,String>> gettailattr(){
        ArrayList<Pair<String,String>> tailattr=new ArrayList<>();
        tailattr.add(Pair.of("tail", "String"));
        return tailattr;
    }
    public static ArrayList<Pair<String,String>> getrootattr(){
        return new ArrayList<>(java.util.List.of(Pair.of("root", "String")));
    }
    private void clear(){
        attributes=new Dirorderattr(new ArrayList<Integer>(), new ArrayList<Pair<String, String>>());
        attributes.add(Pair.of("subid", "String"));
        rows.clear();
    }
    public void copytable(Table newtable){
        newtable.clear();
        newtable.setextid(this.extid);
        ArrayList<Pair<String,String>> attrs=this.getattributescopy();
        newtable.setattributes(attrs);
        for (int i=0;i<this.rownum();i++){
            ArrayList<String> rowvalues=new ArrayList<>();
            for (int j=0;j<this.columnnum();j++){
                rowvalues.add(this.getvalue(i, j));
            }
            newtable.tryinsert(getattributescopy(), rowvalues);
        }
    }
    public int rownum(){
        return rows.size();
    }
    public int columnnum(){
        return attributes.size();
    }
}
