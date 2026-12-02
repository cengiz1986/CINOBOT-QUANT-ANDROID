(function(root){
function audit(m,market,now=Date.now()){
 const unit=market===0?'base_coin':'contracts';
 if(!m||m.unit!==unit||!Array.isArray(m.bars))return {valid:false,error:'unit or bars'};
 let prev=0,sum=0,count=0,gaps=0;
 for(const b of m.bars){
 if(!Number.isSafeInteger(b.time)||b.time<=prev||b.time%60000||b.time>now||!Number.isFinite(b.delta)||!Number.isFinite(b.cvd)||!Number.isSafeInteger(b.trades)||b.trades<=0)return {valid:false,error:'invalid bar'};
 if(prev)gaps+=(b.time-prev)/60000-1;
 sum+=b.delta;count+=b.trades;
 if(Math.abs(sum-b.cvd)>1e-8*Math.max(1,Math.abs(sum),Math.abs(b.cvd)))return {valid:false,error:'delta mismatch'};
 prev=b.time;
 }
 if(!Number.isFinite(m.cvd)||Math.abs(sum-m.cvd)>1e-8*Math.max(1,Math.abs(sum),Math.abs(m.cvd))||count!==m.count)return {valid:false,error:'total mismatch'};
 return {valid:true,unit,gaps,count,cvd:sum,complete:false};
}
const api={audit};if(typeof module!=='undefined')module.exports=api;else root.FlowAudit=api;
})(globalThis);
