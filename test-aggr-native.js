const assert=require('node:assert/strict');const a=require('./app/src/main/assets/aggr-native-adapter.js');const b={time:120000,o:2,h:3,l:1,c:2};const s={markets:[{}, {bars:[b,{...b,time:60000},{...b,time:180000,l:4},b]}]};assert.deepEqual(a.candles(s).map(x=>x.time),[60,120]);assert.deepEqual(a.candles({}),[]);let data;assert.equal(a.render({setData:x=>data=x},s),true);assert.equal(data.length,2);assert.equal(a.render({setData:()=>{throw Error('unexpected')}},{error:'unavailable'}),false);console.log('AGGR adapter checks passed');

// Fixture only: verifies capacity, not real market coverage.
const history=Array.from({length:30600},(_,i)=>({...b,time:(i+1)*60000}));
const merged=a.mergeHistory(history,{markets:[{}, {bars:[{...b,time:60000,c:2.5},{...b,time:30601*60000}]}]});
assert.equal(merged.length,30601);assert.equal(merged[0].close,2);assert.equal(merged.at(-1).time,30601*60);assert.deepEqual(a.mergeHistory([],{}),[]);assert.equal(a.mergeHistory([history[0],history[2]],{}).length,2);
