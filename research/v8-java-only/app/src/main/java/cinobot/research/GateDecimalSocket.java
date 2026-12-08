package cinobot.research;
import okhttp3.*;import okio.ByteString;
import java.util.concurrent.TimeUnit;
/** Android candidate using OkHttp. Consumer parses raw text, checks ack, and owns retry scheduling.
 * Create one shared instance for the active symbol, close it on lifecycle/coin changes.
 * Never expose arbitrary URL or arbitrary outbound messages to WebView JS.
 */
public final class GateDecimalSocket implements AutoCloseable {
 public interface Sink {void onFrame(long generation,String symbol,String raw,long receivedMs,boolean decimalRequested);void onState(long generation,String symbol,String state);}
 private final OkHttpClient client=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).connectTimeout(10,TimeUnit.SECONDS).pingInterval(15,TimeUnit.SECONDS).build();
 private WebSocket socket;private long generation,activeParentToken;private String active;private boolean disposed;
 public synchronized long open(String symbol,Sink sink){return open(symbol,generation+1,sink);}
 public synchronized long open(String symbol,long parentToken,Sink sink){
  if(parentToken<1)throw new IllegalArgumentException("parentToken");
  if(disposed||sink==null)throw new IllegalStateException();GateDecimalRequests.symbol(symbol);stop();final long g=generation;active=symbol;activeParentToken=parentToken;
  Request.Builder b=new Request.Builder().url(GateDecimalRequests.WS);GateDecimalRequests.headers().forEach(b::header);
  socket=client.newWebSocket(b.build(),new WebSocketListener(){
   @Override public void onOpen(WebSocket ws,Response response){synchronized(GateDecimalSocket.this){if(g!=generation||disposed){ws.cancel();return;}if(!ws.send(GateDecimalRequests.subscribe(symbol,System.currentTimeMillis()/1000))){ws.cancel();sink.onState(parentToken,symbol,"SUBSCRIBE_SEND_FAILED");}else sink.onState(parentToken,symbol,"AWAITING_ACK");}}
   @Override public void onMessage(WebSocket ws,String raw){synchronized(GateDecimalSocket.this){if(g!=generation||disposed)return;if(raw.length()>2*1024*1024){ws.cancel();sink.onState(parentToken,symbol,"FRAME_LIMIT");return;}sink.onFrame(parentToken,symbol,raw,System.currentTimeMillis(),true);}}
   @Override public void onMessage(WebSocket ws,ByteString bytes){synchronized(GateDecimalSocket.this){if(g==generation&&!disposed){ws.cancel();sink.onState(parentToken,symbol,"UNSUPPORTED_BINARY");}}}
   @Override public void onClosing(WebSocket ws,int code,String reason){ws.close(1000,null);}
   @Override public void onClosed(WebSocket ws,int code,String reason){synchronized(GateDecimalSocket.this){if(g==generation&&!disposed)sink.onState(parentToken,symbol,"CLOSED");}}
   @Override public void onFailure(WebSocket ws,Throwable e,Response response){synchronized(GateDecimalSocket.this){if(g==generation&&!disposed)sink.onState(parentToken,symbol,response!=null&&response.code()==429?"RATE_LIMIT":"FAILED");}}
  });return parentToken;
 }
 public synchronized void stop(long parentToken){if(activeParentToken==parentToken)stop();}
 public synchronized void stop(){activeParentToken=0;generation++;if(socket!=null){socket.cancel();socket=null;}active=null;}
 @Override public synchronized void close(){if(disposed)return;stop();disposed=true;client.dispatcher().executorService().shutdown();client.connectionPool().evictAll();}
}
