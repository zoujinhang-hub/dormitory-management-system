<script setup>
import { computed, ref } from 'vue'
import { categoryText, date, statusText } from '../ui.js'

const props = defineProps({
  name: String,
  summary: { type: Object, required: true },
  rooms: { type: Array, required: true },
  repairs: { type: Array, required: true },
  notices: { type: Array, required: true },
  unread: { type: Number, default: 0 },
  theme: { type: String, default: 'light' },
  refreshData: { type: Function, required: true },
})
const emit = defineEmits(['navigate', 'open-repair', 'open-notice'])
const filter = ref('pending')
const refreshing = ref(false)
const refreshError = ref('')
const pending = computed(() => props.repairs.filter(item => item.status !== 'COMPLETED'))
const submitted = computed(() => pending.value.filter(item => item.status === 'SUBMITTED').length)
const processing = computed(() => pending.value.filter(item => item.status === 'PROCESSING').length)
const visibleRepairs = computed(() => [...(filter.value === 'pending' ? pending.value : props.repairs)]
  .sort((a, b) => filter.value === 'pending'
    ? new Date(a.createdAt) - new Date(b.createdAt)
    : new Date(b.createdAt) - new Date(a.createdAt)).slice(0, 5))
const available = computed(() => Math.max(0, props.summary.beds - props.summary.occupied))
const occupancy = computed(() => props.summary.beds ? Math.round(props.summary.occupied / props.summary.beds * 100) : 0)
const buildings = computed(() => {
  const groups = new Map()
  props.rooms.forEach(room => {
    const group = groups.get(room.building) || { name: room.building, occupied: 0, beds: 0 }
    group.occupied += room.occupied
    group.beds += room.capacity
    groups.set(room.building, group)
  })
  return [...groups.values()].slice(0, 3)
})
const newestNotice = computed(() => [...props.notices].sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))[0])
const today = new Intl.DateTimeFormat('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }).format(new Date())

async function refreshOverview() {
  if (refreshing.value) return
  refreshing.value = true
  refreshError.value = ''
  try { await props.refreshData() }
  catch (e) { refreshError.value = e.message || '数据刷新失败，请稍后重试。' }
  finally { refreshing.value = false }
}
</script>

<template>
  <div class="workbench" :data-theme="theme" :aria-busy="refreshing">
    <header class="workbench-welcome">
      <div>
        <p class="workbench-date">{{ today }}</p>
        <h1>你好，{{ name }}<span>。</span></h1>
        <p>从这里开始，照顾好每一间宿舍。</p>
      </div>
      <div class="workbench-tools">
        <button class="wb-button wb-button-quiet" @click="emit('navigate', 'messages')">消息中心<span v-if="unread" class="wb-unread">{{ unread > 99 ? '99+' : unread }}</span></button>
        <button class="wb-button wb-button-solid" :disabled="refreshing" @click="refreshOverview">{{ refreshing ? '正在刷新…' : '刷新数据' }}</button>
      </div>
    </header>

    <div v-if="refreshError" class="wb-error" role="alert">{{ refreshError }}<button @click="refreshOverview">重试</button></div>

    <section class="wb-metrics" aria-label="住宿数据概览">
      <button class="wb-metric" @click="emit('navigate', 'students')">
        <span>在住学生</span><strong>{{ summary.occupied }}<small>人</small></strong><p>学生账号共 {{ summary.students }} 个</p>
      </button>
      <button class="wb-metric" @click="emit('navigate', 'rooms')">
        <span>可用床位</span><strong>{{ available }}<small>个</small></strong><p>{{ summary.rooms }} 间宿舍 / {{ summary.beds }} 个床位</p>
      </button>
      <button class="wb-metric wb-metric-action" @click="emit('navigate', 'repairs')">
        <span>待处理报修<span class="wb-metric-link" aria-hidden="true">↗</span></span><strong>{{ summary.openRepairs }}<small>项</small></strong><p>{{ submitted }} 项待受理，{{ processing }} 项处理中</p>
      </button>
      <button class="wb-metric" @click="emit('navigate', 'notices')">
        <span>公告通知</span><strong>{{ summary.notices }}<small>条</small></strong><p>查看已发布的校园通知</p>
      </button>
    </section>

    <div class="wb-columns">
      <section class="wb-surface wb-repairs" aria-labelledby="wb-repairs-heading">
        <div class="wb-section-head"><div><h2 id="wb-repairs-heading">报修工作台</h2><p>先处理待办，让问题及时得到回应。</p></div><button class="wb-link" @click="emit('navigate', 'repairs')">全部工单 <span aria-hidden="true">↗</span></button></div>
        <div class="wb-tabs" aria-label="工单范围">
          <button :class="{ selected: filter === 'pending' }" :aria-pressed="filter === 'pending'" @click="filter = 'pending'">待处理 <span>{{ pending.length }}</span></button>
          <button :class="{ selected: filter === 'all' }" :aria-pressed="filter === 'all'" @click="filter = 'all'">全部 <span>{{ repairs.length }}</span></button>
        </div>
        <div v-if="refreshing" class="wb-skeleton" role="status" aria-label="正在更新工单"><div v-for="n in 3" :key="n"><span></span><i></i></div></div>
        <div v-else-if="visibleRepairs.length" class="wb-repair-list">
          <button v-for="repair in visibleRepairs" :key="repair.id" class="wb-repair-row" @click="emit('open-repair', repair.id)">
            <span class="wb-repair-category">{{ (categoryText[repair.category] || '其他问题').slice(0, 2) }}</span>
            <span class="wb-repair-body"><strong>{{ repair.description }}</strong><span>{{ repair.roomName }}<span class="wb-meta-separator">/</span>{{ date(repair.createdAt) }}</span></span>
            <span class="wb-repair-end"><span :class="['wb-status', repair.status.toLowerCase()]">{{ statusText[repair.status] }}</span><span class="wb-row-open">查看详情 <span aria-hidden="true">→</span></span></span>
          </button>
          <p class="wb-list-note">{{ filter === 'pending' ? '按提交时间排列，优先展示较早的待办' : '按提交时间排列，展示最近工单' }}<span v-if="(filter === 'pending' ? pending.length : repairs.length) > 5">，更多请查看全部工单</span></p>
        </div>
        <div v-else class="wb-empty"><span class="wb-empty-symbol" aria-hidden="true">✓</span><h3>{{ filter === 'pending' ? '目前没有待处理工单' : '还没有报修记录' }}</h3><p>{{ filter === 'pending' ? '新报修提交后，会显示在这里。' : '学生提交报修后，即可在这里跟进。' }}</p><button v-if="filter === 'pending' && repairs.length" class="wb-link" @click="filter = 'all'">查看已完成工单 →</button></div>
        <div class="wb-shortcuts" aria-label="常用操作"><span>常用操作</span><div><button @click="emit('navigate', 'applications')">住宿申请 <span aria-hidden="true">↗</span></button><button @click="emit('navigate', 'students')">学生档案 <span aria-hidden="true">↗</span></button><button @click="emit('navigate', 'history')">住宿历史 <span aria-hidden="true">↗</span></button></div></div>
      </section>

      <aside class="wb-aside">
        <section class="wb-surface wb-occupancy" aria-labelledby="wb-occupancy-heading">
          <div class="wb-section-head"><h2 id="wb-occupancy-heading">住宿情况</h2><button class="wb-link" @click="emit('navigate', 'statistics')">统计报表 ↗</button></div>
          <div class="wb-occupancy-summary"><div class="wb-ring" :style="{ '--occupancy': `${occupancy}%` }" role="img" :aria-label="`床位入住率 ${occupancy}%`"><div><strong>{{ occupancy }}<small>%</small></strong><span>床位入住率</span></div></div><div class="wb-occupancy-values"><span>已入住<strong>{{ summary.occupied }} <small>人</small></strong></span><span>空床位<strong>{{ available }} <small>个</small></strong></span></div></div>
          <div v-if="buildings.length" class="wb-building-list"><div v-for="building in buildings" :key="building.name"><span>{{ building.name }}</span><strong>{{ building.occupied }} <small>/ {{ building.beds }} 人</small></strong></div></div>
          <p v-else class="wb-muted">暂无宿舍数据，请先在宿舍空间添加房间。</p>
        </section>

        <section class="wb-surface wb-notice" aria-labelledby="wb-notice-heading">
          <div class="wb-section-head"><h2 id="wb-notice-heading">最新公告</h2><button class="wb-link" @click="emit('navigate', 'notices')">全部 ↗</button></div>
          <template v-if="newestNotice"><time>{{ date(newestNotice.createdAt) }}</time><h3>{{ newestNotice.title }}</h3><p class="wb-notice-copy">{{ newestNotice.content }}</p><button class="wb-link" @click="emit('open-notice', newestNotice.id)">阅读公告 <span aria-hidden="true">→</span></button></template>
          <div v-else class="wb-notice-empty"><h3>暂时没有公告</h3><p>发布后，最新通知会展示在这里。</p><button class="wb-link" @click="emit('navigate', 'notices')">管理公告 →</button></div>
        </section>
      </aside>
    </div>
    <p class="wb-footer">校园住宿服务平台<span>数据来自当前住宿与报修记录</span></p>
  </div>
</template>

<style scoped>
.workbench { --wb-bg: var(--paper); --wb-surface: var(--white); --wb-text: var(--text); --wb-muted: var(--muted); --wb-green: var(--green); --wb-tint: var(--mint); --wb-line: var(--line); color: var(--wb-text); font-family: "Segoe UI", "Microsoft YaHei", sans-serif; }
.workbench button { font: inherit; }
.workbench button:focus-visible { outline: 3px solid #71a48b; outline-offset: 3px; }
.workbench-welcome { display: flex; align-items: center; justify-content: space-between; gap: 20px; margin-bottom: 27px; }
.workbench-date { font-size: 12px; color: var(--wb-muted); margin: 0 0 10px; }
.workbench-welcome h1 { font-size: clamp(25px, 2.1vw, 32px); font-weight: 650; line-height: 1.35; letter-spacing: -.035em; margin: 0 0 9px; }
.workbench-welcome h1 span { color: var(--wb-green); }
.workbench-welcome > div > p:last-child { color: var(--wb-muted); font-size: 13px; line-height: 1.6; margin: 0; }
.workbench-tools { display: flex; align-items: center; gap: 10px; flex-shrink: 0; }
.wb-button { min-height: 40px; border-radius: 8px; padding: 9px 15px; white-space: nowrap; font-size: 12px !important; font-weight: 600 !important; border: 1px solid var(--wb-line); transition: background .18s, transform .18s; }
.wb-button-solid { background: var(--wb-green); color: #fff; border-color: var(--wb-green); }
.wb-button-quiet { background: var(--wb-surface); color: var(--wb-text); }
.wb-button:hover:not(:disabled) { transform: translateY(-1px); filter: brightness(.97); }
.workbench button:active:not(:disabled) { transform: translateY(1px); }
.wb-unread { display: inline-block; margin-left: 8px; font-size: 11px; background: var(--wb-tint); color: var(--wb-green); border-radius: 4px; padding: 1px 5px; }
.wb-metrics { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); background: var(--wb-surface); border: 1px solid var(--wb-line); border-radius: 12px; padding: 20px 0; margin-bottom: 24px; }
.wb-metric { border: 0; border-right: 1px solid var(--wb-line); background: transparent; text-align: left; padding: 0 22px; color: var(--wb-text); min-width: 0; }
.wb-metric:last-child { border-right: 0; }
.wb-metric > span { display: flex; justify-content: space-between; align-items: center; font-size: 12px; font-weight: 600; color: var(--wb-muted); }
.wb-metric strong { display: block; font-size: clamp(28px, 2.5vw, 37px); font-weight: 650; font-variant-numeric: tabular-nums; line-height: 1.25; margin: 10px 0 8px; letter-spacing: -.04em; }
.wb-metric strong small { font-size: 12px; font-weight: 400; margin-left: 8px; color: var(--wb-muted); letter-spacing: 0; }
.wb-metric p { margin: 0; font-size: 11px; color: var(--wb-muted); line-height: 1.5; }
.wb-metric-action strong, .wb-metric-link { color: var(--wb-green); }
.wb-metric:hover > span { color: var(--wb-green); }
.wb-columns { display: grid; grid-template-columns: minmax(0, 1.65fr) minmax(270px, 1fr); gap: 22px; align-items: start; }
.wb-surface { background: var(--wb-surface); border: 1px solid var(--wb-line); border-radius: 12px; padding: 23px; min-width: 0; }
.wb-section-head { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-bottom: 21px; }
.wb-section-head h2 { font-size: 16px; font-weight: 650; margin: 0; letter-spacing: -.02em; }
.wb-section-head p { font-size: 12px; color: var(--wb-muted); margin: 7px 0 0; line-height: 1.6; }
.wb-link { background: none; border: 0; color: var(--wb-green); padding: 4px 0; font-size: 12px !important; font-weight: 600 !important; white-space: nowrap; }
.wb-link:hover { text-decoration: underline; text-underline-offset: 4px; }
.wb-tabs { display: flex; gap: 5px; border-bottom: 1px solid var(--wb-line); margin-bottom: 3px; }
.wb-tabs button { border: 0; border-bottom: 2px solid transparent; padding: 0 10px 13px; background: none; color: var(--wb-muted); font-size: 12px; }
.wb-tabs button.selected { color: var(--wb-green); border-bottom-color: var(--wb-green); font-weight: 650; }
.wb-tabs button span { display: inline-block; margin-left: 5px; font-size: 10px; background: var(--wb-tint); color: var(--wb-green); border-radius: 4px; padding: 1px 5px; }
.wb-repair-row { width: 100%; display: flex; align-items: center; text-align: left; gap: 13px; padding: 21px 0; border: 0; border-bottom: 1px solid var(--wb-line); background: none; color: var(--wb-text); }
.wb-repair-row:hover .wb-repair-body > strong { color: var(--wb-green); }
.wb-repair-category { display: grid; place-items: center; flex: 0 0 39px; height: 39px; border-radius: 9px; background: var(--wb-tint); color: var(--wb-green); font-size: 11px; font-weight: 650; }
.wb-repair-body { min-width: 0; flex: 1; }
.wb-repair-body > strong { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; font-size: 13px; font-weight: 600; line-height: 1.7; overflow-wrap: anywhere; }
.wb-repair-body > span { display: block; color: var(--wb-muted); font-size: 10px; margin-top: 6px; line-height: 1.7; overflow-wrap: anywhere; }
.wb-meta-separator { margin: 0 6px; opacity: .5; }
.wb-repair-end { display: flex; flex-direction: column; align-items: end; gap: 9px; flex-shrink: 0; }
.wb-status { padding: 3px 7px; border-radius: 5px; font-size: 10px; line-height: 1.5; }
.wb-status.processing { color: #365e4a; background: #e7f0ea; }
.wb-status.submitted { color: #775525; background: #f6efdf; }
.wb-status.completed { color: var(--wb-muted); background: var(--wb-bg); }
.wb-row-open { color: var(--wb-muted); font-size: 10px; }
.wb-row-open span { margin-left: 5px; }
.wb-list-note { color: var(--wb-muted); font-size: 10px; margin: 15px 0 0; line-height: 1.8; }
.wb-shortcuts { margin-top: 31px; padding-top: 20px; border-top: 1px solid var(--wb-line); }
.wb-shortcuts > span { color: var(--wb-muted); font-size: 11px; }
.wb-shortcuts > div { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 9px; margin-top: 12px; }
.wb-shortcuts button { background: var(--wb-bg); border: 1px solid transparent; color: var(--wb-text); text-align: left; display: flex; justify-content: space-between; padding: 12px; border-radius: 8px; font-size: 11px; white-space: nowrap; }
.wb-shortcuts button span { color: var(--wb-muted); margin-left: 5px; }
.wb-shortcuts button:hover { border-color: var(--wb-line); background: var(--wb-tint); }
.wb-aside { display: grid; gap: 22px; min-width: 0; }
.wb-occupancy-summary { display: flex; align-items: center; justify-content: space-around; gap: 22px; padding: 4px 0 20px; }
.wb-ring { flex-shrink: 0; width: 118px; height: 118px; border-radius: 50%; background: conic-gradient(var(--wb-green) var(--occupancy), var(--wb-tint) 0); padding: 9px; }
.wb-ring > div { background: var(--wb-surface); width: 100%; height: 100%; border-radius: 50%; display: flex; flex-direction: column; justify-content: center; align-items: center; }
.wb-ring strong { font-size: 26px; font-weight: 650; letter-spacing: -.05em; }
.wb-ring strong small { font-size: 12px; margin-left: 2px; }
.wb-ring div > span { color: var(--wb-muted); font-size: 10px; margin-top: 5px; }
.wb-occupancy-values { display: grid; gap: 14px; }
.wb-occupancy-values > span { font-size: 11px; color: var(--wb-muted); }
.wb-occupancy-values strong { display: block; color: var(--wb-text); font-size: 20px; font-weight: 600; margin-top: 5px; }
.wb-occupancy-values small { font-size: 10px; font-weight: 400; color: var(--wb-muted); }
.wb-building-list { border-top: 1px solid var(--wb-line); padding-top: 15px; display: grid; gap: 12px; }
.wb-building-list > div { display: flex; justify-content: space-between; gap: 10px; font-size: 11px; }
.wb-building-list > div > span { overflow-wrap: anywhere; }
.wb-building-list strong { font-weight: 600; flex-shrink: 0; }
.wb-building-list small { font-size: 10px; color: var(--wb-muted); font-weight: 400; }
.wb-notice { background: var(--wb-tint); border-color: transparent; }
.wb-notice .wb-section-head { margin-bottom: 22px; }
.wb-notice time { color: var(--wb-muted); font-size: 10px; }
.wb-notice h3 { font-size: 15px; line-height: 1.6; font-weight: 650; margin: 10px 0 9px; overflow-wrap: anywhere; }
.wb-notice-copy { color: var(--wb-muted); font-size: 12px; line-height: 1.9; margin: 0 0 18px; display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden; overflow-wrap: anywhere; }
.wb-notice-empty p, .wb-muted { font-size: 12px; color: var(--wb-muted); line-height: 1.8; }
.wb-footer { display: flex; justify-content: space-between; flex-wrap: wrap; gap: 8px; margin: 24px 0 0; color: var(--wb-muted); font-size: 10px; }
.wb-empty { min-height: 240px; display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; }
.wb-empty-symbol { background: var(--wb-tint); color: var(--wb-green); height: 44px; width: 44px; display: grid; place-items: center; border-radius: 50%; font-size: 20px; margin-bottom: 14px; }
.wb-empty h3 { font-size: 14px; margin: 0 0 9px; }
.wb-empty p { font-size: 12px; color: var(--wb-muted); margin-bottom: 12px; }
.wb-error { padding: 12px 15px; margin-bottom: 20px; border: 1px solid #e5c1b3; border-radius: 8px; color: #843e29; background: #fff1eb; font-size: 13px; display: flex; justify-content: space-between; gap: 15px; }
.wb-error button { border: 0; background: none; color: inherit; text-decoration: underline; }
.wb-skeleton { padding-top: 10px; }
.wb-skeleton > div { height: 81px; display: flex; align-items: center; justify-content: space-between; gap: 20px; border-bottom: 1px solid var(--wb-line); }
.wb-skeleton span, .wb-skeleton i { background: var(--wb-tint); display: block; border-radius: 5px; height: 20px; width: 65%; }
.wb-skeleton i { width: 50px; }
@media (max-width: 1180px) { .wb-metric { padding: 0 17px; } .wb-surface { padding: 19px; } .wb-columns { gap: 17px; grid-template-columns: minmax(0, 1.4fr) minmax(260px, 1fr); } .wb-repair-category { display: none; } }
@media (max-width: 980px) { .wb-columns { grid-template-columns: minmax(0, 1fr); } .wb-aside { grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); } .wb-repair-category { display: grid; } .workbench-welcome { align-items: start; } .workbench-tools { flex-wrap: wrap; justify-content: end; } }
@media (max-width: 600px) { .workbench-welcome { flex-direction: column; gap: 18px; } .workbench-tools { justify-content: start; width: 100%; } .wb-metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); padding: 0; } .wb-metric { padding: 18px; border-bottom: 1px solid var(--wb-line); } .wb-metric:nth-child(2) { border-right: 0; } .wb-metric:nth-child(n+3) { border-bottom: 0; } .wb-aside { grid-template-columns: minmax(0, 1fr); } .wb-repair-category { display: none; } .wb-shortcuts > div { gap: 6px; } .wb-shortcuts button { padding: 12px 8px; } .wb-section-head p { max-width: 200px; } }
.workbench[data-theme="dark"] .wb-button-solid { background: #9ac7ad; color: #172d20; }
.workbench[data-theme="dark"] .wb-status.processing { background: #304b3a; color: #bee1c9; }
.workbench[data-theme="dark"] .wb-status.submitted { background: #443c28; color: #e1cea0; }
.workbench[data-theme="dark"] .wb-error { background: #3f2a23; color: #f0c4b4; border-color: #715044; }
@media (prefers-reduced-motion: reduce) { .workbench button { transition: none; transform: none !important; } }
</style>

