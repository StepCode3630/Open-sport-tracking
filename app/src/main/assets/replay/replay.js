const statusLabel = document.getElementById('status');
const trace = document.getElementById('trace');
const pen = trace.getContext('2d');
const terrainSource = 'replay-terrain';
let map;
let current;
let progress = 0;
const dark = new URLSearchParams(location.search).get('dark') === '1';
document.documentElement.classList.toggle('dark', dark);
const retry = document.getElementById('retry');
retry.onclick = () => events?.postMessage('retry');

function showFailure(message) {
  statusLabel.hidden = false;
  statusLabel.querySelector('span').textContent = message;
  retry.hidden = false;
}
let following = true;
let overhead = false;
let events;
let videoPort;
window.addEventListener('message', event => {
  if (!event.ports.length) return;
  if (event.data === 'video') {
    const port = event.ports[0];
    videoPort = port;
    port.onmessage = ({ data }) => {
      if (videoPort === port) renderVideoFrame(port, ...JSON.parse(data));
    };
    return;
  }
  if (event.data !== 'replay') return;
  events = event.ports[0];
  if (ready) events.postMessage('ready');
});
window.replayMotionEnabled = new URLSearchParams(window.location.search).get('motion') !== '0';
let viewportInsets = { top: 0, bottom: 0, left: 0, right: 0 };

let target;
let ready = false;
let overview = true;
let routeBounds;
let routeData;
let coloring = '';
window.setReplayColor = metric => {
  coloring = metric;
  map?.triggerRepaint();
};
let pitch = 0;
let animation;
let lastFrame;
let transitioning = false;

function cameraTarget(center, behind, ahead, section, time, last) {
  const previous = last?.section === section ? last : null;
  const east = (ahead[0] - behind[0]) * Math.cos(center[1] * Math.PI / 180);
  const north = ahead[1] - behind[1];
  const span = Math.hypot(east, north) * 111320;
  // Hold the heading during stops and small GPS fluctuations.
  const bearing = span < 4 ? previous?.bearing ?? -20 : Math.atan2(east, north) * 180 / Math.PI;
  const zoom = span < 4 ? previous?.zoom ?? 15.5 :
    Math.max(9, Math.min(15.5, 15 - Math.log2(span / 100)));
  return { center, bearing, zoom, section, time };
}

function followFrame(now) {
  animation = undefined;
  if (overview || !following || transitioning || !ready || !target) return;
  const elapsed = Math.max(1, Math.min(80, now - lastFrame));
  lastFrame = now;
  const bearing = overhead ? 0 : target.bearing;
  const turn = (bearing - map.getBearing() + 540) % 360 - 180;
  const zoomDelta = target.zoom - map.getZoom();
  const remaining = Math.max(0, target.arrival - now);
  const fraction = elapsed / (remaining + elapsed);
  progress += (target.progress - progress) * fraction;
  current = current.map((value, i) => value + (target.center[i] - value) * fraction);
  const settled = !remaining && Math.abs(turn) < 0.1 && Math.abs(zoomDelta) < 0.005;
  const maxTurn = elapsed * 0.09;
  map.jumpTo({
    center: current,
    bearing: settled ? bearing : map.getBearing() +
      Math.max(-maxTurn, Math.min(maxTurn, turn * (1 - Math.exp(-elapsed / 240)))),
    zoom: settled ? target.zoom : map.getZoom() + zoomDelta * (1 - Math.exp(-elapsed / 550)),
  });
  if (!settled) animation = requestAnimationFrame(followFrame);
}

function startFollowing() {
  if (overview || animation !== undefined || !target || !following || !ready || transitioning) return;
  lastFrame = performance.now();
  animation = requestAnimationFrame(followFrame);
}

window.updateReplayPosition = (center, behind, ahead, section, time, routeProgress, showOverview = false) => {
  const cut = !target || section !== target.section || time < target.time || time - target.time > 300;
  target = cameraTarget(center, behind, ahead, section, time, target);
  target.progress = routeProgress;
  target.arrival = performance.now() + (cut ? 0 : 55);
  if (overview !== showOverview) {
    overview = showOverview;
    progress = routeProgress;
    current = center;
    if (ready && following) {
      applyPadding();
      frameRoute(900);
    } else map?.triggerRepaint();
    return;
  }
  if (overview || !ready || !following || transitioning || !window.replayMotionEnabled || cut) {
    progress = routeProgress;
    current = center;
    if (overview || !ready || !following || transitioning) map?.triggerRepaint();
    else if (!window.replayMotionEnabled) map.jumpTo({ center });
    else map.jumpTo({ center, bearing: overhead ? 0 : target.bearing, zoom: target.zoom });
    return;
  }
  startFollowing();
};

