import { verifyGoogleId } from '../../lib/google-id.js';
import { pickRoomName } from '../../lib/room-names.js';
import { registerPush, sendRoomPush, queueRoomPush, pushAnchorStatement } from '../../lib/push.js';
const json=(data,status=200)=>new Response(JSON.stringify(data),{status,headers:{'content-type':'application/json; charset=utf-8','cache-control':'no-store','x-content-type-options':'nosniff','x-frame-options':'DENY','referrer-policy':'no-referrer','permissions-policy':'camera=(), microphone=(), geolocation=()'}});
const fail=(message,status=400)=>json({error:message},status);
const now=()=>Date.now();
const chars='ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
function code(n=6){const b=crypto.getRandomValues(new Uint8Array(n));return [...b].map(x=>chars[x%chars.length]).join('')}
function visitor(req){return (req.headers.get('X-Visitor-Id')||'').slice(0,80)}
async function digest(s){const d=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(s));return [...new Uint8Array(d)].map(x=>x.toString(16).padStart(2,'0')).join('')}
async function passwordHash(password,salt){const material=await crypto.subtle.importKey('raw',new TextEncoder().encode(password),'PBKDF2',false,['deriveBits']);const bits=await crypto.subtle.deriveBits({name:'PBKDF2',salt:new TextEncoder().encode(salt),iterations:10000,hash:'SHA-256'},material,256);return [...new Uint8Array(bits)].map(x=>x.toString(16).padStart(2,'0')).join('')}
async function accountPasswordHash(password,salt){const material=await crypto.subtle.importKey('raw',new TextEncoder().encode(password),'PBKDF2',false,['deriveBits']);const bits=await crypto.subtle.deriveBits({name:'PBKDF2',salt:new TextEncoder().encode(salt),iterations:100000,hash:'SHA-256'},material,256);return [...new Uint8Array(bits)].map(x=>x.toString(16).padStart(2,'0')).join('')}
function safeRoom(r,count=0){return {id:r.id,name:r.name,creatorName:r.creator_name,createdAt:r.created_at,expiresAt:r.expires_at,description:r.description||'',rules:r.rules||'',hasPassword:!!r.password_hash,memberCount:count,showJoinLeave:!!(r.show_join_notices??r.show_join_leave)&&!!(r.show_leave_notices??r.show_join_leave),...('show_join_notices' in r?{showJoinNotices:!!r.show_join_notices,showLeaveNotices:!!r.show_leave_notices}:{})}}
async function hasPrimaryKey(db,roomId,key){
 if(!key)return false;
 const primary=await db.prepare("SELECT key_hash FROM room_admins WHERE room_id=? AND visitor_id='__admin_key__'").bind(roomId).first();
 return !!primary&&await digest(key)===primary.key_hash;
}
async function admin(db,req,id,env){const v=visitor(req);if(!v)return false;if(isMaster(req,env))return true;if(await db.prepare('SELECT 1 FROM blocked WHERE room_id=? AND visitor_id=?').bind(id,v).first())return false;if(await db.prepare('SELECT 1 FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,`__invite_guest__:${v}`).first())return false;if(await db.prepare('SELECT 1 FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,`__member_only__:${v}`).first())return false;const key=req.headers.get('X-Admin-Key')||'';if(key){const row=await db.prepare('SELECT key_hash FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,v).first();if(row&&await digest(key)===row.key_hash)return true}else if(await db.prepare('SELECT 1 FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,v).first())return true;const account=await currentAccount(db,req);if(account){const owner=await db.prepare('SELECT creator_account_id FROM rooms WHERE id=?').bind(id).first();if(owner?.creator_account_id&&owner.creator_account_id===account.id)return true}return false}
function isMaster(req,env){const expected=env.D1_DATABASE_SYNC_ID;const supplied=req.headers.get('X-Master-Code')||'';return !!expected&&supplied===expected}
async function member(db,req,id){const v=visitor(req);if(!v)return null;return db.prepare('SELECT * FROM members WHERE room_id=? AND visitor_id=?').bind(id,v).first()}
async function activity(db,id,text){await db.prepare('INSERT INTO activity(room_id,text,created_at) VALUES(?,?,?)').bind(id,text,now()).run()}
// Existing Pages deployments may receive the API before migration 0017.
async function ensureMasterActivity(db){
 if(await db.prepare("SELECT 1 FROM sqlite_master WHERE type='table' AND name='master_activity'").first())return;
 await db.prepare(`CREATE TABLE IF NOT EXISTS master_activity (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  room_id TEXT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
  text TEXT NOT NULL,
  created_at INTEGER NOT NULL
)`).run();
 await db.prepare('CREATE INDEX IF NOT EXISTS master_activity_room ON master_activity(room_id,id)').run();
}
function masterActivity(db,id,text){
 return db.prepare('INSERT INTO master_activity(room_id,text,created_at) VALUES(?,?,?)').bind(id,text,now());
}
async function roomEvent(db,id,text){await db.prepare("INSERT INTO messages(room_id,sender_id,display_name,kind,text,gif_url,created_at) VALUES(?, '', '', 'event', ?, '', ?)").bind(id,text,now()).run()}
async function publicRoom(db,id){const r=await db.prepare('SELECT * FROM rooms WHERE id=? AND expires_at>?').bind(id,now()).first();if(!r)return null;const n=await db.prepare('SELECT COUNT(*) AS n FROM members WHERE room_id=?').bind(id).first();return safeRoom(r,n?.n||0)}
function trim(v,max){return String(v||'').trim().slice(0,max)}
// D1-backed rolling-window limits. Store hashes rather than raw IP/session identifiers.
async function consumeRateLimit(db,action,subject,limit,windowMs,roomId=null){
 const stamp=now(),subjectHash=await digest(subject);
 const row=await db.prepare('SELECT COUNT(*) AS n FROM api_rate_limits WHERE action=? AND subject_hash=? AND created_at>?').bind(action,subjectHash,stamp-windowMs).first();
 if((row?.n||0)>=limit)return false;
 await db.prepare('INSERT INTO api_rate_limits(action,subject_hash,room_id,created_at) VALUES(?,?,?,?)').bind(action,subjectHash,roomId,stamp).run();
 if(stamp%17===0)await db.prepare('DELETE FROM api_rate_limits WHERE created_at<?').bind(stamp-86400000).run();
 return true;
}
async function sendCreatorTelegram(db,env,request,id,room,displayName,text){
 if(!env.TELEGRAM_BOT_TOKEN||!env.TELEGRAM_CHAT_ID)return 'not_configured';
 const recent=await db.prepare("SELECT COUNT(*) n FROM activity WHERE room_id=? AND text='@creator Telegram alert sent' AND created_at>?").bind(id,now()-300000).first();
 if((recent?.n||0)>0)return 'rate_limited';
 const invite=new URL(request.url);invite.pathname='/';invite.search='';invite.hash='';invite.searchParams.set('room',id);
 const message=`@creator mention in ${room.name} (${id})\nFrom: ${displayName}\nMessage: ${text.slice(0,255)}\nJoin room: ${invite.toString()}\n\nReply to this alert to post back into the room, or send /reply ${id} your message.`;
 try{
  const response=await fetch(`https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/sendMessage`,{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({chat_id:env.TELEGRAM_CHAT_ID,text:message})});
  const result=await response.json();
  if(response.ok&&result.ok){await activity(db,id,'@creator Telegram alert sent');return 'sent'}
  const reason=String(result?.description||`HTTP ${response.status}`).replace(/[\r\n]+/g,' ').slice(0,140);
  await activity(db,id,`@creator Telegram alert failed: ${reason}`);
  return `failed:${reason}`;
 }catch{
  await activity(db,id,'@creator Telegram alert failed: network error');
  return 'failed:network error';
 }
}
function constantTimeEqual(a,b){if(a.length!==b.length)return false;let mismatch=0;for(let i=0;i<a.length;i++)mismatch|=a.charCodeAt(i)^b.charCodeAt(i);return mismatch===0}
async function sendTelegramNotice(env,chatId,text){if(!env.TELEGRAM_BOT_TOKEN)return;try{await fetch(`https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/sendMessage`,{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({chat_id:chatId,text})})}catch{}}
function parseTelegramReply(message,fallbackRoomId=''){const text=String(message?.text||'').trim(),command=text.match(/^\/reply(?:@\w+)?\s+([A-Z0-9]{6})\s+([\s\S]+)$/i);if(command)return {roomId:command[1].toUpperCase(),text:command[2].trim()};if(/^\/reply(?:@\w+)?(?:\s|$)/i.test(text))return {error:'Use /reply ROOMCODE message, or reply directly to a @creator alert.'};const original=message?.reply_to_message;if(original?.text){const match=String(original.text).match(/^@creator mention in [\s\S]*?\(([A-Z0-9]{6})\)\s+From:/i);if(match)return {roomId:match[1].toUpperCase(),text}}if(text.startsWith('/'))return {error:'Use /reply ROOMCODE message, or send plain text after receiving a @creator alert.'};if(fallbackRoomId)return {roomId:fallbackRoomId,text};return {error:'No recent @creator alert was found. Mention @creator in a room first, then reply to its alert or use /reply ROOMCODE message.'}}
async function recordTelegramDiagnostic(db,env,update,stage,reason=''){
 try{
  const message=update?.message||null,stamp=now(),updateId=Number.isInteger(update?.update_id)?update.update_id:null;
  const updateType=message?'message':Object.keys(update||{}).filter(k=>k!=='update_id').join(',').slice(0,80)||'unknown';
  const chatMatches=message?Number(String(message.chat?.id)===String(env.TELEGRAM_CHAT_ID)):null;
  const senderMatches=message?Number(String(message.from?.id)===String(env.TELEGRAM_CREATOR_USER_ID)):null;
  await db.prepare('INSERT INTO telegram_webhook_diagnostics(created_at,update_id,stage,reason,update_type,chat_matches,sender_matches,text_length,has_reply_to_message) VALUES(?,?,?,?,?,?,?,?,?)').bind(stamp,updateId,stage,String(reason||'').slice(0,180),updateType,chatMatches,senderMatches,String(message?.text||'').length,Number(!!message?.reply_to_message)).run();
  if(stamp%23<1)await db.prepare('DELETE FROM telegram_webhook_diagnostics WHERE created_at<?').bind(stamp-7*86400000).run();
 }catch(e){console.error('Telegram diagnostic persistence failed',String(e?.message||e).slice(0,120))}
}
async function handleTelegramStatus(request,env,db){
 const subject=request.headers.get('CF-Connecting-IP')||visitor(request)||'unknown-client';
 if(!await consumeRateLimit(db,'telegram-status',subject,10,60000))return fail('Please retry this status check later.',429);
 const expectedUrl=new URL('/api/telegram-webhook',request.url).toString();
 const config={hasBotToken:!!env.TELEGRAM_BOT_TOKEN,hasWebhookSecret:!!env.TELEGRAM_WEBHOOK_SECRET,hasChatId:!!env.TELEGRAM_CHAT_ID,hasCreatorUserId:!!env.TELEGRAM_CREATOR_USER_ID};
 let telegram={apiReachable:false};
 if(env.TELEGRAM_BOT_TOKEN){
  try{
   const response=await fetch('https://api.telegram.org/bot'+env.TELEGRAM_BOT_TOKEN+'/getWebhookInfo');
   const payload=await response.json();
   if(response.ok&&payload?.ok){
    const info=payload.result||{};
    telegram={apiReachable:true,url:info.url||'',urlMatchesExpected:info.url===expectedUrl,pendingUpdateCount:info.pending_update_count??null,lastErrorDate:info.last_error_date??null,lastErrorMessage:String(info.last_error_message||'').slice(0,240)||null,allowedUpdates:info.allowed_updates??null,maxConnections:info.max_connections??null,hasCustomCertificate:!!info.has_custom_certificate};
   }else telegram={apiReachable:true,apiOk:false,error:String(payload?.description||'Telegram API returned an error').slice(0,180)};
  }catch{telegram={apiReachable:false,error:'Could not reach Telegram API from the Pages function'};}
 }
 const recent=await db.prepare('SELECT created_at,update_id,stage,reason,update_type,chat_matches,sender_matches,text_length,has_reply_to_message FROM telegram_webhook_diagnostics ORDER BY created_at DESC LIMIT 25').all();
 return json({ok:true,config,telegram,diagnostics:recent.results||[]});
}
async function handleTelegramResync(request,env,db){
 const supplied=request.headers.get('X-Telegram-Resync-Key')||'';
 if(!env.TELEGRAM_RESYNC_KEY||!constantTimeEqual(supplied,String(env.TELEGRAM_RESYNC_KEY)))return fail('Not found.',404);
 if(!env.TELEGRAM_BOT_TOKEN||!env.TELEGRAM_WEBHOOK_SECRET)return fail('Telegram webhook settings are incomplete.',503);
 const webhookUrl=new URL('/api/telegram-webhook',request.url).toString();
 try{
  const response=await fetch('https://api.telegram.org/bot'+env.TELEGRAM_BOT_TOKEN+'/setWebhook',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({url:webhookUrl,secret_token:String(env.TELEGRAM_WEBHOOK_SECRET),allowed_updates:['message'],drop_pending_updates:false})});
  const payload=await response.json();
  if(!response.ok||!payload?.ok)return fail('Telegram rejected the webhook sync: '+String(payload?.description||'unknown API error').slice(0,150),502);
  await recordTelegramDiagnostic(db,env,null,'webhook_sync','set_webhook_succeeded');
  let info={};
  try{const check=await fetch('https://api.telegram.org/bot'+env.TELEGRAM_BOT_TOKEN+'/getWebhookInfo');const data=await check.json();if(check.ok&&data?.ok)info=data.result||{}}catch{}
  return json({ok:true,urlMatchesExpected:info.url===webhookUrl,pendingUpdateCount:info.pending_update_count??null,lastErrorMessage:String(info.last_error_message||'').slice(0,200)||null,allowedUpdates:info.allowed_updates??null,pendingUpdatesPreserved:true});
 }catch{return fail('Could not synchronize the Telegram webhook. Please inspect the safe webhook status endpoint.',502)}
}
async function handleTelegramWebhook(request,env,db,context){
 const expected=String(env.TELEGRAM_WEBHOOK_SECRET||''),supplied=request.headers.get('X-Telegram-Bot-Api-Secret-Token')||'';
 if(!expected){console.error('Telegram webhook rejected: webhook secret is not configured');return fail('Telegram reply webhook is not configured.',503)}
 if(!constantTimeEqual(supplied,expected)){console.warn('Telegram webhook rejected: secret header mismatch');return fail('Webhook authentication failed.',403)}
 if(!env.TELEGRAM_BOT_TOKEN||!env.TELEGRAM_CHAT_ID||!env.TELEGRAM_CREATOR_USER_ID){console.error('Telegram webhook rejected: required setting missing',{hasBotToken:!!env.TELEGRAM_BOT_TOKEN,hasChatId:!!env.TELEGRAM_CHAT_ID,hasCreatorId:!!env.TELEGRAM_CREATOR_USER_ID});return fail('Telegram reply settings are incomplete.',503)}
 let update;try{update=await request.json()}catch{console.warn('Telegram webhook rejected: invalid JSON');return fail('Invalid Telegram update.')}
 await recordTelegramDiagnostic(db,env,update,'received');
 const message=update?.message;
 if(!Number.isInteger(update?.update_id)||!message){await recordTelegramDiagnostic(db,env,update,'ignored','update_has_no_message');return json({ok:true})}
 if(message.from?.is_bot){await recordTelegramDiagnostic(db,env,update,'ignored','sender_is_bot');return json({ok:true})}
 if(String(message.chat?.id)!==String(env.TELEGRAM_CHAT_ID)){await recordTelegramDiagnostic(db,env,update,'ignored','chat_id_mismatch');console.warn('Telegram webhook ignored: chat ID mismatch',{updateId:update.update_id});return json({ok:true})}
 if(String(message.from?.id)!==String(env.TELEGRAM_CREATOR_USER_ID)){await recordTelegramDiagnostic(db,env,update,'rejected','sender_id_mismatch');console.warn('Telegram webhook sender ID mismatch',{updateId:update.update_id});await sendTelegramNotice(env,message.chat.id,'Husky could not post your reply because TELEGRAM_CREATOR_USER_ID does not match your Telegram numeric user ID. Update that Cloudflare Pages variable, then try again.');return json({ok:true})}
 const text=String(message.text||'').trim();
 if(!text){await recordTelegramDiagnostic(db,env,update,'ignored','message_has_no_text');console.log('Telegram webhook ignored: message has no text',{updateId:update.update_id});return json({ok:true})}
 let fallbackRoomId='';
 if(!text.startsWith('/')&&!message.reply_to_message){const recent=await db.prepare("SELECT a.room_id AS id FROM activity a JOIN rooms r ON r.id=a.room_id WHERE a.text='@creator Telegram alert sent' AND a.created_at>? AND r.expires_at>? ORDER BY a.created_at DESC LIMIT 1").bind(now()-86400000,now()).first();fallbackRoomId=recent?.id||''}
 const reply=parseTelegramReply(message,fallbackRoomId);
 if(reply.error){await recordTelegramDiagnostic(db,env,update,'routing_error',reply.error);console.warn('Telegram webhook could not route reply',{updateId:update.update_id,hasReplyToMessage:!!message.reply_to_message,hasFallbackRoom:!!fallbackRoomId});await sendTelegramNotice(env,message.chat.id,reply.error);return json({ok:true})}
 if(!reply.text)return json({ok:true});
 if(reply.text.length>255){await recordTelegramDiagnostic(db,env,update,'rejected','text_over_255_characters');await sendTelegramNotice(env,message.chat.id,'That reply is over Husky’s 255-character limit and was not posted.');return json({ok:true})}
 const room=await db.prepare('SELECT id FROM rooms WHERE id=? AND expires_at>?').bind(reply.roomId,now()).first();
 if(!room){await recordTelegramDiagnostic(db,env,update,'routing_error','room_missing:'+reply.roomId);console.warn('Telegram reply room missing or expired',{updateId:update.update_id,roomId:reply.roomId});await sendTelegramNotice(env,message.chat.id,`Room ${reply.roomId} was not found or has expired. Send /reply ROOMCODE your message to choose a room explicitly.`);return json({ok:true})}
 const timestamp=now(),senderId=`telegram:${message.from.id}`,displayName='Husky Creator (Telegram)',body=reply.text;
 await db.prepare('DELETE FROM telegram_updates WHERE created_at<?').bind(timestamp-90*86400000).run();
 let result;
 try{
  result=await db.batch([db.prepare('INSERT OR IGNORE INTO telegram_updates(update_id,created_at) VALUES(?,?)').bind(update.update_id,timestamp),db.prepare("INSERT INTO messages(room_id,sender_id,display_name,kind,text,gif_url,created_at) SELECT ?,?,?,'text',?,'',? WHERE changes()=1").bind(room.id,senderId,displayName,body,timestamp),db.prepare('INSERT INTO activity(room_id,text,created_at) SELECT ?,?,? WHERE changes()=1').bind(room.id,'Husky Creator replied via Telegram',timestamp)]);
 }catch(e){await recordTelegramDiagnostic(db,env,update,'d1_insert_failed',String(e?.message||e).replace(/[\r\n]+/g,' ').slice(0,170));console.error('Telegram reply D1 insert failed',{updateId:update.update_id,error:String(e?.message||e).slice(0,120)});await sendTelegramNotice(env,message.chat.id,'Husky could not save your reply due to a database error. Please retry.');return fail('Telegram reply could not be saved.',500)}
 if(!result?.[1]?.meta?.changes){await recordTelegramDiagnostic(db,env,update,'duplicate_or_not_inserted',Number(result?.[0]?.meta?.changes||0)===0?'duplicate_update_id':'message_insert_not_applied');console.warn('Telegram reply was not inserted into messages',{updateId:update.update_id,roomId:reply.roomId,updateWasDuplicate:Number(result?.[0]?.meta?.changes||0)===0});return json({ok:true,duplicate:true})}
  await queueRoomPush(context,sendRoomPush(db,env,room.id,result[1].meta?.last_row_id));
 await recordTelegramDiagnostic(db,env,update,'inserted','room:'+reply.roomId);
 console.log('Telegram reply inserted into room',{updateId:update.update_id,roomId:reply.roomId});
 await sendTelegramNotice(env,message.chat.id,`Sent to ${reply.roomId}.`);
 return json({ok:true})
}
async function currentAccount(db,req){const v=visitor(req);if(!v)return null;return db.prepare('SELECT a.id,a.username,a.avatar FROM browser_accounts b JOIN accounts a ON a.id=b.account_id WHERE b.visitor_id=?').bind(v).first()}
const accountAvatars=['🐺','🐼','🦊','🐯','🐸','🐨','🐙','🚀','🌟','🎧','👾','🐧','🐶','🐱','🐰','🐻','🦁','🐵','🦉','🦆','🦄','🦋','🐝','🐢','🐬','🐳','🦈','🐲','🌈','🌙','☀','⚡','❄','🔥','🍀','🌻','🎮','🎨','🎸','⚽'];
async function isRoomCreatorTarget(db,room,targetId){
 if(!targetId)return false;
 if(targetId===room.creator_id)return true;
 if(!room.creator_account_id)return false;
 const link=await db.prepare('SELECT account_id FROM browser_accounts WHERE visitor_id=?').bind(targetId).first();
 return link?.account_id===room.creator_account_id;
}
async function isUsernameTaken(db,roomId,displayName,excludeVisitorId,accountId=null){
 const [taken,reserved]=await Promise.all([
  accountId
   ?db.prepare("SELECT 1 FROM members m LEFT JOIN browser_accounts b ON b.visitor_id=m.visitor_id WHERE m.room_id=? AND m.visitor_id<>? AND COALESCE(b.account_id,'')<>? AND m.display_name=? COLLATE NOCASE LIMIT 1").bind(roomId,excludeVisitorId,accountId,displayName).first()
   :db.prepare('SELECT 1 FROM members WHERE room_id=? AND visitor_id<>? AND display_name=? COLLATE NOCASE LIMIT 1').bind(roomId,excludeVisitorId,displayName).first(),
  accountId
   ?db.prepare("SELECT 1 FROM room_usernames r LEFT JOIN browser_accounts b ON b.visitor_id=r.visitor_id WHERE r.room_id=? AND r.visitor_id<>? AND COALESCE(b.account_id,'')<>? AND r.display_name=? COLLATE NOCASE LIMIT 1").bind(roomId,excludeVisitorId,accountId,displayName).first()
   :db.prepare('SELECT 1 FROM room_usernames WHERE room_id=? AND visitor_id<>? AND display_name=? COLLATE NOCASE LIMIT 1').bind(roomId,excludeVisitorId,displayName).first()
 ]);
 return !!(taken||reserved);
}
async function reserveRoomUsername(db,roomId,visitorId,displayName){
 const stamp=now();
 const owner=await db.prepare('SELECT visitor_id FROM room_usernames WHERE room_id=? AND display_name=? COLLATE NOCASE LIMIT 1').bind(roomId,displayName).first();
 if(owner&&owner.visitor_id!==visitorId)return;
 const current=await db.prepare('SELECT display_name FROM room_usernames WHERE room_id=? AND visitor_id=?').bind(roomId,visitorId).first();
 if(current&&current.display_name.toLowerCase()!==displayName.toLowerCase()){
  await db.prepare('UPDATE room_usernames SET visitor_id=? WHERE room_id=? AND visitor_id=?').bind(`__retired__:${visitorId}:${stamp}`,roomId,visitorId).run();
 }
 await db.prepare('INSERT INTO room_usernames(room_id,display_name,visitor_id,assigned_at) VALUES(?,?,?,?) ON CONFLICT(room_id,visitor_id) DO UPDATE SET display_name=excluded.display_name,assigned_at=excluded.assigned_at').bind(roomId,displayName,visitorId,stamp).run();
}
async function reserveGeneratedName(db,roomId,visitorId,replace=false){
 const savedName=()=>db.prepare('SELECT display_name FROM room_usernames WHERE room_id=? AND visitor_id=?')
  .bind(roomId,visitorId).first();
 if(!replace){const saved=await savedName();if(saved)return saved.display_name}
 const used=await db.prepare(`SELECT lower(display_name) AS name FROM room_usernames WHERE room_id=?
  UNION SELECT lower(display_name) AS name FROM members WHERE room_id=?`).bind(roomId,roomId).all();
 const taken=new Set((used.results||[]).map(row=>row.name));
 for(let attempt=0;attempt<5;attempt++){
  const name=pickRoomName(taken),stamp=now();
  const provisional=replace?`__generated__:${crypto.randomUUID()}`:visitorId;
  const reserve=db.prepare(`INSERT OR IGNORE INTO room_usernames(room_id,display_name,visitor_id,assigned_at)
   SELECT ?,?,?,? WHERE NOT EXISTS(
    SELECT 1 FROM room_usernames WHERE room_id=? AND display_name=? COLLATE NOCASE
    UNION ALL SELECT 1 FROM members WHERE room_id=? AND display_name=? COLLATE NOCASE)`)
    .bind(roomId,name,provisional,stamp,roomId,name,roomId,name);
  if(!replace){
   await reserve.run();
   const saved=await savedName();
   if(saved)return saved.display_name;
  }else{
   const reserved='EXISTS (SELECT 1 FROM room_usernames WHERE room_id=? AND visitor_id=?)';
   const [result]=await db.batch([
    reserve,
    db.prepare(`UPDATE room_usernames SET visitor_id=? WHERE room_id=? AND visitor_id=? AND ${reserved}`)
     .bind(`__retired__:${crypto.randomUUID()}`,roomId,visitorId,roomId,provisional),
    db.prepare(`UPDATE members SET display_name=?,last_seen=? WHERE room_id=? AND visitor_id=? AND ${reserved}`)
     .bind(name,stamp,roomId,visitorId,roomId,provisional),
    db.prepare('UPDATE room_usernames SET visitor_id=? WHERE room_id=? AND visitor_id=?')
     .bind(visitorId,roomId,provisional)
   ]);
   if(result.meta.changes)return name;
  }
  taken.add(name);
 }
 throw new Error('Could not reserve a unique room username.');
}
const roomPageSize = 150;

