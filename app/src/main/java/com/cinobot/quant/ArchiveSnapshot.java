package com.cinobot.quant;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
public final class ArchiveSnapshot {
 public static String read(Context c,String symbol){
  JSONObject out=new JSONObject();
  if(symbol==null||!symbol.matches("[A-Z0-9]+_USDT"))return "{\"error\":\"symbol\"}";
  if(!c.getDatabasePath("native-market.db").exists())return "{\"error\":\"Arşiv hazırlanıyor; Bağlan düğmesine basın\"}";
  try(SQLiteDatabase db=SQLiteDatabase.openDatabase(c.getDatabasePath("native-market.db").getPath(),null,SQLiteDatabase.OPEN_READONLY)){
   JSONArray markets=new JSONArray();
   for(int m=0;m<2;m++){
    JSONObject market=new JSONObject(); JSONArray bars=new JSONArray(); double cvd=0; long count=0,k=-1,last=0; JSONObject b=null;
    try(Cursor r=db.rawQuery("SELECT time,price,qty,side FROM trades WHERE symbol=? AND market=? ORDER BY time,length(id),id",new String[]{symbol,""+m})){
     while(r.moveToNext()){long t=r.getLong(0),minute=t/60000*60000;double p=r.getDouble(1),q=r.getDouble(2);double delta=q*r.getInt(3);cvd+=delta;count++;last=t;
      if(minute!=k){b=new JSONObject().put("time",minute).put("o",p).put("h",p).put("l",p).put("c",p).put("delta",delta).put("cvd",cvd).put("trades",1);bars.put(b);k=minute;}else{b.put("h",Math.max(b.getDouble("h"),p)).put("l",Math.min(b.getDouble("l"),p)).put("c",p).put("delta",b.getDouble("delta")+delta).put("cvd",cvd).put("trades",b.getLong("trades")+1);}
     }
    }
    market.put("bars",bars).put("cvd",cvd).put("count",count).put("last",last).put("unit",m==0?"base_coin":"contracts").put("coverage","local_observed_only");markets.put(market);
   }
   out.put("markets",markets).put("complete",false).put("service",ArchiveService.status).put("spotStatus",ArchiveService.marketStatus.get(0)).put("futuresStatus",ArchiveService.marketStatus.get(1));
  }catch(Exception e){return new JSONObject(java.util.Collections.singletonMap("error","SQLite: "+e.getClass().getSimpleName()+": "+e.getMessage())).toString();}return out.toString();
 }
}
