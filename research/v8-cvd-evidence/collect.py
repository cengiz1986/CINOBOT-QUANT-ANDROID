#!/usr/bin/env python3
"""Derived from CINOBOT_V8_CVD_GITHUB_KANIT: public historical GET only."""
import datetime as dt, decimal, hashlib, json, pathlib, re, sys, time, urllib.request, urllib.parse, urllib.error, zipfile
D=decimal.Decimal
decimal.getcontext().prec=50
BASE='https://api.gateio.ws/api/v4'
SYMBOL='ETH_USDT'
START=1796231100
END=START+300
LIMIT=500
MAX=64
report={'symbol':SYMBOL,'start_s':START,'end_exclusive_s':END,'requests':[],'markets':{},'historical_multiplier_verified':False,'verified_full_cvd':False}
bodies={}
halt=False
deadline=time.monotonic()+420
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*a,**kw):return None
def dec(v):
    if isinstance(v,bool) or v is None:raise ValueError('missing number')
    d=D(str(v))
    if not d.is_finite():raise ValueError('nonfinite number')
    return d
def get(path,query):
    global halt
    if halt or len(report['requests'])>=MAX or time.monotonic()>deadline:raise RuntimeError('request budget stopped')
    if report['requests']:time.sleep(.6)
    url=BASE+path+'?'+urllib.parse.urlencode(query)
    rec={'url':url,'requested_utc':dt.datetime.now(dt.timezone.utc).isoformat(),'http':None}
    report['requests'].append(rec)
    req=urllib.request.Request(url,headers={'Accept':'application/json','X-Gate-Size-Decimal':'1','User-Agent':'CINOBOT-research-evidence/1'},method='GET')
    def save(resp):
        rec['http']=resp.code
        rec['date']=resp.headers.get('Date')
        raw=resp.read(4*1024*1024+1)
        if len(raw)>4*1024*1024:raise ValueError('response size budget exceeded')
        name=f'raw/{len(report["requests"]):02d}.json'
        bodies[name]=raw
        rec.update(file=name,sha256=hashlib.sha256(raw).hexdigest(),bytes=len(raw))
        return raw
    try:
        with urllib.request.build_opener(NoRedirect()).open(req,timeout=12) as resp:
            raw=save(resp)
            if resp.code!=200:raise ValueError('non-200')
            return json.loads(raw,parse_float=D)
    except urllib.error.HTTPError as e:
        save(e)
        if e.code in (403,429,451):halt=True
        rec['error']=str(e)
        raise
    except Exception as e:
        rec['error']=str(e)
        raise
    finally:rec['finished_utc']=dt.datetime.now(dt.timezone.utc).isoformat()
def parse(r,m):
    if r.get('currency_pair' if m=='spot' else 'contract')!=SYMBOL:raise ValueError('wrong symbol')
    uid=str(r['id'])
    t=dec(r['create_time_ms'])/1000
    p=dec(r['price'])
    if not re.fullmatch(r'[0-9]+',uid) or p<=0:raise ValueError('invalid ID or price')
    if m=='spot':
        q=dec(r['amount'])
        if q<=0 or r['side'] not in ('buy','sell'):raise ValueError('invalid spot trade')
        q=q if r['side']=='buy' else -q
        seq=str(r['sequence_id']) if r.get('sequence_id') is not None else None
        if seq is not None and not seq.isdigit():raise ValueError('invalid sequence')
    else:
        if not isinstance(r.get('size'),str):raise ValueError('decimal size not verified')
        q=dec(r['size'])
        if not q:raise ValueError('zero quantity')
        seq=None
    return uid,(t,p,q,seq)
def aggregate(rows):
    b=sum((p*q for t,p,q,s in rows.values() if q>0),D(0))
    a=sum((-p*q for t,p,q,s in rows.values() if q<0),D(0))
    return {'count':len(rows),'buy_weighted':str(b),'sell_weighted':str(a),'signed_weighted':str(b-a),'unsigned_qty':str(sum((abs(q) for t,p,q,s in rows.values()),D(0)))}
meta=None
try:
    raw=get('/futures/usdt/contracts/'+SYMBOL,{})
    if raw['name']!=SYMBOL:raise ValueError('wrong metadata')
    mult=dec(raw['quanto_multiplier'])
    change=dec(raw['config_change_time'])
    created=dec(raw['create_time'])
    if mult<=0:raise ValueError('invalid multiplier')
    meta=mult
    report['metadata']={'current_multiplier':str(mult),'config_change_time':str(change),'create_time':str(created),'historical_candidate':bool(0<created<=START and 0<change<=START),'note':'Current response is not authenticated historical snapshot'}
