const statusLabel = document.getElementById('status');
const trace = document.getElementById('trace');
const pen = trace.getContext('2d');
const terrainSource = 'replay-terrain';
let map;
let current;
let terrainFailed = false;
let following = true;
window.replayMotionEnabled = new URLSearchParams(window.location.search).get('motion') !== '0';
let viewportInsets = { top: 0, bottom: 0, left: 0, right: 0 };

window.updateReplayPosition = (longitude, latitude) => {
  current = [longitude, latitude];
  if (following) map?.jumpTo({ center: current });
  else map?.triggerRepaint();
};

window.recenterReplayMap = () => {
  following = true;
  if (current) map?.easeTo({ center: current, duration: window.replayMotionEnabled ? 700 : 0 });
};

window.setReplayInsets = (top, bottom, left, right) => {
  viewportInsets = { top, bottom, left, right };
  for (const [edge, value] of Object.entries(viewportInsets)) {
    document.documentElement.style.setProperty(`--replay-${edge}`, `${value}px`);
  }
  map?.setPadding(viewportInsets);
};

function routeChunks(lines) {
  const chunks = [];
  for (const line of lines) {
    for (let offset = 0; offset < line.length - 1; offset += 63) {
      const points = line.slice(offset, offset + 64);
      const bounds = new maplibregl.LngLatBounds();
      points.forEach(point => bounds.extend(point));
      chunks.push({ points, bounds });
    }
  }
  return chunks;
}

function drawTrace(chunks) {
  const ratio = window.devicePixelRatio;
  const width = Math.round(trace.clientWidth * ratio);
  const height = Math.round(trace.clientHeight * ratio);
  if (trace.width !== width) trace.width = width;
  if (trace.height !== height) trace.height = height;
  pen.setTransform(ratio, 0, 0, ratio, 0, 0);
  pen.clearRect(0, 0, trace.clientWidth, trace.clientHeight);
  const visible = map.getBounds();
  pen.beginPath();
  for (const { points, bounds } of chunks) {
    if (bounds.getEast() < visible.getWest() || bounds.getWest() > visible.getEast() ||
        bounds.getNorth() < visible.getSouth() || bounds.getSouth() > visible.getNorth()) continue;
    points.forEach((coordinate, index) => {
      const { x, y } = map.project(coordinate);
      if (index === 0) pen.moveTo(x, y);
      else pen.lineTo(x, y);
    });
  }
  pen.lineCap = 'round';
  pen.lineJoin = 'round';
  pen.strokeStyle = '#242f40';
  pen.lineWidth = 7;
  pen.stroke();
  pen.strokeStyle = '#cca43b';
  pen.lineWidth = 4;
  pen.stroke();

  const position = map.project(current);
  pen.beginPath();
  pen.arc(position.x, position.y, 7, 0, 2 * Math.PI);
  pen.fillStyle = '#242f40';
  pen.fill();
  pen.lineWidth = 2;
  pen.strokeStyle = '#fff';
  pen.stroke();
}

async function loadReplayMap() {
  const routeResponse = await fetch('route.json');
  if (!routeResponse.ok) throw new Error('Route unavailable');
  const route = await routeResponse.json();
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
      layers: [{ id: 'background', type: 'background', paint: { 'background-color': '#e5e5e5' } }],
    };
  }

  if (online) {
    const elevation = {
      type: 'raster-dem', url: 'https://tiles.mapterhorn.com/tilejson.json',
      encoding: 'terrarium', tileSize: 512, maxzoom: 14,
    };
    style.sources[terrainSource] = elevation;
    style.sources['replay-shading'] = { ...elevation };
    style.terrain = { source: terrainSource, exaggeration: 1.2 };
    const firstLabel = style.layers.findIndex(({ type }) => type === 'symbol');
    style.layers.splice(firstLabel < 0 ? style.layers.length : firstLabel, 0, {
      id: 'terrain-shading', type: 'hillshade', source: 'replay-shading', paint: { 'hillshade-exaggeration': 0.4 },
    });
  }
  map = new maplibregl.Map({
    container: 'map', style, center: current, zoom: window.replayMotionEnabled ? 12.5 : 14.5,
    pitch: window.replayMotionEnabled ? 0 : (online ? 62 : 0),
    bearing: -20,
  });
  map.setPadding(viewportInsets);
  map.on('movestart', event => {
    if (event.originalEvent) following = false;
  });
  const chunks = routeChunks(route.coordinates);
  map.on('render', () => drawTrace(chunks));
  map.on('error', ({ sourceId }) => {
    if (sourceId === terrainSource || !map.isStyleLoaded()) {
      terrainFailed = true;
      statusLabel.hidden = false;
      statusLabel.textContent = 'Relief indisponible.';
    }
  });
  map.once('style.load', () => {
    map.easeTo({ center: current, zoom: 14.5, pitch: online ? 62 : 0,
      duration: window.replayMotionEnabled ? 900 : 0 });
    if (online) {
      map.once('idle', () => { if (!terrainFailed) statusLabel.hidden = true; });
    } else {
      statusLabel.textContent = 'Connecte-toi à Internet pour afficher le relief.';
    }
  });
}

loadReplayMap().catch(() => {
  statusLabel.textContent = 'La carte 3D est indisponible sur cet appareil.';
});
