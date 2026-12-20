import test from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { sendRoomPush, mentionsName } from '../lib/push.js';
import { purgeRetention } from '../retention-worker.js';
import { pickRoomName } from '../lib/room-names.js';
import { onRequest } from '../functions/api/[[path]].js';

let DatabaseSync = null;
try {
  ({ DatabaseSync } = await import('node:sqlite'));
} catch {
  // Local runs on Node versions before 22.5 lack node:sqlite.
}

const secret = 'test-only-session-secret-at-least-32-characters';

test('runtime: missing SESSION_SECRET fails closed before handling requests', async () => {
  const response = await onRequest({
    request: new Request('https://example.test/api/account'),
    env: {}
  });
  assert.equal(response.status, 503);
  assert.match((await response.json()).error, /Server setup incomplete/);
  assert.equal(response.headers.get('set-cookie'), null);
});

test('runtime: valid configuration issues a signed HttpOnly Secure session cookie', async () => {
  const response = await onRequest({
    request: new Request('https://example.test/api/account', {
      headers: { 'X-Visitor-Id': 'attacker-controlled-id' }
    }),
    env: { SESSION_SECRET: secret }
  });
  // The DB binding is intentionally absent: this checks the real handler's fail-closed path.
  assert.equal(response.status, 503);
  const cookie = response.headers.get('set-cookie') || '';
  assert.match(cookie, /__Host-husky-session=[0-9a-f-]{36}\.[0-9a-f]{64}/);
  assert.match(cookie, /HttpOnly/);
  assert.match(cookie, /Secure/);
  assert.match(cookie, /SameSite=Lax/);
  const issuedId = response.headers.get('X-Husky-Visitor-Id');
  assert.ok(issuedId);
  assert.notEqual(issuedId, 'attacker-controlled-id');
});

test('runtime: malformed session cookie is replaced with a fresh signed identity', async () => {
  const response = await onRequest({
    request: new Request('https://example.test/api/account', {
      headers: { Cookie: '__Host-husky-session=not-a-valid-session' }
    }),
    env: { SESSION_SECRET: secret }
  });
  assert.equal(response.status, 503);
  assert.match(response.headers.get('set-cookie') || '', /__Host-husky-session=[0-9a-f-]{36}\.[0-9a-f]{64}/);
  assert.notEqual(response.headers.get('X-Husky-Visitor-Id'), 'not-a-valid-session');
});


function createTestDb() {
  const sqlite = new DatabaseSync(':memory:');
  sqlite.exec('PRAGMA foreign_keys = ON;');
  const migrationsDir = new URL('../migrations/', import.meta.url);
  for (const file of readdirSync(migrationsDir).filter(f => f.endsWith('.sql')).sort()) {
    let sql = readFileSync(new URL(file, migrationsDir), 'utf8');
    if (file === '0002_room_admin_tools.sql') {
      // Fresh databases already have creator_id in the initial migration.
      sql = sql.replace('ALTER TABLE rooms ADD COLUMN creator_id TEXT;', '');
    }
    sqlite.exec(sql);
  }
  const wrap = {
    withSession() { return wrap; },
    prepare(sql) {
      const stmt = sqlite.prepare(sql);
      let bound = [];
      const boundApi = {
        bind(...args) { bound = args; return boundApi; },
        async first() { return stmt.get(...bound) ?? null; },
        async all() { return { results: stmt.all(...bound) }; },
        run() {
          const info = stmt.run(...bound);
          return { meta: { changes: Number(info.changes || 0), last_row_id: Number(info.lastInsertRowid || 0) } };
        }
      };
      return boundApi;
    },
    async batch(statements) {
      sqlite.exec('BEGIN');
      try {
        const results = statements.map(statement => statement.run());
        sqlite.exec('COMMIT');
        return results;
      } catch (error) {
        sqlite.exec('ROLLBACK');
        throw error;
      }
    }
  };
  return wrap;
}

function cookieHeader(res) {
  const raw = res.headers.get('set-cookie') || '';
  return raw.split(';')[0];
}

test('runtime: deletion archives chat and registrations, then purges due records except holds', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const now = Date.now();
  await DB.prepare(`INSERT INTO accounts(id,username,email,password_salt,password_hash,created_at)
    VALUES(?,?,?,?,?,?)`).bind('account', 'Example', 'test@example.test', 'salt', 'hash', now).run();
  await DB.prepare('INSERT INTO browser_accounts(visitor_id,account_id,linked_at) VALUES(?,?,?)')
    .bind('visitor', 'account', now).run();
  await DB.prepare(`INSERT INTO rooms(id,name,creator_name,creator_id,created_at,expires_at,creator_account_id)
    VALUES(?,?,?,?,?,?,?)`).bind('ROOM42', 'Expiry test', 'Example', 'visitor', now, now - 1, 'account').run();
  const insert = DB.prepare(`INSERT INTO messages(room_id,sender_id,display_name,kind,text,created_at)
    VALUES('ROOM42','visitor','Example',?,?,?)`);
  for (const [kind, text] of [['text', 'Moderation removal'], ['text', 'Expired room'], ['event', 'Joined room']]) {
    await insert.bind(kind, text, now).run();
  }
  await DB.prepare("DELETE FROM messages WHERE text='Moderation removal'").bind().run();
  // Use the real API's expiry cleanup to exercise the room-to-message cascade.
  const list = await onRequest({
    request: new Request('https://example.test/api/rooms'), env: { SESSION_SECRET: secret, DB }
  });
  assert.equal(list.status, 200);
  assert.equal((await list.json()).stats.rooms, 0);
  await DB.prepare("DELETE FROM accounts WHERE id='account'").bind().run();
  assert.equal((await DB.prepare('SELECT COUNT(*) AS n FROM browser_accounts').bind().first()).n, 0);

  const archived = (await DB.prepare('SELECT * FROM retained_messages ORDER BY message_id').bind().all()).results;
  assert.deepEqual(archived.map(row => row.text), ['Moderation removal', 'Expired room']);
  const registration = await DB.prepare('SELECT * FROM retained_registrations').bind().first();
  assert.deepEqual(Object.keys(registration).sort(),
    ['account_id', 'archived_at', 'email', 'hold_reference', 'registered_at', 'retain_until', 'username']);
  assert.equal(registration.email, 'test@example.test');
  for (const row of [...archived, registration]) {
    assert.ok(row.retain_until >= row.archived_at + 365 * 86400000);
  }
  await DB.prepare('UPDATE retained_messages SET hold_reference=? WHERE message_id=?')
    .bind('case-1', archived[0].message_id).run();
  await purgeRetention(DB, now);
  assert.equal((await DB.prepare('SELECT COUNT(*) AS n FROM retained_messages').bind().first()).n, 2);
  await purgeRetention(DB, Math.max(...archived.map(row => row.retain_until), registration.retain_until));
  assert.equal((await DB.prepare('SELECT COUNT(*) AS n FROM retained_registrations').bind().first()).n, 0);
  assert.deepEqual((await DB.prepare('SELECT text FROM retained_messages').bind().all()).results.map(row => row.text),
    ['Moderation removal']);
});

