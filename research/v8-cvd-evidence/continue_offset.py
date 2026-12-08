#!/usr/bin/env python3
"""Continue genuine Gate evidence. No previous requests repeated. Public GET only."""
import datetime as dt,decimal,hashlib,json,pathlib,re,sys,time,urllib.request,urllib.parse,urllib.error,zipfile
D=decimal.Decimal
decimal.getcontext().prec=50
START=1796231100
END=1796231400
SYMBOL='ETH_USDT'
LIMIT=500
MAX=64
OLD=pathlib.Path('evidence/CINOBOT_GATE_20261202_ETH_RAW_PART2.zip')
def sha(b):return hashlib.sha256(b).hexdigest()
assert sha(OLD.read_bytes())=='0ac63ca507c4dfd15a1e52ff8acf1473b8944774f19dbb5709193186dfe21a7d'
with zipfile.ZipFile(OLD) as z:
    assert z.testzip() is None
    old=json.loads(z.read('report.json'))
    bodies={r['file']:z.read(r['file']) for r in old['requests']}
assert len(bodies)==30 and all(sha(bodies[r['file']])==r['sha256'] for r in old['requests'])
report={'symbol':SYMBOL,'start_s':START,'end_exclusive_s':END,'prior_archive_sha256':sha(OLD.read_bytes()),'requests':list(old['requests']),'historical_multiplier_verified':False,'verified_full_cvd':False,'markets':{}}
def dec(x):
    if x is None or isinstance(x,bool):raise ValueError('invalid numeric')
    v=D(str(x))
    if not v.is_finite():raise ValueError('nonfinite')
    return v
def obj(b):return json.loads(b,parse_float=D)
def parse(r,m):
    if r.get('contract' if m=='futures' else 'currency_pair')!=SYMBOL:raise ValueError('wrong symbol')
    uid=str(r['id']);p=dec(r['price'])
    if not uid.isdigit() or p<=0:raise ValueError('invalid ID/price')
    sec=dec(r['create_time']);raw=dec(r['create_time_ms'])
    candidates=[(unit,t) for unit,t in [('seconds',raw),('milliseconds',raw/1000)] if abs(t-sec)<=D('1')]
    if len(candidates)!=1:raise ValueError('timestamp unit ambiguous or inconsistent')
    unit,t=candidates[0]
    if m=='futures':
        if not isinstance(r.get('size'),str):raise ValueError('decimal size encoding missing')
        q=dec(r['size'])
        if q==0:raise ValueError('zero size')
        sequence=None
    else:
        q=dec(r['amount'])
        if q<=0 or r['side'] not in ('buy','sell'):raise ValueError('invalid spot amount/side')
        q=q if r['side']=='buy' else -q
        sequence=str(r['sequence_id'])
        if not sequence.isdigit():raise ValueError('invalid spot sequence')
    return uid,(t,p,q,sequence),unit
def ag(rows):
    buy=sum((p*q for t,p,q,s in rows.values() if q>0),D(0));sell=sum((-p*q for t,p,q,s in rows.values() if q<0),D(0))
    return {'count':len(rows),'buy_weighted':str(buy),'sell_weighted':str(sell),'signed_weighted':str(buy-sell),'unsigned_qty':str(sum((abs(q) for t,p,q,s in rows.values()),D(0)))}
spot={}
for r in obj(bodies['raw/04.json']):
    uid,v,u=parse(r,'spot')
    if START<=v[0]<END:
        if uid in spot and spot[uid]!=v:raise ValueError('spot duplicate conflict')
        spot[uid]=v
