(function(root){
const trade=(id,time,price,qty,side,market)=>({id:String(id),time:Number(time),price:Number(price),usd:Number(price)*Math.abs(Number(qty)),side,market});
function binance(d){return trade(d.a,d.T,d.p,d.q,d.m?'sell':'buy','Binance Spot');}
function bybit(d){return trade(d.i,d.T,d.p,d.v,d.S==='Buy'?'buy':d.S==='Sell'?'sell':'unknown','Bybit Spot');}
function candles(rows){return rows.map(r=>({time:Number(r.t)*1000,o:Number(r.o),h:Number(r.h),l:Number(r.l),c:Number(r.c)})).filter(b=>Object.values(b).every(Number.isFinite)&&b.o>0&&b.l>0&&b.h>=Math.max(b.o,b.c)&&b.l<=Math.min(b.o,b.c)&&b.time+60000<=Date.now()).sort((a,b)=>a.time-b.time).filter((b,i,a)=>!i||b.time!==a[i-1].time);}
function liquidation(d){return {time:Number(d.T),price:Number(d.p),qty:Number(d.v),side:d.S,market:'Bybit Futures',usd:Number(d.p)*Number(d.v)};}
root.Feeds={binance,bybit,candles,liquidation};if(typeof module!=='undefined')module.exports=root.Feeds;
})(typeof globalThis!=='undefined'?globalThis:this);