test('generated names exhaust each shorter pattern before moving to the next', () => {
  const taken = new Set();
  const tiers = [
    [/^[a-z]{3}_[a-z]{3}$/, 18 * 25],
    [/^[a-z]{4}_[a-z]{3}$/, 33 * 25],
    [/^[a-z]{4}_[a-z]{4}$/, 33 * 37]
  ];
  for (const [pattern, capacity] of tiers) {
    for (let i = 0; i < capacity; i++) {
      const name = pickRoomName(taken);
      assert.match(name, pattern);
      assert.ok(!taken.has(name));
      taken.add(name);
    }
  }
  assert.match(pickRoomName(taken), /^[a-z]{4}_[a-z]{4}_[a-z0-9]+$/);
});

test('runtime: guest names and generated replacements are unique and reserved by room', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const env = { SESSION_SECRET: secret, DB };
  const send = (path, body, cookie, method = 'POST') => onRequest({
    request: new Request(`https://example.test/api/${path}`, {
      method, headers: { 'content-type': 'application/json', ...(cookie ? { Cookie: cookie } : {}) },
      body: JSON.stringify(body)
    }),
    env
  });
  const created = await send('rooms', { name: 'Names room', expiresMinutes: 60 });
  assert.equal(created.status, 201);
  const room = await created.json();
  assert.match(room.creatorName, /^[a-z]{3}_[a-z]{3}$/);
  const path = `rooms/${room.room.id}`;
  const joined = await send(path + '/join', { anonymous: true });
  assert.equal(joined.status, 200);
  const guestCookie = cookieHeader(joined);
  const first = (await joined.json()).member.displayName;
  assert.match(first, /^[a-z]{3}_[a-z]{3}$/);
  assert.notEqual(first, room.creatorName);
  const renamed = await send(path + '/username', { generate: true }, guestCookie, 'PATCH');
  assert.equal(renamed.status, 200);
  const next = (await renamed.json()).displayName;
  assert.match(next, /^[a-z]{3}_[a-z]{3}$/);
  assert.notEqual(next, first);
  assert.notEqual(next, room.creatorName);
  assert.equal((await send(path + '/join', { displayName: first.toUpperCase() })).status, 409);
  const rejoined = await send(path + '/join', { anonymous: true }, guestCookie);
  assert.equal((await rejoined.json()).member.displayName, next);
});

test('runtime: guests can have five active rooms and can create more after signing up', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const env = { SESSION_SECRET: secret, DB };
  const session = await onRequest({ request: new Request('https://example.test/api/account'), env });
  const Cookie = cookieHeader(session);
  const post = (path, body) => onRequest({
    request: new Request(`https://example.test/api/${path}`, {
      method: 'POST',
      headers: { Cookie, 'content-type': 'application/json' },
      body: JSON.stringify(body)
    }),
    env
  });
  const create = name => post('rooms', { name, expiresMinutes: 60 });
  const rooms = [];
  for (let i = 0; i < 5; i++) {
    const response = await create(`Guest room ${i}`);
    assert.equal(response.status, 201);
    rooms.push((await response.json()).room.id);
  }
  const blocked = await create('Guest room six');
  assert.equal(blocked.status, 403);
  assert.equal((await blocked.json()).code, 'guest_room_limit');

  await DB.prepare('UPDATE rooms SET expires_at=? WHERE id=?').bind(Date.now() - 1, rooms[0]).run();
  await DB.prepare('UPDATE api_rate_limits SET created_at=0').run();
  assert.equal((await create('Replacement room')).status, 201);

  const signup = await post('account/signup', {
    username: 'NewHost', email: 'newhost@example.test', password: 'password123'
  });
  assert.ok(signup.ok);
  assert.equal((await create('Signed-in room six')).status, 201);
});

test('runtime: older messages use room-scoped pages and preserve reactions', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const env = { SESSION_SECRET: secret, DB };
  const created = await onRequest({
    request: new Request('https://example.test/api/rooms', {
      method: 'POST', headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ name: 'History room', expiresMinutes: 60 })
    }),
    env
  });
  assert.equal(created.status, 201);
  const cookie = cookieHeader(created);
  const { room } = await created.json();
  const visitor = created.headers.get('X-Husky-Visitor-Id');
  const insert = DB.prepare(`INSERT INTO messages(room_id,sender_id,display_name,kind,text,created_at)
    VALUES(?,?,?,'text',?,?)`);
  for (let i = 0; i < 151; i++) {
    await insert.bind(room.id, visitor, 'Host', `Message ${i}`, Date.now()).run();
  }
  const old = await DB.prepare('SELECT id FROM messages WHERE room_id=? AND text=?').bind(room.id, 'Message 0').first();
  await DB.prepare('INSERT INTO message_reactions(room_id,message_id,visitor_id,emoji,created_at) VALUES(?,?,?,?,?)')
    .bind(room.id, old.id, visitor, '👍', Date.now()).run();
  const get = (suffix = '', headers = { Cookie: cookie }) => onRequest({
    request: new Request(`https://example.test/api/rooms/${room.id}${suffix}`, { headers }), env
  });
  const recent = await (await get()).json();
  assert.equal(recent.messages.length, 150);
  assert.equal(recent.olderBefore, recent.messages[0].id);
  const older = await (await get(`?before=${recent.olderBefore}`)).json();
  assert.equal(older.olderBefore, null);
  assert.equal(older.messages.length, 2);
  assert.equal(older.messages[1].text, 'Message 0');
  assert.deepEqual(older.messages[1].reactions, [{ emoji: '👍', count: 1 }]);
  assert.equal((await get(`?before=${recent.olderBefore}`, {})).status, 403);
  assert.equal((await get('?before=invalid')).status, 400);

  const second = await onRequest({
    request: new Request('https://example.test/api/rooms', {
      method: 'POST', headers: { Cookie: cookie, 'content-type': 'application/json' },
      body: JSON.stringify({ name: 'Another room', expiresMinutes: 60 })
    }),
    env
  });
  assert.equal(second.status, 201);
  const list = await onRequest({ request: new Request('https://example.test/api/rooms', { headers: { Cookie: cookie } }), env });
  const directory = await list.json();
  assert.equal(directory.rooms.filter(entry => entry.onlineCount === 1).length, 2);
  assert.equal(directory.stats.online, 1);
});

