const statusLabel = document.getElementById('status');
const trace = document.getElementById('trace');
const pen = trace.getContext('2d');
const terrainSource = 'replay-terrain';
let map;
let current;
let progress = 0;
const params = new URLSearchParams(location.search);
// Android supplies the same palette to the controls and the interactive trace.
function paletteColor(name) {
  const rgb = params.get(name);
  if (!rgb) return;
  const value = '#' + rgb;
  document.documentElement.style.setProperty('--' + name, value);
  return value;
}
const prussianBlue = paletteColor('prussian-blue');
const platinum = paletteColor('platinum');
const sunflowerGold = paletteColor('sunflower-gold');
const wisteriaBlue = paletteColor('wisteria-blue');
const strawberryRed = paletteColor('strawberry-red');
const dark = params.get('dark') === '1';
const exporting = params.get('export') === 'true';
const outdoor = !exporting && params.get('outdoor') === '1';
const contrast = outdoor || (!exporting && params.get('contrast') === '1');
function mapColor(name) {
  const rgb = params.get(name);
  return rgb ? '#' + rgb : undefined;
}
const nightPaper = mapColor(contrast ? 'recording-map-night-contrast' : 'recording-map-night') ?? '#191d32';
window.setReplayAppearance = enabled => {
  document.documentElement.classList.toggle('dark', enabled);
};
window.setReplayAppearance(params.get('ui-dark') === '1');
const retry = document.getElementById('retry');
const english = params.get('lang') === 'en';
if (english) {
  document.documentElement.lang = 'en';
  document.getElementById('map').setAttribute('aria-label', 'Route on a terrain map');
  statusLabel.querySelector('span').textContent = 'Loading terrain…';
  retry.textContent = 'Try again';
}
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
  if (map && !exporting) reportBearing();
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

function cameraTarget(center, behind, ahead, section, time, last, cinematic = false) {
  const previous = last?.section === section ? last : null;
  const cosLat = Math.cos(center[1] * Math.PI / 180);
  const east = (ahead[0] - behind[0]) * cosLat;
  const north = ahead[1] - behind[1];
  const span = Math.hypot(east, north) * 111320;
  // Hold the heading during stops and small GPS fluctuations.
  const bearing = span < 4 ? previous?.bearing ?? -20 : Math.atan2(east, north) * 180 / Math.PI;
  // A hairpin shortens the chord even at constant speed. Frame both legs instead.
  let distance = span;
  let bend = 0;
  if (cinematic) {
    const leg = point => Math.hypot((point[0] - center[0]) * cosLat, point[1] - center[1]) * 111320;
    const incoming = leg(behind), outgoing = leg(ahead);
    if (Math.min(incoming, outgoing) >= 4) {
      distance = incoming + outgoing;
      bend = Math.min(1, Math.max(0, (1 - span / distance) * 2));
    }
  }
  const zoom = distance < 4 ? previous?.zoom ?? 15.5 :
    Math.max(9, Math.min(15.5, 15 - Math.log2(distance / 100)) - bend * 0.65);
  return { center, bearing, zoom, section, time, bend };
}

// Limit tilt to the sightline above the steepest ridge behind the marker.
function clearPitch(center, elevation, bearing, zoom) {
  const cosLat = Math.cos(center[1] * Math.PI / 180);
  const radians = bearing * Math.PI / 180;
  const maxTilt = Math.min(pitch, map.getMaxPitch());
  const focalLength = innerHeight / (2 * Math.tan(map.getVerticalFieldOfView() * Math.PI / 360));
  const reach = focalLength * 40075017 * cosLat / (512 * 2 ** zoom) * Math.sin(maxTilt * Math.PI / 180);
  const east = Math.sin(radians) / (111320 * cosLat);
  const north = Math.cos(radians) / 111320;
  let limit = maxTilt;
  // Denser sampling near the marker, where a small rise can obscure the route.
  for (let i = 1; i <= 10; i++) {
    const distance = reach * (i / 10) ** 2;
    const height = map.queryTerrainElevation([center[0] - distance * east, center[1] - distance * north]);
    if (!Number.isFinite(height)) return 0;
    const clearance = Math.min(30, distance * 0.1);
    limit = Math.min(limit, Math.atan2(distance, height - elevation + clearance) * 180 / Math.PI);
  }
  return limit < 20 ? 0 : limit;
}

