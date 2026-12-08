import base64,hashlib,pathlib,sys,zipfile
p=pathlib.Path(sys.argv[1]); raw=p.read_bytes()
with zipfile.ZipFile(p) as z:
    if z.testzip() is not None:raise SystemExit('CRC failure')
    print('REPORT_JSON '+z.read('report.json').decode())
if len(raw)>750000:raise SystemExit('EVIDENCE_TOO_LARGE_FOR_LOG_HANDOFF')
enc=base64.b64encode(raw).decode(); chunks=[enc[i:i+3000] for i in range(0,len(enc),3000)]
print(f'EVIDENCE_BEGIN bytes={len(raw)} chunks={len(chunks)} sha256={hashlib.sha256(raw).hexdigest()}')
for i,c in enumerate(chunks):print(f'EVIDENCE_CHUNK {i:05d} {c}')
print('EVIDENCE_END')