function frameRoute(duration) {
  if (!ready || !following) return;
  const motion = window.replayMotionEnabled;
  if (overview) {
    map.stop();
    const margin = Math.max(0, Math.min(38, (innerHeight - viewportInsets.top - viewportInsets.bottom) / 5));
    const camera = map.cameraForBounds(routeBounds, { padding: margin, maxZoom: 16, bearing: 0 });
    if (camera) map.easeTo({ ...camera, pitch: 0, duration: motion ? duration : 0 });
    return;
  }
  const bearing = overhead ? 0 : (motion && target ? target.bearing : -20);
  const zoom = motion && target ? target.zoom : 14.5;
  map.stop();
  transitioning = true;
  map.once('moveend', () => {
    transitioning = false;
    if (motion) startFollowing();
  });
  map.easeTo({ center: current, bearing, zoom, pitch: overhead ? 0 : pitch, duration: motion ? duration : 0 });
}

function releaseCamera() {
  if (!following) return;
  following = false;
  events?.postMessage('free');
}

window.setReplayCamera = mode => {
  const follow = mode !== 'FREE';
  const northUp = mode === 'OVERHEAD';
  if (following === follow && overhead === northUp) return;
  following = follow;
  overhead = northUp;
  if (!ready) return;
  if (following) {
    applyPadding();
    frameRoute(650);
  }
};

window.recenterReplayMap = () => {
  following = true;
  frameRoute(700);
};

function applyPadding() {
  const { top, bottom } = viewportInsets;
  const lead = !overview && !overhead && window.replayMotionEnabled ? Math.max(0, innerHeight - top - bottom) * 0.2 : 0;
  map.setPadding({ ...viewportInsets, top: top + lead });
}

window.setReplayInsets = (top, bottom, left, right) => {
  viewportInsets = { top, bottom, left, right };
  for (const [edge, value] of Object.entries(viewportInsets)) {
    document.documentElement.style.setProperty(`--replay-${edge}`, `${value}px`);
  }
  if (map) {
    const moving = map.isMoving();
    applyPadding();
    if (overview) frameRoute(moving ? 700 : 0);
  }
};

function routeChunks(lines) {
  const chunks = [];
  let firstEdge = 0;
  for (const line of lines) {
    for (let offset = 0; offset < line.length - 1; offset += 63) {
      const points = line.slice(offset, offset + 64);
      const bounds = new maplibregl.LngLatBounds();
      points.forEach(point => bounds.extend(point));
      chunks.push({ points, bounds, firstEdge });
      firstEdge += points.length - 1;
    }
  }
  return chunks;
}

function drawTrace(chunks) {
  const ratio = video?.pixelRatio ?? window.devicePixelRatio;
  const width = Math.round(trace.clientWidth * ratio);
  const height = Math.round(trace.clientHeight * ratio);
  if (trace.width !== width) trace.width = width;
  if (trace.height !== height) trace.height = height;
  pen.setTransform(ratio, 0, 0, ratio, 0, 0);
  pen.clearRect(0, 0, trace.clientWidth, trace.clientHeight);
  const visible = map.getBounds();
  const route = new Path2D();
  const completed = new Path2D();
  const bands = routeData[coloring];
  const slow = new Path2D();
  const fast = new Path2D();
  let position = map.project(current);
  for (const { points, bounds, firstEdge } of chunks) {
    if (bounds.getEast() < visible.getWest() || bounds.getWest() > visible.getEast() ||
        bounds.getNorth() < visible.getSouth() || bounds.getSouth() > visible.getNorth()) continue;
    const done = progress - firstEdge;
    let previousPoint;
    points.forEach((coordinate, index) => {
      const projected = map.project(coordinate);
      const { x, y } = projected;
      if (index === 0) {
        previousPoint = projected;
        route.moveTo(x, y);
        completed.moveTo(x, y);
        return;
      }
      route.lineTo(x, y);
      if (index <= done) {
        completed.lineTo(x, y);
      } else if (index - 1 < done) {
        // Keep the marker on the active edge while the camera smooths over corners.
        const fraction = done - (index - 1);
        const previous = points[index - 1];
        position = map.project(previous.map((value, i) => value + (coordinate[i] - value) * fraction));
        completed.lineTo(position.x, position.y);
      }
      if (bands && index - 1 < done) {
        const band = bands[firstEdge + index - 1];
        const path = band === '1' ? slow : band === '3' ? fast : null;
        const end = index <= done ? projected : position;
        path?.moveTo(previousPoint.x, previousPoint.y);
        path?.lineTo(end.x, end.y);
      }
      previousPoint = projected;
    });
  }
  pen.lineCap = 'round';
  pen.lineJoin = 'round';
  pen.strokeStyle = '#242f40';
  pen.lineWidth = 7;
  pen.stroke(route);
  pen.lineWidth = 4;
  pen.strokeStyle = '#e5e5e5';
  pen.stroke(route);
  pen.strokeStyle = '#cca43b';
  pen.stroke(completed);
  if (bands) {
    pen.strokeStyle = '#55bcf5';
    pen.stroke(slow);
    pen.strokeStyle = '#ff7945';
    pen.stroke(fast);
  }

  const start = map.project(chunks[0].points[0]);
  const last = chunks[chunks.length - 1].points;
  const finish = map.project(last[last.length - 1]);
  drawDot(start, 10, '#fff', '#242f40');
  drawFinish(finish);
  drawDot(position, 7, '#242f40', '#fff');
}

