(function(root){
function catalog(rows){return [...new Set(rows.filter(r=>r.in_delisting!==true&&/^[A-Z0-9]+_USDT$/.test(r.name)).map(r=>r.name))].sort();}
function scan(before,after,allowed){const old=new Map(before.rows.map(r=>[r.contract,r]));const dt=after.receivedAt-before.receivedAt;if(dt<10000||dt>90000)return [];return after.rows.flatMap(r=>{const p=Number(r.last),q=Number(old.get(r.contract)?.last);if(!allowed.has(r.contract)||!(p>0&&q>0&&Number.isFinite(p)&&Number.isFinite(q)))return [];const change=100*(p/q-1);return [{symbol:r.contract,change,seconds:dt/1000}];}).sort((a,b)=>Math.abs(b.change)-Math.abs(a.change));}
const api={catalog,scan};if(typeof module!=='undefined')module.exports=api;else root.MarketScan=api;
})(globalThis);