function roomMessagesQuery(db,id,{master=false,before=null,reactions=true,room}={}) {
 // Filter legacy announcements before pagination. Ordinary chat text is never filtered.
 const hidden=["m.text GLOB '* changed their username to *'"];
 if(!(room?.show_join_notices??room?.show_join_leave))hidden.push("m.text GLOB '* joined the room'");
 if(!(room?.show_leave_notices??room?.show_join_leave))hidden.push("m.text GLOB '* left the room'");
 const reactionColumn=reactions?`(SELECT json_group_array(json_object('emoji',emoji,'count',total))
   FROM (SELECT emoji,COUNT(*) AS total FROM message_reactions
    WHERE room_id=m.room_id AND message_id=m.id GROUP BY emoji))`:"'[]'";
 const sql=`SELECT m.*,ba.account_id AS sender_account_id,CASE WHEN a.visitor_id IS NULL THEN 0 ELSE 1 END AS is_admin,
  ${reactionColumn} AS reactions
  FROM messages m LEFT JOIN browser_accounts ba ON ba.visitor_id=m.sender_id
  LEFT JOIN room_admins a ON a.room_id=m.room_id AND a.visitor_id=m.sender_id WHERE m.room_id=?
  AND (m.kind!='event' OR NOT (${hidden.join(' OR ')}))
  ${before===null?'':'AND m.id<?'} ORDER BY m.id DESC ${master&&before===null?'':'LIMIT '+(roomPageSize+1)}`;
 return db.prepare(sql).bind(...(before===null?[id]:[id,before]));
}

