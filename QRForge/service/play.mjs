import {sign} from 'node:crypto'
import {readFile} from 'node:fs/promises'

const pkg='dev.sourav.qrforge'
const root='https://androidpublisher.googleapis.com/androidpublisher/v3/applications/'+pkg+'/purchases/'
const audience='https://oauth2.googleapis.com/token'
const encode=obj=>Buffer.from(JSON.stringify(obj)).toString('base64url')
let cached
async function credential(){
  const now=Math.floor(Date.now()/1000)
  if(cached?.expires>now+60)return cached.value
  const key=JSON.parse(await readFile(process.env.QR_PLAY_ACCOUNT,'utf8'))
  const payload=encode({alg:'RS256',typ:'JWT'})+'.'+encode({
    iss:key.client_email,aud:audience,scope:'https://www.googleapis.com/auth/androidpublisher',
    iat:now,exp:now+3600
  })
  const assertion=payload+'.'+sign('RSA-SHA256',Buffer.from(payload),key.private_key).toString('base64url')
  const res=await fetch(audience,{method:'POST',signal:AbortSignal.timeout(8000),
    body:new URLSearchParams({grant_type:'urn:ietf:params:oauth:grant-type:jwt-bearer',assertion})})
  if(!res.ok)throw Error()
  const data=await res.json()
  cached={value:data.access_token,expires:now+data.expires_in}
  return cached.value
}

export function active(product,receipt,now=Date.now()){
  if(product==='pro_lifetime')return receipt.purchaseState===0
  return ['SUBSCRIPTION_STATE_ACTIVE','SUBSCRIPTION_STATE_IN_GRACE_PERIOD','SUBSCRIPTION_STATE_CANCELED'].includes(receipt.subscriptionState)
    && receipt.lineItems?.some(item=>item.productId===product&&Date.parse(item.expiryTime)>now)===true
}
export async function verify({product,token}){
  if(!['pro_monthly','pro_yearly','pro_lifetime'].includes(product)||typeof token!=='string'||!token.length||token.length>4096)throw Error()
  const path=product==='pro_lifetime'?'products/pro_lifetime/tokens/':'subscriptionsv2/tokens/'
  const res=await fetch(root+path+encodeURIComponent(token),{signal:AbortSignal.timeout(8000),headers:{Authorization:'Bearer '+await credential()}})
  if(!res.ok)return false
  return active(product,await res.json())
}