sa=ag(spot)
ss=sorted(int(v[3]) for v in spot.values())
sc=[x for x in obj(bodies['raw/02.json']) if dec(x[0])==START][0]
sq=dec(sa['buy_weighted'])+dec(sa['sell_weighted'])
spass=bool(ss) and all(b==a+1 for a,b in zip(ss,ss[1:])) and sq==dec(sc[1]) and len(sc)==8 and dec(sa['unsigned_qty'])==dec(sc[6]) and str(sc[-1]).lower()=='true'
report['markets']['spot']={'calculation':sa,'sequence_continuous':bool(ss) and all(b==a+1 for a,b in zip(ss,ss[1:])),'quote_volume_match':sq==dec(sc[1]),'base_volume_match':len(sc)==8 and dec(sa['unsigned_qty'])==dec(sc[6]),'closed_candle':str(sc[-1]),'coverage_corrob':spass,'source':'existing raw/02 and raw/04; no requests'}
meta=obj(bodies['raw/01.json']);mult=dec(meta['quanto_multiplier'])
assert meta['name']==SYMBOL and mult>0
fc=[x for x in obj(bodies['raw/03.json']) if dec(x['t'])==START][0]
rows={};units={};leaves=[];parents=[];errors=[]
def ingest(data,lo,hi,file,leaf):
    page={}
    for r in data:
        uid,v,u=parse(r,'futures')
        units[u]=units.get(u,0)+1
        if not lo-1<=v[0]<hi+1:raise ValueError('outside requested bounds '+file)
        if not START<=v[0]<END:continue
        if uid in page and page[uid]!=v:raise ValueError('within-page conflict')
        page[uid]=v
    if leaf:
        for uid,v in page.items():
            if uid in rows and rows[uid]!=v:raise ValueError('overlap conflict')
            rows[uid]=v
        leaves.append([lo,hi,len(data),file])
    else:parents.append((file,page))
old_leaf_files={x[3] for x in old['markets']['futures']['leaves']}
for req in old['requests'][4:]:
    q=urllib.parse.parse_qs(urllib.parse.urlsplit(req['url']).query)
    lo=int(q['from'][0])+1;hi=int(q['to'][0])
    data=obj(bodies[req['file']])
    ingest(data,lo,hi,req['file'],req['file'] in old_leaf_files)
pending=[tuple(x) for x in old['markets']['futures']['pending']]
assert len(leaves)==11 and pending[0]==(1796231302,1796231303)
assert len(rows)==2638
deadline=time.monotonic()+410
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*a,**kw):return None
def get(lo,hi,offset):
    if len(report['requests'])>=MAX or time.monotonic()>deadline:raise RuntimeError('total request budget stopped')
    time.sleep(.6)
    url='https://api.gateio.ws/api/v4/futures/usdt/trades?'+urllib.parse.urlencode({'contract':SYMBOL,'from':lo-1,'to':hi,'limit':LIMIT,'offset':offset})
    rec={'url':url,'requested_utc':dt.datetime.now(dt.timezone.utc).isoformat(),'http':None}
    report['requests'].append(rec)
    req=urllib.request.Request(url,headers={'Accept':'application/json','X-Gate-Size-Decimal':'1','User-Agent':'CINOBOT-research-evidence/2'},method='GET')
    def save(resp):
        rec['http']=resp.code;rec['date']=resp.headers.get('Date')
        raw=resp.read(4*1024*1024+1)
        if len(raw)>4*1024*1024:raise ValueError('body budget')
        file=f'raw/{len(report["requests"]):02d}.json';bodies[file]=raw
        rec.update(file=file,sha256=sha(raw),bytes=len(raw))
        return raw,file
    try:
        with urllib.request.build_opener(NoRedirect()).open(req,timeout=12) as resp:
            raw,file=save(resp)
            if resp.code!=200:raise ValueError('non-200')
            return obj(raw),file
    except urllib.error.HTTPError as e:
        save(e);rec['error']=str(e);raise
    except Exception as e:rec['error']=str(e);raise
    finally:rec['finished_utc']=dt.datetime.now(dt.timezone.utc).isoformat()
# Offset paging for the four remaining ranges. Reuse saturated initial page.
def existing_first(lo,hi):
    for req in reversed(old['requests']):
        q=urllib.parse.parse_qs(urllib.parse.urlsplit(req['url']).query)
        if '/futures/usdt/trades?' in req['url'] and q.get('from')==[str(lo-1)] and q.get('to')==[str(hi)]:
            return obj(bodies[req['file']]),req['file']
    return None
