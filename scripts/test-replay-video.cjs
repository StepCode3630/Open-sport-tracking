const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const point = [6, 46];
const north = [6, 46.001];
const east = [6.001, 46];
const overview = [7, 47];
const metrics = ['24,8 km/h', 'D+ 498 m', '12,52 km'];
const settings = { title: 'Vélo', distance: metrics[2], date: '12 décembre', summary: metrics };
const decoded = [];
const colors = fs.readFileSync(path.join(__dirname, '../app/src/main/res/values/colors.xml'), 'utf8');
const palette = new URLSearchParams();
const expectedCss = {};
const controls = ['prussian-blue', 'platinum', 'sunflower-gold', 'wisteria-blue', 'strawberry-red'];
for (const [, resource, rgb] of colors.matchAll(/<color name="(\w+)">#([0-9A-F]{6})<\/color>/gi)) {
  const name = resource.replaceAll('_', '-');
  palette.set(name, rgb.toLowerCase());
  if (controls.includes(name)) expectedCss['--' + name] = '#' + rgb.toLowerCase();
}
const location = { search: '?' + palette };
const css = {};
let camera, capture, idle, ratio, padding, text, images, result;
let sourcesReady = true;
const canvas = {
  setTransform(r) { assert.equal(r, ratio); },
  fillRect() {},
  measureText: str => ({ width: str.length * 8 }),
  fillText(str, x, y, max) { text.push({ str, x, y, max }); },
  drawImage(image, x, y, w, h) { images.push({ src: image.src, x, y, w, h }); },
};
let overviewPadding;
const classes = new Set();
const document = {
  querySelector: () => ({ offsetHeight: 72 }),
  documentElement: {
    classList: {
      toggle(name, enabled) { if (enabled) classes.add(name); else classes.delete(name); },
      add(name) { classes.add(name); }, remove(name) { classes.delete(name); },
    },
    style: { setProperty(key, value) { css[key] = value; }, removeProperty(key) { delete css[key]; } },
  },
  getElementById: () => ({ hidden: true, getContext() {} }),
  createElement: () => ({ getContext: () => canvas, toDataURL: () => 'jpeg' }),
};
const context = vm.createContext({
  document, location, innerHeight: 640, window: { location, addEventListener() {} },
  URLSearchParams, performance, fetch: () => new Promise(() => {}),
  Image: class {
    naturalWidth = 1200;
    naturalHeight = 900;
    async decode() {
      decoded.push(this.src);
      if (this.src === 'photo/99.jpg') throw Error('bad photo');
    }
  },
  testMap: {
    stop() {}, resize() {}, easeTo() {},
    setPixelRatio(r) { ratio = r; }, getPixelRatio: () => 1,
    setPadding(value) { padding = value; },
    cameraForBounds(_, { padding }) {
      if (typeof padding === 'object') overviewPadding = padding;
      return { center: { toArray: () => overview }, zoom: 8 };
    },
    jumpTo(next) { camera = next; },
    getCenter: () => point, getPitch: () => 0, getBearing: () => 0, getZoom: () => 12,
    queryTerrainElevation: () => 0, getCenterElevation: () => 0,
    once(event, fn) {
      if (event === 'idle') idle = fn;
      else capture = fn;
    },
    triggerRepaint() {
      const render = capture;
      capture = null;
      render?.();
      if (sourcesReady && idle) {
        const ready = idle;
        idle = null;
        ready();
      }
    },
    areTilesLoaded: () => true, getCanvas: () => ({}),
  },
  settings,
});
const source = path.join(__dirname, '../app/src/main/assets/replay/replay.js');
const script = fs.readFileSync(source, 'utf8');

function checkTerrainFollow() {
  let ground = () => 1750;
  let view = { bearing: 0, pitch: 60, zoom: 15 };
  const test = vm.createContext({
    ...context, window: { location, addEventListener() {} }, requestAnimationFrame: () => 1,
    terrainMap: {
      ...context.testMap,
      getMaxPitch: () => 60, getVerticalFieldOfView: () => 36.87,
      getPitch: () => view.pitch, getZoom: () => view.zoom, getBearing: () => view.bearing,
      queryTerrainElevation: coord => ground(coord),
      jumpTo(camera) { view = camera; },
    },
  });
  vm.runInContext(script, test);
  vm.runInContext('map = terrainMap; ready = true; overview = false; pitch = 62', test);
  const update = (time, section = 1) =>
    test.updateReplayPosition(point, point, north, section, time, 0);
  update(0);
  assert.equal(view.elevation, 1750);
  assert.equal(view.pitch, 60);

  // A switchback should widen the view even when both samples coincide.
  const bend = test.cameraTarget(point, north, north, 1, 0, null, true);
  const straight = test.cameraTarget(point, north, [6, 45.999], 1, 0, null, true);
  assert.ok(bend.zoom < straight.zoom);
  assert.equal(bend.bend, 1);
  assert.equal(straight.bend, 0);
  assert.equal(test.cameraTarget(point, north, north, 1, 0, null).zoom, 15.5);
  assert.equal(test.cameraTarget(point, point, north, 1, 0, null, true).bend, 0);

  // A ridge between the marker and camera must matter even when both ends are clear.
  ground = ([, lat]) => lat < 45.998 && lat > 45.996 ? 2200 : 1750;
  const protectedView = test.followCamera(point, 0, 15);
  assert.ok(protectedView.pitch > 20 && protectedView.pitch < 45);
  assert.equal(test.followCamera(point, 180, 15).pitch, 60);
  ground = ([, lat]) => lat < 46 ? 3000 : 1750;
  assert.equal(test.followCamera(point, 0, 15).pitch, 0);
  ground = () => null;
  assert.equal(test.followCamera(point, 0, 15).pitch, 0);

  // An upcoming drop is visible to the preview before it affects the current position.
  ground = ([, lat]) => lat > 46 ? 1600 : 1750;
  update(50);
  test.followFrame(performance.now() + 60);
  const lowered = view.pitch;
  assert.ok(lowered > 0 && lowered < 60);
  ground = () => 1750;
  update(100);
  test.followFrame(performance.now() + 60);
  assert.ok(view.pitch <= lowered);
  const held = view.pitch;
  update(350);
  update(610);
  test.followFrame(performance.now() + 140);
  assert.ok(view.pitch > held && view.pitch < 60);
  update(120, 2);
  assert.equal(view.pitch, 60);
  test.window.replayMotionEnabled = false;
  ground = () => 2130;
  update(150, 2);
  assert.equal(view.elevation, 2130);
  vm.runInContext('overhead = true', test);
  update(180, 2);
  assert.equal(view.pitch, 0);
  test.window.setReplayCamera('FREE');
  ground = () => 900;
  update(200, 2);
  assert.equal(view.elevation, 2130);
}
checkTerrainFollow();

function checkQuality() {
  const ratios = [];
  const test = vm.createContext({ ...context, window: { location, devicePixelRatio: 3, addEventListener() {} },
    qualityMap: { setPixelRatio: value => ratios.push(value), triggerRepaint() {} } });
  vm.runInContext(script, test);
  vm.runInContext('map = qualityMap; clock = {}', test);
  for (let t = 0; t <= 1600; t += 40) test.adaptQuality(t);
  assert.deepEqual(ratios, [2.25]);
  for (let t = 1625; t <= 4700; t += 25) test.adaptQuality(t);
  assert.deepEqual(ratios, [2.25]);
  for (let t = 4710; t <= 7900; t += 10) test.adaptQuality(t);
  assert.deepEqual(ratios, [2.25, 3]);
  for (let t = 7950; t <= 11500; t += 50) test.adaptQuality(t);
  vm.runInContext('clock = null', test);
  test.adaptQuality(11510);
  assert.deepEqual(ratios, [2.25, 3, 2.25, 3]);
}
checkQuality();

function checkPlayback() {
  let now = 0;
  const test = vm.createContext({
    ...context, window: { location, addEventListener() {} },
    performance: { now: () => now }, requestAnimationFrame: () => 1,
    samples: [[point, 0, 1, 0], [east, 1000, 1, 1], [east, 1500, 1, 1],
      [overview, 2000, 2, 1], [north, 2000, 3, 1], [point, 3000, 3, 2]],
  });
  vm.runInContext(script, test);
  const read = expression => vm.runInContext(expression, test);
  read('routeData = { samples }; map = testMap; ready = true; overview = false');
  assert.deepEqual(Array.from(test.replayLines(test.samples), line => [...line]), [[point, east], [north, point]]);
  assert.equal(test.sampleAt(1750)[0], east);
  assert.equal(test.sampleAt(2000)[0], north);
  assert.equal(test.sampleAt(2500)[3], 1.5);
  const sync = test.window.syncReplay;
  sync(0, 2, 800, false);
  test.followFrame(now = 125);
  assert.equal(read('progress'), 0.25);
  sync(230, 2, 1000, false);
  assert.equal(read('progress'), 0.25);
  test.followFrame(now = 130);
  assert.ok(read('progress') > 0.25 && read('progress') < 0.26);
  assert.equal(test.clockTime(425), 830);
  sync(100, 2, 800, false, null, 1);
  assert.equal(read('progress'), 0.1);
  test.window.setReplayCamera('FREE');
  test.followFrame(now = 500);
  assert.equal(read('progress'), 0.8);
  assert.equal(read('clock'), null);
  sync(2000, 1, 0, false, test.samples[3]);
  assert.equal(read('current'), overview);
  sync(200, 1, 3000, false);
  test.followFrame(now = 1500);
  assert.equal(read('progress'), 0.8);
  sync(100, 1, 0, false);
  test.followFrame(now = 1600);
  assert.equal(read('progress'), 0.1);
  test.window.replayMotionEnabled = false;
  sync(500, 1, 3000, false);
  assert.equal(read('clock'), null);
  assert.equal(read('progress'), 0.5);
}
checkPlayback();

function checkTrace(test, exporting) {
  const strokes = [];
  let marker, projections = 0, zoom = 9;
  const pen = {
    setTransform() {}, clearRect() {}, beginPath() {}, fill() {}, fillRect() {},
    stroke(path) { if (path) strokes.push(path); },
    arc(x, y) { marker = [x, y]; },
  };
  test.window.devicePixelRatio = 2;
  test.document = { ...document, getElementById: () => ({
    clientWidth: 360, clientHeight: 640, getContext: () => pen,
  }) };
  test.Path2D = class extends Array {
    moveTo(x, y) { this.push(['M', x, y]); }
    lineTo(x, y) { this.push(['L', x, y]); }
  };
  test.maplibregl = { LngLatBounds: class {
    west = Infinity; east = -Infinity; south = Infinity; north = -Infinity;
    extend([x, y]) {
      this.west = Math.min(this.west, x);
      this.east = Math.max(this.east, x);
      this.south = Math.min(this.south, y);
      this.north = Math.max(this.north, y);
    }
    getWest() { return this.west; } getEast() { return this.east; }
    getSouth() { return this.south; } getNorth() { return this.north; }
  } };
  const visible = new test.maplibregl.LngLatBounds();
  visible.extend([-180, -90]);
  visible.extend([180, 90]);
  test.traceMap = {
    getCenter: () => ({ lng: 0, lat: 0 }), getBearing: () => 90, getPitch: () => 62,
    getBounds: () => visible, getZoom: () => zoom,
    project([x, y]) { projections++; return { x, y }; },
  };
  vm.runInContext(script, test);
  const line = Array.from({ length: 1001 }, (_, i) => [i / 10000, i === 200 ? 0.01 : 0]);
  const chunks = test.routeChunks([line, [north, east]]);
  test.bands = '1'.repeat(400) + '3'.repeat(601);
  vm.runInContext("map = traceMap; current = [0, 0]; routeData = { GRADE: bands }; coloring = 'GRADE'", test);
  function draw(progress) {
    strokes.length = projections = 0;
    vm.runInContext('progress = ' + progress, test);
    test.drawTrace(chunks);
  }
  draw(512.5);
  const [route, , completed, slow, fast] = strokes;
  assert.ok(route.some(([, x, y]) => x === 0.02 && y === 0.01));
  assert.deepEqual(route.at(-2), ['M', ...north]);
  assert.deepEqual(slow.at(-1), ['L', 0.04, 0]);
  assert.deepEqual(fast[0], ['M', 0.04, 0]);
  assert.ok(Math.abs(marker[0] - 0.05125) < 1e-10);
  assert.deepEqual(fast.at(-1), ['L', ...marker]);
  assert.deepEqual(completed.at(-1), fast.at(-1));
  if (exporting) assert.equal(route.filter(([op]) => op === 'L').length, 1001);
  else assert.ok(projections < 50);
  draw(10.5);
  assert.equal(strokes[4].length, 0);
  assert.ok(Math.abs(marker[0] - 0.00105) < 1e-10);
  if (!exporting) {
    const zoomFor = test.traceZoom();
    assert.equal(zoomFor(chunks[0].bounds), zoom);
    assert.ok(zoomFor(chunks.at(-1).bounds) < zoom);
  }
  test.traceMap.getPitch = () => 0;
  zoom = 18;
  draw(10.5);
  assert.ok(projections >= 1001);
}

for (const exporting of [true, false]) {
  const location = { search: '?' + palette + '&dark=1&outdoor=1&export=' + exporting };
  const test = vm.createContext({ ...context, location, window: { location, addEventListener() {} } });
  checkTrace(test, exporting);
  const style = { sources: {}, layers: [
    { type: 'background' },
    { type: 'line', 'source-layer': 'transportation' },
    { type: 'symbol', id: 'highway-name-minor' },
  ] };
  test.styleTerrainMap(style);
  assert.equal(style.layers.length, exporting ? 3 : 2);
  assert.equal(style.layers[0].paint['background-color'],
    exporting ? '#242f40' : '#' + palette.get('recording-map-night-contrast'));
  assert.equal(style.layers[1].paint['line-opacity'], exporting ? 0.55 : 1);
}
vm.runInContext(script, context);
assert.equal(Object.keys(expectedCss).length, controls.length);
assert.equal(vm.runInContext('nightPaper', context), '#' + palette.get('recording-map-night'));
assert.deepEqual(css, expectedCss);
assert.equal(classes.has('dark'), false);
context.window.setReplayAppearance(true);
assert.equal(classes.has('dark'), true);
assert.equal(vm.runInContext('dark', context), false);
context.window.setReplayAppearance(false);
assert.equal(classes.has('dark'), false);
vm.runInContext('map = testMap; ready = true; pitch = 62; routeData = { video: settings }', context);

async function frame(data = {}, ahead = point, section = 1, size = [720, 1280]) {
  text = [];
  images = [];
  result = null;
  const port = { postMessage(message) { result = message; } };
  await context.renderVideoFrame(port, point, point, ahead, section, 0, 0, ...size, 30,
    { overview: 0, metrics: [], ...data });
  assert.equal(result, data.memory?.id === 99 ? 'asset' : 'jpeg');
  return [camera.bearing, camera.zoom];
}

async function checkLoading(language) {
  const location = { search: '?' + palette + '&lang=' + language };
  const message = {};
  let cached, initial, installed, resolveStyle;
  const requests = [];
  const handlers = {};
  const cache = {
    match: async () => cached?.clone(),
    async put(url, response) {
      assert.equal(url, 'https://tiles.openfreemap.org/styles/liberty');
      cached = response;
    },
  };
  const status = { hidden: false, querySelector: () => message };
  const retry = { hidden: true };
  const test = vm.createContext({
    ...context, location, AbortSignal, Response,
    window: { location, addEventListener() {}, caches: { open: async () => cache } },
    document: { ...document, getElementById: id => id === 'status' ? status : id === 'retry' ? retry : id === 'map' ? { setAttribute() {} } : document.getElementById(id) },
    maplibregl: {
      LngLatBounds: class { extend() {} },
      Map: class {
        constructor({ style }) {
          initial = style;
          return {
            ...context.testMap, on() {}, once(name, fn) { handlers[name] = fn; },
            getCanvas: () => ({ after() {}, addEventListener() {} }),
            setStyle(style) { installed = style; handlers['style.load'](); },
          };
        }
      },
    },
  });
  test.fetch = async (url, options) => {
    if (url === 'route.json') {
      assert.equal(options.cache, 'no-store');
      return Response.json({ samples: [[point, 0, 1, 0], [east, 1000, 1, 1]] });
    }
    requests.push(options.cache);
    return new Promise(resolve => { resolveStyle = resolve; });
  };
  vm.runInContext(script, test);
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(initial.terrain, undefined);
  handlers['style.load']();
  assert.equal(vm.runInContext('ready', test), true);
  const loading = handlers.render();
  resolveStyle(new Response('', { status: 503 }));
  await loading;
  assert.equal(retry.hidden, false);
  assert.equal(message.textContent, language === 'en' ? 'Map offline. Showing track only.' : 'Carte hors ligne. Tracé seul.');
  test.window.setReplayCamera('FREE');
  test.window.syncReplay(500, 1, 0, false);
  const retrying = retry.onclick();
  await new Promise(resolve => setImmediate(resolve));
  resolveStyle(Response.json({ version: 8, sources: {}, layers: [] }));
  await retrying;
  assert.equal(installed.terrain.source, 'replay-terrain');
  assert.equal(status.hidden, true);
  assert.equal(vm.runInContext('!following && progress === 0.5', test), true);
  const raw = await test.basemapStyle(false);
  assert.equal(raw.terrain, undefined);
  assert.deepEqual(requests, ['default', 'reload']);
}

async function check() {
  await checkLoading('fr');
  await checkLoading('en');
  // A cold map can render an empty tile set before the basemap and DEM sources arrive.
  sourcesReady = false;
  images = [];
  text = [];
  const sent = [];
  await context.renderVideoFrame({ postMessage: data => sent.push(data) },
    point, point, east, 1, 0, 0, 960, 540, 24, { intro: true, overview: 1 });
  context.testMap.triggerRepaint();
  assert.deepEqual(sent, []);
  sourcesReady = true;
  context.testMap.triggerRepaint();
  assert.deepEqual(sent, ['jpeg']);
  await frame({}, east, 1, [960, 540]);
  assert.equal(idle, null);
  context.window.finishVideo();
  assert.equal(overviewPadding.bottom - overviewPadding.top, 72);

  // A stopped frame must not inherit the interactive player's heading or zoom.
  for (const direction of [north, east]) {
    context.updateReplayPosition(point, point, direction, 1, 0, 0, true);
    assert.deepEqual(await frame(), [-20, 15.5]);
    const moving = await frame({}, east);
    assert.deepEqual(await frame(), moving);
    assert.deepEqual(await frame({}, point, 2), [-20, 15.5]);
    context.window.finishVideo();
  }

  settings.logo = true;
  for (const [w, h] of [[360, 640], [640, 360], [360, 360]]) {
    for (const scale of [1.5, 2, 3]) {
      const draw = data => frame(data, east, 1, [w * scale, h * scale]);
      decoded.length = 0;
      await draw({ intro: true, overview: 1 });
      assert.equal(css['--video-width'], w + 'px');
      assert.equal(css['--video-height'], h + 'px');
      assert.equal(ratio, scale);
      assert.deepEqual([...camera.center], overview);
      assert.equal(camera.pitch, 0);
      assert.equal(text[0].str, settings.title);
      assert.ok(text[1].str.includes(settings.date));
      assert.ok(text[1].x + text[1].max < images[2].x);

      await draw({ intro: true, overview: 0.5 });
      assert.equal(camera.pitch, 31);
      assert.equal(camera.bearing, 45);
      assert.ok(camera.center[0] > point[0] && camera.center[0] < overview[0]);
      const memory = { id: 1, photo: true, text: '<b>La montée</b> '.repeat(100) };
      const highlight = 'Point culminant · 1 300 m';
      for (let i = 0; i < 2; i++) await draw({ metrics, highlight, memory });
      assert.deepEqual(decoded, ['logo.png', 'photo/1.jpg']);
      assert.deepEqual([...camera.center], point);
      assert.equal(camera.pitch, 62);
      assert.equal(camera.bearing, 90);
      const marker = (h + padding.top - padding.bottom) / 2;
      const [, , logo, photo] = images;
      assert.ok(text[0].x + text[0].max < logo.x);
      assert.equal(text[1].str, highlight);
      assert.ok(text[1].y < marker - 10 && photo.y > marker + 10);
      assert.ok(text[2].x > photo.x + photo.w && text[2].str.startsWith('<b>'));
      assert.ok(text.at(-2).str.endsWith('…'));
      assert.ok(text.at(-1).str.includes('OpenStreetMap'));
      assert.ok(text.at(-1).y > photo.y + photo.h + 10);
      await draw({ memory: { ...memory, text: '' } });
      assert.equal(text.length, 1);
      assert.ok(Math.abs(images[3].x + images[3].w / 2 - w / 2) < 0.01);
      await draw({ memory: { ...memory, photo: false } });
      assert.equal(images.length, 3);
      await draw({ outro: true, overview: 1 });
      assert.ok(metrics.every(value => text[1].str.includes(value)));
      await draw({ memory: { ...memory, id: 99 } });
      assert.equal(images.length, 0);
      context.window.finishVideo();
      assert.deepEqual(css, expectedCss);
    }
  }
  settings.overhead = true;
  settings.logo = false;
  await frame({}, east);
  assert.equal(camera.pitch, 0);
  assert.equal(camera.bearing, 0);
  assert.equal(text.length, 1);
  assert.equal(images.length, 2);
  const pending = context.renderVideoFrame({ postMessage: () => assert.fail('late frame') },
    point, point, east, 1, 0, 0, 720, 1280, 30, { memory: { photo: true, id: 2 } });
  context.window.finishVideo();
  await pending;

  const messages = [];
  context.messages = messages;
  vm.runInContext('events = { postMessage: value => messages.push(value) }; following = true', context);
  context.testMap.getBearing = () => -35;
  context.testMap.easeTo = options => { camera = options; };
  vm.runInContext('reportBearing()', context);
  context.testMap.getBearing = () => -35.1;
  context.reportBearing();
  context.window.resetReplayNorth();
  assert.deepEqual(messages, ['bearing:-35', 'free']);
  assert.deepEqual({ ...camera }, { bearing: 0, duration: 500 });
  context.window.replayMotionEnabled = false;
  context.window.resetReplayNorth();
  assert.equal(camera.duration, 0);
}
check().catch(error => { console.error(error); process.exitCode = 1; });
