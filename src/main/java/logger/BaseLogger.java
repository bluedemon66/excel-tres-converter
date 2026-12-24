package logger;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Date;

public class BaseLogger implements Interlogger{
    private String logpath;
    private static File logfile;
    private  static int lognum;
    private static final int maxlognum=1000;
    static {
        lognum=0;
        logfile=new File("log.txt");
    }
    public BaseLogger(String logpath){
        this.logpath=logpath;

    }
    @Override
    public Date getdate(){ //get the current date and time use function in some package
        Date date = new Date();
        return date;
    }

    @Override
    public void log(String classname,String function,String message){
        try {
            FileWriter fw = new FileWriter(logfile, true);
            BufferedWriter bw = new BufferedWriter(fw);
            PrintWriter out = new PrintWriter(bw);
            out.println("["+getdate().toString()+"]"+"["+classname+"]"+"["+function+"]"+"["+message+"]");
            out.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
        lognum++;
        if (lognum >= maxlognum) {
            clearlog();
        }
    }
    @Override
    public int getlognum(){
        return lognum;
    }
    @Override
    public void clearlog(){
        lognum=0;
        logfile.delete();
    }

}
