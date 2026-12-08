"""Offline exact CVD buckets from the immutable Gate archive. No network."""
import json,hashlib,zipfile,sys
from decimal import Decimal as D
from pathlib import Path
START=1796231100; END=START+300; STEPS=(1,5,15,30,60)
SHA="2ad9e107759675b161efb1e220e90f0b87b13db5911ec73a6186379cdf3542b3"
p=Path(sys.argv[1]); assert hashlib.sha256(p.read_bytes()).hexdigest()==SHA
with zipfile.ZipFile(p) as z:
    assert z.testzip() is None
    manifest=json.loads(z.read("report.json"))
    for r in manifest["requests"]:
        assert hashlib.sha256(z.read(r["file"])).hexdigest()==r["sha256"]
    def read(i): return json.loads(z.read(f"raw/{i:02}.json"),parse_float=D)
    meta=read(1); assert meta["name"]=="ETH_USDT" and meta["type"]=="direct"
    assert 0<int(meta["config_change_time"])<=START and 0<int(meta["create_time"])<=START
    multiplier=D(meta["quanto_multiplier"]); assert multiplier>0
    result={"symbol":"ETH_USDT","start_s":START,"end_exclusive_s":END,"archive_sha256":SHA,"live_eligible":False,"metadata_snapshot":False,"metadata_status":"CORROBORATED_NOT_EXACT_AS_OF","intervals":{},"markets":{}}
    prior=json.loads(Path("evidence/INDEPENDENT_REPLAY.json").read_text())["actual_replay"]
    for market,indices in [("spot",[4]),("futures",range(5,39))]:
        rows={}
        for i in indices:
            for r in read(i):
                assert r["contract" if market=="futures" else "currency_pair"]=="ETH_USDT"
                coarse=D(r["create_time"]); raw=D(r["create_time_ms"])
                ts=[v for v in (raw,raw/1000) if abs(v-coarse)<=1]
                assert len(ts)==1
                t=ts[0]
                if not START<=t<END: continue
                ident=int(r["id"]); seq=int(r.get("sequence_id",ident))
                price=D(r["price"]); qty=D(r["size" if market=="futures" else "amount"])
                assert price>0 and qty!=0
                if market=="spot":
                    assert qty>0 and r["side"] in ("buy","sell")
                    if r["side"]=="sell": qty=-qty
                row=(seq,t,price,qty)
                assert ident not in rows or rows[ident]==row
                rows[ident]=row
        seqs=sorted(r[0] for r in rows.values())
        assert len(seqs)==prior[market]["count"] and all(b==a+1 for a,b in zip(seqs,seqs[1:]))
        counts=[0]*300; deltas=[D(0)]*300
        factor=D(1) if market=="spot" else multiplier
        for seq,t,price,qty in rows.values():
            j=int(t-START);counts[j]+=1;deltas[j]+=price*qty*factor
        assert sum(deltas)==D(prior[market]["cvd_usdt"])
        result["markets"][market]={"trades":sum(counts),"empty_seconds":counts.count(0),"cvd_usdt":str(sum(deltas))}
        for step in STEPS:
            series=[];total=D(0)
            for j in range(0,300,step):
                n=sum(counts[j:j+step]);delta=sum(deltas[j:j+step]);total+=delta
                series.append({"time":START+j+step,"count":n,"delta":str(delta),"cvd":str(total)})
            assert sum(x["count"] for x in series)==len(rows) and total==sum(deltas)
            assert all(D(x["delta"])==0 for x in series if x["count"]==0)
            if step==60: assert [D(x["delta"]) for x in series]==[D(v) for v in prior[market]["minute_delta_usdt"]]
            result["intervals"].setdefault(str(step),{})[market]=series
    # Independently reconcile every coarse bucket with 1-second source aggregation.
    for step in STEPS[1:]:
        for market in ("spot","futures"):
            fine=result["intervals"]["1"][market]
            for j,x in enumerate(result["intervals"][str(step)][market]):
                source=fine[j*step:(j+1)*step]
                assert x["count"]==sum(v["count"] for v in source)
                assert D(x["delta"])==sum(D(v["delta"]) for v in source)
                assert D(x["cvd"])==D(source[-1]["cvd"])
out=Path(sys.argv[2]);out.write_text(json.dumps(result,separators=(",",":")))
print("BUCKET_PASS "+json.dumps({"markets":result["markets"],"intervals":{k:{m:len(v) for m,v in a.items()} for k,a in result["intervals"].items()},"coarse_bucket_checks":190,"archive_sha256":SHA},separators=(",",":")))