async function readRoomMessages(db,id,visitorId,accountId,{master=false,before=null,room}={}) {
 const result=await roomMessagesQuery(db,id,{master,before,room}).all();
 const rows=result.results||[];
 const more=(!master||before!==null)&&rows.length>roomPageSize;
 if(more)rows.pop();
 const oldest=rows.at(-1)?.id;
 return {
  olderBefore:more?oldest:null,
  messages:rows.reverse().map(x=>({id:x.id,senderId:x.sender_id,
   isMine:x.sender_id===visitorId||!!accountId&&x.sender_account_id===accountId,
   displayName:x.display_name,kind:x.kind,text:x.text,gifUrl:x.gif_url,createdAt:x.created_at,
   editedAt:x.edited_at||null,replyToId:x.reply_to_id||null,reactions:JSON.parse(x.reactions),
   role:x.is_admin?'admin':'member'}))
 };
}

async function reportRoomOpenTiming(request,env,db) {
 const expected=env.HUSKY_DEVELOPER_KEY;
 if(typeof expected!=='string'||!expected||expected.length>256)return fail('Developer timings are unavailable.',503);
 const body=await request.json().catch(()=>null),key=body?.key,id=body?.room;
 if(typeof key!=='string'||!key||key.length>256||!constantTimeEqual(await digest(key),await digest(expected)))
  return fail('Invalid developer key.',403);
 const duration=value=>Number.isFinite(value)&&value>=0&&value<=120000?Math.round(value):null;
 const joinMs=duration(body.joinMs),firstDrawMs=duration(body.firstDrawMs),serverMs=duration(body.serverMs);
 if(typeof id!=='string'||!/^[A-Z0-9]{6}$/.test(id)||joinMs===null||firstDrawMs===null||firstDrawMs<joinMs)
  return fail('Invalid timing sample.');
 if(!await consumeRateLimit(db,'developer-room-timing','developer-room-timing',12,15*60000))
  return fail('Too many timing samples. Try again in 15 minutes.',429);
 const active=await db.prepare('SELECT 1 FROM rooms r JOIN members m ON m.room_id=r.id WHERE r.id=? AND r.expires_at>? AND m.visitor_id=? AND NOT EXISTS (SELECT 1 FROM blocked b WHERE b.room_id=r.id AND b.visitor_id=m.visitor_id)').bind(id,now(),visitor(request)).first();
 if(!active)return fail('Room access has expired.',403);
 const reactionOrder=crypto.getRandomValues(new Uint8Array(1))[0]%2===0?[true,false]:[false,true];
 const sqlMs={};
 for(const reactions of reactionOrder){
  const result=await roomMessagesQuery(db,id,{reactions}).all();
  sqlMs[reactions?'withReactionsMs':'withoutReactionsMs']=result.meta?.timings?.sql_duration_ms??result.meta?.duration??null;
 }
 const sample={joinMs,serverMs,firstDrawMs,androidAfterResponseMs:firstDrawMs-joinMs,...sqlMs};
 console.info('HuskyRoomTiming',sample);
 return json(sample);
}

// Deployments that receive the Android update before the migration initialize the same table on first use.
const sendReceiptSchema = `CREATE TABLE IF NOT EXISTS message_send_receipts (
  room_id TEXT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
  sender_id TEXT NOT NULL,
  client_send_id TEXT NOT NULL,
  payload_hash TEXT NOT NULL,
  message_id INTEGER NOT NULL,
  PRIMARY KEY (room_id, sender_id, client_send_id)
) WITHOUT ROWID`;
async function findSendReceipt(db,roomId,senderId,sendId){
 const query=()=>db.prepare(`SELECT r.payload_hash,m.id,m.display_name,m.kind,m.text,m.gif_url,
   m.created_at,m.edited_at,m.reply_to_id
   FROM message_send_receipts r LEFT JOIN messages m ON m.id=r.message_id AND m.room_id=r.room_id
   WHERE r.room_id=? AND r.sender_id=? AND r.client_send_id=?`).bind(roomId,senderId,sendId).first();
 try{return await query()}
 catch(error){
  if(!/no such table: (?:main\.)?message_send_receipts\b/i.test(String(error)))throw error;
  await db.prepare(sendReceiptSchema).run();
  return query();
 }
}
function replayMessage(receipt,payloadHash,senderId){
 if(receipt.payload_hash!==payloadHash)return fail('This send ID is already in use.',409);
 const message=receipt.id==null?null:{id:receipt.id,senderId,isMine:true,displayName:receipt.display_name,kind:receipt.kind,
  text:receipt.text,gifUrl:receipt.gif_url,createdAt:receipt.created_at,editedAt:receipt.edited_at,
  replyToId:receipt.reply_to_id,role:'member',reactions:[]};
 return json({ok:true,replayed:true,message});
}

