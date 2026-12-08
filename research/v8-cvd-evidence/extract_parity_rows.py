import hashlib,json,sys,zipfile,csv
from decimal import Decimal
from pathlib import Path
p=Path(sys.argv[1])
assert hashlib.sha256(p.read_bytes()).hexdigest()=="2ad9e107759675b161efb1e220e90f0b87b13db5911ec73a6186379cdf3542b3"
with zipfile.ZipFile(p) as z:
    assert z.testzip() is None
    manifest=json.loads(z.read("report.json"))
    for r in manifest["requests"]:
        assert hashlib.sha256(z.read(r["file"])).hexdigest()==r["sha256"]
    meta=json.loads(z.read("raw/01.json"),parse_float=Decimal)
    assert meta["name"]=="ETH_USDT" and meta["type"]=="direct"
    assert 0<int(meta["config_change_time"])<=1796231100 and int(meta["create_time"])<=1796231100
    print(meta["quanto_multiplier"],file=sys.stderr)
    w=csv.writer(sys.stdout,delimiter="\t",lineterminator="\n")
    for i in range(4,39):
        market="S" if i==4 else "F"
        for r in json.loads(z.read(f"raw/{i:02d}.json"),parse_float=Decimal):
            assert r["currency_pair" if market=="S" else "contract"]=="ETH_USDT"
            w.writerow([market,r["id"],r["sequence_id"] if market=="S" else r["id"],r["create_time"],r["create_time_ms"],r["price"],r["amount"] if market=="S" else r["size"],r["side"] if market=="S" else "-"])
