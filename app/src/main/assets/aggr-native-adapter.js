/* Adapter for AGGR's Lightweight Charts API. No synthetic bars. */
(function(root){
function candles(snapshot,market=1){
 const rows=snapshot?.markets?.[market]?.bars;
 if(!Array.isArray(rows))return [];
 const unique=new Map();
 for(const b of rows){
 const {time,o,h,l,c}=b;
 if(![time,o,h,l,c].every(Number.isFinite)||!Number.isSafeInteger(time)||time<=0||time%60000!==0||l<=0||l>Math.min(o,c)||h<Math.max(o,c))continue;
 unique.set(time,{time:time/1000,open:o,high:h,low:l,close:c});
 }
 return [...unique.values()].sort((a,b)=>a.time-b.time);
}
function render(series,snapshot,market=1){if(!snapshot||snapshot.error)return false;series.setData(candles(snapshot,market));return true;}
// Official closed REST candles take precedence over partial local trade bars.
function mergeHistory(history,snapshot,market=1){
 const live=candles(snapshot,market), historical=candles({markets:[{bars:history}]},0);
 const map=new Map(live.map(b=>[b.time,b]));
 for(const b of historical)map.set(b.time,b);
 return [...map.values()].sort((a,b)=>a.time-b.time);
}
const api={candles,render,mergeHistory};
if(typeof module!=='undefined')module.exports=api;else root.NativeAggrAdapter=api;
})(typeof globalThis!=='undefined'?globalThis:this);