async function roomThread(db,room,v,accountId,member,isYourRoom) {
 const {id}=room,master=member.isMaster,isAdmin=member.role==='admin';
 let privateLog;
 if(master){
  await masterActivity(db,id,'Viewed room').run();
  privateLog=await db.prepare('SELECT text,created_at AS createdAt FROM master_activity WHERE room_id=? ORDER BY id DESC LIMIT 100').bind(id).all();
 }
 const activitySql=master?'SELECT text,created_at FROM activity WHERE room_id=? ORDER BY id':'SELECT text,created_at FROM activity WHERE room_id=? ORDER BY id DESC LIMIT 40';
 const [messagePage,members,activityRows,blockedRows]=await Promise.all([readRoomMessages(db,id,v,accountId,{master,room}),db.prepare('SELECT m.visitor_id,m.display_name,m.last_seen,ba.account_id AS member_account_id,CASE WHEN a.visitor_id IS NULL THEN 0 ELSE 1 END AS is_admin,CASE WHEN z.visitor_id IS NULL THEN 0 ELSE 1 END AS muted FROM members m LEFT JOIN browser_accounts ba ON ba.visitor_id=m.visitor_id LEFT JOIN room_admins a ON a.room_id=m.room_id AND a.visitor_id=m.visitor_id LEFT JOIN muted z ON z.room_id=m.room_id AND z.visitor_id=m.visitor_id WHERE m.room_id=? ORDER BY m.joined_at').bind(id).all(),isAdmin?db.prepare(activitySql).bind(id).all():Promise.resolve({results:[]}),master?db.prepare('SELECT visitor_id,created_at FROM blocked WHERE room_id=? ORDER BY created_at DESC').bind(id).all():Promise.resolve({results:[]})]);
 return {idempotentSend:true,room:{...safeRoom(room,(members.results||[]).length),isYourRoom},member,...messagePage,members:(members.results||[]).map(x=>({visitorId:x.visitor_id,displayName:x.display_name,lastSeen:x.last_seen,role:x.is_admin||(isAdmin&&x.visitor_id===v)?'admin':'member',muted:!!x.muted,isCreator:x.visitor_id===room.creator_id||(!!room.creator_account_id&&x.member_account_id===room.creator_account_id)})),...(master?{masterActivity:privateLog.results||[]}:{}),activity:(activityRows.results||[]).reverse(),blocked:(blockedRows.results||[]).map(x=>({visitorId:x.visitor_id,createdAt:x.created_at}))};
}