function followCamera(center, bearing, zoom, elapsed) {
  const camera = { center, bearing, zoom, pitch: 0 };
  if (!pitch) return camera;
  // At fractional zoom the automatic center can stay at sea level under loaded terrain.
  const elevation = map.queryTerrainElevation(center);
  if (!Number.isFinite(elevation)) return camera;
  camera.elevation = elevation;
  if (overhead) return camera;
  const limit = clearPitch(center, elevation, bearing, zoom);
  camera.pitch = limit;
  if (elapsed) {
    const desired = Math.min(limit, target.preview?.pitch ?? limit, pitch - 24 * target.bend);
    const previous = map.getPitch();
    const tau = desired < previous ? 160 : 650;
    camera.pitch = Math.min(limit, previous + (desired - previous) * (1 - Math.exp(-elapsed / tau)));
    if (Math.abs(camera.pitch - desired) < 0.1) camera.pitch = desired;
  }
  return camera;
}

// Each interactive sample contains [coordinate, time, section, completed edges].
function replayLines(samples) {
  const lines = [];
  let line;
  for (let i = 1; i < samples.length; i++) {
    const [point, , section, edge] = samples[i];
    const previous = samples[i - 1];
    if (section !== previous[2]) line = null;
    if (edge === previous[3]) continue;
    if (!line) {
      line = [previous[0]];
      lines.push(line);
    }
    line.push(point);
  }
  return lines;
}

function sampleAt(time) {
  const { samples } = routeData;
  let low = 0, high = samples.length;
  // Upper bound picks the last fix at a shared timestamp, like WorkoutReplay.at.
  while (low < high) {
    const mid = (low + high) >> 1;
    if (samples[mid][1] <= time) low = mid + 1;
    else high = mid;
  }
  if (!low) return samples[0];
  const a = samples[low - 1], b = samples[low];
  if (!b || a[2] !== b[2] || time === a[1]) return a;
  const fraction = (time - a[1]) / (b[1] - a[1]);
  const point = a[0].map((value, i) => value + (b[0][i] - value) * fraction);
  return [point, time, a[2], a[3] + (b[3] - a[3]) * fraction];
}

let clock;
function positionAt(time, rate, showOverview, memory) {
  const [center, , section, edge] = memory ?? sampleAt(time);
  function nearby(offset) {
    const sample = sampleAt(time + Math.round(offset * rate));
    return sample[2] === section ? sample[0] : center;
  }
  updateReplayPosition(center, nearby(-250), nearby(550), section, time / rate, edge, showOverview);
}

function clockTime(now) {
  const { start, time, rate, drift, end } = clock;
  const elapsed = Math.max(0, now - start);
  return Math.min(end, time + elapsed * rate + drift * Math.max(0, 1 - elapsed / 300));
}

window.syncReplay = (time, rate, until, showOverview, memory, seek) => {
  const now = performance.now();
  // Spread small timing corrections over the next sync interval instead of repeating frames.
  const continuing = clock && clock.rate === rate && clock.seek === seek;
  const drift = continuing ? clockTime(now) - time : 0;
  const smooth = continuing && Math.abs(drift) < 100 * rate;
  // Never advance past a memory or keep playing if Android stops sending updates.
  clock = until > time && window.replayMotionEnabled ?
    { time, rate, seek, drift: smooth ? drift : 0,
      start: now, end: Math.min(until, time + 600 * rate) } : null;
  if (clock && smooth) return;
  positionAt(time, rate, showOverview, memory);
  if (clock) startFollowing();
};

let qualityStart;
let qualityFrames = 0;
let reducedDetail = false;

function adaptQuality(now) {
  if (exporting) return;
  const moving = clock && !transitioning;
  let reduce = false;
  if (moving) {
    qualityStart ??= now;
    const span = now - qualityStart;
    // Require sustained headroom before restoring detail to avoid rapid switches.
    if (span < (reducedDetail ? 3000 : 1500)) {
      qualityFrames++;
      return;
    }
    reduce = qualityFrames * 1000 / span < (reducedDetail ? 50 : 35);
  }
  qualityStart = undefined;
  qualityFrames = 0;
  if (reduce === reducedDetail) return;
  reducedDetail = reduce;
  const native = window.devicePixelRatio;
  map.setPixelRatio(reduce ? Math.max(1, native * 0.75) : native);
  map.triggerRepaint();
}

