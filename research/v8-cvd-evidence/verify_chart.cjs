const assert=require('node:assert/strict'),fs=require('node:fs'),{series,evidence}=require('./cvd_series.cjs');
const lines=fs.readFileSync(process.argv[2],'utf8').trim().split('\n').map(s=>s.split('\t'));
const s=series();
assert.equal(s.liveEligible,false);
for(const [m,key] of [['S','spot'],['F','futures']]){
 const expected=lines.filter(x=>x[0]==='M'&&x[1]===m);
 assert.equal(s[key].length,6);assert.equal(s[key][0].value,0);
 expected.forEach((row,i)=>{assert.equal(s[key][i+1].time,evidence.start_s+(i+1)*60);assert.equal(s[key][i+1].value,Number(row[4]))});
}
console.log('GRAPH_PASS points=12 real_window=300 live_eligible=false');
