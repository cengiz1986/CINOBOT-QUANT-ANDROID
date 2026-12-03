const assert=require('node:assert/strict');
async function collect(request,symbol,end){
 assert.match(symbol,/^[A-Z0-9]+_USDT$/);
 assert.ok(Number.isSafeInteger(end)&&end%60===0&&end<=Math.floor(Date.now()/60000)*60);
 const start=end-30600*60, bars=new Map();
 for(let i=0;i<34;i++){
  const from=start+i*900*60,to=from+900*60-1;
  const url=new URL('https://api.gateio.ws/api/v4/futures/usdt/candlesticks');
  for(const [k,v] of Object.entries({contract:symbol,interval:'1m',from,to}))url.searchParams.set(k,String(v));
  const r=await request.get(url.href,{timeout:10000,maxRedirects:0});
  assert.ok(r.ok(),'Gate HTTP '+r.status()+' page '+i);
  const rows=await r.json();assert.ok(Array.isArray(rows)&&rows.length<=900);
  for(const x of rows){
   const t=Number(x.t),o=Number(x.o),h=Number(x.h),l=Number(x.l),c=Number(x.c);
   assert.ok(Number.isSafeInteger(t)&&t%60===0&&t>=from&&t<=to);
   assert.ok([o,h,l,c].every(v=>Number.isFinite(v)&&v>0)&&h>=Math.max(o,c,l)&&l<=Math.min(o,c,h));
   assert.ok(!bars.has(t),'duplicate '+t);
   bars.set(t,{time:t,open:o,high:h,low:l,close:c});
  }
  await new Promise(r=>setTimeout(r,250));
 }
 const missing=[];for(let t=start;t<end;t+=60)if(!bars.has(t))missing.push(t);
 return {symbol,start,end,source:'Gate official futures REST',pages:34,complete:missing.length===0,missing,bars:[...bars.values()].sort((a,b)=>a.time-b.time)};
}
module.exports={collect};