test('runtime: opt-in join returns the first message page after room authorization', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const env = { DB, SESSION_SECRET: secret };
  const call = (path, body, cookie) => onRequest({
    request: new Request(`https://example.test/api/${path}`, {
      method: 'POST', headers: { 'content-type': 'application/json', ...(cookie ? { Cookie: cookie } : {}) },
      body: JSON.stringify(body)
    }), env
  });
  const created = await call('rooms', { name: 'Private room', expiresMinutes: 60, password: 'room-pass-1234' });
  assert.equal(created.status, 201);
  const { room } = await created.json();
  assert.equal((await call(`rooms/${room.id}/messages`, {text: 'Private message'}, cookieHeader(created))).status, 201);
  const wrong = await call(`rooms/${room.id}/join`, { password: 'wrong-password', includeThread: true });
  assert.equal(wrong.status, 403);
  assert.equal((await wrong.json()).messages, undefined);
  const joined = await call(`rooms/${room.id}/join`, { password: 'room-pass-1234', includeThread: true });
  assert.equal(joined.status, 200);
  const thread = await joined.json();
  assert.equal(thread.member.role, 'member');
  assert.equal(thread.room.id, room.id);
  assert.equal(thread.idempotentSend, true);
  assert.ok(thread.messages.some(message => message.text === 'Private message'));
  assert.equal(thread.members.length, 2);
  const legacy = await call(`rooms/${room.id}/join`, {}, cookieHeader(joined));
  assert.equal(legacy.status, 200);
  assert.equal((await legacy.json()).messages, undefined);
});

test('runtime: Android retries are atomic and cannot restore a moderated message', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  await DB.prepare('DROP TABLE message_send_receipts').run();
  const env = { DB, SESSION_SECRET: secret };
  const call = (path, body, cookie, method = 'POST') => onRequest({
    request: new Request(`https://example.test/api/${path}`, {
      method, headers: { 'content-type': 'application/json', ...(cookie ? { Cookie: cookie } : {}) },
      ...(body ? { body: JSON.stringify(body) } : {})
    }), env
  });
  const created = await call('rooms', { name: 'Retry room', expiresMinutes: 60 });
  const owner = cookieHeader(created);
  const { room } = await created.json();
  const path = `rooms/${room.id}/messages`;
  const joined = await call(`rooms/${room.id}/join`, {});
  const member = cookieHeader(joined);
  const payload = { text: 'Keep exactly once', clientSendId: crypto.randomUUID() };
  const responses = await Promise.all([call(path, payload, member), call(path, payload, member)]);
  assert.deepEqual(responses.map(response => response.status).sort(), [200, 201]);
  const [one, two] = await Promise.all(responses.map(response => response.json()));
  assert.equal(one.message.id, two.message.id);
  assert.equal((await call(path, { ...payload, text: 'Different message' }, member)).status, 409);
  assert.equal((await call(`${path}/${one.message.id}`, null, owner, 'DELETE')).status, 200);
  const afterDeletion = await call(path, payload, member);
  assert.equal(afterDeletion.status, 200);
  assert.equal((await afterDeletion.json()).message, null);
  const count = await DB.prepare('SELECT COUNT(*) AS n FROM messages WHERE room_id=? AND text=?')
    .bind(room.id, payload.text).first();
  assert.equal(count.n, 0);
  assert.equal((await call(path, payload, owner)).status, 201);
});

