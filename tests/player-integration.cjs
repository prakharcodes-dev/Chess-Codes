const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const net = require('node:net');
const os = require('node:os');
const { spawn } = require('node:child_process');
const { once } = require('node:events');

async function main() {
  const build = path.resolve('.test-build');
  fs.mkdirSync(build, { recursive: true });
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'chesscodes-integration-'));
  const socket = net.createServer();
  socket.listen(0, '127.0.0.1');
  await once(socket, 'listening');
  const port = socket.address().port;
  await new Promise(resolve => socket.close(resolve));
  const base = `http://127.0.0.1:${port}`;
  const java = process.env.TEST_JAVA || 'java';
  const driver = process.env.TEST_H2_JAR;
  if (!driver) throw new Error('Set TEST_H2_JAR to the H2 2.4.240 jar path');
  let child;
  async function start() {
    child = spawn(java, ['-cp', [build, driver].join(path.delimiter), 'ChessServe'], {
      env: { ...process.env, PORT: String(port), DATABASE_URL: 'jdbc:h2:file:' + path.join(dir, 'db').replaceAll('\\', '/') },
      stdio: ['ignore', 'pipe', 'pipe']
    });
    let output = '';
    child.stdout.on('data', data => output += data);
    child.stderr.on('data', data => output += data);
    for (let i = 0; i < 150; i++) {
      if (child.exitCode !== null) throw new Error('Server exited: ' + output);
      try { if ((await fetch(base + '/health')).ok) return; } catch {}
      await new Promise(resolve => setTimeout(resolve, 100));
    }
    throw new Error('Server startup timed out: ' + output);
  }
  async function stop() {
    if (child && child.exitCode === null) {
      const done = once(child, 'exit');
      child.kill();
      await done;
    }
  }
  async function request(url, cookie, method = 'GET', fields = null) {
    return fetch(base + url, { method, headers: {
      'X-ChessCodes': '1', ...(cookie ? { Cookie: cookie } : {})
    }, ...(fields ? { body: new URLSearchParams(fields) } : {}) });
  }
  async function create(name) {
    const res = await request('/api/guest', null, 'POST', {username:name, avatar:'fox', accent:'blue'});
    assert.equal(res.status, 200);
    const cookie = res.headers.get('set-cookie').split(';')[0];
    assert.match(res.headers.get('set-cookie'), /HttpOnly/);
    assert.match(res.headers.get('set-cookie'), /SameSite=Lax/);
    return { cookie, player: (await res.json()).player };
  }
  try {
    await start();
    const a = await create('Alice Test'), b = await create('Bob Test');
    assert.notEqual(a.player.id, b.player.id);
    assert.equal((await request('/api/guest', null, 'POST', {username:'alice test', avatar:'fox', accent:'blue'})).status, 409);
    assert.equal((await request('/api/history')).status, 401);
    assert.equal((await request('/api/guest', null, 'PUT', {username:'Other Name', avatar:'fox', accent:'blue'})).status, 401);
    assert.equal((await (await request('/api/guest', a.cookie)).json()).player.id, a.player.id);
    assert.equal((await request('/api/guest', a.cookie, 'PUT', {username:'Alice Edited', avatar:'owl', accent:'teal'})).status, 200);
    assert.equal((await (await request('/api/guest', b.cookie)).json()).player.username, 'Bob Test');
    const room = await (await request('/create', a.cookie)).json();
    const join = await request('/join?gameId=' + room.gameId, b.cookie);
    assert.match(await join.text(), /^black:/);
    const move = (guest, coords) => request('/sendMove?' + new URLSearchParams({
      gameId:room.gameId, playerId:guest.player.id, move:coords
    }), guest.cookie);
    assert.equal((await move(a, '6,4,3,4')).status, 400);
    assert.equal((await request('/sendMove?' + new URLSearchParams({
      gameId:room.gameId, playerId:a.player.id, move:'6,4,3,4'
    }), b.cookie)).status, 403);
    assert.equal((await move(a, '6,5,5,5')).status, 200);
    assert.equal((await move(b, '1,4,3,4')).status, 200);
    assert.equal((await move(a, '6,6,4,6')).status, 200);
    assert.equal((await move(b, '0,3,4,7')).status, 200);
    const history = await (await request('/api/history', a.cookie)).json();
    assert.equal(history.games.length, 1);
    assert.equal(history.games[0].result, 'loss');
    assert.equal((await (await request('/api/stats', b.cookie)).json()).wins, 1);
    const abandoned = await (await request('/create', a.cookie)).json();
    assert.ok(abandoned.gameId);
    assert.equal((await request('/join?gameId=' + abandoned.gameId, b.cookie)).status, 200);
    assert.equal((await request('/sendMove?' + new URLSearchParams({
      gameId:abandoned.gameId, playerId:a.player.id, move:'6,4,4,4'
    }), a.cookie)).status, 200);
    await stop();
    await start();
    assert.equal((await (await request('/api/guest', a.cookie)).json()).player.username, 'Alice Edited');
    assert.equal((await (await request('/api/history', a.cookie)).json()).games.length, 1);
    assert.equal((await (await request('/api/history', b.cookie)).json()).games[0].result, 'win');
    console.log('Guest creation, editing, isolation, legal game, history and restart passed');
  } finally {
    await stop();
    fs.rmSync(dir, { recursive:true, force:true });
  }
}

main().catch(error => { console.error(error); process.exitCode = 1; });
