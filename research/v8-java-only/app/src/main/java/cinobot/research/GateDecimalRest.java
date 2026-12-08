package cinobot.research;
import java.net.*;import javax.net.ssl.HttpsURLConnection;import java.io.*;import java.nio.charset.StandardCharsets;
/** Call on a background executor. Dedicated public endpoint, no redirects, no retries. */
public final class GateDecimalRest {
 public static final class Reply {public final int status;public final String raw;public final long received_ms;public final boolean decimalRequested;Reply(int s,String r,long t,boolean d){status=s;raw=r;received_ms=t;decimalRequested=d;}}
 public static Reply get(String symbol,long from,long to,int limit)throws IOException{
  HttpsURLConnection c=(HttpsURLConnection)GateDecimalRequests.page(symbol,from,to,limit).toURL().openConnection();
  try{c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setRequestMethod("GET");c.setConnectTimeout(8000);c.setReadTimeout(12000);for(java.util.Map.Entry<String,String> h:GateDecimalRequests.headers().entrySet())c.setRequestProperty(h.getKey(),h.getValue());int status=c.getResponseCode();if(status!=200)return new Reply(status,"",System.currentTimeMillis(),true);
   try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if(out.size()+n>8*1024*1024)throw new IOException("BODY_LIMIT");out.write(b,0,n);}return new Reply(status,new String(out.toByteArray(),StandardCharsets.UTF_8),System.currentTimeMillis(),true);}
  }finally{c.disconnect();}
 }
}
