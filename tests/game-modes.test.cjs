const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

function workspace() {
  const html = fs.readFileSync('frontend/index.html', 'utf8');
  const values = {timeControl:'5', gameVariant:'standard', computerPlayerName:'Player', playerSide:'white', computerDifficulty:'2'};
  const elements = new Map();
  const document = {
    querySelectorAll() { return []; },
    getElementById(id) {
      if (!elements.has(id)) elements.set(id, {value:values[id] || '', checked:false, style:{},
        classList:{add(){}, remove(){}, toggle(){}}, appendChild() {}});
      return elements.get(id);
    },
    createElement() { return {appendChild(){}, classList:{add(){}, remove(){}}, style:{}}; }
  };
  const context = vm.createContext({
    document, window:{location:{protocol:'http:', origin:'http://localhost'}, addEventListener(){}},
    localStorage:{getItem(){return null;}, setItem(){}}, setTimeout(){}, clearTimeout(){},
    setInterval(){}, clearInterval(){}, structuredClone, console, Date, URLSearchParams
  });
  vm.runInContext(html.slice(html.indexOf('<script>') + 8, html.indexOf('</script>')), context);
  vm.runInContext('drawBoard = updateInfo = updateClock = updateCapturedDisplay = resetCoachSession = updateCoachLiveUI = addChatMessage = showMsg = setSpectatorControls = () => {};', context);
  return context;
}

test('local game starts and advances turns', () => {
  const ctx = workspace();
  vm.runInContext('startLocalMatch(); makeMove(6,4,4,4)', ctx);
  assert.equal(vm.runInContext('turn', ctx), 'black');
  assert.equal(vm.runInContext('vsComputer || online || trainingMode', ctx), false);
  assert.equal(vm.runInContext('board[4][4].type', ctx), 'pawn');
});

test('computer mode starts and can choose a legal reply', () => {
  const ctx = workspace();
  vm.runInContext('startComputerGame(); makeMove(6,4,4,4)', ctx);
  assert.equal(vm.runInContext('vsComputer', ctx), true);
  assert.equal(vm.runInContext('turn', ctx), 'black');
  assert.equal(vm.runInContext('Boolean(getComputerMove())', ctx), true);
});
