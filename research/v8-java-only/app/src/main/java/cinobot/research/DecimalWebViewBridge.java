package cinobot.research;
import android.webkit.WebView;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import androidx.webkit.JavaScriptReplyProxy;
import org.json.JSONObject;
import java.util.Collections;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
/** Opt-in adapter; Activity must install before loading PAGE via a restricted WebViewAssetLoader,
 * and call onPause/onResume/onNavigation/close. No JavascriptInterface, no arbitrary URLs or payloads. */
public final class DecimalWebViewBridge implements AutoCloseable {
 private final WebView view; private final java.util.Map<Long,GateDecimalSocket> sockets=new java.util.HashMap<>(); private final SocketBudget socketBudget=new SocketBudget();
 private final ExecutorService executor=Executors.newSingleThreadExecutor();
 private final AtomicInteger pendingUi=new AtomicInteger(); private final java.util.concurrent.atomic.AtomicBoolean overflow=new java.util.concurrent.atomic.AtomicBoolean();
 private String session;private long generation,lastPageAt,budgetStart;private int pages;private boolean disposed,paused,rateLimited,installed,busy;
 private Future<?> job;
 public DecimalWebViewBridge(WebView view){this.view=view;}
 public boolean install(){if(installed||disposed||!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))return false;
  WebViewCompat.addWebMessageListener(view,"CinoDecimalNative",Collections.singleton(BridgePolicy.ORIGIN),(v,msg,origin,main,reply)->{
   if(disposed||paused||!BridgePolicy.allowed(origin.toString(),main,v.getUrl()))return;
   try{String raw=msg.getData();if(raw==null||raw.length()>2048)return;JSONObject q=new JSONObject(raw);String op=q.getString("op"),sid=q.getString("sid");if(!BridgePolicy.session(sid))return;
    if(op.equals("hello")){reset();session=sid;send(reply,new JSONObject().put("type","ready").put("sid",sid));return;}
    if(!sid.equals(session))return;long token=q.getLong("token");if(!BridgePolicy.token(token))return;
    if(op.equals("stop")){stopSocket(token);return;}
    if(op.equals("start")){String symbol=GateDecimalRequests.symbol(q.getString("symbol"));if(rateLimited||socketBudget.blocked()){send(reply,event("state",sid,token,symbol).put("state","RATE_LIMIT"));return;}if(sockets.containsKey(token)||!socketBudget.allow(android.os.SystemClock.elapsedRealtime(),sockets.size())){send(reply,event("state",sid,token,symbol).put("state","BUDGET_LIMIT"));return;}final GateDecimalSocket socket=new GateDecimalSocket();sockets.put(token,socket);final long gen=generation;
     socket.open(symbol,token,new GateDecimalSocket.Sink(){public void onFrame(long t,String s,String data,long received,boolean decimal){post(gen,sid,t,s,reply,()->event("frame",sid,t,s).put("raw",data).put("received_ms",received).put("decimalRequested",decimal));}public void onState(long t,String s,String state){post(gen,sid,t,s,reply,()->event("state",sid,t,s).put("state",state));}});return;}
    if(op.equals("page")){String symbol=GateDecimalRequests.symbol(q.getString("symbol"));long from=q.getLong("from"),to=q.getLong("to");int limit=q.getInt("limit");GateDecimalRequests.page(symbol,from,to,limit);long now=android.os.SystemClock.elapsedRealtime();if(now-budgetStart>=300000){budgetStart=now;pages=0;}if(rateLimited||pages>=24||busy||lastPageAt!=0&&now-lastPageAt<350){send(reply,event("page",sid,token,symbol).put("status",rateLimited?429:503));return;}busy=true;pages++;lastPageAt=now;final long gen=generation;
     job=executor.submit(()->{GateDecimalRest.Reply result=null;try{result=GateDecimalRest.get(symbol,from,to,limit);}catch(Exception ignored){} final GateDecimalRest.Reply r=result;view.post(()->{if(gen!=generation||disposed||paused||!sid.equals(session))return;busy=false;if(r!=null&&r.status==429){rateLimited=true;socketBudget.rateLimit();stopAll();}try{send(reply,event("page",sid,token,symbol).put("status",r==null?503:r.status).put("raw",r==null?"":r.raw).put("received_ms",r==null?0:r.received_ms).put("decimalRequested",r!=null&&r.decimalRequested));}catch(Exception ignored){}});});return;}
   }catch(Exception ignored){} });installed=true;return true;
 }
 private interface JsonFactory {JSONObject get()throws Exception;}
 private JSONObject event(String type,String sid,long token,String symbol)throws Exception{return new JSONObject().put("type",type).put("sid",sid).put("generation",token).put("token",token).put("symbol",symbol);}
 private void post(long gen,String sid,long token,String symbol,JavaScriptReplyProxy reply,JsonFactory f){if(pendingUi.incrementAndGet()>128){pendingUi.decrementAndGet();if(!overflow.compareAndSet(false,true))return;view.post(()->{overflow.set(false);if(gen==generation&&sockets.containsKey(token)){stopAll();try{send(reply,event("state",sid,token,symbol).put("state","POOL_OVERFLOW"));}catch(Exception ignored){}}});return;}view.post(()->{pendingUi.decrementAndGet();if(gen!=generation||disposed||paused||!sid.equals(session)||!sockets.containsKey(token))return;try{JSONObject x=f.get();if("RATE_LIMIT".equals(x.optString("state"))){rateLimited=true;socketBudget.rateLimit();stopAll();}send(reply,x);}catch(Exception ignored){}});}
 private void send(JavaScriptReplyProxy reply,JSONObject message){if(!disposed&&!paused&&BridgePolicy.PAGE.equals(view.getUrl()))reply.postMessage(message.toString());}
 private void stopSocket(long token){GateDecimalSocket socket=sockets.remove(token);if(socket!=null)socket.close();}
 private void stopAll(){for(Long t:new java.util.ArrayList<>(sockets.keySet()))stopSocket(t);}
 private void reset(){generation++;session=null;stopAll();if(job!=null)job.cancel(true);busy=false;}
 public void onNavigation(){reset();}
 public void onPause(){paused=true;generation++;stopAll();if(job!=null)job.cancel(true);busy=false;}
 public void onResume(){if(!disposed)paused=false;}
 public void close(){if(disposed)return;reset();disposed=true;if(installed)WebViewCompat.removeWebMessageListener(view,"CinoDecimalNative");stopAll();executor.shutdownNow();}
}
