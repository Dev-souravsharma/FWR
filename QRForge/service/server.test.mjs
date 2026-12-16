import test from 'node:test'
import assert from 'node:assert/strict'
import {service,route} from './server.mjs'
import {once} from 'node:events'

test('routing order and Indian time',()=>{
  const rules={url:'base',weekend:'holiday',android:'app',morning:'breakfast'}
  assert.equal(route(rules,'Android',Date.parse('2026-12-16T04:00Z')),'breakfast')
  assert.equal(route(rules,'Android',Date.parse('2026-12-16T08:00Z')),'app')
  assert.equal(route(rules,'Android',Date.parse('2026-12-19T08:00Z')),'holiday')
})
test('private dashboard, public pages, stable edits and expiry',async t=>{
  const token='x'.repeat(40)
  const s=service(':memory:',token).listen(0,'127.0.0.1')
  t.after(()=>s.close())
  await once(s,'listening')
  const get=(url,options)=>fetch('http://127.0.0.1:'+s.address().port+url,{redirect:'manual',...options})
  const headers={authorization:'Bearer '+token}
  const save=data=>get('/admin/save',{headers,method:'POST',body:JSON.stringify({title:'Test',...data})})
  assert.equal((await get('/admin/list')).status,401)
  assert.equal((await save({kind:'Link',url:'javascript:alert(1)'})).status,400)
  const {id}=await (await save({kind:'Link',url:'https://example.org'})).json()
  const path='/q/'+id
  assert.equal((await get(path)).headers.get('location'),'https://example.org/')
  await save({id,kind:'Capsule',body:'hidden',release:'2099-01-01T00:00Z'})
  assert.doesNotMatch(await (await get(path)).text(),/hidden/)
  await save({id,kind:'Menu',body:'<script>'})
  assert.match(await (await get(path)).text(),/&lt;script&gt;/)
  for(const kind of ['Lost','Event']){
    await save({id,kind})
    assert.equal((await get(path,{method:'POST',body:'message=hello'})).status,200)
    assert.doesNotMatch(await (await get(path)).text(),/hello/)
  }
  const [row]=await (await get('/admin/list',{headers})).json()
  assert.equal(row.messages.length,2)
  assert.equal(row.daily[0].n,5)
  await save({id,kind:'Menu',expiry:'2020-01-01T00:00Z'})
  assert.equal((await get(path)).status,410)
  await get('/admin/'+id,{headers,method:'DELETE'})
  assert.equal((await get(path)).status,404)
})
test('art needs authorization and enforces workspace credits',async t=>{
  const token='k'.repeat(32)
  const s=service(':memory:',token,async prompt=>Buffer.from(prompt).toString('base64'),1).listen(0,'127.0.0.1')
  t.after(()=>s.close())
  await once(s,'listening')
  const post=key=>fetch('http://127.0.0.1:'+s.address().port+'/admin/art',{
    method:'POST',headers:{authorization:'Bearer '+key},body:JSON.stringify({prompt:'fern'})
  })
  assert.equal((await post('bad')).status,401)
  assert.equal((await post(token)).status,200)
  assert.equal((await post(token)).status,429)
})
import {active} from './play.mjs'
test('entitlement requires purchased item or matching unexpired plan',()=>{
  assert.equal(active('pro_lifetime',{purchaseState:2}),false)
  assert.equal(active('pro_lifetime',{purchaseState:0}),true)
  const receipt={subscriptionState:'SUBSCRIPTION_STATE_CANCELED',lineItems:[{productId:'pro_monthly',expiryTime:'2027-01-01T00:00Z'}]}
  assert.equal(active('pro_monthly',receipt,0),true)
  assert.equal(active('pro_yearly',receipt,0),false)
  assert.equal(active('pro_monthly',receipt,Date.parse('2027-01-01')),false)
})