function drawDot({ x, y }, radius, fill, outline) {
  pen.beginPath();
  pen.arc(x, y, radius, 0, 2 * Math.PI);
  pen.fillStyle = fill;
  pen.fill();
  pen.lineWidth = 2;
  pen.strokeStyle = outline;
  pen.stroke();
}

function drawFinish({ x, y }) {
  pen.fillStyle = '#242f40';
  pen.fillRect(x - 1, y - 26, 3, 26);
  pen.fillRect(x, y - 26, 18, 14);
  pen.fillStyle = '#fff';
  for (let row = 0; row < 3; row++) {
    for (let column = row % 2; column < 4; column += 2) {
      pen.fillRect(x + 1 + column * 4, y - 25 + row * 4, 4, 4);
    }
  }
}

function styleTerrainMap(style) {
  const ink = dark ? '#f4f6fb' : '#242f40';
  const halo = dark ? '#182432' : '#ffffff';
  style.layers = style.layers.filter(layer =>
    !['building-3d', 'road_one_way_arrow', 'road_one_way_arrow_opposite'].includes(layer.id) &&
    !(dark && layer.type === 'raster'));
  for (const layer of style.layers) {
    const source = layer['source-layer'];
    const paint = layer.paint ??= {};
    if (layer.type === 'line' && source === 'transportation') paint['line-opacity'] = 0.55;
    if (layer.type === 'symbol' && ['poi', 'transportation_name'].includes(source)) {
      layer.minzoom = Math.max(15, layer.minzoom || 0);
    }
    if (source === 'poi' && layer.layout) delete layer.layout['icon-image'];
    if (layer.layout?.['text-field']) {
      paint['text-color'] = ink;
      paint['text-halo-color'] = halo;
      paint['text-halo-width'] = 1.4;
    }
    if (!dark) continue;
    if (layer.type === 'background') paint['background-color'] = '#242f40';
    if (layer.type === 'fill') {
      delete paint['fill-pattern'];
      paint['fill-color'] = source === 'water' ? '#12324c' :
        ['landcover', 'park'].includes(source) ? '#28483f' : '#354354';
      paint['fill-outline-color'] = paint['fill-color'];
    }
    if (layer.type === 'line') {
      paint['line-color'] = source === 'waterway' ? '#407391' : '#637286';
    }
  }
  if (style.sources.openmaptiles && style.glyphs) {
    style.layers.push({
      id: 'replay-summits', source: 'openmaptiles', 'source-layer': 'mountain_peak',
      type: 'symbol', minzoom: 11, filter: ['has', 'name'],
      layout: {
        'text-field': ['concat', ['get', 'name'], ['case', ['has', 'ele'],
          ['concat', ' · ', ['to-string', ['get', 'ele']], ' m'], '']],
        'text-font': ['Noto Sans Regular'], 'text-size': 12, 'text-padding': 6,
      },
      paint: { 'text-color': ink, 'text-halo-color': halo, 'text-halo-width': 1.5 },
    });
  }
}

