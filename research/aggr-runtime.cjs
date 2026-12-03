const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const fs=require('node:fs');
(async()=>{
 const browser=await chromium.launch({headless:true});
 const page=await browser.newPage();
 const errors=[],workers=[],requests=[];
 page.on('pageerror',e=>errors.push({message:e.message,stack:e.stack}));
 page.on('worker',w=>workers.push(w.url()));
 page.on('response',r=>{if(r.status()>=400)requests.push([r.status(),r.url()]);});
 const results={};
 async function check(name,fn){try{results[name]={pass:true,detail:await fn()};}catch(e){results[name]={pass:false,error:e.message};}}
 try{
 await check('workspace',async()=>{await page.goto('http://localhost:8765/aggr/index.html',{waitUntil:'domcontentloaded'});await page.waitForFunction(()=>localStorage.getItem('cinobot-workspace-installed')==='1'&&document.querySelector('#app canvas'),{},{timeout:45000});return await page.evaluate(()=>({hash:location.hash,canvases:document.querySelectorAll('#app canvas').length}));});
 await check('worker_assets',async()=>{const urls=await page.evaluate(()=>['editorWorkerService','css','html','json','typescript'].map(x=>MonacoEnvironment.getWorkerUrl('',x)));for(const url of urls){const r=await page.request.get(new URL(url,page.url()).href);assert.equal(r.status(),200);}return urls;});
 await check('gate_catalog',async()=>{const r=await page.request.get('https://api.gateio.ws/api/v4/futures/usdt/contracts',{timeout:15000});assert.ok(r.ok());const rows=await r.json();assert.ok(rows.some(x=>x.name==='AKE_USDT'&&!x.in_delisting));return rows.length;});
 await check('gate_history',async()=>{const end=Math.floor(Date.now()/60000)*60;const r=await page.request.get('https://api.gateio.ws/api/v4/futures/usdt/candlesticks?contract=AKE_USDT&interval=1m&from='+(end-60*60)+'&to='+(end-1),{timeout:15000});assert.ok(r.ok());const rows=await r.json();assert.ok(rows.length>0);assert.ok(rows.every(x=>Number(x.t)<end&&['o','h','l','c'].every(k=>Number(x[k])>0)));return {count:rows.length,target:60};});
 await check('timeframe_ui',async()=>{
 const target=page.locator('button.pane-chart__timeframe:not(.pane-header__highlight):visible').first();
 await target.waitFor({state:'visible',timeout:10000});
 const label=await target.innerText();
 await target.click();
 await page.waitForFunction(label=>Array.from(document.querySelectorAll('button.pane-chart__timeframe.pane-header__highlight')).some(b=>b.innerText===label),label,{timeout:10000});
 return {selected:label};
 });
 const originalMarkets=await page.evaluate(async()=>{const {K}=await import('/aggr/index.5c4cb14.js');return Object.fromEntries(Object.entries(K.state.panes.panes).map(([id,p])=>[id,p.markets.slice()]));});
 await check('coin_selection_ui',async()=>{
 const store=await page.evaluate(async()=>{const m=await import('/aggr/index.5c4cb14.js');return Object.entries(m.K.state.panes.panes).filter(([id,p])=>p.markets.includes('GATEIO:AKE_USDT')).map(([id])=>id);});
 assert.ok(store.length);
 const search=page.locator('.pane-header button:has(.icon-search):visible').first();
 await search.click({timeout:10000});
 const dialog=page.locator('.search-dialog:visible');
 const input=dialog.locator('input.search-dialog__tags-item[type=text]');
 await input.waitFor({state:'visible',timeout:10000});
 await input.fill('BTC');
 const row=dialog.locator('.search-dialog__results tr.-action').filter({hasText:/BTC/}).first();
 await row.waitFor({state:'visible',timeout:15000});
 const label=await row.innerText();
 await row.click();
 await dialog.getByRole('button',{name:/^connect/i}).click({timeout:10000});
 await page.waitForFunction(async()=>{const m=await import('/aggr/index.5c4cb14.js');return Object.values(m.K.state.panes.panes).some(p=>p.markets.includes('GATEIO:BTC_USDT'));},{},{timeout:15000});
 return {selected:label,confirmed:'GATEIO:BTC_USDT',scope:'at least one pane'};
 });
 await check('all_panels_market_roles',async()=>{
 const expected=Object.fromEntries(Object.entries(originalMarkets).map(([id,markets])=>[id,markets.map(m=>m==='GATEIO:AKE_USDT'?'GATEIO:BTC_USDT':m==='GATEIO:AKE_USDT-SPOT'?'GATEIO:BTC_USDT-SPOT':m)]));
 assert.equal(Object.keys(expected).length,8);
 assert.ok(Object.values(expected).flat().includes('GATEIO:BTC_USDT-SPOT'));
 assert.ok(Object.values(expected).flat().includes('GATEIO:BTC_USDT'));
 await page.evaluate(async expected=>{const {K}=await import('/aggr/index.5c4cb14.js');for(const [id,markets] of Object.entries(expected))if(markets.length)await K.dispatch('panes/setMarketsForPane',{id,markets});},expected);
 await page.waitForFunction(async expected=>{const {K}=await import('/aggr/index.5c4cb14.js');return Object.entries(expected).every(([id,markets])=>JSON.stringify(K.state.panes.panes[id].markets.slice().sort())===JSON.stringify(markets.slice().sort()));},expected,{timeout:15000});
 return expected;
 });
 // These require actual UI interaction and observed output; never mark them passed on configuration alone.
 for(const name of ['history_30600_rendered','audio_output','spot_futures_cvd','worker_execution'])results[name]={pass:false,error:'Runtime acceptance probe not implemented yet'};
 }finally{await page.screenshot({path:'aggr-runtime.png'}).catch(()=>{});await browser.close();fs.writeFileSync('aggr-runtime.json',JSON.stringify({results,errors,workers,requests},null,2));}
 if(errors.length||Object.values(results).some(x=>!x.pass))process.exitCode=1;
})().catch(e=>{console.error(e);process.exitCode=1;});
