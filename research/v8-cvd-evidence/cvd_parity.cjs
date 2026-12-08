'use strict';
const fs=require('node:fs'),S=10n**12n,START=1796231100n*S,END=START+300n*S;
function check(ok,m){if(!ok)throw Error(m)}
function d(v){const m=String(v).match(/^(-?)(\d+)(?:\.(\d+))?$/);check(m&&(!m[3]||m[3].length<=12),'decimal');return (m[1]?-1n:1n)*(BigInt(m[2])*S+BigInt((m[3]||'').padEnd(12,'0')))}
function fmt(v,n=12){let sign=v<0n?'-':'';if(v<0n)v=-v;let t=v.toString().padStart(n+1,'0'),f=t.slice(-n).replace(/0+$/,'');return sign+t.slice(0,-n)+(f?'.'+f:'')}
const abs=v=>v<0n?-v:v;
const factor=d(process.argv[3]);check(factor>0n,'multiplier');
const markets={S:new Map(),F:new Map()};
for(const line of fs.readFileSync(process.argv[2],'utf8').trimEnd().split('\n')){
 const a=line.split('\t');check(a.length===8&&Object.hasOwn(markets,a[0]),'row');
 const [m,id,seq,coarse,raw,price,quantity,side]=a;check(/^\d+$/.test(id)&&/^\d+$/.test(seq),'id');
 const c=d(coarse),r=d(raw),ms=r/1000n,secOK=abs(r-c)<=S,msOK=abs(ms-c)<=S;check(secOK!==msOK,'timestamp');
 const t=secOK?r:ms;if(t<START||t>=END)continue;
 const p=d(price);let q=d(quantity);check(p>0n&&q!==0n,'trade');
 if(m==='S'){check(q>0n&&['buy','sell'].includes(side),'side');if(side==='sell')q=-q}
 const sig=[seq,fmt(t),fmt(p),fmt(q)].join('\t'),old=markets[m].get(id);check(!old||old.sig===sig,'duplicate conflict');markets[m].set(id,{seq,t,p,q,sig})
}
for(const m of ['S','F']){
 const rows=[...markets[m]].sort((a,b)=>BigInt(a[0])<BigInt(b[0])?-1:BigInt(a[0])>BigInt(b[0])?1:0);
 const mins=Array(5).fill(0n);let buy=0n,sell=0n,qty=0n,prev=null;
 for(const [id,r] of rows){const seq=BigInt(r.seq);check(prev===null||seq===prev+1n,'gap');prev=seq;
 const delta=r.p*r.q*(m==='S'?S:factor);qty+=abs(r.q);if(delta>0n)buy+=delta;else sell-=delta;mins[Number((r.t-START)/(60n*S))]+=delta;
 console.log(['T',m,id,r.sig,fmt(delta,36)].join('\t'))}
 console.log(['S',m,rows.length,fmt(buy,36),fmt(sell,36),fmt(qty)].join('\t'));
 let cum=0n;for(let i=0;i<5;i++){cum+=mins[i];console.log(['M',m,i,fmt(mins[i],36),fmt(cum,36)].join('\t'))}
}