test('runtime: assigned usernames cannot be reused until the room expires, and room password never grants admin', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const env = { SESSION_SECRET: secret, DB };

  // 1. Creator signs up and creates a password-protected room
  const signupRes = await onRequest({
    request: new Request('https://example.test/api/account/signup', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'AliceHost', email: 'alice@example.com', password: 'password123', avatar: '🐺' })
    }),
    env
  });
  assert.equal(signupRes.status, 201);
  const aliceCookie = cookieHeader(signupRes);

  const createRes = await onRequest({
    request: new Request('https://example.test/api/rooms', {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookie },
      body: JSON.stringify({ name: 'Secret Room', password: 'roompass123', expiresMinutes: 60 })
    }),
    env
  });
  assert.equal(createRes.status, 201);
  const created = await createRes.json();
  assert.ok(created.adminKey, 'creator receives adminKey even when logged in');
  const roomId = created.room.id;

  // 2. Guest B joins with the room password and a custom username "Bob"
  const joinBobRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ password: 'roompass123', displayName: 'Bob' })
    }),
    env
  });
  assert.equal(joinBobRes.status, 200);
  const bobCookie = cookieHeader(joinBobRes);
  const bobJoin = await joinBobRes.json();
  assert.equal(bobJoin.member.role, 'member');
  assert.equal(bobJoin.member.displayName, 'Bob');

  // Guest B renames to "Bobby", then leaves
  const renameRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/username`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ displayName: 'Bobby' })
    }),
    env
  });
  assert.equal(renameRes.status, 200);

  const leaveBobRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/leave`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: '{}'
    }),
    env
  });
  assert.equal(leaveBobRes.status, 200);

  // 3. Guest C cannot reuse "Bobby" (or "AliceHost") even after Bob left
  const reuseRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ password: 'roompass123', displayName: 'bobby' })
    }),
    env
  });
  assert.equal(reuseRes.status, 409);

  // 4. Creator logs in on Browser B with the same account and joins using the room password -> must be member, NOT admin
  const loginBRes = await onRequest({
    request: new Request('https://example.test/api/account/login', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'AliceHost', password: 'password123' })
    }),
    env
  });
  assert.equal(loginBRes.status, 200);
  const browserBCookie = cookieHeader(loginBRes);

  const joinRoomPassRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: browserBCookie },
      body: JSON.stringify({ password: 'roompass123' })
    }),
    env
  });
  assert.equal(joinRoomPassRes.status, 200);
  const joinRoomPass = await joinRoomPassRes.json();
  assert.equal(joinRoomPass.member.role, 'member');

  // Leave Browser B and rejoin with the admin password -> must be admin
  await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/leave`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: browserBCookie },
      body: '{}'
    }),
    env
  });

  const joinAdminRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: browserBCookie, 'X-Admin-Key': created.adminKey },
      body: JSON.stringify({ password: created.adminKey })
    }),
    env
  });
  assert.equal(joinAdminRes.status, 200);
  const joinAdmin = await joinAdminRes.json();
  assert.equal(joinAdmin.member.role, 'admin');

  // 5. Creator on original browser leaves, rejoins with room password -> member, then leaves and rejoins with adminKey -> admin
  await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/leave`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookie },
      body: '{}'
    }),
    env
  });

  const creatorAsMemberRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookie },
      body: JSON.stringify({ password: 'roompass123' })
    }),
    env
  });
  assert.equal(creatorAsMemberRes.status, 200);
  assert.equal((await creatorAsMemberRes.json()).member.role, 'member');

  await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/leave`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookie },
      body: '{}'
    }),
    env
  });

  const creatorAsAdminRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookie, 'X-Admin-Key': created.adminKey },
      body: JSON.stringify({ password: created.adminKey })
    }),
    env
  });
  assert.equal(creatorAsAdminRes.status, 200);
  assert.equal((await creatorAsAdminRes.json()).member.role, 'admin');
});


test('runtime: fixes 1,3,4,6,8,9,10 (blocked admin, mute bypass, password length, cross-browser account, duplicate room rename, retired usernames)', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const env = { SESSION_SECRET: secret, DB };

  // Sign up Alice & create two rooms
  const aliceSignup = await onRequest({
    request: new Request('https://example.test/api/account/signup', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'AliceOne', email: 'alice1@example.com', password: 'password123', avatar: '🐺' })
    }),
    env
  });
  const aliceCookieA = cookieHeader(aliceSignup);

  const r1 = await (await onRequest({
    request: new Request('https://example.test/api/rooms', {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ name: 'Alpha Room', password: 'roompass123', expiresMinutes: 60 })
    }),
    env
  })).json();

  const r2 = await (await onRequest({
    request: new Request('https://example.test/api/rooms', {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ name: 'Beta Room', expiresMinutes: 60 })
    }),
    env
  })).json();

  // #9: Renaming Beta Room to Alpha Room must fail with 409
  const dupRenameRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/settings`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ name: 'alpha room', expiresMinutes: 60 })
    }),
    env
  });
  assert.equal(dupRenameRes.status, 409);

  // #4: Updating password to < 8 chars must fail with 400
  const shortPassRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r1.room.id}/password`, {
      method: 'PUT',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ password: '12345' })
    }),
    env
  });
  assert.equal(shortPassRes.status, 400);

  // Alice sends a message from Browser A
  await onRequest({
    request: new Request(`https://example.test/api/rooms/${r1.room.id}/messages`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ text: 'Hello from Browser A', kind: 'text' })
    }),
    env
  });

  // #8 & #6: Alice logs in on Browser B and joins her own password room WITHOUT password -> ADMIN, no duplicate member, can edit Browser A's message
  const aliceLoginB = await onRequest({
    request: new Request('https://example.test/api/account/login', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'AliceOne', password: 'password123' })
    }),
    env
  });
  const aliceCookieB = cookieHeader(aliceLoginB);

  const joinBRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r1.room.id}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieB },
      body: JSON.stringify({})
    }),
    env
  });
  assert.equal(joinBRes.status, 200);
  assert.equal((await joinBRes.json()).member.role, 'admin');

  const roomStateB = await (await onRequest({
    request: new Request(`https://example.test/api/rooms/${r1.room.id}` , { headers: { Cookie: aliceCookieB } }),
    env
  })).json();
  assert.equal(roomStateB.members.length, 1, 'no duplicate member row for same account');
  const msgFromA = roomStateB.messages.find(m => m.text === 'Hello from Browser A');
  assert.ok(msgFromA?.isMine, 'message from Browser A is marked isMine on Browser B');

  const editFromB = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r1.room.id}/messages/${msgFromA.id}`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieB },
      body: JSON.stringify({ text: 'Edited from Browser B' })
    }),
    env
  });
  assert.equal(editFromB.status, 200);

  // Guest Bob joins open room r2 with custom name "CustomBob", renames to "NewBob" -> old "CustomBob" stays retired (#10)
  const bobJoin = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ anonymous: false, displayName: 'CustomBob' })
    }),
    env
  });
  assert.equal(bobJoin.status, 200);
  const bobCookie = cookieHeader(bobJoin);
  const bobId = bobJoin.headers.get('X-Husky-Visitor-Id');

  await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/messages`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ text: 'Bob msg', kind: 'text' })
    }),
    env
  });
  const r2State = await (await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}`, { headers: { Cookie: bobCookie } }),
    env
  })).json();
  const bobMsgId = r2State.messages.find(m => m.text === 'Bob msg').id;

  const bobRename = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/username`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ displayName: 'NewBob' })
    }),
    env
  });
  assert.equal(bobRename.status, 200);

  // Guest Charlie cannot reuse retired "CustomBob"
  const charlieJoin = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ anonymous: false, displayName: 'CustomBob' })
    }),
    env
  });
  assert.equal(charlieJoin.status, 409);

  // #3: Mute Bob -> edit, react, and rename must all be blocked with 403
  await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/mute`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ targetId: bobId })
    }),
    env
  });
  assert.equal((await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/messages/${bobMsgId}`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ text: 'Bypass!' })
    }),
    env
  })).status, 403);
  assert.equal((await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/messages/${bobMsgId}/reactions`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ emoji: '👍' })
    }),
    env
  })).status, 403);
  assert.equal((await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/username`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: bobCookie },
      body: JSON.stringify({ displayName: 'MutedRename' })
    }),
    env
  })).status, 403);

  // #1: Promote Bob to admin, then block Bob -> Bob's admin key must be invalidated
  const promo = await (await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/admins`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ targetId: bobId })
    }),
    env
  })).json();
  await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/block`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: aliceCookieA },
      body: JSON.stringify({ targetId: bobId })
    }),
    env
  });
  const blockedAdminAction = await onRequest({
    request: new Request(`https://example.test/api/rooms/${r2.room.id}/settings`, {
      method: 'PATCH',
      headers: { 'content-type': 'application/json', Cookie: bobCookie, 'X-Admin-Key': promo.adminKey },
      body: JSON.stringify({ name: 'Hijacked', expiresMinutes: 60 })
    }),
    env
  });
  assert.equal(blockedAdminAction.status, 403);
});


