import { readFileSync } from 'node:fs';
import { createContext, runInContext } from 'node:vm';
import test from 'node:test';
import assert from 'node:assert/strict';

const source = readFileSync(new URL('../app.js', import.meta.url), 'utf8');

function setup(names, bindings) {
  const fields = new Map();
  const context = createContext({
    $(id) {
      if (!fields.has(id)) fields.set(id, { value: '', hidden: false });
      return fields.get(id);
    },
    alert: assert.fail,
    ...bindings
  });
  for (const name of names) {
    const start = source.indexOf(`function ${name}(`);
    assert.ok(start >= 0);
    const declaration = source.slice(start - (source.slice(start - 6, start) === 'async ' ? 6 : 0));
    const firstLine = declaration.slice(0, declaration.indexOf('\n'));
    const text = firstLine.endsWith('}') ? firstLine : declaration.slice(0, declaration.indexOf('\n}\n') + 2);
    runInContext(text, context);
  }
  return context;
}

test('a stale room refresh cannot overwrite a new room or block its refresh', async () => {
  const pending = new Map();
  const c = setup(['syncRoom'], {
    activeRoom: { id: 'room-a' }, roomView: 1, activeMember: { role: 'member' },
    deletingRoom: false, roomSync: null,
    api(path) {
      if (path.endsWith('/typing')) return Promise.resolve({ typing: [] });
      return new Promise(resolve => pending.set(path, resolve));
    },
    updateRoom(room) { c.activeRoom = room; },
    renderChat() {}, renderMembers() {}
  });
  const first = c.syncRoom();
  c.roomView++;
  c.roomSync = null;
  c.activeRoom = { id: 'room-b' };
  const second = c.syncRoom();
  pending.get('rooms/room-a')({ room: { id: 'room-a' }, member: { role: 'member' } });
  await first;
  assert.equal(c.activeRoom.id, 'room-b');
  assert.notEqual(c.roomSync, null);
  pending.get('rooms/room-b')({ room: { id: 'room-b' }, member: { role: 'member' } });
  await second;
  assert.equal(c.activeRoom.id, 'room-b');
  assert.equal(c.roomSync, null);
});

test('duplicate sends are suppressed and the next draft survives', async () => {
  let count = 0;
  let finish;
  const c = setup(['sendMessage'], {
    activeRoom: { id: 'room-a' }, roomView: 1, sendPending: false,
    roomDrafts: new Map(), draftRevision: 1, replyToMessageId: null,
    api() {
      count++;
      return new Promise(resolve => { finish = resolve; });
    },
    syncRoom() {}
  });
  c.$('message-input').value = 'First message';
  const send = c.sendMessage();
  await c.sendMessage();
  c.$('message-input').value = 'Next draft';
  c.draftRevision++;
  finish({});
  await send;
  assert.equal(count, 1);
  assert.equal(c.$('message-input').value, 'Next draft');
  assert.equal(c.sendPending, false);
});

test('closing a socket before its first open schedules a reconnect', () => {
  let retries = 0;
  const c = setup(['connectLive'], {
    globalSocket: null, liveSocket: null, roomView: 1, globalReconnectTimer: null,
    location: { protocol: 'https:', host: 'example.test' },
    navigator: { onLine: true }, document: { hidden: false },
    WebSocket: class {},
    setTimeout() { return ++retries; }
  });
  c.connectLive('', true, 0);
  c.globalSocket.onclose();
  assert.equal(retries, 1);
});

test('chat styles preserve literal text and escape markup; initials use first and last words',()=>{
  const c=setup(['formattedMessage','senderBadge'],{});
  runInContext(source.split('\n').find(line=>line.startsWith('const esc =')),c);
  assert.equal(c.formattedMessage('**Hi** *there* ***both***'),'<strong>Hi</strong> <em>there</em> <strong><em>both</em></strong>');
  assert.equal(c.formattedMessage('**<img>**'),'<strong>&lt;img&gt;</strong>');
  assert.equal(c.formattedMessage('a * b'),'a * b');
  assert.match(c.senderBadge('Rahul Kumar'),/>RK<\/span>/);
  assert.match(c.senderBadge('rahul'),/>RA<\/span>/);
  assert.match(c.senderBadge('李 雷'),/>李雷<\/span>/);
});

test('web Google sign-in offers retry when unavailable and renders on recovery', async()=>{
  const slot={replaceChildren(...items){this.items=items}};
  const id={initialize(config){this.config=config},renderButton(target){this.target=target}};
  const c=setup(['openGoogleLogin'],{
    $:()=>slot,document:{createElement:()=>({setAttribute(){}})},
    window:{google:{accounts:{id}}},google:{accounts:{id}},
    api:async()=>{throw new Error('Not found')}
  });
  await c.openGoogleLogin();
  assert.match(slot.items[1].textContent,/unavailable/);
  c.api=async()=>({enabled:false});
  await slot.items[0].onclick();
  assert.match(slot.items[1].textContent,/password/);
  c.api=async()=>({enabled:true,clientId:'client',issued:123,nonce:'challenge'});
  await slot.items[0].onclick();
  assert.equal(id.target,slot);
  assert.equal(id.config.client_id,'client');
  assert.equal(slot.items.length,0);
});

test('room and master activity display both timestamp formats in local time',()=>{
  const c=setup(['formatActivityDate','renderActivity'],{esc:String});
  const time=new Date(2026,11,20,21,45).getTime();
  for(const row of [{createdAt:time},{created_at:time},{createdAt:String(time)}]){
    assert.match(c.formatActivityDate(row),/20 Dec 2026.*9:45.*pm/i);
    c.renderActivity([row]);
    assert.doesNotMatch(c.$('activity-log').innerHTML,/Invalid Date|Time unavailable/);
  }
  for(const row of [{},{createdAt:'bad'}])assert.equal(c.formatActivityDate(row),'Time unavailable');
  assert.equal((source.match(/esc\(formatActivityDate\(a\)\)/g)||[]).length,3);
});
