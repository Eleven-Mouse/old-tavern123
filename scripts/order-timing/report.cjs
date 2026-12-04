const fs = require('node:fs')

const round = value => Math.round(value * 10) / 10
function summary(values) {
  const sorted = values.filter(Number.isFinite).sort((a, b) => a - b)
  const percentile = p => sorted.length ? round(sorted[Math.max(0, Math.ceil(sorted.length * p) - 1)]) : null
  return { count: sorted.length, p50Ms: percentile(.5), p95Ms: percentile(.95), maxMs: sorted.length ? round(sorted.at(-1)) : null }
}

function report(records) {
  const ids = [...new Set(records.filter(row => row.stage === 'submit_start').map(row => row.traceId))]
  const attempts = ids.map(traceId => {
    const rows = records.filter(row => row.traceId === traceId).sort((a, b) => a.at - b.at)
    const submit = rows.find(row => row.stage === 'submit_response')
    const failure = rows.find(row => row.stage === 'submit_failed')
    const committedAt = rows.find(row => Number.isFinite(row.committedAt))?.committedAt
      ?? rows.find(row => row.stage === 'committed')?.at
    const clients = Object.fromEntries(['staff', 'tablet'].map(client => {
      const events = rows.filter(row => row.client === client)
      const received = events.find(row => row.stage === 'push_received')
      const returned = events.find(row => row.stage === 'refresh_return' && row.matched)
      const displayed = events.find(row => row.stage === 'displayed')
      const clock = events.filter(row => row.stage === 'clock_sample' && Number.isFinite(row.rttMs))
        .sort((a, b) => a.rttMs - b.rttMs)[0]
      const offset = clock ? clock.startedAt + clock.rttMs / 2 - clock.serverAt : null
      const uncertaintyMs = clock ? round(clock.rttMs / 2) : null
      const estimatedMs = displayed && Number.isFinite(committedAt) && offset !== null
        ? round(displayed.at - offset - committedAt) : null
      const sentAt = received?.sentAt ?? events.find(row => row.stage === 'notify_send')?.at
      return [client, {
        pushReceived: !!received, refreshReturned: !!returned, displayed: !!displayed,
        scope: displayed?.scope ?? null, submitToDisplayComparable: !!displayed && Number.isFinite(estimatedMs),
        commitToDisplayMs: estimatedMs, clockUncertaintyMs: uncertaintyMs,
        displayUpperBound: displayed?.upperBound === true,
        commitToNotifyMs: Number.isFinite(sentAt) && Number.isFinite(committedAt) ? round(sentAt - committedAt) : null,
        notifyToReceiveMs: received && Number.isFinite(sentAt) && offset !== null ? round(received.at - offset - sentAt) : null,
        clockConsistent: estimatedMs === null || estimatedMs >= -(uncertaintyMs || 0),
        receiveToDisplayMs: displayed && received ? round(displayed.at - received.at) : null,
        refreshMs: returned?.durationMs ?? null,
        refreshReturnToDisplayMs: returned && displayed && returned.at <= displayed.at ? round(displayed.at - returned.at) : null,
        withinOneSecond: estimatedMs === null || estimatedMs < -uncertaintyMs ? null : estimatedMs + uncertaintyMs <= 1000 ? true
          : !displayed?.upperBound && estimatedMs - uncertaintyMs > 1000 ? false : null,
        missing: [!received && 'push_received', !returned && 'refresh_return', !displayed && 'displayed', !clock && 'clock_sample'].filter(Boolean)
      }]
    }))
    return { traceId, success: !!submit, failed: !!failure, replayed: submit?.replayed === true,
      submitMs: submit?.durationMs ?? failure?.durationMs ?? null, committedAt: committedAt ?? null, clients }
  })
  return {
    generatedAt: new Date().toISOString(), samples: attempts.length,
    submission: summary(attempts.filter(row => row.success && !row.replayed).map(row => row.submitMs)),
    clients: Object.fromEntries(['staff', 'tablet'].map(client => [client, {
      batchDisplay: summary(attempts.filter(row => row.clients[client].scope === 'batch' && row.clients[client].clockConsistent
        && !row.clients[client].displayUpperBound)
        .map(row => row.clients[client].commitToDisplayMs)),
      batchDisplayUpperBounds: summary(attempts.filter(row => row.clients[client].scope === 'batch'
        && row.clients[client].clockConsistent && row.clients[client].displayUpperBound)
        .map(row => row.clients[client].commitToDisplayMs)),
      tableStatusDisplay: summary(attempts.filter(row => row.clients[client].scope === 'table-status' && row.clients[client].clockConsistent)
        .map(row => row.clients[client].commitToDisplayMs)),
      missingDisplay: attempts.filter(row => !row.clients[client].displayed).length
    }])),
    attempts,
    limitations: ['跨设备耗时为校时估计，误差范围见每条记录；多实例服务器自身也需同步时钟。',
      '页面显示指 Vue 更新后浏览器帧边界或 uni.nextTick，不代表物理屏幕像素呈现。',
      '缺失阶段保留为未知，不以轮询间隔、零值或本地模拟耗时替代线上观测。',
      '服务员桌台状态与具体点单批次显示分开统计；本报告不代表小程序真机验收。']
  }
}

function readRecords(file) {
  return fs.readFileSync(file, 'utf8').split(/\r?\n/).flatMap(line => {
    const match = line.match(/(?:ORDER_TIMING\s+)?(\{.*\})/)
    if (!match) return []
    try { const value = JSON.parse(match[1]); return value.traceId && value.stage ? [value] : [] } catch { return [] }
  })
}

module.exports = { report, readRecords, summary }
if (require.main === module) {
  const files = process.argv.slice(2)
  if (!files.length) throw Error('用法：node scripts/order-timing/report.cjs <采样日志.ndjson> [后端日志]')
  process.stdout.write(JSON.stringify(report(files.flatMap(readRecords)), null, 2) + '\n')
}
