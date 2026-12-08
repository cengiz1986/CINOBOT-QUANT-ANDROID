/* Research-only bridge for original AGGR Chart controllers (chartInstance). */
(function(root){'use strict';
function mount(controllers,evidence,colors){
 if(evidence.live_eligible!==false||evidence.symbol!=='ETH_USDT')throw Error('research archive required');
 if(controllers.length!==3||controllers.some(c=>c.archiveResearchMode!==true||!c.chartInstance))throw Error('three isolated archive controllers required');
 const steps=[1,5,15,30,60], nodes=[], unsub=[];let busy=false,step=15,closed=false;
 const valid=()=>{if(closed||nodes.some(n=>n.controller.chartInstance!==n.chart))throw Error('chart lifecycle changed');};
 const same=(a,b)=>a&&b&&Math.abs(a.from-b.from)<1e-6&&Math.abs(a.to-b.to)<1e-6;
 function range(r,source){if(busy||!r||closed)return;valid();busy=true;try{for(const n of nodes){if(n===source)continue;const t=n.chart.timeScale();if(!same(t.getVisibleLogicalRange(),r))t.setVisibleLogicalRange(r);}}finally{busy=false;}}
 for(const [i,c] of controllers.entries()){
  const chart=c.chartInstance, markets=i===0?['spot','futures']:i===1?['spot']:['futures'];
  const series=Object.fromEntries(markets.map(m=>[m,chart.addLineSeries({title:m==='spot'?'Gate CVD SPOT':'Gate CVD PERP',color:colors[m],lineWidth:2,priceScaleId:'v8-research-'+m})]));
  const n={controller:c,chart,series};nodes.push(n);
  const cb=r=>range(r,n);chart.timeScale().subscribeVisibleLogicalRangeChange(cb);unsub.push(()=>chart.timeScale().unsubscribeVisibleLogicalRangeChange(cb));
 }
 function select(next){valid();if(!steps.includes(next))throw Error('interval');const d=evidence.intervals[String(next)];
  const data={};for(const m of ['spot','futures']){if(d[m].length!==300/next)throw Error('coverage');let prev=0;data[m]=[{time:evidence.start_s,value:0},...d[m].map((r,i)=>{const v=Number(r.cvd),delta=Number(r.delta);if(r.time!==evidence.start_s+(i+1)*next||!Number.isFinite(v)||!Number.isFinite(delta)||!Number.isSafeInteger(r.count)||r.count<0||(!r.count&&(v!==prev||delta!==0)))throw Error('invalid bucket');prev=v;return {time:r.time,value:v}})];}
  busy=true;try{for(const n of nodes)for(const [m,s] of Object.entries(n.series))s.setData(data[m]);step=next;for(const n of nodes)n.chart.timeScale().setVisibleLogicalRange({from:0,to:300/step});}finally{busy=false;}return data;
 }
 function setRange(r){valid();busy=true;try{for(const n of nodes)n.chart.timeScale().setVisibleLogicalRange(r);}finally{busy=false;}}
 function zoom(f){valid();if(!(f>0))throw Error('zoom');const r=nodes[0].chart.timeScale().getVisibleLogicalRange();if(!r)return;const mid=(r.from+r.to)/2,half=Math.max(1,(r.to-r.from)*f/2);setRange({from:mid-half,to:mid+half});}
 function pan(f){valid();const r=nodes[0].chart.timeScale().getVisibleLogicalRange();if(!r)return;const shift=(r.to-r.from)*f;setRange({from:r.from+shift,to:r.to+shift});}
 function reset(){setRange({from:0,to:300/step});}
 function dispose(){if(closed)return;closed=true;for(const f of unsub)f();for(const n of nodes)if(n.controller.chartInstance===n.chart)for(const s of Object.values(n.series))n.chart.removeSeries(s);}
 return {nodes,select,zoom,pan,reset,setRange,dispose,get step(){return step}};
}
root.GSResearchCvd={mount};
})(globalThis);
