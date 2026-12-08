import sys,json,hashlib
from decimal import Decimal as D
from pathlib import Path
out=Path(sys.argv[1]).read_bytes()
r=json.loads(Path("evidence/INDEPENDENT_REPLAY.json").read_text())["actual_replay"]
lines=[x.split("\t") for x in out.decode().splitlines()]
trades=[x for x in lines if x[0]=="T"]
assert len(trades)==5647
for m,key in [("S","spot"),("F","futures")]:
    z=r[key]
    sums=[x for x in lines if x[:2]==["S",m]]
    assert len(sums)==1 and int(sums[0][2])==z["count"]
    assert [D(x) for x in sums[0][3:]]==[D(z["buy_usdt"]),D(z["sell_usdt"]),D(z["quantity"])]
    minutes=[x for x in lines if x[:2]==["M",m]]
    assert len(minutes)==5 and [D(x[3]) for x in minutes]==[D(v) for v in z["minute_delta_usdt"]]
    assert D(minutes[-1][4])==D(z["cvd_usdt"])
print("PARITY_PASS trade_rows=5647 minute_rows=10 summary_rows=2 sha256="+hashlib.sha256(out).hexdigest())
