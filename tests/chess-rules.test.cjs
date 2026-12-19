const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const html = fs.readFileSync('frontend/index.html', 'utf8');
function section(start, end) {
  return html.slice(html.indexOf(start), html.indexOf(end, html.indexOf(start)));
}
const rules = section('function createRuleState(', 'let ruleState =') +
  section('function applyRuleMove(', 'function inBounds(') +
  section('function findKing(', 'function applyRuleMove(') +
  section('function inBounds(', 'function getAllMoves(');

function position(fen) {
  const types = { p: 'pawn', n: 'knight', b: 'bishop', r: 'rook', q: 'queen', k: 'king' };
  const board = fen.split(' ')[0].split('/').map(rank => [...rank].flatMap(c =>
    /[1-8]/.test(c) ? Array(Number(c)).fill(null) : [{ type: types[c.toLowerCase()], color: c === c.toUpperCase() ? 'white' : 'black' }]));
  const ctx = vm.createContext({ board, fen });
  vm.runInContext(rules + '\nvar ruleState = createRuleState(fen);', ctx);
  return ctx;
}

function has(ctx, r, c, tr, tc) {
  return vm.runInContext(`getMoves(${r}, ${c}).some(m => m.row === ${tr} && m.col === ${tc})`, ctx);
}
function move(ctx, r, c, tr, tc, promotion = null) {
  assert.equal(has(ctx, r, c, tr, tc), true);
  ctx.promotion = promotion;
  vm.runInContext(`ruleState = applyRuleMove(board, ruleState, ${r}, ${c}, ${tr}, ${tc}, promotion)`, ctx);
}

test('both castles move the rook and king', () => {
  for (const [dest, rookDest, rookFrom] of [[6, 5, 7], [2, 3, 0]]) {
    const ctx = position('4k3/8/8/8/8/8/8/R3K2R w KQ -');
    move(ctx, 7, 4, 7, dest);
    assert.equal(ctx.board[7][dest].type, 'king');
    assert.equal(ctx.board[7][rookDest].type, 'rook');
    assert.equal(ctx.board[7][rookFrom], null);
    assert.equal(ctx.ruleState.whiteK, false);
    assert.equal(ctx.ruleState.whiteQ, false);
  }
});

test('castling is forbidden in check, through attack, and after king or rook moves', () => {
  assert.equal(has(position('k3r3/8/8/8/8/8/8/4K2R w K -'), 7, 4, 7, 6), false);
  assert.equal(has(position('k4r2/8/8/8/8/8/8/4K2R w K -'), 7, 4, 7, 6), false);
  const king = position('4k3/8/8/8/8/8/8/R3K2R w KQ -');
  move(king, 7, 4, 6, 4);
  move(king, 6, 4, 7, 4);
  assert.equal(has(king, 7, 4, 7, 6), false);
  const rook = position('4k3/8/8/8/8/8/8/R3K2R w KQ -');
  move(rook, 7, 7, 6, 7);
  move(rook, 6, 7, 7, 7);
  assert.equal(has(rook, 7, 4, 7, 6), false);
  assert.equal(has(rook, 7, 4, 7, 2), true);
});

test('en passant removes the pawn and expires after one move', () => {
  const ctx = position('4k3/3p4/8/4P3/8/8/8/4K3 b - -');
  move(ctx, 1, 3, 3, 3);
  assert.equal(has(ctx, 3, 4, 2, 3), true);
  move(ctx, 3, 4, 2, 3);
  assert.equal(ctx.board[3][3], null);
  assert.equal(ctx.board[2][3].color, 'white');
  const expired = position('4k3/3p4/8/4P3/8/8/8/4K3 b - -');
  move(expired, 1, 3, 3, 3);
  move(expired, 7, 4, 6, 4);
  assert.equal(has(expired, 3, 4, 2, 3), false);
});

test('en passant cannot expose the king', () => {
  const ctx = position('4k3/3p4/8/4P2K/8/8/8/8 b - -');
  move(ctx, 1, 3, 3, 3);
  assert.equal(has(ctx, 3, 4, 2, 3), true);
  const pinned = position('4k3/5p2/8/r5PK/8/8/8/8 b - -');
  move(pinned, 1, 5, 3, 5);
  assert.equal(has(pinned, 3, 6, 2, 5), false);
});

test('promotion, checkmate and stalemate', () => {
  const promotion = position('4k3/P7/8/8/8/8/8/4K3 w - -');
  move(promotion, 1, 0, 0, 0, 'knight');
  assert.equal(promotion.board[0][0].type, 'knight');
  const mate = position('rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq -');
  assert.equal(vm.runInContext('checkmate("white")', mate), true);
  const stale = position('7k/5Q2/6K1/8/8/8/8/8 b - -');
  assert.equal(vm.runInContext('stalemate("black")', stale), true);
});