except Exception as e:report['metadata_error']=str(e)
candles={}
for m,path,key in [('spot','/spot/candlesticks','currency_pair'),('futures','/futures/usdt/candlesticks','contract')]:
    try:
        data=get(path,{key:SYMBOL,'interval':'5m','from':START,'to':END})
        matches=[r for r in data if dec(r[0] if m=='spot' else r['t'])==START]
        if len(matches)!=1:raise ValueError('missing/conflicting target candle')
        candles[m]=matches[0]
    except Exception as e:report[m+'_candle_error']=str(e)
# Alternate partition traversal so one market cannot consume entire request budget.
states={m:{'pending':[(START,END)],'leaves':[],'rows':{},'error':None} for m in ('spot','futures')}
while any(s['pending'] and not s['error'] for s in states.values()):
    for m,s in states.items():
        if not s['pending'] or s['error']:continue
        lo,hi=s['pending'].pop(0)
        path='/spot/trades' if m=='spot' else '/futures/usdt/trades'
        key='currency_pair' if m=='spot' else 'contract'
        try:
            data=get(path,{key:SYMBOL,'from':lo-1,'to':hi,'limit':LIMIT})
            if not isinstance(data,list):raise ValueError('response not list')
            if len(data)>=LIMIT:
                if hi-lo<=1:raise ValueError('saturated minimum interval')
                mid=(lo+hi)//2
                s['pending'][:0]=[(lo,mid),(mid,hi)]
                continue
            parsed={}
            for r in data:
                uid,val=parse(r,m)
                if not lo-1<=val[0]<hi+1:raise ValueError('outside requested bounds')
                if not START<=val[0]<END:continue
                if uid in parsed and parsed[uid]!=val:raise ValueError('conflicting page ID')
                if uid in s['rows'] and s['rows'][uid]!=val:raise ValueError('conflicting overlap ID')
                parsed[uid]=val
            s['rows'].update(parsed)
            s['leaves'].append([lo,hi,len(data)])
        except Exception as e:s['error']=str(e)
for m,s in states.items():
    agg=aggregate(s['rows'])
    r={'partition_traversal_finished':not s['pending'] and not s['error'],'calculation':agg,'leaf_ranges':s['leaves'],'pending':s['pending'],'error':s['error']}
    report['markets'][m]=r
    if m=='spot':
        seqs=sorted(int(v[3]) for v in s['rows'].values() if v[3] is not None)
        r['sequence_crosscheck']={'count':len(seqs),'all_rows':len(seqs)==len(s['rows']),'continuous':bool(seqs) and all(b==a+1 for a,b in zip(seqs,seqs[1:]))}
    try:
        c=candles[m]
        w=dec(agg['buy_weighted'])+dec(agg['sell_weighted'])
        q=dec(agg['unsigned_qty'])
        if m=='spot':
            r['volume_crosscheck']={'trade_quote':str(w),'candle_quote':str(c[1]),'difference':str(dec(c[1])-w),'base_match':q==dec(c[6]) if len(c)==8 else None,'closed_flag':str(c[-1])}
        else:
            quote=dec(c['sum'])
            r['volume_crosscheck']={'trade_contracts':str(q),'candle_contracts':str(c['v']),'contract_match':q==dec(c['v']),'candle_quote':str(quote),'implied_multiplier':str(quote/w) if w else None,'candidate_quote_difference':str(quote-w*meta) if meta is not None else None}
    except Exception as e:r['crosscheck_error']=str(e)
report['status']='RAW_REVIEW_REQUIRED' if all(s['partition_traversal_finished'] for s in report['markets'].values()) else 'BLOCKED_OR_PARTIAL'
report['limitations']=['No full coverage certification from short pages alone','Current multiplier is not historical proof','Futures weighted quantity is contracts times price, not USDT','No synthetic records']
out=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(out,'x',compression=zipfile.ZIP_DEFLATED) as z:
    for n,b in bodies.items():z.writestr(n,b)
    z.writestr('report.json',json.dumps(report,ensure_ascii=False,indent=2))
print('REQUESTS',len(report['requests']),'STATUS',report['status'])