async function loadReplayMap() {
  const routeResponse = await fetch('route.json');
  if (!routeResponse.ok) throw new Error('Route unavailable');
  routeData = await routeResponse.json();
  const route = routeData.geometry ?? routeData;
  current ??= route.coordinates[0][0];

  let online = true;
  let style;
  try {
    const response = await fetch('https://tiles.openfreemap.org/styles/liberty', { signal: AbortSignal.timeout(10000) });
    if (!response.ok) throw new Error('Basemap unavailable');
    style = await response.json();
  } catch {
    online = false;
    style = {
      version: 8, sources: {},
      layers: [{ id: 'background', type: 'background', paint: { 'background-color': dark ? '#242f40' : '#e5e5e5' } }],
    };
  }

  if (online) {
    styleTerrainMap(style);
    const elevation = {
      type: 'raster-dem', url: 'https://tiles.mapterhorn.com/tilejson.json',
      encoding: 'terrarium', tileSize: 512, maxzoom: 14,
    };
    style.sources[terrainSource] = elevation;
    style.sources['replay-shading'] = { ...elevation };
    style.terrain = { source: terrainSource, exaggeration: 1.2 };
    const firstLabel = style.layers.findIndex(({ type }) => type === 'symbol');
    style.layers.splice(firstLabel < 0 ? style.layers.length : firstLabel, 0, {
      id: 'terrain-shading', type: 'hillshade', source: 'replay-shading', paint: {
        'hillshade-exaggeration': 0.5,
        'hillshade-shadow-color': dark ? '#101824' : '#445369',
        'hillshade-highlight-color': dark ? '#576777' : '#fff8e5',
      },
    });
  }
  pitch = online ? 62 : 0;
  map = new maplibregl.Map({
    container: 'map', style, attributionControl: { compact: true }, center: current, zoom: window.replayMotionEnabled ? 12.5 : 14.5,
    pitch: window.replayMotionEnabled ? 0 : (online ? 62 : 0),
    bearing: -20,
  });
  applyPadding();
  // Yield before the next animation frame can interrupt MapLibre's drag handler.
  map.getCanvas().addEventListener('pointermove', event => {
    if (event.buttons) releaseCamera();
  });
  map.on('click', () => events?.postMessage('toggle'));
  map.on('movestart', event => {
    if (event.originalEvent) releaseCamera();
  });
  const chunks = routeChunks(route.coordinates);
  routeBounds = new maplibregl.LngLatBounds();
  chunks.forEach(chunk => routeBounds.extend(chunk.bounds));
  map.on('render', () => drawTrace(chunks));
  map.on('error', ({ sourceId }) => {
    if (sourceId === terrainSource || sourceId === 'replay-shading') showFailure('Relief indisponible.');
    else if (sourceId === 'openmaptiles') showFailure('Fond de carte indisponible.');
  });
  map.once('style.load', () => {
    ready = true;
    events?.postMessage('ready');
    if (following) frameRoute(0);
    else {
      const camera = map.cameraForBounds(routeBounds, { padding: 30, maxZoom: 16 });
      if (camera) map.jumpTo({ ...camera, pitch: 0 });
    }
    if (online) {
      if (retry.hidden) statusLabel.hidden = true;
    } else {
      showFailure('Carte hors ligne. Tracé seul.');
    }
  });
}

loadReplayMap().catch(() => {
  showFailure('La carte 3D est indisponible sur cet appareil.');
});

window.prepareReplayImage = details => {
  window.replayImage = null;
  const wasFollowing = following;
  following = true;
  frameRoute(0);
  following = wasFollowing;
  // Read WebGL pixels in the render callback, before the drawing buffer is cleared.
  const deadline = performance.now() + 3000;
  function capture() {
    if (!overview) {
      window.replayImage = '';
      return;
    }
    if (!map.areTilesLoaded() && performance.now() < deadline) {
      setTimeout(renderPhoto, 100);
      return;
    }
    const photo = document.createElement('canvas');
    const { top, bottom } = viewportInsets;
    const height = innerHeight - top - bottom;
    if (height <= 0) return;
    photo.width = 1080;
    const mapHeight = Math.round(photo.width * height / innerWidth);
    photo.height = mapHeight + 240;
    const ctx = photo.getContext('2d');
    ctx.fillStyle = '#242f40';
    ctx.fillRect(0, 0, photo.width, photo.height);
    for (const layer of [map.getCanvas(), trace]) {
      const scale = layer.height / innerHeight;
      ctx.drawImage(layer, 0, top * scale, layer.width, height * scale, 0, 0, photo.width, mapHeight);
    }
    ctx.fillStyle = '#cca43b';
    ctx.font = 'bold 48px sans-serif';
    ctx.fillText(details.slice(0, 2).join(' · '), 40, mapHeight + 68, 1000);
    ctx.fillStyle = '#fff';
    ctx.font = '38px sans-serif';
    ctx.fillText(details.slice(2).join('   ·   '), 40, mapHeight + 134, 1000);
    ctx.font = '22px sans-serif';
    ctx.fillText('Open sport tracking   ·   OpenFreeMap © OpenMapTiles © OpenStreetMap contributors   ·   Mapterhorn',
      40, mapHeight + 205, 1000);
    window.replayImage = photo.toDataURL('image/jpeg', 0.93);
  }
  function renderPhoto() {
    map.once('render', capture);
    map.triggerRepaint();
  }
  renderPhoto();
};