test('runtime: creator cannot be blocked/muted, open-room admin-key guessing is throttled, guest creator can delete via adminKey, mid-room login avoids collision', { skip: !DatabaseSync }, async () => {
  const DB = createTestDb();
  const env = { SESSION_SECRET: secret, DB };

  // Guest A creates an open room
  const createRes = await onRequest({
    request: new Request('https://example.test/api/rooms', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ name: 'OpenGuard', creatorName: 'GuestOwner', expiresMinutes: 60 })
    }),
    env
  });
  assert.equal(createRes.status, 201);
  const created = await createRes.json();
  const roomId = created.room.id;
  const ownerCookie = cookieHeader(createRes);
  const ownerId = createRes.headers.get('X-Husky-Visitor-Id');

  // Guest B joins and is promoted to admin
  const bobJoin = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ anonymous: false, displayName: 'BobMod' })
    }),
    env
  });
  const bobCookie = cookieHeader(bobJoin);
  const bobId = bobJoin.headers.get('X-Husky-Visitor-Id');

  const promo = await (await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/admins`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: ownerCookie, 'X-Admin-Key': created.adminKey },
      body: JSON.stringify({ targetId: bobId })
    }),
    env
  })).json();

  // #1: Promoted admin cannot block or mute the room creator
  assert.equal((await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/block`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: bobCookie, 'X-Admin-Key': promo.adminKey },
      body: JSON.stringify({ targetId: ownerId })
    }),
    env
  })).status, 403);
  assert.equal((await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/mute`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: bobCookie, 'X-Admin-Key': promo.adminKey },
      body: JSON.stringify({ targetId: ownerId })
    }),
    env
  })).status, 403);

  // #2: 5 wrong X-Admin-Key guesses on open room -> 6th returns 429
  for (let i = 0; i < 5; i++) {
    const res = await onRequest({
      request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
        method: 'POST',
        headers: { 'content-type': 'application/json', 'CF-Connecting-IP': '1.2.3.4', 'X-Admin-Key': `WRONG${i}` },
        body: JSON.stringify({ anonymous: true })
      }),
      env
    });
    assert.equal(res.status, 403);
  }
  const throttled = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', 'CF-Connecting-IP': '1.2.3.4', 'X-Admin-Key': 'WRONG5' },
      body: JSON.stringify({ anonymous: true })
    }),
    env
  });
  assert.equal(throttled.status, 429);

  // #4: Sign up "GuestOwner" account, then a 3rd browser joins as GuestC and logs into GuestOwner -> keeps GuestC (no duplicate GuestOwner!)
  await onRequest({
    request: new Request('https://example.test/api/account/signup', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'GuestOwner', email: 'go@example.com', password: 'password123', avatar: '🐺' })
    }),
    env
  });
  const cJoin = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ anonymous: false, displayName: 'GuestC' })
    }),
    env
  });
  const cCookie = cookieHeader(cJoin);
  await onRequest({
    request: new Request('https://example.test/api/account/login', {
      method: 'POST',
      headers: { 'content-type': 'application/json', Cookie: cCookie },
      body: JSON.stringify({ username: 'GuestOwner', password: 'password123' })
    }),
    env
  });
  const stateC = await (await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}`, { headers: { Cookie: cCookie } }),
    env
  })).json();
  assert.equal(stateC.member.displayName, 'GuestC', 'mid-room login does not duplicate existing member username');

  // #3: Guest creator joins from another browser using primary adminKey and can delete the room
  const ownerBJoin = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', 'X-Admin-Key': created.adminKey },
      body: JSON.stringify({ anonymous: false, displayName: 'OwnerBrowserB' })
    }),
    env
  });
  const ownerBCookie = cookieHeader(ownerBJoin);
  const delRes = await onRequest({
    request: new Request(`https://example.test/api/rooms/${roomId}`, {
      method: 'DELETE',
      headers: { Cookie: ownerBCookie, 'X-Admin-Key': created.adminKey }
    }),
    env
  });
  assert.equal(delRes.status, 200);
});

test('runtime: push registration requires membership, excludes sender, handles stale tokens and stops after leaving', { skip: !DatabaseSync }, async () => {
 const DB=createTestDb(), env={SESSION_SECRET:secret,DB};
 async function call(path,body,cookie='',method='POST'){
  return onRequest({request:new Request('https://example.test/api/'+path,{method,headers:{'content-type':'application/json',Cookie:cookie},body:JSON.stringify(body)}),env});
 }
 const created=await call('rooms',{name:'Push room',creatorName:'Host',expiresMinutes:60});
 const host=cookieHeader(created),room=(await created.json()).room.id;
 const joined=await call('rooms/'+room+'/join',{displayName:'Reader'});
 const reader=cookieHeader(joined);
 const token='test_push_token_12345678901234567890';
 assert.equal((await call('push',{roomId:room,token},reader)).status,503);
 env.FCM_SERVICE_ACCOUNT='configured-for-registration';
 assert.equal((await call('push',{roomId:room,token})).status,403);
 assert.equal((await call('push',{roomId:room,token},reader)).status,200);
 assert.equal((await call('push',{roomId:room,token:'host_push_token_12345678901234567890'},host)).status,200);
 const wait=[];
 const sent=await onRequest({request:new Request('https://example.test/api/rooms/'+room+'/messages',{method:'POST',headers:{'content-type':'application/json',Cookie:host},body:JSON.stringify({text:'Hello push'})}),env:{...env,FCM_SERVICE_ACCOUNT:''},waitUntil(task){wait.push(task)}});
 const message=(await sent.json()).message;
 assert.ok(message.id>0);assert.equal(message.isMine,true);assert.equal(message.text,'Hello push');
 const keys=await crypto.subtle.generateKey({name:'RSASSA-PKCS1-v1_5',modulusLength:2048,publicExponent:new Uint8Array([1,0,1]),hash:'SHA-256'},true,['sign','verify']);
 const raw=await crypto.subtle.exportKey('pkcs8',keys.privateKey);
 env.FCM_SERVICE_ACCOUNT=JSON.stringify({project_id:'test-project',client_email:'test@example.test',private_key:'-----BEGIN PRIVATE KEY-----\n'+Buffer.from(raw).toString('base64')+'\n-----END PRIVATE KEY-----'});
 const requests=[],original=globalThis.fetch;
 globalThis.fetch=async(url,options)=>{
  requests.push({url,body:options.body});
  if(String(url).includes('oauth2.googleapis.com'))return Response.json({access_token:'test-access'});
  return Response.json({error:{details:[{errorCode:'UNREGISTERED'}]}},{status:404});
 };
 try{
  await sendRoomPush(DB,env,room,message.id);
  const deliveries=requests.filter(r=>String(r.url).includes('messages:send'));
  assert.equal(deliveries.length,1,'sender must not get their own push');
  const payload=JSON.parse(deliveries[0].body).message;
  assert.equal(payload.token,token);assert.equal(payload.data.body,'Host: Hello push');
  assert.equal(payload.android.priority,'HIGH');
  assert.equal(await DB.prepare('SELECT 1 FROM push_subscriptions WHERE token=?').bind(token).first(),null,'remove invalid tokens');
  assert.equal((await call('push',{roomId:room,token},reader)).status,200);
  assert.equal((await call('rooms/'+room+'/leave',{},reader)).status,200);
  requests.length=0;await sendRoomPush(DB,env,room,message.id);
  assert.equal(requests.length,0,'departed member gets no push');
 }finally{globalThis.fetch=original;}
});

