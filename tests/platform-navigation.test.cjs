const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const html = fs.readFileSync('frontend/index.html', 'utf8');
const navigation = html.slice(html.indexOf('const visitTraining ='), html.indexOf('const art = document.getElementById'));

function createWorkspace() {
  const elements = Object.fromEntries([
    'platformDashboard', 'platformInfo', 'mainContainer', 'platformInfoTitle',
    'platformInfoHeading', 'platformInfoText', 'platformTrainingSummary'
  ].map(id => [id, { hidden: false, textContent: '', classList: { remove() {} } }]));
  const buttons = ['dashboard', 'play', 'coach', 'customize', 'computer', 'training', 'puzzles', 'tournaments', 'leaderboards', 'chat', 'academy']
    .map(page => ({ dataset: { page }, attributes: {}, addEventListener() {},
      setAttribute(key, value) { this.attributes[key] = value; },
      removeAttribute(key) { delete this.attributes[key]; }
    }));
  const tabs = [];
  const context = {
    document: {
      getElementById: id => elements[id],
      querySelectorAll: () => buttons,
      querySelector: () => null
    },
    window: { scrollTo() {} },
    showTab: tab => tabs.push(tab),
    startLocalMatch: () => tabs.push('local')
  };
  vm.createContext(context);
  vm.runInContext(navigation, context);
  return { elements, buttons, tabs, context };
}

test('navigation opens existing views and labels unavailable sections', () => {
  const { elements, buttons, tabs, context } = createWorkspace();
  context.openPlatformPage('computer');
  assert.equal(elements.platformDashboard.hidden, true);
  assert.equal(elements.mainContainer.hidden, false);
  assert.equal(tabs.at(-1), 'computerTab');
  assert.equal(buttons.find(b => b.dataset.page === 'computer').attributes['aria-current'], 'page');
  context.openPlatformPage('tournaments');
  assert.equal(elements.mainContainer.hidden, true);
  assert.equal(elements.platformInfo.hidden, false);
  assert.match(elements.platformInfoHeading.textContent, /coming soon/);
  context.openPlatformPage('dashboard');
  assert.equal(elements.platformDashboard.hidden, false);
  assert.equal(elements.platformInfo.hidden, true);
});

test('local play uses the existing game and training totals reflect attempts', () => {
  const { elements, tabs, context } = createWorkspace();
  context.openPlatformPage('local');
  assert.deepEqual(tabs, ['gameTab', 'local']);
  vm.runInContext('visitTraining.correct = 3; visitTraining.wrong = 1; visitTraining.completed = 1; updatePlatformTraining()', context);
  assert.match(elements.platformTrainingSummary.textContent, /3 solved · 75% accuracy · 1 session ended/);
});
