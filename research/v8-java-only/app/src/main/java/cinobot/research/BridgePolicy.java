package cinobot.research;
/** Independent of Android. Strict same-origin main document, no file/wildcard fallback. */
public final class BridgePolicy {
 public static final String ORIGIN="https://appassets.androidplatform.net";
 public static final String PAGE=ORIGIN+"/assets/index.html";
 public static boolean allowed(String origin,boolean main,String page){return main&&ORIGIN.equals(origin)&&PAGE.equals(page);}
 public static boolean token(long n){return n>0&&n<=9007199254740991L;}
 public static boolean session(String s){return s!=null&&s.matches("[a-f0-9]{32}");}
 private BridgePolicy(){}
}