async function handleRequest({request,env,context}){
 if(!env.DB)return fail('Cloudflare D1 binding DB is missing. See README setup.',503);
 const db=env.DB.withSession('first-primary'),method=request.method,path=new URL(request.url).pathname.replace(/^\/api\/?/,'').split('/').filter(Boolean).map(decodeURIComponent),master=isMaster(request,env);
 try{
  if(path.length===2&&path[0]==='developer'&&path[1]==='room-timing'&&method==='POST')
   return await reportRoomOpenTiming(request,env,db);
  if(path.length===2&&path[0]==='developer'&&path[1]==='capture'&&method==='POST'){
   const expected=env.HUSKY_DEVELOPER_KEY;
   if(typeof expected!=='string'||!expected||expected.length>256)return fail('Developer capture is unavailable.',503);
   const ip=request.headers.get('CF-Connecting-IP')||visitor(request);
   if(!await consumeRateLimit(db,'developer_capture_ip',ip,5,15*60*1000))
    return fail('Too many attempts. Try again in 15 minutes.',429);
   const body=await request.json().catch(()=>null),key=body?.key;
   if(typeof key!=='string'||!key||key.length>256||!constantTimeEqual(await digest(key),await digest(expected)))
    return fail('Invalid developer key.',403);
   return json({captureAllowed:true});
  }
  const offeredMaster=request.headers.get('X-Master-Code')||'';if(offeredMaster&&!master){const ip=await digest(request.headers.get('CF-Connecting-IP')||visitor(request)),attempts=await db.prepare('SELECT COUNT(*) n FROM master_attempts WHERE visitor_id=? AND created_at>?').bind(ip,now()-900000).first();if((attempts?.n||0)>=5)return fail('Too many master-code attempts. Try again in 15 minutes.',429);await db.prepare('INSERT INTO master_attempts(visitor_id,created_at) VALUES(?,?)').bind(ip,now()).run()}
  await db.batch([pushAnchorStatement(db,method==='DELETE'&&path[0]==='rooms'&&path.length===2?path[1].toUpperCase():''),db.prepare('DELETE FROM rooms WHERE expires_at<=?').bind(now())]);
  if(path.length===1&&path[0]==='push'&&['POST','DELETE'].includes(method)){
   if(!await consumeRateLimit(db,'push_registration',visitor(request),30,60000))return fail('Please retry later.',429);
   return registerPush(db,env,request,visitor(request));
  }
  if(path.length===1&&path[0]==='live'&&method==='GET'){
   if(!env.REALTIME)return fail('Real-time service is not configured.',503);
   const stub=env.REALTIME.get(env.REALTIME.idFromName('__global__'));
   return stub.fetch(new Request('https://realtime/connect',request));
  }
  if(path.length===1&&path[0]==='telegram-resync'&&method==='GET')return await handleTelegramResync(request,env,db);
  if(path.length===1&&path[0]==='telegram-status'&&method==='GET')return await handleTelegramStatus(request,env,db);
  if(path.length===1&&path[0]==='telegram-webhook'&&method==='POST')return await handleTelegramWebhook(request,env,db,context);
  if(path.length===1&&path[0]==='account'&&method==='GET'){const account=await currentAccount(db,request);return json({account:account?{username:account.username,avatar:account.avatar}:null})}
  if(path.length===2&&path[0]==='account'&&path[1]==='google'&&method==='GET'){
   if(!env.GOOGLE_CLIENT_ID)return json({enabled:false});
   const issued=now();
   const nonce=await sessionSignature('google:'+visitor(request)+':'+issued,env.SESSION_SECRET);
   return json({enabled:true,clientId:env.GOOGLE_CLIENT_ID,issued,nonce});
  }
  if(path.length===2&&path[0]==='account'&&['signup','login','google'].includes(path[1])&&method==='POST'){
   const v=visitor(request);if(!v)return fail('Browser identity is missing.');
   const b=await request.json(),identifier=trim(b.username,254),username=trim(b.username,24),email=trim(b.email,254).toLowerCase(),password=String(b.password||''),action=path[1],stamp=now(),windowStart=stamp-15*60*1000,ip=digest(request.headers.get('CF-Connecting-IP')||'unknown-client'),userKey=digest(action==='google'?'google:'+v:identifier.toLowerCase());
   const [ipCount,userCount]=await Promise.all([db.prepare('SELECT COUNT(*) n FROM account_auth_attempts WHERE ip_hash=? AND created_at>?').bind(await ip,windowStart).first(),db.prepare('SELECT COUNT(*) n FROM account_auth_attempts WHERE username_key=? AND created_at>?').bind(await userKey,windowStart).first()]);
   if((ipCount?.n||0)>=20||(userCount?.n||0)>=10)return fail('Too many sign-in attempts. Please wait 15 minutes and try again.',429);
   await db.prepare('INSERT INTO account_auth_attempts(ip_hash,username_key,action,created_at) VALUES(?,?,?,?)').bind(await ip,await userKey,action==='google'?'login':action,stamp).run();
   if(stamp%10===0)await db.prepare('DELETE FROM account_auth_attempts WHERE created_at<?').bind(stamp-24*60*60*1000).run();
   if(action==='signup'&&!/^[A-Za-z0-9_]{3,24}$/.test(username))return fail('Use 3–24 letters, numbers or underscores for the username.');
   if(action==='signup'&&(!email||email.length>254||!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)))return fail('Enter a valid email address.');
   if(action==='signup'&&(password.length<8||password.length>128))return fail('Password must be 8–128 characters.');
   if(action==='login'&&!identifier)return fail('Enter your username or email address.');
   if(action==='login'&&!password)return fail('Enter your password.');
   let account;
   if(action==='google'){
    if(!env.GOOGLE_CLIENT_ID)return fail('Google sign-in is unavailable.',503);
    if(!Number.isSafeInteger(b.issued)||stamp<b.issued||stamp-b.issued>600000)return fail('Start Google sign-in again.',401);
    const nonce=await sessionSignature('google:'+v+':'+b.issued,env.SESSION_SECRET);
    const identity=await verifyGoogleId(b.idToken,env.GOOGLE_CLIENT_ID,nonce);
    if(!identity)return fail('Google sign-in could not be verified.',401);
    account=await db.prepare('SELECT id,username,avatar FROM accounts WHERE google_sub=?').bind(identity.sub).first();
    if(!account){
     // Never attach a Google identity to a password account by email alone.
     const handle='Husky_'+code(10);
     account={id:crypto.randomUUID(),username:handle,avatar:'🐺'};
     try{
      await db.prepare('INSERT INTO accounts(id,username,email,password_salt,password_hash,avatar,created_at,google_sub) VALUES(?,?,?,?,?,?,?,?)')
       .bind(account.id,handle,identity.email,code(24),'!',account.avatar,stamp,identity.sub).run();
     }catch(e){
      if(/unique/i.test(String(e)))return fail('This email is already registered. Sign in with your password.',409);
      throw e;
     }
    }
   }else if(action==='signup'){
    const salt=code(24),hash=await accountPasswordHash(password,salt),avatar=accountAvatars.includes(b.avatar)?b.avatar:'🐺';
    account={id:crypto.randomUUID(),username,avatar};
    try{await db.prepare('INSERT INTO accounts(id,username,email,password_salt,password_hash,avatar,created_at) VALUES(?,?,?,?,?,?,?)').bind(account.id,username,email,salt,hash,avatar,now()).run()}
    catch(e){if(/unique|constraint/i.test(String(e))){const taken=await db.prepare('SELECT email FROM accounts WHERE username=? COLLATE NOCASE').bind(username).first();return fail(taken?'That username is already taken.':'That email address is already registered.',409)}throw e}
   }else{
    account=await db.prepare('SELECT id,username,avatar,password_salt,password_hash FROM accounts WHERE username=? COLLATE NOCASE OR email=? COLLATE NOCASE LIMIT 1').bind(identifier,identifier.toLowerCase()).first();
    if(!account||!constantTimeEqual(await accountPasswordHash(password,account.password_salt),account.password_hash))return fail('Incorrect username/email or password.',401)
   }
   await db.prepare('DELETE FROM browser_accounts WHERE visitor_id=?').bind(v).run();await db.prepare('INSERT INTO browser_accounts(visitor_id,account_id,linked_at) VALUES(?,?,?)').bind(v,account.id,now()).run();
   await db.prepare('UPDATE rooms SET creator_account_id=? WHERE creator_id=? AND creator_account_id IS NULL').bind(account.id,v).run();
   const activeRooms=await db.prepare('SELECT room_id FROM members WHERE visitor_id=?').bind(v).all();
   for(const r of (activeRooms.results||[])){
    if(!await isUsernameTaken(db,r.room_id,account.username,v,account.id)){
     await db.prepare('UPDATE members SET display_name=? WHERE room_id=? AND visitor_id=?').bind(account.username,r.room_id,v).run();
     await reserveRoomUsername(db,r.room_id,v,account.username);
    }
   }
   await db.prepare('UPDATE rooms SET creator_name=? WHERE creator_id=? AND creator_account_id=?').bind(account.username,v,account.id).run();return json({account:{username:account.username,avatar:account.avatar}},action==='signup'?201:200)
  }
  if(path.length===2&&path[0]==='account'&&path[1]==='logout'&&method==='POST'){await db.prepare('DELETE FROM browser_accounts WHERE visitor_id=?').bind(visitor(request)).run();return json({ok:true})}
  if(path.length===2&&path[0]==='account'&&path[1]==='profile'&&method==='POST'){const account=await currentAccount(db,request);if(!account)return fail('Log in first.',401);const b=await request.json(),avatar=String(b.avatar||'');if(!accountAvatars.includes(avatar))return fail('Choose a supported profile icon.');await db.prepare('UPDATE accounts SET avatar=? WHERE id=?').bind(avatar,account.id).run();return json({account:{username:account.username,avatar}})}
  if(path.length===1&&path[0]==='rooms'&&method==='GET'){
   const stamp=now(),account=await currentAccount(db,request),v=visitor(request);
   const rows=await db.prepare(`SELECT r.*,COUNT(m.visitor_id) member_count,SUM(CASE WHEN m.last_seen>? THEN 1 ELSE 0 END) online_count,
    (SELECT COUNT(*) FROM messages x WHERE x.room_id=r.id AND x.kind!='event') message_count,
    self.visitor_id AS joined_visitor,lm.id AS last_message_id,lm.text AS last_text,lm.kind AS last_kind,lm.display_name AS last_sender,lm.created_at AS last_message_at
    FROM rooms r LEFT JOIN members m ON m.room_id=r.id
    LEFT JOIN members self ON self.room_id=r.id AND self.visitor_id=? AND NOT EXISTS(SELECT 1 FROM blocked bx WHERE bx.room_id=r.id AND bx.visitor_id=self.visitor_id)
    LEFT JOIN messages lm ON lm.id=(SELECT MAX(x.id) FROM messages x WHERE x.room_id=r.id AND x.kind!='event')
    WHERE r.expires_at>? AND (r.creator_id=? OR r.creator_account_id=? OR self.visitor_id IS NOT NULL
     OR r.id IN(SELECT id FROM rooms WHERE expires_at>? ORDER BY created_at DESC LIMIT 100))
    GROUP BY r.id ORDER BY COALESCE(lm.created_at,r.created_at) DESC,r.created_at DESC,r.id`).bind(stamp-30000,v,stamp,v,account?.id||'',stamp).all();
   const stats=await db.prepare("SELECT (SELECT COUNT(*) FROM rooms WHERE expires_at>?) room_count,(SELECT COUNT(*) FROM messages m JOIN rooms r ON r.id=m.room_id WHERE r.expires_at>? AND m.kind!='event') message_count,(SELECT COUNT(*) FROM members m JOIN rooms r ON r.id=m.room_id WHERE r.expires_at>?) member_count,(SELECT COUNT(DISTINCT CASE WHEN b.account_id IS NULL THEN 'guest:'||m.visitor_id ELSE 'account:'||b.account_id END) FROM members m JOIN rooms r ON r.id=m.room_id LEFT JOIN browser_accounts b ON b.visitor_id=m.visitor_id WHERE r.expires_at>? AND m.last_seen>?) online_count").bind(stamp,stamp,stamp,stamp,stamp-30000).first();
   return json({rooms:(rows.results||[]).map(r=>({...safeRoom(r,r.member_count),
    isYourRoom:r.creator_id===v||!!account&&r.creator_account_id===account.id,isJoined:!!r.joined_visitor,
    onlineCount:r.online_count||0,messageCount:r.message_count,
    lastMessageId:r.joined_visitor?(r.last_message_id||0):0,lastActivityAt:r.last_message_at||r.created_at,
    lastMessage:r.joined_visitor&&r.last_message_id?{text:r.password_hash?'Message received':r.last_text,displayName:r.password_hash?'':r.last_sender,kind:r.last_kind,createdAt:r.last_message_at}:null
   })),stats:{rooms:stats?.room_count||0,messages:stats?.message_count||0,members:stats?.member_count||0,online:stats?.online_count||0}});
  }
  if(path.length===1&&path[0]==='master'&&method==='GET'){
   if(!master)return fail('Master admin access is required.',403);
   const masterVisitor=visitor(request);if(masterVisitor)await db.prepare('DELETE FROM members WHERE visitor_id=?').bind(masterVisitor).run();
   const stamp=now();const [rows,stats]=await Promise.all([db.prepare("SELECT r.*,COUNT(m.visitor_id) member_count,SUM(CASE WHEN m.last_seen>? THEN 1 ELSE 0 END) online_count,(SELECT COUNT(*) FROM messages x WHERE x.room_id=r.id AND x.kind!='event') message_count FROM rooms r LEFT JOIN members m ON m.room_id=r.id WHERE r.expires_at>? GROUP BY r.id ORDER BY r.created_at DESC LIMIT 100").bind(stamp-30000,stamp).all(),db.prepare("SELECT (SELECT COUNT(*) FROM rooms WHERE expires_at>?) room_count,(SELECT COUNT(*) FROM messages m JOIN rooms r ON r.id=m.room_id WHERE r.expires_at>? AND m.kind!='event') message_count,(SELECT COUNT(*) FROM members m JOIN rooms r ON r.id=m.room_id WHERE r.expires_at>?) member_count,(SELECT COUNT(DISTINCT CASE WHEN b.account_id IS NULL THEN 'guest:'||m.visitor_id ELSE 'account:'||b.account_id END) FROM members m JOIN rooms r ON r.id=m.room_id LEFT JOIN browser_accounts b ON b.visitor_id=m.visitor_id WHERE r.expires_at>? AND m.last_seen>?) online_count").bind(stamp,stamp,stamp,stamp,stamp-30000).first()]);
   return json({rooms:(rows.results||[]).map(r=>({...safeRoom(r,r.member_count),onlineCount:r.online_count||0,messageCount:r.message_count})),stats:{rooms:stats?.room_count||0,messages:stats?.message_count||0,members:stats?.member_count||0,online:stats?.online_count||0}});
  }
  if(path.length===1&&path[0]==='media'&&method==='GET'){
   if(!env.GIPHY_API_KEY)return fail('GIF and sticker search is not configured yet. Add GIPHY_API_KEY in Pages settings.',503);
   return json({apiKey:env.GIPHY_API_KEY});
  }
  if(path.length===1&&path[0]==='rooms'&&method==='POST'){
   const body=await request.json(),v=visitor(request);if(!v)return fail('Browser identity is missing. Refresh and retry.');
   const account=await currentAccount(db,request);
   const guestRoomLimit=5;
   const activeGuestRooms='SELECT COUNT(*) AS count FROM rooms WHERE creator_id=? AND creator_account_id IS NULL AND expires_at>?';
   const guestLimitResponse=()=>json({code:'guest_room_limit',error:'Guests can have up to 5 active rooms. Sign up or sign in to create more.'},403);
   if(!account&&(await db.prepare(activeGuestRooms).bind(v,now()).first()).count>=guestRoomLimit)return guestLimitResponse();
   const clientIp=request.headers.get('CF-Connecting-IP')||v;
   if(!await consumeRateLimit(db,'room_create_visitor',v,5,15*60*1000))return json({error:'Too many rooms created from this browser. Please wait 15 minutes and try again.'},429);
   if(!await consumeRateLimit(db,'room_create_ip',clientIp,10,15*60*1000))return json({error:'Too many rooms created from this network. Please wait 15 minutes and try again.'},429);
   const expires=Number(body.expiresMinutes);if(!Number.isInteger(expires)||expires<1||expires>43200)return fail('Expiry must be from 1 minute to 30 days.');
   const roomId=code(),created=now(),name=trim(body.name,48)||`${['Cozy','Happy','Quiet','Sunny','Friendly'][Math.floor(Math.random()*5)]} ${['Corner','Club','Lounge','Room','Hideout'][Math.floor(Math.random()*5)]}`,creator=account?.username||trim(body.creatorName,24)||pickRoomName(),adminKey=code(8),salt=code(16),pass=trim(body.password,64),pHash=pass?await passwordHash(pass,salt):null;if(pass&&pass.length<8)return fail('Room passwords must be at least 8 characters.');if(await db.prepare('SELECT 1 FROM rooms WHERE name=? COLLATE NOCASE AND expires_at>? LIMIT 1').bind(name,created).first())return fail('That room name is already taken. Choose a different name.',409);
   const adminHash=await digest(adminKey);
   // Check the cap again inside the write so requests cannot create a sixth active guest room concurrently.
   const roomInserted="EXISTS (SELECT 1 FROM room_admins WHERE room_id=? AND visitor_id='__admin_key__' AND key_hash=?)";
   const [insertRoom]=await db.batch([
    db.prepare(`INSERT INTO rooms(id,name,creator_name,creator_id,creator_account_id,created_at,expires_at,description,password_salt,password_hash)
     SELECT ?,?,?,?,?,?,?,?,?,? WHERE ? IS NOT NULL OR (${activeGuestRooms}) < ?`)
      .bind(roomId,name,creator,v,account?.id??null,created,created+expires*60000,trim(body.description,180),pass?salt:null,pHash,account?.id??null,v,created,guestRoomLimit),
    db.prepare('INSERT INTO room_admins(room_id,visitor_id,key_hash) SELECT ?,?,? WHERE changes()=1').bind(roomId,'__admin_key__',adminHash),
    db.prepare(`INSERT INTO room_admins(room_id,visitor_id,key_hash) SELECT ?,?,? WHERE ${roomInserted}`).bind(roomId,v,adminHash,roomId,adminHash),
    db.prepare(`INSERT INTO members(room_id,visitor_id,display_name,joined_at,last_seen) SELECT ?,?,?,?,? WHERE ${roomInserted}`).bind(roomId,v,creator,created,created,roomId,adminHash),
    db.prepare(`INSERT OR IGNORE INTO room_usernames(room_id,display_name,visitor_id,assigned_at) SELECT ?,?,?,? WHERE ${roomInserted}`).bind(roomId,creator,v,created,roomId,adminHash),
    db.prepare(`INSERT INTO activity(room_id,text,created_at) SELECT ?,?,? WHERE ${roomInserted}`).bind(roomId,`${creator} created the room`,created,roomId,adminHash),
    db.prepare(`INSERT INTO messages(room_id,sender_id,display_name,kind,text,created_at) SELECT ?,?,'','event',?,? WHERE ${roomInserted}`).bind(roomId,'',`${creator} created the room`,created,roomId,adminHash)
   ]);
   if(!insertRoom.meta.changes)return guestLimitResponse();
   return json({room:{...await publicRoom(db,roomId),isYourRoom:true},adminKey,creatorName:creator,idempotentSend:true},201);
  }
  if(path[0]!=='rooms'||!path[1])return fail('Not found.',404);
  const id=path[1].toUpperCase(),room=await db.prepare('SELECT * FROM rooms WHERE id=? AND expires_at>?').bind(id,now()).first();if(!room)return fail('Room not found or expired.',404);
  if(master)await ensureMasterActivity(db);
  const logAdminAction=text=>master?masterActivity(db,id,text).run():activity(db,id,text);
     if(path.length===3&&path[2]==='live'&&method==='GET'){
    if(!env.REALTIME)return fail('Real-time service is not configured.',503);
    const m=await member(db,request,id);if(!m)return fail('Join this room first.',403);
    const stub=env.REALTIME.get(env.REALTIME.idFromName(id));
    return stub.fetch(new Request('https://realtime/connect',request));
   }
if(path.length===2&&method==='GET'){
   const cursor=new URL(request.url).searchParams.get('before');
   const before=cursor===null?null:Number(cursor);
   if(before!==null&&(!/^\d+$/.test(cursor)||!Number.isSafeInteger(before)||before<1))return fail('Invalid message history cursor.');
   const account=await currentAccount(db,request),isYourRoom=room.creator_id===visitor(request)||!!account&&room.creator_account_id===account.id;let m=await member(db,request,id);if(master&&m&&before===null){await db.prepare('DELETE FROM members WHERE room_id=? AND visitor_id=?').bind(id,visitor(request)).run();m=null}if(!m&&!master){if(await db.prepare('SELECT 1 FROM blocked WHERE room_id=? AND visitor_id=?').bind(id,visitor(request)).first())return fail('You are blocked from this room.',403);if(before!==null)return fail('Join this room first.',403);return json({room:{...await publicRoom(db,id),isYourRoom}})}
   const v=visitor(request);
   if(before!==null)return json(await readRoomMessages(db,id,v,account?.id,{master,before,room}));
   const isAdmin=await admin(db,request,id,env);if(m)await db.prepare('UPDATE members SET last_seen=? WHERE room_id=? AND visitor_id=?').bind(now(),id,v).run();
   const membership={displayName:m?.display_name||'',role:isAdmin?'admin':'member',isCreator:isYourRoom||(isAdmin&&await hasPrimaryKey(db,id,request.headers.get('X-Admin-Key')||'')),isMaster:master};
   return json(await roomThread(db,room,v,account?.id,membership,isYourRoom));
  }
  if(path.length===3&&path[2]==='invite'&&method==='GET'){
   if(!await admin(db,request,id,env))return fail('Only a room admin can generate an invite link.',403);
   const supplied=trim(new URL(request.url).searchParams.get('token'),128),saved=await db.prepare('SELECT key_hash FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,'__invite_token__').first();
   if(!supplied||!saved||!constantTimeEqual(await digest(supplied),saved.key_hash))return fail('This invite link is no longer valid. Generate a new one.',404);
   return json({inviteToken:supplied});
  }
  if(path.length===3&&path[2]==='invite'&&method==='POST'){
   if(!await admin(db,request,id,env))return fail('Only a room admin can generate an invite link.',403);
   const inviteToken=code(32);
   await db.prepare('INSERT OR REPLACE INTO room_admins(room_id,visitor_id,key_hash) VALUES(?,?,?)').bind(id,'__invite_token__',await digest(inviteToken)).run();
   await logAdminAction('A room invite link was generated or regenerated');
   return json({inviteToken});
  }
  if(path.length===3&&path[2]==='username'&&method==='PATCH'){
   const v=visitor(request),m=await member(db,request,id),account=await currentAccount(db,request);if(!m)return fail('Join this room first.',403);
   if(await db.prepare('SELECT 1 FROM muted WHERE room_id=? AND visitor_id=?').bind(id,v).first())return fail('You are muted in this room. You can still read messages.',403);
   const b=await request.json();
   let displayName;
   if(b.generate===true){
    displayName=await reserveGeneratedName(db,id,v,true);
   }else{
    displayName=trim(b.displayName,24);
    if(displayName.length<2||/[\u0000-\u001f\u007f]/.test(displayName))return fail('Username must be 2–24 characters and cannot contain control characters.');
    if(await isUsernameTaken(db,id,displayName,v,account?.id||null))return fail('That username is already in use in this room. Choose another.',409);
    await db.prepare('UPDATE members SET display_name=?,last_seen=? WHERE room_id=? AND visitor_id=?').bind(displayName,now(),id,v).run();
    await reserveRoomUsername(db,id,v,displayName);
   }
   if(m.display_name!==displayName){
    const change=`${m.display_name} changed their username to ${displayName}`;
    await activity(db,id,change);
   }
   return json({ok:true,displayName});
  }
  if(path.length===3&&path[2]==='join'&&method==='POST'){
   const b=await request.json(),v=visitor(request),credential=request.headers.get('X-Admin-Key')||'',joinMaster=master||!!env.D1_DATABASE_SYNC_ID&&credential===env.D1_DATABASE_SYNC_ID,account=await currentAccount(db,request),isOwner=!!account&&room.creator_account_id===account.id;
   const suppliedInvite=trim(b.inviteToken,128),inviteRow=suppliedInvite?await db.prepare('SELECT key_hash FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,'__invite_token__').first():null,inviteAuthorized=!!inviteRow&&constantTimeEqual(await digest(suppliedInvite),inviteRow.key_hash);
   if(suppliedInvite&&!inviteAuthorized)return fail('This invite link has been revoked or expired.',403);
   if(!v)return fail('Browser identity is missing.');
   let credentialIsAdmin=false,credentialHash='';
   if(!master&&!joinMaster&&credential){
    credentialHash=await digest(credential);
    const adminRow=await db.prepare("SELECT 1 FROM room_admins WHERE room_id=? AND visitor_id!='__invite_token__' AND substr(visitor_id,1,17)!='__invite_guest__:' AND substr(visitor_id,1,16)!='__member_only__:' AND key_hash=? LIMIT 1").bind(id,credentialHash).first();
    credentialIsAdmin=!!adminRow;
   }
   if(joinMaster){await db.prepare('DELETE FROM members WHERE room_id=? AND visitor_id=?').bind(id,v).run();return json({room:safeRoom(room),member:{displayName:'Master Admin',role:'admin',isCreator:false,isMaster:true},masterConsole:true})}
   if(!joinMaster&&await db.prepare('SELECT 1 FROM blocked WHERE room_id=? AND visitor_id=?').bind(id,v).first())return fail('You are blocked from this room.',403);
   const explicitPassword=trim(b.password,64);
   const existing=await member(db,request,id);
   if(!existing&&!joinMaster&&!credentialIsAdmin&&credential&&!room.password_hash){
    const attemptId=await digest(request.headers.get('CF-Connecting-IP')||v),tries=await db.prepare('SELECT COUNT(*) n FROM join_attempts WHERE room_id=? AND visitor_id=? AND created_at>?').bind(id,attemptId,now()-900000).first();
    if((tries?.n||0)>=5)return fail('Too many password attempts. Try again in 15 minutes.',429);
    await db.prepare('INSERT INTO join_attempts(room_id,visitor_id,created_at) VALUES(?,?,?)').bind(id,attemptId,now()).run();
    return fail('Incorrect admin password.',403);
   }
   if(!existing&&!joinMaster&&!credentialIsAdmin&&!isOwner&&!inviteAuthorized&&room.password_hash){const attemptId=await digest(request.headers.get('CF-Connecting-IP')||v),tries=await db.prepare('SELECT COUNT(*) n FROM join_attempts WHERE room_id=? AND visitor_id=? AND created_at>?').bind(id,attemptId,now()-900000).first();if((tries?.n||0)>=5)return fail('Too many password attempts. Try again in 15 minutes.',429);const h=await passwordHash(explicitPassword,room.password_salt);if(h!==room.password_hash){await db.prepare('INSERT INTO join_attempts(room_id,visitor_id,created_at) VALUES(?,?,?)').bind(id,attemptId,now()).run();return fail('Incorrect room or admin password.',403)}}
   if(!existing){
    if(account){
     const staleMembers=await db.prepare('SELECT m.visitor_id FROM members m JOIN browser_accounts ba ON ba.visitor_id=m.visitor_id WHERE m.room_id=? AND ba.account_id=? AND m.visitor_id<>?').bind(id,account.id,v).all();
     for(const stale of (staleMembers.results||[])){
      await db.prepare('DELETE FROM members WHERE room_id=? AND visitor_id=?').bind(id,stale.visitor_id).run();
     }
    }
    const anonymous=!!b.anonymous&&!room.password_hash&&!account;
    let dn;
    if(anonymous){dn=await reserveGeneratedName(db,id,v)}
    else{
     const requested=account?.username||trim(b.displayName,24);
     if(requested){
      if(await isUsernameTaken(db,id,requested,v,account?.id||null))return fail('That username is already in use in this room. Choose another.',409);
      dn=requested;
      await reserveRoomUsername(db,id,v,dn);
     }else{
      dn=await reserveGeneratedName(db,id,v);
     }
    }
    await db.prepare('INSERT INTO members(room_id,visitor_id,display_name,joined_at,last_seen) VALUES(?,?,?,?,?)').bind(id,v,dn,now(),now()).run();await activity(db,id,`${dn} joined the room`);if((room.show_join_notices??room.show_join_leave))await roomEvent(db,id,`${dn} joined the room`);
   }else await db.prepare('UPDATE members SET last_seen=? WHERE room_id=? AND visitor_id=?').bind(now(),id,v).run();
   if(existing&&!explicitPassword&&!credential&&!suppliedInvite){
    const isAdmin=await admin(db,request,id,env);
    const isYourRoom=room.creator_id===v||isOwner;
    const membership={displayName:existing.display_name,role:isAdmin?'admin':'member',isCreator:isYourRoom,isMaster:false};
    if(b.includeThread===true)return json(await roomThread(db,room,v,account?.id,membership,isYourRoom));
    return json({room:{...await publicRoom(db,id),isYourRoom},member:membership});
   }
   const ownerAutoAdmin=isOwner&&!explicitPassword&&!inviteAuthorized;
   if(inviteAuthorized){
    await db.prepare('INSERT OR REPLACE INTO room_admins(room_id,visitor_id,key_hash) VALUES(?,?,?)').bind(id,`__invite_guest__:${v}`,await digest('invite-guest')).run();
   }else if(credentialIsAdmin||ownerAutoAdmin){
    const ops=[
     db.prepare('DELETE FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,`__invite_guest__:${v}`),
     db.prepare('DELETE FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,`__member_only__:${v}`)
    ];
    if(credentialIsAdmin)ops.push(db.prepare('INSERT OR REPLACE INTO room_admins(room_id,visitor_id,key_hash) VALUES(?,?,?)').bind(id,v,credentialHash));
    await db.batch(ops);
   }else{
    await db.batch([
     db.prepare('DELETE FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,`__invite_guest__:${v}`),
     db.prepare('DELETE FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,v),
     db.prepare('INSERT OR REPLACE INTO room_admins(room_id,visitor_id,key_hash) VALUES(?,?,?)').bind(id,`__member_only__:${v}`,await digest('member-only'))
    ]);
   }
   const isAdmin=!inviteAuthorized&&(credentialIsAdmin||ownerAutoAdmin||joinMaster||(await admin(db,request,id,env))),isCreator=room.creator_id===v||(!!account&&room.creator_account_id===account.id)||(isAdmin&&await hasPrimaryKey(db,id,credential)),m=await member(db,request,id);const membership={displayName:m.display_name,role:isAdmin?'admin':'member',isCreator,isMaster:joinMaster};
   if(b.includeThread===true)return json(await roomThread(db,room,v,account?.id,membership,room.creator_id===v||isOwner));
   return json({room:{...await publicRoom(db,id),isYourRoom:room.creator_id===v||isOwner},member:membership});
  }
  if(path.length===3&&path[2]==='leave'&&method==='POST'){const v=visitor(request),m=await member(db,request,id);if(m){await db.prepare('DELETE FROM members WHERE room_id=? AND visitor_id=?').bind(id,v).run();await activity(db,id,`${m.display_name} left the room`);if((room.show_leave_notices??room.show_join_leave))await roomEvent(db,id,`${m.display_name} left the room`)}await db.batch([db.prepare('DELETE FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,`__invite_guest__:${v}`),db.prepare('DELETE FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,`__member_only__:${v}`)]);return json({ok:true})}
  if(path.length===3&&path[2]==='messages'&&method==='POST'){
   const v=visitor(request),m=await member(db,request,id);
   if(!m)return fail('Join this room first.',403);
   const b=await request.json(),sendId=b.clientSendId??null;
   if(sendId!==null&&(typeof sendId!=='string'||!/^[a-f0-9-]{36}$/.test(sendId)))return fail('Invalid send ID.');
   const kind=b.kind==='gif'?'gif':'text',text=trim(b.text,255),replyToId=Number(b.replyToId)||null;
   let gif='',payloadHash=null;
   if(kind==='gif'){
    try{const u=new URL(String(b.gifUrl||''));if(u.protocol!=='https:'||u.href.length>500)throw 0;gif=u.href}
    catch{return fail('GIF URL must be a valid HTTPS link under 500 characters.')}
   }
   if(sendId!==null){
    payloadHash=await digest(JSON.stringify([kind,text,gif,replyToId]));
    const receipt=await findSendReceipt(db,id,v,sendId);
    if(receipt)return replayMessage(receipt,payloadHash,v);
   }
   if(await db.prepare('SELECT 1 FROM muted WHERE room_id=? AND visitor_id=?').bind(id,v).first())return fail('You are muted in this room. You can still read messages.',403);
   const clientIp=request.headers.get('CF-Connecting-IP')||v;
   if(!await consumeRateLimit(db,'message_send_room_visitor',`${id}:${v}`,30,60*1000,id))return json({error:'You are sending messages too quickly. Please wait a minute and try again.'},429);
   if(!await consumeRateLimit(db,'message_send_room_ip',`${id}:${clientIp}`,90,60*1000,id))return json({error:'Too many messages from this network in this room. Please wait a minute and try again.'},429);
   if(kind==='text'&&!text)return fail('Message cannot be empty.');
   if(replyToId){
    const parent=await db.prepare("SELECT id FROM messages WHERE id=? AND room_id=? AND kind!='event'").bind(replyToId,id).first();
    if(!parent)return fail('Reply target not found.',404);
   }
   const messageStamp=now();
   const columns='room_id,sender_id,display_name,kind,text,gif_url,created_at,reply_to_id';
   const values=[id,v,m.display_name,kind,text,gif,messageStamp,replyToId];
   let inserted;
   if(sendId===null){
    inserted=await db.prepare(`INSERT INTO messages(${columns}) VALUES(?,?,?,?,?,?,?,?)`).bind(...values).run();
   }else{
    [inserted]=await db.batch([
     db.prepare(`INSERT INTO messages(${columns}) SELECT ?,?,?,?,?,?,?,?
      WHERE NOT EXISTS (SELECT 1 FROM message_send_receipts WHERE room_id=? AND sender_id=? AND client_send_id=?)`)
      .bind(...values,id,v,sendId),
     db.prepare(`INSERT INTO message_send_receipts(room_id,sender_id,client_send_id,payload_hash,message_id)
      SELECT ?,?,?,?,last_insert_rowid() WHERE changes()=1`).bind(id,v,sendId,payloadHash)
    ]);
    if(!inserted.meta?.changes){
     const receipt=await findSendReceipt(db,id,v,sendId);
     return receipt?replayMessage(receipt,payloadHash,v):fail('Room expired during send.',404);
    }
   }
   const messageId=inserted.meta?.last_row_id;
   await queueRoomPush(context,sendRoomPush(db,env,id,messageId));
   const adminTagged=kind==='text'&&/(^|\s)@admin\b/i.test(text);
   if(adminTagged){await activity(db,id,`${m.display_name} tagged @admin`);await roomEvent(db,id,`${m.display_name} tagged @admin - room admins, please review`)}
   const creatorTagged=kind==='text'&&/(^|\s)@creator\b/i.test(text);
   const creatorAlert=creatorTagged?await sendCreatorTelegram(db,env,request,id,room,m.display_name,text):'none';
   return json({ok:true,creatorAlert,message:{id:messageId,senderId:v,isMine:true,displayName:m.display_name,
    kind,text,gifUrl:gif,createdAt:messageStamp,replyToId,role:'member',reactions:[]}},201);
  }
  if(path.length===4&&path[2]==='messages'&&method==='PATCH'){
   const v=visitor(request),m=await member(db,request,id),account=await currentAccount(db,request);if(!m)return fail('Join this room first.',403);if(await db.prepare('SELECT 1 FROM muted WHERE room_id=? AND visitor_id=?').bind(id,v).first())return fail('You are muted in this room. You can still read messages.',403);const mid=Number(path[3]),row=await db.prepare('SELECT m.sender_id,m.kind,ba.account_id AS sender_account_id FROM messages m LEFT JOIN browser_accounts ba ON ba.visitor_id=m.sender_id WHERE m.id=? AND m.room_id=?').bind(mid,id).first();if(!row||row.kind==='event')return fail('Message not found.',404);if(row.sender_id!==v&&!(account&&row.sender_account_id===account.id))return fail('You can edit only your own messages.',403);const b=await request.json(),text=trim(b.text,255);if(!text)return fail('Message cannot be empty.');await db.prepare("UPDATE messages SET text=?,edited_at=? WHERE id=? AND room_id=?").bind(text,now(),mid,id).run();return json({ok:true});
  }
  if(path.length===4&&path[2]==='messages'&&method==='DELETE'){
   const mid=Number(path[3]);
   if(master){
    // Both statements are scoped to this room. A repeat delete creates no audit entry.
    const [,removed]=await db.batch([
     db.prepare('INSERT INTO master_activity(room_id,text,created_at) SELECT room_id,?,? FROM messages WHERE id=? AND room_id=?')
      .bind(`Deleted message #${mid}`,now(),mid,id),
     db.prepare('DELETE FROM messages WHERE id=? AND room_id=?').bind(mid,id)
    ]);
    return removed.meta.changes?json({ok:true}):fail('Message not found.',404);
   }
   const v=visitor(request),m=await member(db,request,id),account=await currentAccount(db,request);
   if(!m)return fail('Join this room first.',403);
   const row=await db.prepare('SELECT m.sender_id,m.kind,ba.account_id AS sender_account_id FROM messages m LEFT JOIN browser_accounts ba ON ba.visitor_id=m.sender_id WHERE m.id=? AND m.room_id=?').bind(mid,id).first();
   if(!row)return fail('Message not found.',404);
   if(row.sender_id!==v&&!(account&&row.sender_account_id===account.id)&&!await admin(db,request,id,env))return fail('You can delete only your own messages.',403);
   await db.prepare('DELETE FROM messages WHERE id=? AND room_id=?').bind(mid,id).run();
   await activity(db,id,`${m.display_name} deleted a message`);
   return json({ok:true});
  }
  if(path.length===5&&path[2]==='messages'&&path[4]==='reactions'&&method==='POST'){
   const v=visitor(request),m=await member(db,request,id);if(!m)return fail('Join this room first.',403);if(await db.prepare('SELECT 1 FROM muted WHERE room_id=? AND visitor_id=?').bind(id,v).first())return fail('You are muted in this room. You can still read messages.',403);const mid=Number(path[3]),b=await request.json(),emoji=String(b.emoji||'');if(!['👍','❤️','😂','😮','😢','🎉'].includes(emoji))return fail('Unsupported reaction.');const exists=await db.prepare('SELECT 1 FROM messages WHERE id=? AND room_id=? AND kind!=\'event\'').bind(mid,id).first();if(!exists)return fail('Message not found.',404);const current=await db.prepare('SELECT 1 FROM message_reactions WHERE message_id=? AND visitor_id=? AND emoji=?').bind(mid,v,emoji).first();if(current)await db.prepare('DELETE FROM message_reactions WHERE message_id=? AND visitor_id=? AND emoji=?').bind(mid,v,emoji).run();else await db.prepare('INSERT INTO message_reactions(room_id,message_id,visitor_id,emoji,created_at) VALUES(?,?,?,?,?)').bind(id,mid,v,emoji,now()).run();return json({ok:true});
  }
  if(path.length===3&&path[2]==='typing'&&method==='GET'){const v=visitor(request),m=await member(db,request,id);if(!m)return fail('Join this room first.',403);const rows=await db.prepare('SELECT display_name FROM typing WHERE room_id=? AND visitor_id!=? AND updated_at>? ORDER BY updated_at DESC LIMIT 5').bind(id,v,now()-8000).all();return json({typing:(rows.results||[]).map(x=>x.display_name)});}
  if(path.length===3&&path[2]==='typing'&&method==='POST'){
   const v=visitor(request),m=await member(db,request,id);if(!m)return fail('Join this room first.',403);const b=await request.json();if(b.typing)await db.prepare('INSERT OR REPLACE INTO typing(room_id,visitor_id,display_name,updated_at) VALUES(?,?,?,?)').bind(id,v,m.display_name,now()).run();else await db.prepare('DELETE FROM typing WHERE room_id=? AND visitor_id=?').bind(id,v).run();const rows=await db.prepare('SELECT display_name FROM typing WHERE room_id=? AND visitor_id!=? AND updated_at>? ORDER BY updated_at DESC LIMIT 5').bind(id,v,now()-8000).all();return json({typing:(rows.results||[]).map(x=>x.display_name)});
  }
  if(path.length===3&&path[2]==='settings'&&method==='PATCH'){
   if(!await admin(db,request,id,env))return fail('Only the room admin can change settings.',403);
   const actor=await member(db,request,id),b=await request.json(),mins=Number(b.expiresMinutes);
   const account=await currentAccount(db,request);
   const isYourRoom=room.creator_id===visitor(request)||!!account&&room.creator_account_id===account.id;
   const notices=[],values=[];
   // Older clients always send a combined checkbox, even for admin-only edits.
   if(isYourRoom && typeof b.showJoinLeave==='boolean' && !('showJoinNotices' in b || 'showLeaveNotices' in b)
      && b.showJoinLeave!==safeRoom(room).showJoinLeave){
    if('show_join_notices' in room)b.showJoinNotices=b.showLeaveNotices=b.showJoinLeave;
    else if('show_join_leave' in room){
     notices.push('show_join_leave=?');
     values.push(Number(b.showJoinLeave));
    }
   }
   for(const [field,column] of [['showJoinNotices','show_join_notices'],['showLeaveNotices','show_leave_notices']]){
    if(!Object.hasOwn(b,field))continue;
    if(!isYourRoom)return fail('Only the room owner can change chat notices.',403);
    if(typeof b[field]!=='boolean')return fail('Chat notices must be on or off.');
    if(!(column in room))return fail('Room notice settings need a database update.',503);
    notices.push(column+'=?');
    values.push(Number(b[field]));
   }
   if(!Number.isInteger(mins)||mins<1||mins>43200)return fail('Expiry must be from 1 minute to 30 days.');
   const newName=trim(b.name,48)||room.name;
   if(newName.toLowerCase()!==room.name.toLowerCase()&&await db.prepare('SELECT 1 FROM rooms WHERE id<>? AND name=? COLLATE NOCASE AND expires_at>? LIMIT 1').bind(id,newName,now()).first())return fail('That room name is already taken.',409);
   const extra=notices.length?', '+notices.join(', '):'';
   await db.prepare(`UPDATE rooms SET name=?,description=?,rules=?,expires_at=?${extra} WHERE id=?`)
    .bind(newName,trim(b.description,180),trim(b.rules,500),now()+mins*60000,...values,id).run();
   await logAdminAction(`${actor?.display_name||'An admin'} updated room settings`);
   return json({room:{...await publicRoom(db,id),isYourRoom}});
  }
  if(path.length===3&&path[2]==='password'&&method==='PUT'){
   if(!await admin(db,request,id,env))return fail('Only the room admin can change the password.',403);const actor=await member(db,request,id),b=await request.json(),p=trim(b.password,64);if(p&&p.length<8)return fail('Room passwords must be at least 8 characters.');const salt=p?code(16):null,hash=p?await passwordHash(p,salt):null;await db.prepare('UPDATE rooms SET password_salt=?,password_hash=? WHERE id=?').bind(salt,hash,id).run();await logAdminAction(`${actor?.display_name||'An admin'} ${p?'changed':'removed'} the room password`);return json({ok:true});
  }
  if(path.length===3&&path[2]==='block'&&method==='POST'){
   if(!await admin(db,request,id,env))return fail('Only the room admin can block members.',403);const actor=await member(db,request,id),b=await request.json(),target=String(b.targetId||'');if(!target)return fail('Choose a member to block.');if(target===visitor(request))return fail('You cannot block yourself.',400);if(await isRoomCreatorTarget(db,room,target))return fail('The room creator cannot be blocked.',403);const blocked=await db.prepare('SELECT display_name FROM members WHERE room_id=? AND visitor_id=?').bind(id,target).first();await db.batch([db.prepare('INSERT OR IGNORE INTO blocked(room_id,visitor_id,created_at) VALUES(?,?,?)').bind(id,target,now()),db.prepare('DELETE FROM members WHERE room_id=? AND visitor_id=?').bind(id,target),db.prepare('DELETE FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,target),db.prepare('DELETE FROM typing WHERE room_id=? AND visitor_id=?').bind(id,target)]);await logAdminAction(`${actor?.display_name||'An admin'} blocked ${blocked?.display_name||'a member'}`);return json({ok:true});
  }
  if(path.length===4&&path[2]==='blocked'&&method==='DELETE'){
   if(!await admin(db,request,id,env))return fail('Only the room admin can unblock members.',403);await db.prepare('DELETE FROM blocked WHERE room_id=? AND visitor_id=?').bind(id,path[3]).run();await logAdminAction('An admin unblocked a browser identity');return json({ok:true});
  }
  if(path.length===3&&path[2]==='admins'&&method==='POST'){
   if(!await admin(db,request,id,env))return fail('Only the room admin can nominate admins.',403);const b=await request.json(),target=String(b.targetId||''),m=await db.prepare('SELECT display_name FROM members WHERE room_id=? AND visitor_id=?').bind(id,target).first();if(!m)return fail('That member is no longer in the room.');const key=code(8);await db.prepare('INSERT OR REPLACE INTO room_admins(room_id,visitor_id,key_hash) VALUES(?,?,?)').bind(id,target,await digest(key)).run();await logAdminAction(`${m.display_name} was made an admin`);return json({adminKey:key,displayName:m.display_name});
  }
  if(path.length===4&&path[2]==='admins'&&method==='DELETE'){
   if(!await admin(db,request,id,env))return fail('Only a room admin can change admin roles.',403);const target=decodeURIComponent(path[3]);if(target===room.creator_id)return fail('The room creator cannot be demoted.',400);const row=await db.prepare('SELECT display_name FROM members WHERE room_id=? AND visitor_id=?').bind(id,target).first();if(!row)return fail('That member is no longer in the room.');const assigned=await db.prepare('SELECT 1 FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,target).first();if(!assigned)return fail('That member is not an admin.');const count=await db.prepare("SELECT COUNT(*) n FROM room_admins WHERE room_id=? AND visitor_id NOT IN ('__invite_token__','__admin_key__') AND substr(visitor_id,1,17)!='__invite_guest__:' AND substr(visitor_id,1,16)!='__member_only__:'").bind(id).first();if((count?.n||0)<=1)return fail('The last room admin cannot be demoted.',400);await db.prepare('DELETE FROM room_admins WHERE room_id=? AND visitor_id=?').bind(id,target).run();await logAdminAction(`${row.display_name} was demoted from admin`);return json({ok:true});
  }
  if(path.length===3&&path[2]==='mute'&&method==='POST'){
   if(!await admin(db,request,id,env))return fail('Only the room admin can mute members.',403);const b=await request.json(),target=String(b.targetId||'');if(!target)return fail('Choose a member.');if(await isRoomCreatorTarget(db,room,target))return fail('The room creator cannot be muted.',403);const m=await db.prepare('SELECT display_name FROM members WHERE room_id=? AND visitor_id=?').bind(id,target).first();if(!m)return fail('That member is not in the room.');await db.prepare('INSERT OR IGNORE INTO muted(room_id,visitor_id,created_at) VALUES(?,?,?)').bind(id,target,now()).run();await logAdminAction(`${m.display_name} was muted`);return json({ok:true});
  }
  if(path.length===3&&path[2]==='unmute'&&method==='POST'){
   if(!await admin(db,request,id,env))return fail('Only the room admin can unmute members.',403);const b=await request.json(),target=String(b.targetId||'');await db.prepare('DELETE FROM muted WHERE room_id=? AND visitor_id=?').bind(id,target).run();const m=await db.prepare('SELECT display_name FROM members WHERE room_id=? AND visitor_id=?').bind(id,target).first();await logAdminAction(`${m?.display_name||'A member'} was unmuted`);return json({ok:true});
  }
  if(path.length===2&&method==='DELETE'){
   const owner=await db.prepare('SELECT creator_id,creator_account_id FROM rooms WHERE id=?').bind(id).first(),account=await currentAccount(db,request),key=request.headers.get('X-Admin-Key')||'';
   const isCreator=owner?.creator_id===visitor(request)||(!!account&&owner?.creator_account_id===account.id)||await hasPrimaryKey(db,id,key);
   if(!master&&(!isCreator||!await admin(db,request,id,env)))return fail('Only the room creator or the master admin can delete this room.',403);
   await db.prepare('DELETE FROM rooms WHERE id=?').bind(id).run();return json({ok:true});
  }
  return fail('Not found.',404);
 }catch(e){console.error('API request failed',e);return fail('An unexpected server error occurred. Please try again.',500)}
}


// Server-issued, signed browser identity. Client-supplied X-Visitor-Id is overwritten
// before any endpoint runs, so public member IDs cannot be used to impersonate users.
async function sessionSignature(id, secret) {
 const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(secret), {name:'HMAC',hash:'SHA-256'}, false, ['sign']);
 const bytes = new Uint8Array(await crypto.subtle.sign('HMAC', key, new TextEncoder().encode(id)));
 return [...bytes].map(x=>x.toString(16).padStart(2,'0')).join('');
}
async function sessionVisitor(request, secret) {
 const cookie = (request.headers.get('Cookie') || '').split(';').map(v=>v.trim()).find(v=>v.startsWith('__Host-husky-session='));
 if (!cookie) return null;
 const token = cookie.slice('__Host-husky-session='.length);
 const dot = token.lastIndexOf('.');
 if (dot < 1) return null;
 const id = token.slice(0,dot), supplied = token.slice(dot+1);
 if (!/^[0-9a-f-]{36}$/i.test(id) || !/^[0-9a-f]{64}$/i.test(supplied)) return null;
 const expected = await sessionSignature(id, secret);
 return constantTimeEqual(supplied, expected) ? id : null;
}
export async function onRequest(context) {
 const {request,env}=context;
 const measureRoomOpen=request.method==='POST'&&request.headers.get('X-Husky-Room-Timing')==='1'
  && /^\/api\/rooms\/[A-Z0-9]{6}\/join$/.test(new URL(request.url).pathname);
 const started=measureRoomOpen?performance.now():0;
 if (!env.SESSION_SECRET || String(env.SESSION_SECRET).length < 32) {
  return fail('Server setup incomplete: add a SESSION_SECRET with at least 32 characters in Cloudflare Pages secrets.',503);
 }
 const id = await sessionVisitor(request, String(env.SESSION_SECRET)) || crypto.randomUUID();
 const signature = await sessionSignature(id, String(env.SESSION_SECRET));
 const headers = new Headers(request.headers);
 headers.set('X-Visitor-Id', id);
 const trustedRequest = new Request(request, {headers});
 const response = await handleRequest({request:trustedRequest,env,context});
 if(response.status===101)return response;
 if(response.ok&&env.REALTIME&&env.REALTIME_PUBLISH_SECRET&&['POST','PATCH','PUT','DELETE'].includes(request.method)){
  const parts=new URL(request.url).pathname.split('/').filter(Boolean).slice(1),targets=[];
  if(parts[0]==='rooms'&&parts[1])targets.push(parts[1].toUpperCase());
  if(parts[0]==='rooms'&&(!parts[1]||(request.method==='DELETE'&&parts.length===2)||['join','leave','settings','block','unblock','admins','blocked'].includes(parts[2])))targets.push('__global__');
   // Telegram inserts messages directly into D1, so derive the target room from the update and publish an invalidation too.
   if(parts[0]==='telegram-webhook'&&request.method==='POST'){try{const update=await request.clone().json(),message=update?.message,text=String(message?.text||'').trim(),command=text.match(/^\/reply(?:@\w+)?\s+([A-Z0-9]{6})\s+/i),original=String(message?.reply_to_message?.text||''),alertMatch=original.match(/^@creator mention in [\s\S]*?\(([A-Z0-9]{6})\)\s+From:/i);let roomId=(command?.[1]||alertMatch?.[1]||'').toUpperCase();if(!roomId&&text&&!text.startsWith('/')&&!message?.reply_to_message&&env.DB){const db=env.DB.withSession('first-primary'),recent=await db.prepare("SELECT a.room_id AS id FROM activity a JOIN rooms r ON r.id=a.room_id WHERE a.text='@creator Telegram alert sent' AND a.created_at>? AND r.expires_at>? ORDER BY a.created_at DESC LIMIT 1").bind(now()-86400000,now()).first();roomId=recent?.id||''}if(roomId)targets.push(roomId)}catch(error){console.error('Could not determine Telegram reply room for realtime publish',error)}}
  const publish=Promise.all(targets.map(async roomId=>{try{const stub=env.REALTIME.get(env.REALTIME.idFromName(roomId));await stub.fetch('https://realtime/publish',{method:'POST',headers:{'content-type':'application/json','x-husky-publish-secret':String(env.REALTIME_PUBLISH_SECRET)},body:JSON.stringify({type:'invalidate',roomId})})}catch(error){console.error('Realtime publish failed',error)}}));
  const joiningRoom=request.method==='POST'&&parts.length===3&&parts[0]==='rooms'&&parts[2]==='join';
  if(joiningRoom&&typeof context.waitUntil==='function')context.waitUntil(publish);
  else await publish;
 }
 const responseHeaders = new Headers(response.headers);
 if(measureRoomOpen)responseHeaders.set('Server-Timing',`husky-room;dur=${Math.round(performance.now()-started)}`);
 responseHeaders.set('X-Husky-Visitor-Id', id);
 responseHeaders.append('Set-Cookie', `__Host-husky-session=${id}.${signature}; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=2592000`);
 return new Response(response.body, {status:response.status,statusText:response.statusText,headers:responseHeaders});
}
