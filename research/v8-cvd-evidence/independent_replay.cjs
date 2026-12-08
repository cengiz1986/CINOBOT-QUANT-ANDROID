'use strict';
// Offline V8 research-only ETH_USDT replay. No network, order, or APK APIs.
function audit(files){
 const START=1796231100,END=1796231400,SYMBOL="ETH_USDT",S=10n**8n;
 const check=(c,msg)=>{if(!c)throw Error(msg)};
 const read=n=>JSON.parse(files[n]);
 const dec=v=>{let m=String(v).match(/^(-?)(\d+)(?:\.(\d+))?$/);check(m&&(!m[3]||m[3].length<=8),"decimal precision");return (m[1]?-1n:1n)*(BigInt(m[2])*S+BigInt((m[3]||"").padEnd(8,"0")))};
 const fmt=(v,d=16)=>{let neg=v<0n;if(neg)v=-v;let t=v.toString().padStart(d+1,"0");return (neg?"-":"")+t.slice(0,-d)+"."+t.slice(-d).replace(/0+$/,"").padEnd(1,"0")};
 const meta=read("raw/01.json"),sc=read("raw/02.json").find(x=>Number(x[0])===START),fc=read("raw/03.json").find(x=>Number(x.t)===START);
 check(meta.name===SYMBOL&&meta.type==="direct","metadata");check(sc&&fc,"candles");
 let m=dec(meta.quanto_multiplier);check(m>0n,"multiplier");
 function market(names,fut){
 let rows=new Map(),duplicates=0,rawRows=0;
 for(let n of names)for(let r of read(n)){
 rawRows++;check(r[fut?"contract":"currency_pair"]===SYMBOL,"symbol");
 let sec=Number(r.create_time),raw=Number(r.create_time_ms);let opts=[raw,raw/1000].filter(t=>Number.isFinite(t)&&Math.abs(t-sec)<=1);check(opts.length===1,"time unit");let t=opts[0];if(t<START||t>=END)continue;
 let id=String(r.id),p=dec(r.price),q=dec(fut?r.size:r.amount);check(/^\d+$/.test(id)&&p>0n&&q!==0n,"trade");
 if(!fut){check(q>0n&&["buy","sell"].includes(r.side)&&/^\d+$/.test(String(r.sequence_id)),"spot fields");if(r.side==="sell")q=-q}
 let seq=fut?id:String(r.sequence_id),sig=[t,p,q,seq].join("|");if(rows.has(id)){check(rows.get(id).sig===sig,"duplicate conflict");duplicates++;continue}rows.set(id,{id,t,p,q,seq,sig})
 }
 const sorted=[...rows.values()].sort((a,b)=>BigInt(a.seq)<BigInt(b.seq)?-1:BigInt(a.seq)>BigInt(b.seq)?1:0);
 check(sorted.length>0&&sorted.every((r,i)=>!i||BigInt(r.seq)===BigInt(sorted[i-1].seq)+1n),"sequence gap");
 let buy=0n,sell=0n,qty=0n;const perMinute=Array(5).fill(0n);
 for(const r of sorted){const w=r.p*r.q;if(w>0n)buy+=w;else sell-=w;qty+=r.q<0n?-r.q:r.q;perMinute[Math.floor((r.t-START)/60)]+=w}
 const factor=fut?m:S;const cash=w=>fmt(w*factor,24);
 check(qty===dec(fut?fc.v:sc[6]),"quantity mismatch");
 check((buy+sell)*factor===dec(fut?fc.sum:sc[1])*S*S,"quote volume mismatch");
 if(!fut)check(String(sc[7])==="true","open candle");
 return {count:sorted.length,raw_rows:rawRows,duplicates_removed:duplicates,quantity:fmt(qty,8),buy_usdt:cash(buy),sell_usdt:cash(sell),cvd_usdt:cash(buy-sell),minute_delta_usdt:perMinute.map(cash),sequence_continuous:true,candle_quote_match:true,candle_qty_match:true};
 }
 let spot=market(["raw/04.json"],false),futures=market(Array.from({length:34},(_,i)=>"raw/"+String(i+5).padStart(2,"0")+".json"),true);
 const metadataAsOf=Number(meta.create_time)<=START&&Number(meta.config_change_time)<=START&&Number(meta.config_change_time)>0;
 check(metadataAsOf,"metadata not applicable");
 return {symbol:SYMBOL,start_utc:new Date(START*1000).toISOString(),end_exclusive_utc:new Date(END*1000).toISOString(),spot,futures,metadata:{multiplier:String(meta.quanto_multiplier),last_config_change_utc:new Date(Number(meta.config_change_time)*1000).toISOString(),as_of_inferred_from_last_change:true,independent_historical_snapshot:false,candle_corroborated:true},status:"CANDLE_AND_METADATA_CORROBORATED_RESEARCH_ONLY",verified_full_cvd:false,live_eligible:false};
}
module.exports={audit};
if(require.main===module){
 const fs=require('node:fs'),path=require('node:path'),crypto=require('node:crypto');
 const dir=process.argv[2];if(!dir)throw Error('Usage: node independent_replay.cjs extracted_archive_dir');
 const files={};for(let i=1;i<=38;i++){const n='raw/'+String(i).padStart(2,'0')+'.json';files[n]=fs.readFileSync(path.join(dir,n),'utf8')}
 const manifest=JSON.parse(fs.readFileSync(path.join(dir,'report.json'),'utf8'));
 for(const r of manifest.requests){if(!files[r.file]||crypto.createHash('sha256').update(files[r.file]).digest('hex')!==r.sha256)throw Error('raw hash mismatch '+r.file)}
 console.log(JSON.stringify(audit(files),null,2));
}
