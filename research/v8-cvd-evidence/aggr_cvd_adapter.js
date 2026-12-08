/* Isolated research adapter for the pinned AGGR Lightweight Charts v4 API. */
(function(root){
'use strict';
function render(chart,evidence){
 if(evidence.live_eligible!==false||evidence.symbol!=='ETH_USDT')throw Error('research evidence only');
 const spot=chart.addLineSeries({color:'#2ce1a6',lineWidth:2,priceScaleId:'left',title:'Spot CVD'});
 const futures=chart.addLineSeries({color:'#ffb84d',lineWidth:2,priceScaleId:'right',title:'Futures CVD'});
 function select(step){
  if(![1,5,15,30,60].includes(step))throw Error('interval');
  const source=evidence.intervals[String(step)],expected=300/step;
  function convert(m){
   const rows=source[m];if(rows.length!==expected)throw Error('coverage');
   let prev=0;
   const out=[{time:evidence.start_s,value:0}];
   rows.forEach((r,i)=>{
    const value=Number(r.cvd),delta=Number(r.delta);
    if(!Number.isFinite(value)||!Number.isFinite(delta)||r.time!==evidence.start_s+(i+1)*step||!Number.isSafeInteger(r.count)||r.count<0)throw Error('row');
    if(r.count===0&&(delta!==0||value!==prev))throw Error('invalid empty bucket');
    out.push({time:r.time,value});prev=value;
   });return out;
  }
  const a=convert('spot'),b=convert('futures');
  spot.setData(a);futures.setData(b);chart.timeScale().fitContent();
  return {spot:a,futures:b};
 }
 return {select,spot,futures};
}
root.V8AggrCvd={render};
})(globalThis);
