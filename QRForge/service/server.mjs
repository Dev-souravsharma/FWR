import {verify} from './play.mjs'
import {DatabaseSync} from 'node:sqlite'
import {randomBytes,timingSafeEqual} from 'node:crypto'
import {createServer} from 'node:http'
import {pathToFileURL} from 'node:url'
const fields=['url','android','ios','desktop','morning','evening','weekend','expired']
const modes=['Link','Capsule','Menu','Lost','Event']
const esc=s=>String(s).replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;')
function clean(input){
  const v={}
  for(const k of ['kind','title','body','release','expiry',...fields]){
    v[k]=String(input[k]??'').trim()
    if(v[k].length>(k==='body'?4000:512))throw Error()
  }
  if(!modes.includes(v.kind)||!v.title)throw Error()
  if(v.kind==='Capsule'&&(!v.release||!v.body))throw Error()
  if(v.kind==='Link'&&!v.url)throw Error()
  for(const k of ['release','expiry']){
    if(v[k]&&(!/^\d{4}-\d\d-\d\dT\d\d:\d\dZ$/.test(v[k])||!Number.isFinite(Date.parse(v[k]))))throw Error()
  }
  for(const k of fields)if(v[k]){
    const u=new URL(v[k])
    if(u.protocol!=='https:'||u.username||u.password)throw Error()
    v[k]=u.href
  }
  return v
}
export function route(v,agent,now){
  if(v.expiry && now>=Date.parse(v.expiry))return v.expired||null
  const date=new Date(now+19800000)
  const device=/android/i.test(agent)?'android':/iphone|ipad/i.test(agent)?'ios':'desktop'
  return ([0,6].includes(date.getUTCDay())&&v.weekend)||
    (date.getUTCHours()<12?v.morning:v.evening)||v[device]||v.url
}
export async function generate(prompt){
  const endpoint=new URL(process.env.QR_ART_URL)
  if(endpoint.protocol!=='https:'||!process.env.QR_ART_KEY||!process.env.QR_ART_MODEL)throw Error()
  const reply=await fetch(endpoint,{
    method:'POST',redirect:'error',signal:AbortSignal.timeout(90000),
    headers:{Authorization:'Bearer '+process.env.QR_ART_KEY,'Content-Type':'application/json'},
    body:JSON.stringify({model:process.env.QR_ART_MODEL,prompt:'Square decorative background with no lettering or QR codes. '+prompt,n:1,size:'1024x1024'})
  })
  if(!reply.ok)throw Error()
  const data=(await reply.json()).data[0].b64_json
  if(typeof data!=='string'||!data.length||data.length>8000000)throw Error()
  return data
}
export function service(file,secret,art=generate,budget=Number(process.env.QR_ART_CREDITS||0)){
  if(!secret||secret.length<32)throw Error('Set QR_ADMIN to a random secret of at least 32 characters')
  const db=new DatabaseSync(file)
  db.exec(`PRAGMA foreign_keys=ON;
    CREATE TABLE IF NOT EXISTS spend (id INTEGER PRIMARY KEY);
    CREATE TABLE IF NOT EXISTS codes(id TEXT PRIMARY KEY,data TEXT NOT NULL);
    CREATE TABLE IF NOT EXISTS hits(id TEXT REFERENCES codes ON DELETE CASCADE,day TEXT,n INTEGER,PRIMARY KEY(id,day));
    CREATE TABLE IF NOT EXISTS inbox(id TEXT REFERENCES codes ON DELETE CASCADE,created INTEGER,msg TEXT);`)
  const limits=new Map()
  const notices=new Map()
  const webhook=process.env.QR_LOST_WEBHOOK
  function notify(id,event){
    if(!webhook||!webhook.startsWith('https://'))return
    const k=id+event
    if(Date.now()-(notices.get(k)||0)<60000)return
    notices.set(k,Date.now())
    fetch(webhook,{method:'POST',redirect:'error',signal:AbortSignal.timeout(5000),
      headers:{'Content-Type':'application/json'},
      body:JSON.stringify({id,event,at:new Date().toISOString()})}).catch(()=>{})
  }
  return createServer(async(req,res)=>{
    const path=req.url.split('?')[0]
    const id=path.split('/')[2]
    res.setHeader('Cache-Control','no-store')
    res.setHeader('Content-Security-Policy',"default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'")
    res.setHeader('Referrer-Policy','no-referrer')
    res.setHeader('X-Content-Type-Options','nosniff')
    function send(status,content,type='text/plain'){
      res.writeHead(status,{'Content-Type':type+'; charset=utf-8'})
      res.end(content)
    }
    const json=data=>send(200,JSON.stringify(data),'application/json')
    const html=data=>send(200,'<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1"><style>body{margin:10vh auto;max-width:36rem;padding:1rem;font:18px/1.6 system-ui;color:#123f43}article{white-space:pre-wrap}textarea,button{font:inherit;padding:.6rem;max-width:90%}button{background:#006654;color:white;border:0;border-radius:12px}</style>'+data,'text/html')
    async function read(){
      let n=0
      const chunks=[]
      for await(const b of req){n+=b.length;if(n>24000)throw Error();chunks.push(b)}
      return Buffer.concat(chunks).toString()
    }
    try{
      if(req.method==="POST"&&path==="/play/verify"&&process.env.QR_PLAY_ACCOUNT)return json({active:await verify(JSON.parse(await read()))})
      if(path.startsWith('/admin/')){
        const auth=Buffer.from(req.headers.authorization||'')
        const token=Buffer.from('Bearer '+secret)
        if(auth.length!==token.length||!timingSafeEqual(auth,token))return send(401,'Unauthorized')
        if(req.method==='POST'&&path==='/admin/art'){
          const prompt=JSON.parse(await read()).prompt
          if(typeof prompt!=='string'||!prompt.trim()||prompt.length>400)throw Error()
          if(!Number.isSafeInteger(budget)||db.prepare('SELECT count(*) n FROM spend').get().n>=budget)
            return send(429,'No credits')
          const ticket=db.prepare('INSERT INTO spend DEFAULT VALUES').run().lastInsertRowid
          try{return json({image:await art(prompt)})}
          catch{db.prepare('DELETE FROM spend WHERE id=?').run(ticket);return send(502,'Artwork unavailable')}
        }
        if(req.method==='GET'&&path==='/admin/list'){
          return json(db.prepare('SELECT id,data FROM codes').all().map(row=>({
            id:row.id,...JSON.parse(row.data),
            daily:db.prepare('SELECT day,n FROM hits WHERE id=? ORDER BY day DESC LIMIT 30').all(row.id),
            messages:db.prepare('SELECT created,msg FROM inbox WHERE id=? ORDER BY created DESC LIMIT 100').all(row.id)
          })))
        }
        if(req.method==='POST'&&path==='/admin/save'){
          const input=JSON.parse(await read())
          const data=JSON.stringify(clean(input))
          const key=input.id||randomBytes(16).toString('hex')
          if(input.id){
            if(!db.prepare('UPDATE codes SET data=? WHERE id=?').run(data,key).changes)return send(404,'Unknown code')
          }else db.prepare('INSERT INTO codes VALUES(?,?)').run(key,data)
          return json({id:key})
        }
        if(req.method==='DELETE'&&path==='/admin/'+id){
          db.prepare('DELETE FROM codes WHERE id=?').run(id)
          return json({deleted:true})
        }
        return send(404,'Unknown operation')
      }
      const row=path==='/q/'+id&&db.prepare('SELECT data FROM codes WHERE id=?').get(id)
      if(!row)return send(404,'Unknown code')
      const v=JSON.parse(row.data)
      const now=Date.now()
      const expired=v.expiry&&now>=Date.parse(v.expiry)
      const form=['Lost','Event'].includes(v.kind)
      if(req.method==='POST'&&form&&!expired){
        const minute=Math.floor(now/60000)
        const count=limits.get(id)
        if(count?.minute===minute&&count.n>=10)return send(429,'Try later')
        limits.set(id,{minute,n:count?.minute===minute?count.n+1:1})
        const msg=new URLSearchParams(await read()).get('message')?.trim()
        if(!msg||msg.length>500)throw Error()
        db.prepare('INSERT INTO inbox VALUES(?,?,?)').run(id,now,msg)
        if(v.kind==='Lost')notify(id,'message')
        return html('<h1>Received</h1>Thank you.')
      }
      if(req.method!=='GET')return send(405,'Method unavailable')
      db.prepare('INSERT INTO hits VALUES(?,?,1) ON CONFLICT(id,day) DO UPDATE SET n=n+1').run(id,new Date(now).toISOString().slice(0,10))
      if(expired||v.kind==='Link'){
        const target=route(v,req.headers['user-agent']||'',now)
        if(!target)return send(410,'This code has expired')
        res.writeHead(302,{Location:target});return res.end()
      }
      if(v.kind==='Lost')notify(id,'open')
      const header='<h1>'+esc(v.title)+'</h1>'
      if(v.kind==='Capsule'&&now<Date.parse(v.release)){
        res.setHeader('Refresh','60')
        return html(header+'Opens in '+Math.ceil((Date.parse(v.release)-now)/60000)+' minutes · '+esc(v.release))
      }
      return html(header+'<article>'+esc(v.body)+'</article>'+(form?
        '<form method="post"><p>'+(v.kind==='Lost'?'Leave a message for the owner':'Enter your name to check in')+'</p><textarea name="message" required maxlength="500"></textarea><p>Visible to the organizer. Only share details you want them to receive.</p><button>Submit</button></form>':''))
    }catch{return send(400,'Invalid input')}
  }).on('close',()=>db.close())
}
if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href)
  service(process.env.QR_DB||'forge.sqlite',process.env.QR_ADMIN).listen(Number(process.env.PORT||8080),'127.0.0.1')