test('runtime: guest ownership survives the public room limit and private previews/session access stay private', {skip:!DatabaseSync}, async()=>{
 const DB=createTestDb(),env={SESSION_SECRET:secret,DB};
 async function call(path,body,cookie='',method=body===undefined?'GET':'POST'){
  return onRequest({request:new Request('https://example.test/api/'+path,{method,headers:{'content-type':'application/json',Cookie:cookie},...(body===undefined?{}:{body:JSON.stringify(body)})}),env});
 }
 const created=await call('rooms',{name:'Private room',creatorName:'Owner',password:'roompass123',expiresMinutes:60});
 const owner=cookieHeader(created),room=(await created.json()).room.id;
 for(let i=0;i<101;i++)await DB.prepare('INSERT INTO rooms(id,name,creator_name,creator_id,created_at,expires_at) VALUES(?,?,?,?,?,?)').bind('PUB'+String(i).padStart(3,'0'),'Public '+i,'Other','other',Date.now()+i+100,Date.now()+3600000).run();
 const mine=(await (await call('rooms',undefined,owner)).json()).rooms.find(r=>r.id===room);
 assert.equal((await call('rooms/'+room+'/join',{},owner)).status,200);
 const ownerState=await (await call('rooms/'+room,undefined,owner)).json();
 assert.equal(ownerState.member.role,'admin','resuming original signed admin session preserves role');
 assert.equal(mine.isYourRoom,true,'guest creator must see My rooms even when older than 100 public rooms');
 const outsider=(await (await call('rooms')).json()).rooms.find(r=>r.id===room);
 assert.equal(outsider,undefined,'private membership is not fabricated to force it into the public limit');
 const joined=await call('rooms/'+room+'/join',{password:'roompass123',displayName:'Reader'});
 const reader=cookieHeader(joined);
 assert.equal((await call('rooms/'+room+'/join',{},reader)).status,200,'existing member need not re-enter password');
 assert.equal((await call('rooms/'+room+'/username',{displayName:'NewReader'},reader,'PATCH')).status,200);
 assert.equal((await call('rooms/'+room+'/join',{},reader)).status,200,'renaming does not revoke password access');
 const sent=await call('rooms/'+room+'/messages',{text:'Secret text'},owner);
 await sent.json();
 await call('rooms/'+room+'/messages',{text:'My own reply'},reader);
 let row=(await (await call('rooms',undefined,reader)).json()).rooms.find(r=>r.id===room);
 assert.equal(row.isJoined,true);assert.equal(row.lastMessage.text,'Message received');assert.equal(row.lastMessage.displayName,'');
 row=(await (await call('rooms',undefined,reader)).json()).rooms.find(r=>r.id===room);
 await call('rooms/'+room+'/messages',{text:'Next private message'},owner);
 row=(await (await call('rooms',undefined,reader)).json()).rooms.find(r=>r.id===room);
 assert.equal((await call('rooms/'+room+'/leave',{},reader)).status,200);
 assert.equal((await call('rooms/'+room+'/join',{},reader)).status,403,'explicit leave revokes remembered password access');
});
test('runtime: all-room push keeps locked rooms subscribed and never transmits their message body', {skip:!DatabaseSync}, async()=>{
 const DB=createTestDb(),env={SESSION_SECRET:secret,DB};
 async function call(path,body,cookie=''){return onRequest({request:new Request('https://example.test/api/'+path,{method:'POST',headers:{'content-type':'application/json',Cookie:cookie},body:JSON.stringify(body)}),env});}
 const a=await call('rooms',{name:'Locked',creatorName:'Host',password:'roompass123',expiresMinutes:60}),host=cookieHeader(a),locked=(await a.json()).room.id;
 const b=await call('rooms',{name:'Open',creatorName:'Host',expiresMinutes:60},host),open=(await b.json()).room.id;
 const joined=await call('rooms/'+locked+'/join',{password:'roompass123',displayName:'Alice'}),reader=cookieHeader(joined);
 await call('rooms/'+open+'/join',{displayName:'Alice'},reader);
 const sent=await call('rooms/'+locked+'/messages',{text:'hello @Alice private content'},host),message=(await sent.json()).message;
 env.FCM_SERVICE_ACCOUNT='configured';
 const token='all_rooms_device_token_12345678901234567890';
 const registered=await call('push',{allRooms:true,token},reader);
 assert.equal(registered.status,200);assert.deepEqual(new Set((await registered.json()).rooms),new Set([locked,open]));
 const keys=await crypto.subtle.generateKey({name:'RSASSA-PKCS1-v1_5',modulusLength:2048,publicExponent:new Uint8Array([1,0,1]),hash:'SHA-256'},true,['sign','verify']);
 const raw=await crypto.subtle.exportKey('pkcs8',keys.privateKey);
 env.FCM_SERVICE_ACCOUNT=JSON.stringify({project_id:'test',client_email:'test@example.test',private_key:'-----BEGIN PRIVATE KEY-----\n'+Buffer.from(raw).toString('base64')+'\n-----END PRIVATE KEY-----'});
 const original=globalThis.fetch,requests=[];
 globalThis.fetch=async(url,options)=>{if(String(url).includes('oauth2.googleapis.com'))return Response.json({access_token:'test'});requests.push(JSON.parse(options.body));return Response.json({name:'accepted'});};
 try{
  await sendRoomPush(DB,env,locked,message.id);
  assert.equal(requests.length,1);const payload=requests[0].message.data;
  assert.equal(payload.locked,'1');assert.equal(payload.body,'Message received');assert.equal(payload.mentioned,'1');
  assert.ok(!JSON.stringify(payload).includes('private content'));

  await DB.prepare('UPDATE messages SET text=? WHERE id=?').bind('hello @ALL!',message.id).run();
  const now=Date.now();
  for(let i=0;i<101;i++){
   const visitorId='guest-'+i;
   await DB.prepare('INSERT INTO members(room_id,visitor_id,display_name,joined_at,last_seen) VALUES(?,?,?,?,?)')
    .bind(locked,visitorId,'Member '+i,now,now).run();
   await DB.prepare('INSERT INTO push_subscriptions(token,visitor_id,room_id,updated_at) VALUES(?,?,?,?)')
    .bind('broadcast-device-token-'+i,visitorId,locked,now).run();
  }
  requests.length=0;
  await sendRoomPush(DB,env,locked,message.id);
  assert.equal(new Set(requests.map(({message})=>message.token)).size,102);
  assert.ok(requests.every(({message})=>message.data.mentioned==='1'&&message.data.body==='Message received'));
 }finally{globalThis.fetch=original;}
});
test('mention detection uses complete usernames',()=>{
 assert.equal(mentionsName('hello @Alice!','Alice'),true);
 assert.equal(mentionsName('@ALICE hello','Alice'),true);
 assert.equal(mentionsName('@Alicex hello','Alice'),false);
 assert.equal(mentionsName('contactfoo@alice','alice'),false);
 assert.equal(mentionsName('@Alice Fox!','Alice Fox'),true);
});

test('runtime: guest-created rooms attach to an authenticated account without transferring existing ownership', {skip:!DatabaseSync}, async()=>{
 const DB=createTestDb(),env={SESSION_SECRET:secret,DB};
 const call=(path,body,cookie='',method=body===undefined?'GET':'POST')=>onRequest({request:new Request('https://example.test/api/'+path,{method,headers:{'content-type':'application/json',Cookie:cookie},...(body===undefined?{}:{body:JSON.stringify(body)})}),env});
 const created=await call('rooms',{name:'Guest-owned',creatorName:'Guest',expiresMinutes:60}),guest=cookieHeader(created),id=(await created.json()).room.id;
 const signup=await call('account/signup',{username:'RoomOwner',email:'roomowner@example.test',password:'password123'},guest);assert.equal(signup.status,201);
 const login=await call('account/login',{username:'RoomOwner',password:'password123'}),otherDevice=cookieHeader(login);
 const rooms=(await (await call('rooms',undefined,otherDevice)).json()).rooms;
 assert.equal(rooms.find(r=>r.id===id).isYourRoom,true,'My rooms works across devices after guest signs in');
 const before=await DB.prepare('SELECT creator_account_id FROM rooms WHERE id=?').bind(id).first();
 await call('account/logout',{},guest);
 await call('account/signup',{username:'DifferentOwner',email:'different@example.test',password:'password123'},guest);
 const after=await DB.prepare('SELECT creator_account_id FROM rooms WHERE id=?').bind(id).first();
 assert.equal(after.creator_account_id,before.creator_account_id,'signing in as someone else must not transfer prior ownership');
});

