/**
 * Rebuild the local map used for the demo and offline fallback. Four public tiles
 * containing the fictional route are read. No device coordinates are involved.
 *
 * Copy this file into an empty working directory. Run:
 *   npm install --no-save @mapbox/vector-tile@2.0.4 pbf@4.0.1
 *   node demo-map.mjs
 * Copy demo_taipei.bin into app/src/main/res/raw/. To reproduce the Dec 2026
 * extract, put the four decompressed .pbf files next to this script, or pass
 * https://tiles.openfreemap.org/planet/20261214_190122_pt as the first argument.
 *
 * OpenFreeMap © OpenMapTiles. Data © OpenStreetMap contributors, ODbL 1.0.
 * See app/src/main/assets/demo-map-license.txt for the data licence.
 */
import { VectorTile } from '@mapbox/vector-tile'
import Pbf from 'pbf'
import { existsSync, readFileSync, writeFileSync } from 'node:fs'
import { gzipSync } from 'node:zlib'

const data = []
function short(n) {
  if (!Number.isInteger(n) || n < -32768 || n > 32767) throw new RangeError('invalid map value ' + n)
  data.push((n >> 8) & 255, n & 255)
}

const land = { school: 1, university: 1, hospital: 2, library: 1, commercial: 3, retail: 3, pitch: 0, track: 0 }
const road = { rail: 5, service: 6, path: 6, minor: 7, tertiary: 8, secondary: 9, primary: 10, trunk: 11, motorway: 11 }
const seen = new Set()
const labels = []
const origin = process.argv[2] || (await (await fetch('https://tiles.openfreemap.org/planet')).json()).tiles[0].split('/{z}')[0]
short(1) // format version
for (let x = 6861; x <= 6862; x++) for (let y = 3506; y <= 3507; y++) {
  const name = x + '-' + y + '.pbf'
  if (!existsSync(name)) {
    const response = await fetch(origin + '/13/' + x + '/' + y + '.pbf')
    if (!response.ok) throw new Error('cannot fetch ' + name + ' (' + response.status + ')')
    writeFileSync(name, new Uint8Array(await response.arrayBuffer()))
  }
  const { layers } = new VectorTile(new Pbf(readFileSync(name)))
  const paths = Array.from({ length: 12 }, () => [])
  for (const id of ['landcover', 'park', 'landuse', 'water', 'transportation', 'poi', 'transportation_name']) {
    const layer = layers[id]
    for (let i = 0; i < (layer?.length || 0); i++) {
      const f = layer.feature(i)
      if (f.extent !== 4096) throw new Error('unexpected extent')
      const p = f.properties
      const parts = f.loadGeometry()
      if (id === 'poi' || id === 'transportation_name') {
        const station = id === 'poi'
        if (station ? p.class !== 'railway' : !(road[p.class] >= 8) || f.type !== 2) continue
        const text = p['name:zh-Hant'] || p.name
        if (!text || text.length > 10) continue
        const part = parts[0]
        // Use the centre of the longest segment, placing text along the road.
        let length = 0, tx = part[0].x, ty = part[0].y, angle = 0
        for (let j = 1; j < part.length; j++) {
          const a = part[j - 1], b = part[j]
          const size = Math.hypot(a.x - b.x, a.y - b.y)
          if (size <= length) continue
          length = size
          tx = Math.round((a.x + b.x) / 2)
          ty = Math.round((a.y + b.y) / 2)
          angle = Math.round(Math.atan2(b.y - a.y, b.x - a.x) * 180 / Math.PI)
          angle = (angle + 450) % 180 - 90
        }
        if (tx < 0 || ty < 0 || tx >= 4096 || ty >= 4096 || (!station && length < 80)) continue
        const key = (station ? 's' : 'r') + text
        if (seen.has(key)) continue
        seen.add(key)
        labels.push([station ? 0 : (road[p.class] >= 9 ? 1 : 2), tx + (x - 6861) * 4096,
          ty + (y - 3506) * 4096, angle, text])
        continue
      }
      const index = id === 'landuse' ? land[p.class] : id === 'water' ? 4 :
        id === 'transportation' ? road[p.class] : 0
      if (index === undefined || f.type !== (index < 5 ? 3 : 2)) continue
      for (const part of parts) if (part.length > 1) paths[index].push(part)
    }
  }
  for (const group of paths) {
    short(group.length)
    for (const part of group) {
      short(part.length)
      for (const { x, y } of part) { short(x); short(y) }
    }
  }
}
short(labels.length)
for (const [kind, x, y, angle, text] of labels.sort((a, b) => a[0] - b[0])) {
  short(kind); short(x); short(y); short(angle)
  const bytes = Buffer.from(text, 'utf8')
  short(bytes.length)
  data.push(...bytes)
}
writeFileSync('demo_taipei.bin', gzipSync(Buffer.from(data), { level: 9 }))
