package logger;
import java.util.Date;
interface Interlogger{
    public Date getdate();
    public void log(String classname,String behavior,String message);
    public int getlognum();
    public void clearlog();
}