// Render on the player's map to reuse its tile cache. Only one frame is in flight.
let video;
window.videoStats = () => [Math.round(video.mapMs), Math.round(video.jpegMs)];
function renderVideoFrame(port, center, behind, ahead, section, routeProgress, meters, width, height, fps) {
  if (!ready || !pitch || !retry.hidden) return port.postMessage('');
  if (!video) {
    beginVideo(width, height);
  }
  const session = video;
  const started = performance.now();
  current = center;
  progress = routeProgress;
  const camera = cameraTarget(center, behind, ahead, section, 0, session.lastCamera);
  if (session.lastCamera?.section === section) {
    const turn = (camera.bearing - map.getBearing() + 540) % 360 - 180;
    const step = 30 / fps;
    const maxTurn = 3 * step;
    camera.bearing = map.getBearing() + Math.max(-maxTurn, Math.min(maxTurn, turn * (1 - 0.85 ** step)));
    camera.zoom = map.getZoom() + (camera.zoom - map.getZoom()) * (1 - 0.88 ** step);
  }
  session.lastCamera = camera;
  map.jumpTo({ center, bearing: camera.bearing, zoom: camera.zoom, pitch,
    elevation: map.queryTerrainElevation(center) ?? 0 });
  let adjusted = false;
  function capture() {
    if (session !== video) return;
    if (!retry.hidden) {
      port.postMessage('');
      return;
    }
    if (!map.areTilesLoaded()) {
      map.once('render', capture);
      return;
    }
    // The first jump can precede the elevation tiles for the new center.
    const elevation = map.queryTerrainElevation(center);
    if (!adjusted && elevation != null && Math.abs(elevation - map.getCenterElevation()) > 0.5) {
      adjusted = true;
      map.once('render', capture);
      map.setCenterElevation(elevation);
      return;
    }
    const composed = performance.now();
    session.mapMs += composed - started;
    const ctx = session.canvas.getContext('2d');
    // Keep the overlays in the original 720 × 1280 coordinate system.
    ctx.setTransform(width / 720, 0, 0, height / 1280, 0, 0);
    for (const layer of [map.getCanvas(), trace]) ctx.drawImage(layer, 0, 0, 720, 1280);
    ctx.fillStyle = '#242f40';
    ctx.fillRect(28, 30, 270, 76);
    ctx.fillRect(28, 1210, 664, 54);
    ctx.fillStyle = '#cca43b';
    ctx.fillRect(28, 30, 7, 76);
    ctx.font = 'bold 42px sans-serif';
    ctx.fillStyle = '#fff';
    ctx.fillText((meters / 1000).toFixed(2).replace('.', ',') + ' km', 52, 82, 226);
    ctx.font = '18px sans-serif';
    ctx.fillText('OpenFreeMap © OpenMapTiles © OpenStreetMap contributors · Mapterhorn', 40, 1243, 640);
    const jpeg = session.canvas.toDataURL('image/jpeg', 0.94);
    session.jpegMs += performance.now() - composed;
    port.postMessage(jpeg);
  }
  map.once('render', capture);
  map.triggerRepaint();
}

function beginVideo(width, height) {
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  video = {
    mapMs: 0, jpegMs: 0, canvas, current, progress, following, ratio: map.getPixelRatio(),
    pixelRatio: width / 360,
    camera: { center: map.getCenter(), bearing: map.getBearing(), zoom: map.getZoom(), pitch: map.getPitch() },
  };
  following = false;
  map.stop();
  document.documentElement.classList.add('exporting');
  map.setPixelRatio(video.pixelRatio);
  map.resize();
  map.setPadding({ top: 100, bottom: 0, left: 0, right: 0 });
}

window.finishVideo = () => {
  videoPort?.close();
  videoPort = null;
  if (!video) return;
  const saved = video;
  video = null;
  current = saved.current;
  progress = saved.progress;
  following = saved.following;
  document.documentElement.classList.remove('exporting');
  map.setPixelRatio(saved.ratio);
  map.resize();
  applyPadding();
  map.jumpTo(saved.camera);
  if (following) frameRoute(0);
};
