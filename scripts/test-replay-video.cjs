const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const location = { search: '' };
const document = {
  documentElement: { classList: { toggle() {} } },
  getElementById: () => ({ hidden: true, getContext() {} }),
};
const context = vm.createContext({
  document, location, window: { location, addEventListener() {} },
  URLSearchParams, performance, fetch: () => new Promise(() => {}),
});
const source = path.join(__dirname, '../app/src/main/assets/replay/replay.js');
vm.runInContext(fs.readFileSync(source, 'utf8'), context);

let camera;
context.testMap = {
  jumpTo(next) { camera = next; },
  getBearing: () => camera.bearing,
  getZoom: () => camera.zoom,
  queryTerrainElevation: () => 0,
  once() {}, triggerRepaint() {},
};
vm.runInContext('map = testMap; ready = true; pitch = 62', context);
const point = [6, 46];
const north = [6, 46.001];
const east = [6.001, 46];
function frame(ahead, section = 1) {
  context.renderVideoFrame(null, point, point, ahead, section, 0, 0, 720, 1280, 30);
  return [camera.bearing, camera.zoom];
}

// A stopped frame must not inherit the interactive player's heading or zoom.
for (const direction of [north, east]) {
  context.window.updateReplayPosition(point, point, direction, 1, 0, 0, true);
  vm.runInContext('video = {}', context);
  assert.deepEqual(frame(point), [-20, 15.5]);
  const moving = frame(east);
  assert.deepEqual(frame(point), moving);
  assert.deepEqual(frame(point, 2), [-20, 15.5]);
}