test('runtime: multi-room push uses the existing schema and survives anchor expiry and deletion', {skip:!DatabaseSync}, async()=>{
 const DB=createTestDb(),env={SESSION_SECRET:secret,DB};
 const call=(path,body,cookie='',method=body===undefined?'GET':'POST')=>onRequest({request:new Request('https://example.test/api/'+path,{method,headers:{'content-type':'application/json',Cookie:cookie},...(body===undefined?{}:{body:JSON.stringify(body)})}),env});
 const a=await call('rooms',{name:'One',creatorName:'Host',expiresMinutes:60}),host=cookieHeader(a),one=(await a.json()).room.id;
 const b=await call('rooms',{name:'Two',creatorName:'Host',expiresMinutes:60},host),two=(await b.json()).room.id;
 const joined=await call('rooms/'+one+'/join',{displayName:'Reader'}),reader=cookieHeader(joined);
 await call('rooms/'+two+'/join',{displayName:'Reader'},reader);
 env.FCM_SERVICE_ACCOUNT='configured';const token='existing_table_device_token_12345678901234567890';
 assert.equal((await call('push',{allRooms:true,token},reader)).status,200);
 let row=await DB.prepare('SELECT room_id FROM push_subscriptions WHERE token=?').bind(token).first();
 const other=row.room_id===one?two:one;
 await DB.prepare('UPDATE rooms SET expires_at=? WHERE id=?').bind(Date.now()-1,row.room_id).run();
 assert.equal((await call('rooms',undefined,reader)).status,200);
 row=await DB.prepare('SELECT room_id FROM push_subscriptions WHERE token=?').bind(token).first();
 assert.equal(row.room_id,other,'move registration before expired anchor cascades');
 const third=await call('rooms',{name:'Three',creatorName:'Host',expiresMinutes:60},host),three=(await third.json()).room.id;
 await call('rooms/'+three+'/join',{displayName:'Reader'},reader);
 assert.equal((await call('push',{allRooms:true,token},reader)).status,200);
 row=await DB.prepare('SELECT room_id FROM push_subscriptions WHERE token=?').bind(token).first();
 const survivor=row.room_id===other?three:other;
 assert.equal((await call('rooms/'+row.room_id,undefined,host,'DELETE')).status,200);
 row=await DB.prepare('SELECT room_id FROM push_subscriptions WHERE token=?').bind(token).first();
 assert.equal(row.room_id,survivor,'move registration before deleting anchor');
 const extra=await DB.prepare("SELECT name FROM sqlite_master WHERE name IN ('room_read_receipts','device_room_push_subscriptions')").all();
 assert.deepEqual(extra.results,[],'no additional migration is needed');
});

test('room names stay on previous messages through manual rename, regeneration and signup', {skip:!DatabaseSync}, async()=>{
  const DB=createTestDb(), env={DB,SESSION_SECRET:secret};
  let cookie='';
  async function send(path,body,method='POST'){
    const request=new Request('https://example.test/api/'+path,{method,
      headers:{Cookie:cookie,'content-type':'application/json'},body:JSON.stringify(body)});
    const response=await onRequest({request,env});
    cookie=cookieHeader(response)||cookie;
    const result=await response.json();
    assert.ok(response.ok,JSON.stringify(result));
    return result;
  }
  const {room}=await send('rooms',{name:'History',creatorName:'First',expiresMinutes:60});
  const path='rooms/'+room.id;
  await send(path+'/messages',{text:'one'});
  await send(path+'/username',{displayName:'Second'},'PATCH');
  await send(path+'/messages',{text:'two'});
  const generated=await send(path+'/username',{generate:true},'PATCH');
  await send(path+'/messages',{text:'three'});
  await send('account/signup',{username:'LastUser',email:'last@example.org',password:'test-only-password'});
  await send(path+'/messages',{text:'four'});
  const rows=(await DB.prepare("SELECT display_name FROM messages WHERE kind='text' ORDER BY id").all()).results;
  assert.deepEqual(rows.map(r=>r.display_name),['First','Second',generated.displayName,'LastUser']);
  assert.equal(await DB.prepare("SELECT id FROM messages WHERE kind='event' AND text LIKE '% changed their username to %'").first(),null);
});

test('Google login checks signed claims, session, and stable identity', {skip:!DatabaseSync}, async t=>{
  const DB=createTestDb(), env={DB,SESSION_SECRET:secret,GOOGLE_CLIENT_ID:'test-client'};
  const url='https://example.test/api/account/google';
  const challenge=await onRequest({request:new Request(url),env});
  const {issued,nonce}=await challenge.json(), cookie=cookieHeader(challenge);
  const algorithm={name:'RSASSA-PKCS1-v1_5',hash:'SHA-256'};
  const pair=await crypto.subtle.generateKey({...algorithm,modulusLength:2048,publicExponent:new Uint8Array([1,0,1])},true,['sign','verify']);
  const jwk=await crypto.subtle.exportKey('jwk',pair.publicKey);
  t.mock.method(globalThis,'fetch',async()=>Response.json({keys:[{...jwk,kid:'test',use:'sig'}]}));
  async function login(changes={},session=cookie){
    const iat=Math.floor(Date.now()/1000);
    const encode=value=>Buffer.from(JSON.stringify(value)).toString('base64url');
    const claims={iat,exp:iat+600,iss:'https://accounts.google.com',sub:'test-id',email:'a@example.org',
      email_verified:true,aud:env.GOOGLE_CLIENT_ID,nonce,...changes};
    const data=encode({alg:'RS256',kid:'test'})+'.'+encode(claims);
    const sig=await crypto.subtle.sign(algorithm,pair.privateKey,Buffer.from(data));
    const idToken=data+'.'+Buffer.from(sig).toString('base64url');
    return onRequest({request:new Request(url,{method:'POST',headers:{Cookie:session,'content-type':'application/json'},
      body:JSON.stringify({issued,idToken})}),env});
  }
  for(const change of [{email_verified:false},{aud:'wrong'},{iss:'wrong'},{nonce:'wrong'},{exp:1}])
    assert.equal((await login(change)).status,401);
  assert.equal((await login({},'')).status,401);
  const first=await login();
  assert.equal(first.status,200);
  const username=(await first.json()).account.username;
  assert.equal((await (await login({email:'changed@example.org'})).json()).account.username,username);
  assert.equal((await login({sub:'other'})).status,409);
});

