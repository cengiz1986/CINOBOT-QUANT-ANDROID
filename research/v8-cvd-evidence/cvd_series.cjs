'use strict';
const evidence={
  "symbol": "ETH_USDT",
  "start_s": 1796231100,
  "end_exclusive_s": 1796231400,
  "source_archive_sha256": "2ad9e107759675b161efb1e220e90f0b87b13db5911ec73a6186379cdf3542b3",
  "metadata_status": "OFFICIAL_DATED_GUIDE_AND_CANDLE_CORROBORATED_NO_AS_OF_SNAPSHOT",
  "live_eligible": false,
  "spot_delta": [
    "-3868.875993",
    "47975.967501",
    "-41695.459585",
    "-83560.983827",
    "-48891.654797"
  ],
  "futures_delta": [
    "1318128.0321",
    "-585090.83626",
    "188984.55148",
    "-633068.01467",
    "312255.4967"
  ]
};
function series(){
 const scale=1000000n;
 function micro(s){const m=String(s).match(/^(-?)(\d+)(?:\.(\d{1,6}))?$/);if(!m)throw Error('precision');return (m[1]?-1n:1n)*(BigInt(m[2])*scale+BigInt((m[3]||'').padEnd(6,'0')))}
 const make=arr=>{let n=0n;return [{time:evidence.start_s,value:0},...arr.map((s,i)=>{n+=micro(s);return {time:evidence.start_s+(i+1)*60,value:Number(n)/Number(scale)}})]};
 return {spot:make(evidence.spot_delta),futures:make(evidence.futures_delta),liveEligible:false};
}
if(typeof module!=='undefined')module.exports={evidence,series};
else globalThis.V8ResearchCvd={evidence,series};
