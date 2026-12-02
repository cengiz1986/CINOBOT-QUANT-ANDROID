package com.cinobot.quant;
import okhttp3.*;
import java.util.concurrent.TimeUnit;
import org.json.*;
public final class GateHistory {
 private static final OkHttpClient HTTP=new OkHttpClient.Builder().connectTimeout(10,TimeUnit.SECONDS).readTimeout(15,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build();
 public static String page(String symbol,long from,long to){
  try {
   if(symbol==null||!symbol.matches("[A-Z0-9]+_USDT")||from<=0||to<from||to-from>=54000||to>=System.currentTimeMillis()/1000)throw new IllegalArgumentException("Invalid candle range");
   HttpUrl url=HttpUrl.get("https://api.gateio.ws/api/v4/futures/usdt/candlesticks").newBuilder().addQueryParameter("contract",symbol).addQueryParameter("interval","1m").addQueryParameter("from",Long.toString(from)).addQueryParameter("to",Long.toString(to)).build();
   try(Response r=HTTP.newCall(new Request.Builder().url(url).get().build()).execute()){
    if(!r.isSuccessful())throw new java.io.IOException("HTTP "+r.code());
    return new JSONArray(r.body().string()).toString();
   }
  }catch(Exception e){return new JSONObject(java.util.Collections.singletonMap("error",String.valueOf(e.getMessage()))).toString();}
 }
}