test('only the owner controls independent join and leave notices, both initially off', {skip:!DatabaseSync}, async()=>{
  const DB=createTestDb(), env={DB,SESSION_SECRET:secret};
  const call=(path,method,body,cookie='',key='')=>onRequest({
    request:new Request('https://example.test/api/'+path,{
      method,headers:{'content-type':'application/json',Cookie:cookie,'X-Admin-Key':key},
      body:body===undefined?undefined:JSON.stringify(body)
    }),env
  });
  const created=await call('rooms','POST',{name:'Quiet room',expiresMinutes:60,creatorName:'Owner'});
  const owner=cookieHeader(created),{room,adminKey}=await created.json(),path='rooms/'+room.id;
  assert.equal(room.showJoinNotices,false);
  assert.equal(room.showLeaveNotices,false);
  const settings=(flags,cookie=owner,key=adminKey)=>call(path+'/settings','PATCH',{expiresMinutes:60,...flags},cookie,key);
  const join=name=>call(path+'/join','POST',{displayName:name,includeThread:true});
  const leave=async cookie=>assert.equal((await call(path+'/leave','POST',{},cookie)).status,200);
  const read=async()=> (await call(path,'GET',undefined,owner,adminKey)).json();
  const events=async()=> (await read()).messages.filter(m=>m.kind==='event').map(m=>m.text);
  const quiet=await join('Quiet');
  await leave(cookieHeader(quiet));
  assert.deepEqual(await events(),['Owner created the room']);
  const mod=await join('Moderator'), modCookie=cookieHeader(mod);
  const promoted=await call(path+'/admins','POST',{targetId:mod.headers.get('X-Husky-Visitor-Id')},owner,adminKey);
  const modKey=(await promoted.json()).adminKey;
  assert.ok(modKey);
  const elevated=await call(path+'/join','POST',{},modCookie,modKey);
  assert.equal((await elevated.json()).member.role,'admin');
  assert.equal((await settings({showJoinNotices:true},modCookie,modKey)).status,403);
  assert.equal((await settings({showLeaveNotices:true},modCookie,modKey)).status,403);
  assert.equal((await settings({showJoinNotices:'yes'})).status,400);
  assert.equal((await settings({showJoinNotices:true})).status,200);
  assert.equal((await settings({},modCookie,modKey)).status,200);
  const first=await join('First');
  const thread=await first.json();
  assert.equal(thread.room.showJoinNotices,true);
  assert.ok(thread.messages.some(m=>m.text==='First joined the room'));
  await leave(cookieHeader(first));
  assert.ok(!(await events()).includes('First left the room'));
  assert.equal((await settings({showJoinNotices:false,showLeaveNotices:true})).status,200);
  const second=await join('Second');
  await leave(cookieHeader(second));
  assert.deepEqual(await events(),['Owner created the room','Second left the room']);
  assert.equal((await settings({showJoinNotices:true})).status,200);
  assert.deepEqual(await events(),['Owner created the room','First joined the room','Second left the room']);
  assert.ok((await read()).activity.some(a=>a.text==='Quiet joined the room'));
});

test('legacy rename events stay hidden in chat history without hiding normal messages', {skip:!DatabaseSync}, async()=>{
  const DB=createTestDb(), env={DB,SESSION_SECRET:secret};
  const created=await onRequest({request:new Request('https://example.test/api/rooms',{
    method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({name:'History room',expiresMinutes:60})
  }),env});
  const {room}=await created.json();
  const text='Ann changed their username to Amy';
  for(const kind of ['event','text']){
    await DB.prepare("INSERT INTO messages(room_id,sender_id,display_name,kind,text,created_at) VALUES(?, '', '', ?, ?, ?)")
      .bind(room.id,kind,text,Date.now()).run();
  }
  for(const suffix of ['', '?before=9999']){
    const thread=await onRequest({request:new Request('https://example.test/api/rooms/'+room.id+suffix,{
      headers:{Cookie:cookieHeader(created)}
    }),env});
    assert.deepEqual((await thread.json()).messages.filter(m=>m.text===text).map(m=>m.kind),['text']);
  }
});

test('master deletes without joining and private moderation never enters room activity', {skip:!DatabaseSync}, async()=>{
  const DB=createTestDb(),env={DB,SESSION_SECRET:secret,D1_DATABASE_SYNC_ID:'test-master'};
  // Simulate an existing Pages database awaiting migration 0017.
  await DB.prepare('DROP TABLE master_activity').run();
  const call=(path,method='GET',body,cookie='',master='',admin='')=>onRequest({
    request:new Request('https://example.test/api/'+path,{
      method,headers:{'content-type':'application/json',Cookie:cookie,'X-Master-Code':master,'X-Admin-Key':admin},
      body:body===undefined?undefined:JSON.stringify(body)
    }),env
  });
  const created=await call('rooms','POST',{name:'Private audit',expiresMinutes:60,creatorName:'Owner'});
  const owner=cookieHeader(created),{room,adminKey}=await created.json(),path='rooms/'+room.id;
  const joined=await call(path+'/join','POST',{displayName:'Guest'});
  const guest=cookieHeader(joined),targetId=joined.headers.get('X-Husky-Visitor-Id');
  assert.equal((await call(path+'/messages','POST',{text:'remove me'},guest)).status,201);
  const {id}=await DB.prepare("SELECT id FROM messages WHERE text='remove me'").first();
  const endpoint=path+'/messages/'+id;
  const readOwner=async()=> (await call(path,'GET',undefined,owner,'',adminKey)).json();
  const before=await readOwner();
  assert.equal((await call(endpoint,'DELETE')).status,403);
  assert.equal((await call(endpoint,'DELETE',undefined,'','wrong')).status,403);
  const dashboard=await call('master','GET',undefined,'',env.D1_DATABASE_SYNC_ID);
  const cookie=cookieHeader(dashboard);
  const master=(url,method,body)=>call(url,method,body,cookie,env.D1_DATABASE_SYNC_ID);
  const first=await (await master(path)).json();
  assert.equal(first.masterActivity[0].text,'Viewed room');
  assert.equal((await master(endpoint,'DELETE')).status,200);
  assert.equal((await master(endpoint,'DELETE')).status,404);
  assert.equal((await master(path+'/mute','POST',{targetId})).status,200);
  const after=await readOwner();
  assert.deepEqual(after.activity,before.activity);
  assert.equal('masterActivity' in after,false);
  assert.equal('masterActivity' in await (await call(path,'GET',undefined,guest)).json(),false);
  assert.deepEqual(after.messages.map(m=>m.id),before.messages.filter(m=>m.id!==id).map(m=>m.id));
  assert.equal(after.members.length,2);
  const {masterActivity}=await (await master(path)).json();
  assert.equal(masterActivity.filter(a=>a.text==='Deleted message #'+id).length,1);
  assert.ok(masterActivity.some(a=>a.text.includes('muted')));
  assert.ok(!JSON.stringify(masterActivity).includes('remove me'));
});