offset_audit=[]
while pending:
    lo,hi=pending[0]
    try:
        prior=existing_first(lo,hi)
        data,file=prior if prior else get(lo,hi,0)
        group=[];seen_page=set();last_id=None;direction=None;offset=0;files=[]
        while True:
            if not isinstance(data,list) or len(data)>LIMIT:raise ValueError('invalid page')
            ids_page=[int(x['id']) for x in data]
            if len(ids_page)!=len(set(ids_page)) or any(x in seen_page for x in ids_page):raise ValueError('offset repeated ID; server may ignore offset')
            if len(ids_page)>1:
                d=1 if ids_page[1]>ids_page[0] else -1
                if not all((b-a)*d==1 for a,b in zip(ids_page,ids_page[1:])):raise ValueError('page ID gap or ordering')
                if direction is not None and d!=direction:raise ValueError('page order changed')
                direction=d
            if last_id is not None and ids_page and (direction is None or (ids_page[0]-last_id)*direction!=1):raise ValueError('offset boundary ID gap')
            if ids_page:last_id=ids_page[-1]
            seen_page.update(ids_page);group.extend(data);files.append(file)
            if len(data)<LIMIT:break
            offset+=LIMIT
            data,file=get(lo,hi,offset)
        ingest(group,lo,hi,','.join(files),True)
        offset_audit.append({'range':[lo,hi],'files':files,'rows':len(group),'complete':True})
        pending.pop(0)
    except Exception as e:
        errors.append(str(e));break
report['offset_audit']=offset_audit
fa=ag(rows);weighted=dec(fa['buy_weighted'])+dec(fa['sell_weighted']);q=dec(fa['unsigned_qty']);v=dec(fc['v']);quote=dec(fc['sum'])
ids=sorted(int(x) for x in rows)
ordered=sorted(leaves)
covered=bool(ordered) and ordered[0][0]==START and ordered[-1][1]==END and all(a[1]==b[0] for a,b in zip(ordered,ordered[1:]))
parent_misses=sum(1 for file,page in parents for uid,value in page.items() if rows.get(uid)!=value)
quote_diff=quote-weighted*mult
config=dec(meta['config_change_time']);created=dec(meta['create_time'])
candidate=0<created<=START and 0<config<=START
fpass=bool(rows) and not pending and not errors and covered and parent_misses==0 and q==v and quote_diff==0 and candidate
report['markets']['futures']={'calculation':fa,'pending':pending,'errors':errors,'leaves':ordered,'timestamp_units_observed':units,'partition_coverage':covered,'parent_mismatches':parent_misses,'id_continuity':bool(ids) and all(b==a+1 for a,b in zip(ids,ids[1:])),'candle_contracts':str(v),'contract_volume_match':q==v,'candle_quote':str(quote),'candidate_quote_difference':str(quote_diff),'implied_multiplier':str(quote/weighted) if weighted else None,'candidate_cvd_usdt':str(dec(fa['signed_weighted'])*mult) if fpass else None,'coverage_corrob':fpass}
report['metadata']={'current_multiplier':str(mult),'config_change_time':str(config),'create_time':str(created),'candidate_at_window':candidate,'independent_candle_volume_corroboration':fpass,'historical_snapshot_obtained':False}
report['new_requests']=len(report['requests'])-30
report['status']='CANDLE_AND_ARCHIVE_CORROBORATED_REVIEW_REQUIRED' if spass and fpass else 'BLOCKED_OR_PARTIAL'
report['limitations']=['No automatic authenticated historical metadata certificate','Exact candle volume is corroboration, not a provider completeness attestation','No synthetic records']
out=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(out,'x',compression=zipfile.ZIP_DEFLATED) as z:
    for n,b in bodies.items():z.writestr(n,b)
    z.writestr('report.json',json.dumps(report,indent=2))
print('REQUESTS',len(report['requests']),'NEW',report['new_requests'],'STATUS',report['status'])
