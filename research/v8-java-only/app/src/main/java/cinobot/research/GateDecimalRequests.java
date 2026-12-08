package cinobot.research;
import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
/** Public read-only request policy, Android/JVM compatible. No API credentials. */
public final class GateDecimalRequests {
 public static final String WS="wss://fx-ws.gateio.ws/v4/ws/usdt";
 public static final String REST="https://api.gateio.ws/api/v4/futures/usdt/trades";
 public static String symbol(String s){if(s==null||!s.matches("[A-Z0-9]{1,30}_USDT"))throw new IllegalArgumentException("symbol");return s;}
 public static Map<String,String> headers(){Map<String,String> h=new LinkedHashMap<>();h.put("X-Gate-Size-Decimal","1");h.put("Accept","application/json");return Collections.unmodifiableMap(h);}
 public static URI page(String s,long from,long to,int limit){symbol(s);if(from<0||to<=from||to-from>300||limit<2||limit>1000)throw new IllegalArgumentException("range");return URI.create(REST+"?contract="+s+"&from="+from+"&to="+to+"&limit="+limit);}
 public static String subscribe(String s,long seconds){symbol(s);if(seconds<=0)throw new IllegalArgumentException("time");return "{\"time\":"+seconds+",\"channel\":\"futures.trades\",\"event\":\"subscribe\",\"payload\":[\""+s+"\"]}";}
 private GateDecimalRequests(){}
}