function followFrame(now) {
  if (clock) {
    const { rate, end } = clock;
    const next = clockTime(now);
    positionAt(next, rate, false);
    if (next >= end) clock = null;
  }
  adaptQuality(now);
  animation = clock ? requestAnimationFrame(followFrame) : undefined;
  if (overview || !following || transitioning || !ready || !target) return;
  const elapsed = Math.max(1, Math.min(80, now - lastFrame));
  lastFrame = now;
  const bearing = overhead ? 0 : target.bearing;
  const turn = (bearing - map.getBearing() + 540) % 360 - 180;
  const zoomDelta = target.zoom - map.getZoom();
  const settled = Math.abs(turn) < 0.1 && Math.abs(zoomDelta) < 0.005;
  const maxTurn = elapsed * 0.09;
  const camera = followCamera(current,
    settled ? bearing : map.getBearing() +
      Math.max(-maxTurn, Math.min(maxTurn, turn * (1 - Math.exp(-elapsed / 240)))),
    settled ? target.zoom : map.getZoom() + zoomDelta * (1 - Math.exp(-elapsed / 550)), elapsed);
  const tilting = Math.abs(camera.pitch - map.getPitch()) > 0.001;
  map.jumpTo(camera);
  if (!clock && (!settled || tilting)) animation = requestAnimationFrame(followFrame);
}

function startFollowing() {
  if (animation !== undefined || !ready || !target || overview || (!clock && (!following || transitioning))) return;
  lastFrame = performance.now();
  animation = requestAnimationFrame(followFrame);
}

function updateReplayPosition(center, behind, ahead, section, time, routeProgress, showOverview = false) {
  const cut = !target || section !== target.section || time < target.time || time - target.time > 300;
  const preview = !cut && target.preview;
  const lastCheck = cut ? -Infinity : target.lastCheck;
  target = cameraTarget(center, behind, ahead, section, time, target,
    following && !overhead && window.replayMotionEnabled);
  target.lastCheck = lastCheck;
  progress = routeProgress;
  current = center;
  if (overview !== showOverview) {
    overview = showOverview;
    if (ready && following) {
      applyPadding();
      frameRoute(900);
    } else map?.triggerRepaint();
    return;
  }
  if (overview || !ready || !following || transitioning || !window.replayMotionEnabled || cut) {
    if (overview || !ready || !following || transitioning) map?.triggerRepaint();
    else if (!window.replayMotionEnabled) map.jumpTo(followCamera(center, map.getBearing(), map.getZoom()));
    else map.jumpTo(followCamera(center, overhead ? 0 : target.bearing, target.zoom));
    return;
  }
  if (pitch && !overhead) {
    // Hold the lowest predicted tilt until we reach the 550 ms lookahead.
    if (preview && preview.until > time) target.preview = preview;
    if (time - lastCheck >= 45) {
      target.lastCheck = time;
      const elevation = map.queryTerrainElevation(ahead);
      if (Number.isFinite(elevation)) {
        const tilt = clearPitch(ahead, elevation, target.bearing, target.zoom);
        if (tilt < (target.preview?.pitch ?? pitch)) target.preview = { pitch: tilt, until: time + 550 };
      }
    }
  }
  startFollowing();
}

function frameRoute(duration) {
  if (!ready || !following) return;
  const motion = window.replayMotionEnabled;
  if (overview) {
    map.stop();
    const space = Math.max(0, innerHeight - viewportInsets.top - viewportInsets.bottom);
    const credits = document.querySelector('.maplibregl-ctrl-bottom-right')?.offsetHeight ?? 0;
    const reserved = Math.min(space / 2, Math.max(credits, 56));
    const margin = Math.min(38, (space - reserved) / 5);
    const padding = { top: margin, bottom: margin + reserved, left: margin, right: margin };
    const camera = map.cameraForBounds(routeBounds, { padding, maxZoom: 16, bearing: 0 });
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
    else if (following && !overview) map.jumpTo(followCamera(current, bearing, zoom));
  });
  map.easeTo({ ...followCamera(current, bearing, zoom), duration: motion ? duration : 0 });
}

function releaseCamera() {
  if (!following) return;
  following = false;
  events?.postMessage('free');
}

let lastBearing;
function reportBearing() {
  const bearing = Math.round(map.getBearing());
  if (!events || bearing === lastBearing) return;
  lastBearing = bearing;
  events.postMessage('bearing:' + bearing);
}

window.resetReplayNorth = () => {
  if (!ready || exporting) return;
  releaseCamera();
  map.easeTo({ bearing: 0, duration: window.replayMotionEnabled ? 500 : 0 });
};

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

function routeChunks(lines, edges = exporting ? 63 : 512) {
  const chunks = [];
  let firstEdge = 0;
  for (const line of lines) {
    for (let offset = 0; offset < line.length - 1; offset += edges) {
      const points = line.slice(offset, offset + edges + 1);
      const bounds = new maplibregl.LngLatBounds();
      points.forEach(point => bounds.extend(point));
      chunks.push({ points, bounds, firstEdge });
      firstEdge += points.length - 1;
    }
  }
  return chunks;
}

