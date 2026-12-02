package com.cinobot.quant;
import okhttp3.*;
import org.json.*;
import java.util.concurrent.TimeUnit;
public final class GateMarket {
 private static final OkHttpClient HTTP=new OkHttpClient.Builder().connectTimeout(8,TimeUnit.SECONDS).readTimeout(12,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build();
 public static String read(boolean catalog){
  String endpoint=catalog?"contracts":"tickers";
  try(Response r=HTTP.newCall(new Request.Builder().url("https://api.gateio.ws/api/v4/futures/usdt/"+endpoint).get().build()).execute()){
   if(!r.isSuccessful())throw new java.io.IOException("HTTP "+r.code());
   return new JSONObject().put("rows",new JSONArray(r.body().string())).put("receivedAt",System.currentTimeMillis()).toString();
  }catch(Exception e){return new JSONObject(java.util.Collections.singletonMap("error",String.valueOf(e.getMessage()))).toString();}
 }
}