// A tilted view compresses distant terrain. Estimate depth at the nearest corner
// so chunks containing the camera target always retain the full zoom level.
function traceZoom() {
  const zoom = map.getZoom();
  const center = map.getCenter();
  const heading = map.getBearing() * Math.PI / 180;
  const scale = 512 * 2 ** zoom / 360;
  const east = scale * Math.sin(heading);
  const north = scale * Math.cos(heading) / Math.cos(center.lat * Math.PI / 180);
  const tilt = Math.sin(map.getPitch() * Math.PI / 180) / (1.5 * Math.max(1, innerHeight));
  return bounds => {
    const lng = east > 0 ? bounds.getWest() : bounds.getEast();
    const lat = north > 0 ? bounds.getSouth() : bounds.getNorth();
    const ahead = (lng - center.lng) * east + (lat - center.lat) * north;
    return Math.round(zoom - Math.log2(1 + Math.max(0, ahead) * tilt)) - (reducedDetail ? 1 : 0);
  };
}

// Simplify in approximate map pixels, retaining original indices for progress and color bands.
function traceDetail(chunk, zoom) {
  if (chunk.zoom === zoom) return chunk.keep;
  const { points } = chunk;
  const keep = new Uint8Array(points.length);
  const scale = 512 * 2 ** zoom / 360;
  const latitudeScale = scale / Math.cos(points[0][1] * Math.PI / 180);
  function split(a, b) {
    if (b <= a + 1) return;
    const [lng, lat] = points[a];
    const dx = (points[b][0] - lng) * scale;
    const dy = (points[b][1] - lat) * latitudeScale;
    const length2 = dx * dx + dy * dy;
    // Sample long straight sections too, so the line still follows the relief.
    let pivot = length2 > 32 * 32 ? (a + b) >> 1 : -1;
    let maxError = 1; // Squared distance in CSS pixels at this level of detail.
    for (let i = a + 1; i < b; i++) {
      const x = (points[i][0] - lng) * scale;
      const y = (points[i][1] - lat) * latitudeScale;
      const t = length2 ? Math.max(0, Math.min(1, (x * dx + y * dy) / length2)) : 0;
      const error = (x - t * dx) ** 2 + (y - t * dy) ** 2;
      if (error > maxError) {
        maxError = error;
        pivot = i;
      }
    }
    if (pivot < 0) return;
    keep[pivot] = 1;
    split(a, pivot);
    split(pivot, b);
  }
  keep[0] = keep[points.length - 1] = 1;
  split(0, points.length - 1);
  chunk.zoom = zoom;
  chunk.keep = keep;
  return keep;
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
  const zoomFor = exporting ? null : traceZoom();
  let position, lastCoordinate, lastProjection;
  for (const chunk of chunks) {
    const { points, bounds, firstEdge } = chunk;
    if (bounds.getEast() < visible.getWest() || bounds.getWest() > visible.getEast() ||
        bounds.getNorth() < visible.getSouth() || bounds.getSouth() > visible.getNorth()) continue;
    const done = progress - firstEdge;
    const keep = zoomFor && traceDetail(chunk, zoomFor(bounds));
    let previousPoint;
    points.forEach((coordinate, index) => {
      if (keep && !keep[index] && Math.abs(index - done) > 1) {
        if (!bands || index >= done || bands[firstEdge + index - 1] === bands[firstEdge + index]) return;
      }
      const projected = coordinate === lastCoordinate ? lastProjection : map.project(coordinate);
      lastCoordinate = coordinate;
      lastProjection = projected;
      const { x, y } = projected;
      if (index === 0) {
        previousPoint = projected;
        route.moveTo(x, y);
        if (done > 0) completed.moveTo(x, y);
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
  pen.strokeStyle = video ? '#242f40' : prussianBlue;
  const thickness = video?.settings.thickness ?? (outdoor ? 8 : 4);
  pen.lineWidth = thickness + (video ? 3 : 4);
  pen.stroke(route);
  pen.lineWidth = thickness;
  pen.strokeStyle = video ? '#e5e5e5' : platinum;
  pen.stroke(route);
  pen.strokeStyle = video?.settings.color ?? (video ? (dark ? '#ffce54' : '#cca43b') : sunflowerGold);
  pen.stroke(completed);
  if (bands) {
    pen.strokeStyle = video ? '#55bcf5' : wisteriaBlue;
    pen.stroke(slow);
    pen.strokeStyle = video ? '#ff7945' : strawberryRed;
    pen.stroke(fast);
  }

  const start = map.project(chunks[0].points[0]);
  const last = chunks[chunks.length - 1].points;
  const finish = map.project(last[last.length - 1]);
  const outline = video ? '#242f40' : prussianBlue;
  const light = video ? '#fff' : platinum;
  drawDot(start, 10, video ? light : wisteriaBlue, outline);
  drawFinish(finish, outline, light);
  drawDot(position ?? map.project(current), outdoor ? 10 : 7, outline, light);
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

function drawFinish({ x, y }, outline, light) {
  if (!video) {
    pen.fillStyle = light;
    pen.fillRect(x - 2, y - 27, 21, 16);
    pen.fillRect(x - 2, y - 11, 5, 11);
  }
  pen.fillStyle = outline;
  pen.fillRect(x - 1, y - 26, 3, 26);
  pen.fillRect(x, y - 26, 18, 14);
  pen.fillStyle = light;
  for (let row = 0; row < 3; row++) {
    for (let column = row % 2; column < 4; column += 2) {
      pen.fillRect(x + 1 + column * 4, y - 25 + row * 4, 4, 4);
    }
  }
}

function styleTerrainMap(style) {
  const nightInk = mapColor('recording-map-label') ?? '#dde5f0';
  const ink = dark ? (exporting ? '#f4f6fb' : contrast ? '#ffffff' : nightInk) : '#242f40';
  const water = mapColor('recording-map-water') ?? '#164f78';
  const park = mapColor('recording-map-park') ?? '#214a40';
  const building = mapColor('recording-map-building') ?? '#30384e';
  const road = mapColor('recording-map-major-road') ?? '#829cc1';
  const halo = dark ? '#182432' : '#ffffff';
  style.layers = style.layers.filter(layer =>
    !['building-3d', 'road_one_way_arrow', 'road_one_way_arrow_opposite'].includes(layer.id) &&
    !(outdoor && ['highway-name-minor', 'label_other', 'highway-name-path'].includes(layer.id)) &&
    !(dark && layer.type === 'raster'));
  for (const layer of style.layers) {
    const source = layer['source-layer'];
    const paint = layer.paint ??= {};
    if (layer.type === 'line' && source === 'transportation') {
      paint['line-opacity'] = contrast ? 1 : exporting ? 0.55 : 0.85;
      if (contrast && !dark) paint['line-color'] = '#48546c';
    }
    if (layer.type === 'symbol' && ['poi', 'transportation_name'].includes(source)) {
      layer.minzoom = Math.max(15, layer.minzoom || 0);
    }
    if (source === 'poi' && layer.layout) delete layer.layout['icon-image'];
    if (layer.layout?.['text-field']) {
      paint['text-color'] = ink;
      paint['text-halo-color'] = halo;
      paint['text-halo-width'] = contrast ? 2 : 1.4;
    }
    if (!dark) continue;
    if (layer.type === 'background') paint['background-color'] = exporting ? '#242f40' : nightPaper;
    if (layer.type === 'fill') {
      delete paint['fill-pattern'];
      paint['fill-color'] = source === 'water' ? (exporting ? '#12324c' : water) :
        ['landcover', 'park'].includes(source) ? (exporting ? '#28483f' : park) : (exporting ? '#354354' : building);
      paint['fill-outline-color'] = paint['fill-color'];
    }
    if (layer.type === 'line') {
      paint['line-color'] = source === 'waterway' ? '#407391' : exporting ? '#637286' : contrast ? nightInk : road;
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

async function basemapStyle(refresh) {
  const url = 'https://tiles.openfreemap.org/styles/liberty';
  let cache;
  if (!exporting) {
    try {
      cache = await window.caches?.open('replay-style');
      const saved = !refresh && await cache?.match(url);
      if (saved && Date.now() < Number(saved.headers.get('expires-at'))) return await saved.json();
    } catch {
      // Storage can be disabled in the WebView.
    }
  }
  const response = await fetch(url, { signal: AbortSignal.timeout(10000), cache: refresh ? 'reload' : 'default' });
  if (!response.ok) throw new Error('Basemap unavailable');
  const style = await response.json();
  if (style.version !== 8 || !style.sources || !Array.isArray(style.layers)) throw new Error('Invalid style');
  const policy = response.headers.get('cache-control') ?? '';
  const seconds = Math.min(3600, Number(policy.match(/max-age=(\d+)/i)?.[1] ?? 3600));
  if (cache && seconds && !/no-store|no-cache/i.test(policy)) {
    // Reuse only the unmodified public style, never the route or theme-specific layers.
    const saved = new Response(JSON.stringify(style), { headers: { 'expires-at': String(Date.now() + seconds * 1000) } });
    cache.put(url, saved).catch(() => {});
  }
  return style;
}

async function terrainStyle(refresh = false) {
  try {
    const style = await basemapStyle(refresh);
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
    return style;
  } catch {
    return null;
  }
}

async function loadReplayMap() {
  const terrain = terrainStyle();
  const routeResponse = await fetch('route.json', { cache: 'no-store' });
  if (!routeResponse.ok) throw new Error('Route unavailable');
  routeData = await routeResponse.json();
  const lines = exporting ? (routeData.geometry ?? routeData).coordinates : replayLines(routeData.samples);
  current ??= lines[0][0];

  // The MP4 renderer must never capture the temporary flat map.
  const initial = exporting ? await terrain : null;
  pitch = initial ? 62 : 0;
  const style = initial ?? {
    version: 8, sources: {},
    layers: [{ id: 'background', type: 'background', paint: { 'background-color': dark ? '#242f40' : '#e5e5e5' } }],
  };
  map = new maplibregl.Map({
    container: 'map', style, attributionControl: { compact: true }, center: current, zoom: window.replayMotionEnabled ? 12.5 : 14.5,
    reduceMotion: window.replayMotionEnabled ? undefined : true,
    pitch: window.replayMotionEnabled ? 0 : pitch,
    bearing: -20,
  });
  // Keep the route below map attribution and above the terrain.
  if (!exporting) {
    map.getCanvas().after(trace);
    map.on('rotate', reportBearing);
    map.on('sourcedata', event => {
      if (event.sourceId === terrainSource) refreshTerrainCamera();
    });
    reportBearing();
  }
  applyPadding();
  // Yield before the next animation frame can interrupt MapLibre's drag handler.
  map.getCanvas().addEventListener('pointermove', event => {
    if (event.buttons) releaseCamera();
  });
  map.on('click', () => events?.postMessage('toggle'));
  map.on('movestart', event => {
    if (event.originalEvent) releaseCamera();
  });
  const chunks = routeChunks(lines);
  routeBounds = new maplibregl.LngLatBounds();
  chunks.forEach(chunk => routeBounds.extend(chunk.bounds));
  // Keep offscreen points out of the projection loop when inspecting a small area.
  let closeChunks;
  map.on('render', () => {
    const close = !exporting && map.getZoom() >= 14;
    if (close) closeChunks ??= routeChunks(lines, 63);
    drawTrace(close ? closeChunks : chunks);
  });
  map.on('error', ({ sourceId }) => {
    if (sourceId === terrainSource || sourceId === 'replay-shading') showFailure(english ? 'Terrain unavailable.' : 'Relief indisponible.');
    else if (sourceId === 'openmaptiles') showFailure(english ? 'Base map unavailable.' : 'Fond de carte indisponible.');
  });
  map.once('style.load', () => {
    ready = true;
    events?.postMessage('ready');
    if (following) frameRoute(0);
    else {
      const camera = map.cameraForBounds(routeBounds, { padding: 30, maxZoom: 16 });
      if (camera) map.jumpTo({ ...camera, pitch: 0 });
    }
    if (!exporting) {
      map.once('render', () => upgradeMap(terrain));
      retry.onclick = () => upgradeMap(terrainStyle(true));
    } else if (!initial) showFailure(english ? 'Map offline. Showing track only.' : 'Carte hors ligne. Tracé seul.');
    else if (retry.hidden) statusLabel.hidden = true;
  });
}

function refreshTerrainCamera() {
  if (!ready || !following || overview || transitioning) return;
  if (window.replayMotionEnabled) startFollowing();
  else map.jumpTo(followCamera(current, map.getBearing(), map.getZoom()));
}

async function upgradeMap(terrain) {
  retry.hidden = true;
  statusLabel.querySelector('span').textContent = english ? 'Loading terrain…' : 'Chargement du relief…';
  const style = await terrain;
  if (!style) return showFailure(english ? 'Map offline. Showing track only.' : 'Carte hors ligne. Tracé seul.');
  try {
    map.once('style.load', () => {
      pitch = 62;
      if (retry.hidden) statusLabel.hidden = true;
      refreshTerrainCamera();
    });
    map.setStyle(style, { diff: false });
  } catch {
    showFailure(english ? 'Base map unavailable.' : 'Fond de carte indisponible.');
  }
}

loadReplayMap().catch(() => {
  showFailure(english ? '3D maps are unavailable on this device.' : 'La carte 3D est indisponible sur cet appareil.');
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

// Only one frame is in flight. Retain the logo and at most the current photo.
let video;
window.videoStats = () => [Math.round(video.mapMs), Math.round(video.jpegMs)];

async function videoImage(url) {
  const image = new Image();
  image.src = url;
  await image.decode();
  return image;
}

async function renderVideoFrame(port, center, behind, ahead, section, routeProgress, meters, width, height, fps, frame) {
  if (!ready || !pitch || !retry.hidden) return port.postMessage('');
  if (!video) beginVideo(width, height);
  const session = video;
  const started = performance.now();
  const photoId = frame.memory?.photo ? frame.memory.id : null;
  try {
    if (session.settings.logo && !session.logo) session.logo = await videoImage('logo.png');
    if (session !== video) return;
    if (session.photoId !== photoId) {
      session.photo = photoId == null ? null : await videoImage(`photo/${photoId}.jpg`);
      session.photoId = photoId;
    }
  } catch {
    if (session === video) port.postMessage('asset');
    return;
  }
  if (session !== video) return;
  current = center;
  progress = routeProgress;
  const last = session.lastCamera;
  const camera = cameraTarget(center, behind, ahead, section, 0, last);
  if (last?.section === section) {
    const delta = camera.bearing - last.bearing;
    const turn = delta - 360 * Math.round(delta / 360);
    const step = 30 / fps;
    const maxTurn = 3 * step;
    camera.bearing = last.bearing + Math.max(-maxTurn, Math.min(maxTurn, turn * (1 - 0.85 ** step)));
    camera.zoom = last.zoom + (camera.zoom - last.zoom) * (1 - 0.88 ** step);
  }
  session.lastCamera = camera;
  const blend = frame.overview;
  const follow = session.settings.overhead ? 0 : 1 - blend;
  const zoom = camera.zoom + (session.overview.zoom - camera.zoom) * blend;
  // Scale the pan by the zoom change so long routes stay in view during the descent.
  const pan = blend * Math.min(1, 2 ** (session.overview.zoom - zoom));
  const focus = center.map((value, i) => value + (session.overview.center[i] - value) * pan);
  if (!blend || last?.section !== section) session.north = 360 * Math.round(camera.bearing / 360);
  map.jumpTo({ center: focus, bearing: follow ? (camera.bearing - session.north) * follow : 0, zoom,
    pitch: pitch * follow, elevation: map.queryTerrainElevation(focus) ?? 0 });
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
    const elevation = map.queryTerrainElevation(focus);
    if (!adjusted && elevation != null && Math.abs(elevation - map.getCenterElevation()) > 0.5) {
      adjusted = true;
      map.once('render', capture);
      map.setCenterElevation(elevation);
      return;
    }
    const composed = performance.now();
    session.mapMs += composed - started;
    drawVideoFrame(session, frame);
    const jpeg = session.canvas.toDataURL('image/jpeg', 0.94);
    session.jpegMs += performance.now() - composed;
    port.postMessage(jpeg);
  }
  function requestCapture() {
    if (session !== video) return;
    map.once('render', capture);
    map.triggerRepaint();
  }
  if (last) return requestCapture();
  // Before the first idle event even an empty set of tiles can report ready.
  map.once('idle', requestCapture);
  map.triggerRepaint();
}

function drawVideoFrame(session, frame) {
  const { canvas, pixelRatio, width, height, settings, logo } = session;
  const ctx = canvas.getContext('2d');
  ctx.setTransform(pixelRatio, 0, 0, pixelRatio, 0, 0);
  for (const layer of [map.getCanvas(), trace]) ctx.drawImage(layer, 0, 0, width, height);

  const navy = 'rgba(25, 36, 53, 0.94)';
  const gold = '#f3c85c';
  const available = width - 24 - (logo ? 50 : 0);
  ctx.textBaseline = 'middle';
  function panel(y, w, h) {
    ctx.fillStyle = navy;
    ctx.fillRect(12, y, w, h);
    ctx.fillStyle = gold;
    ctx.fillRect(12, y, 3, h);
  }
  if (logo) {
    ctx.fillStyle = navy;
    ctx.fillRect(width - 54, 12, 42, 42);
    ctx.drawImage(logo, width - 51, 15, 36, 36);
  }
  if (frame.intro || frame.outro) {
    const w = Math.min(available, 420);
    ctx.globalAlpha = frame.overview;
    panel(12, w, 76);
    ctx.fillStyle = '#fff';
    ctx.font = 'bold 25px sans-serif';
    ctx.fillText(settings.title, 27, 37, w - 30);
    ctx.fillStyle = gold;
    ctx.font = 'bold 15px sans-serif';
    const details = frame.intro ? [settings.distance, settings.date] : settings.summary;
    ctx.fillText(details.filter(Boolean).join('  ·  '), 27, 66, w - 30);
    ctx.globalAlpha = 1;
  } else {
    if (frame.metrics.length) {
      const text = frame.metrics.join('  ·  ');
      ctx.font = frame.metrics.length === 1 ? 'bold 21px sans-serif' : 'bold 16px sans-serif';
      const w = Math.min(available, ctx.measureText(text).width + 30);
      panel(12, w, 42);
      ctx.fillStyle = '#fff';
      ctx.fillText(text, 27, 34, w - 30);
    }
    if (frame.highlight) {
      const y = frame.metrics.length ? 61 : 12;
      ctx.font = 'bold 14px sans-serif';
      const w = Math.min(available, ctx.measureText(frame.highlight).width + 30);
      panel(y, w, 33);
      ctx.fillText(frame.highlight, 27, y + 17, w - 30);
    }
    if (frame.memory) drawVideoMemory(ctx, session, frame.memory.text, navy);
  }
  ctx.fillStyle = navy;
  ctx.fillRect(0, height - 24, width, 24);
  ctx.fillStyle = '#fff';
  ctx.font = width > 360 ? '11px sans-serif' : '9px sans-serif';
  ctx.textAlign = 'center';
  ctx.fillText('OpenFreeMap © OpenMapTiles © OpenStreetMap contributors · Mapterhorn',
    width / 2, height - 12, width - 18);
  ctx.textAlign = 'left';
}

function videoCaption(ctx, caption, space, maxLines) {
  const lines = [];
  for (const word of caption.split(' ')) {
    const line = lines[lines.length - 1];
    if (line && ctx.measureText(line + ' ' + word).width <= space) {
      lines[lines.length - 1] += ' ' + word;
    } else if (lines.length >= maxLines) {
      lines[lines.length - 1] += '…';
      break;
    } else if (ctx.measureText(word).width <= space) {
      lines.push(word);
    } else {
      let part = '';
      for (const char of word) {
        if (ctx.measureText(part + char + '…').width > space) break;
        part += char;
      }
      lines.push(part + '…');
      break;
    }
  }
  return lines;
}

function drawVideoMemory(ctx, { width, height, photo }, text, navy) {
  const caption = text.trim().replace(/\s+/g, ' ');
  const maxWidth = Math.min(width - 24, 440);
  const maxHeight = height === 640 ? 200 : 104;
  const area = caption ? maxWidth * 0.45 : maxWidth;
  const scale = photo ? Math.min((area - 12) / photo.naturalWidth, (maxHeight - 12) / photo.naturalHeight) : 0;
  const pw = photo ? photo.naturalWidth * scale : 0;
  const ph = photo ? photo.naturalHeight * scale : 0;
  const w = caption ? maxWidth : pw + 12;
  const space = w - 28 - pw;
  ctx.font = 'bold 15px sans-serif';
  const lines = caption ? videoCaption(ctx, caption, space, Math.floor((maxHeight - 16) / 21)) : [];
  const h = Math.max(ph + 12, lines.length * 21 + 16);
  const x = (width - w) / 2;
  const y = height - 34 - h;
  ctx.fillStyle = navy;
  ctx.fillRect(x, y, w, h);
  if (photo) ctx.drawImage(photo, x + 6, y + (h - ph) / 2, pw, ph);
  ctx.fillStyle = '#fff';
  const top = y + (h - (lines.length - 1) * 21) / 2;
  lines.forEach((line, i) => ctx.fillText(line, x + pw + 14, top + i * 21, space));
}

function beginVideo(width, height) {
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  const pixelRatio = Math.min(width, height) / 360;
  video = {
    mapMs: 0, jpegMs: 0, canvas, current, progress, following, ratio: map.getPixelRatio(),
    pixelRatio, width: width / pixelRatio, height: height / pixelRatio, settings: routeData.video,
    camera: { center: map.getCenter(), bearing: map.getBearing(), zoom: map.getZoom(), pitch: map.getPitch() },
  };
  following = false;
  map.stop();
  const root = document.documentElement;
  root.style.setProperty('--video-width', `${video.width}px`);
  root.style.setProperty('--video-height', `${video.height}px`);
  root.classList.add('exporting');
  map.setPixelRatio(pixelRatio);
  map.resize();
  map.setPadding({ top: video.height === 640 ? 130 : 82, bottom: 30, left: 0, right: 0 });
  const bounds = map.cameraForBounds(routeBounds, { padding: 32, maxZoom: 16, bearing: 0 });
  video.overview = { center: bounds.center.toArray(), zoom: bounds.zoom };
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
  document.documentElement.style.removeProperty('--video-width');
  document.documentElement.style.removeProperty('--video-height');
  map.setPixelRatio(saved.ratio);
  map.resize();
  applyPadding();
  map.jumpTo(saved.camera);
  if (following) frameRoute(0);
};
