<script setup>
import { computed } from 'vue'
import { date, statusText } from '../ui.js'
const props = defineProps({ name: String, rooms: Array, repairs: Array, notices: Array, unread: Number })
const emit = defineEmits(['navigate', 'repair', 'open-repair', 'open-notice'])
const room = computed(() => props.rooms[0])
const pending = computed(() => props.repairs.filter(item => item.status !== 'COMPLETED').length)
const completed = computed(() => props.repairs.filter(item => item.status === 'COMPLETED').length)
const recent = computed(() => [...props.repairs].sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt)).slice(0, 4))
const notice = computed(() => [...props.notices].sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))[0])
</script>

<template>
  <div class="student-home">
    <header class="page-heading"><div><h1>你好，{{ name }}。</h1><p>你的宿舍、报修和校园通知都在这里。</p></div><button class="primary" @click="emit('repair')">提交报修 <span aria-hidden="true">↗</span></button></header>
    <section class="student-room panel" aria-labelledby="student-room-heading">
      <div class="student-room-heading"><h2 id="student-room-heading">我的宿舍</h2><button class="text-action" @click="emit('navigate', 'rooms')">宿舍详情 ↗</button></div>
      <div class="student-room-body"><div><p>{{ room ? room.building : '住宿信息' }}</p><h3>{{ room ? room.number : '暂未分配宿舍' }}<small v-if="room">室</small></h3><p>{{ room ? `当前入住 ${room.occupied} / ${room.capacity} 人` : '可在个人中心提交入住申请，审批后生效。' }}</p></div><div class="student-room-links"><button @click="emit('navigate', 'profile')">申请入住 / 调宿 <span aria-hidden="true">↗</span></button><button @click="emit('navigate', 'applications')">住宿申请 <span aria-hidden="true">↗</span></button><button @click="emit('navigate', 'history')">住宿历史 <span aria-hidden="true">↗</span></button></div></div>
    </section>
    <section class="student-metrics" aria-label="我的服务记录">
      <button @click="emit('navigate', 'repairs')"><span>待处理报修</span><strong>{{ pending }}<small>项</small></strong></button>
      <button @click="emit('navigate', 'repairs')"><span>已完成报修</span><strong>{{ completed }}<small>项</small></strong></button>
      <button @click="emit('navigate', 'messages')"><span>未读消息</span><strong>{{ unread }}<small>条</small></strong></button>
    </section>
    <div class="student-home-columns">
      <section class="panel"><div class="panel-head"><h2>我的报修</h2><button class="text-action" @click="emit('navigate', 'repairs')">全部工单 ↗</button></div><div v-if="recent.length" class="student-repair-list"><button v-for="repair in recent" :key="repair.id" @click="emit('open-repair', repair.id)"><div><strong>{{ repair.description }}</strong><small>{{ repair.roomName }} / {{ date(repair.createdAt) }}</small></div><span :class="['status', repair.status.toLowerCase()]">{{ statusText[repair.status] }}</span><span class="student-row-arrow" aria-hidden="true">→</span></button></div><div v-else class="empty"><h3>还没有报修记录</h3><p>遇到设施故障时，点击右上角“提交报修”。</p></div></section>
      <section class="panel student-notice"><div class="panel-head"><h2>最新公告</h2><button class="text-action" @click="emit('navigate', 'notices')">全部 ↗</button></div><template v-if="notice"><time>{{ date(notice.createdAt) }}</time><h3>{{ notice.title }}</h3><p>{{ notice.content }}</p><button class="text-action" @click="emit('open-notice', notice.id)">阅读公告 →</button></template><div v-else class="empty">暂时没有公告，新通知会显示在这里。</div></section>
    </div>
  </div>
</template>

<style scoped>
.student-room { background: var(--mint); border-color: transparent; margin-bottom: 22px; }
.student-room-heading { display: flex; align-items: center; justify-content: space-between; gap: 15px; }
.student-room-heading h2 { font-size: 14px; font-weight: 600; margin: 0; }
.student-room-body { display: flex; align-items: center; justify-content: space-between; gap: 30px; padding-top: 24px; }
.student-room-body p { font-size: 12px; color: var(--muted); line-height: 1.8; margin: 0; }
.student-room-body h3 { font-size: 34px; font-weight: 650; margin: 8px 0 10px; letter-spacing: -.04em; }
.student-room-body h3 small { font-size: 13px; color: var(--muted); font-weight: 400; margin-left: 9px; }
.student-room-links { display: grid; grid-template-columns: minmax(0, 1fr); gap: 8px; min-width: 180px; }
.student-room-links button { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 11px 14px; background: var(--white); border: 1px solid transparent; color: var(--text); border-radius: 8px; font-size: 12px; text-align: left; }
.student-room-links button:hover { border-color: var(--accent-soft); }
.student-room-links button span { color: var(--green); }
.student-metrics { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); padding: 20px 0; margin-bottom: 22px; background: var(--white); border: 1px solid var(--line); border-radius: 12px; }
.student-metrics button { display: flex; align-items: center; justify-content: space-between; gap: 18px; padding: 0 24px; border: 0; border-right: 1px solid var(--line); background: none; color: var(--text); text-align: left; }
.student-metrics button:last-child { border-right: 0; }
.student-metrics button > span { color: var(--muted); font-size: 12px; }
.student-metrics button strong { font-size: 27px; font-weight: 650; font-variant-numeric: tabular-nums; }
.student-metrics button:hover strong { color: var(--green); }
.student-metrics button small { font-size: 11px; color: var(--muted); font-weight: 400; margin-left: 6px; }
.student-home-columns { display: grid; grid-template-columns: minmax(0, 1.6fr) minmax(270px, 1fr); gap: 22px; align-items: start; }
.student-repair-list > button { display: flex; width: 100%; align-items: center; gap: 15px; padding: 20px 0; text-align: left; color: var(--text); border: 0; border-bottom: 1px solid var(--line); background: none; }
.student-repair-list > button:first-child { padding-top: 0; }
.student-repair-list > button:last-child { border-bottom: 0; padding-bottom: 0; }
.student-repair-list > button > div { flex: 1; min-width: 0; }
.student-repair-list strong { display: block; font-size: 13px; font-weight: 600; line-height: 1.7; overflow-wrap: anywhere; }
.student-repair-list small { display: block; font-size: 11px; color: var(--muted); margin-top: 7px; line-height: 1.8; overflow-wrap: anywhere; }
.student-repair-list > button:hover strong, .student-row-arrow { color: var(--green); }
.student-row-arrow { font-size: 14px; }
.student-notice { background: var(--mint); border-color: transparent; }
.student-notice time { font-size: 11px; color: var(--muted); }
.student-notice h3 { font-size: 16px; font-weight: 650; line-height: 1.6; margin: 13px 0 10px; }
.student-notice p { font-size: 13px; color: var(--muted); line-height: 1.9; margin-bottom: 19px; overflow-wrap: anywhere; display: -webkit-box; -webkit-line-clamp: 4; -webkit-box-orient: vertical; overflow: hidden; }
.empty h3 { font-size: 15px; color: var(--text); margin-bottom: 12px; }
.empty p { font-size: 12px; margin: 0; }
@media (max-width: 980px) { .student-home-columns { grid-template-columns: minmax(0, 1fr); } }
@media (max-width: 600px) { .student-room-body { align-items: stretch; flex-direction: column; gap: 22px; } .student-room-links { min-width: 0; } .student-metrics { padding: 16px 0; } .student-metrics button { flex-direction: column; align-items: start; gap: 10px; padding: 0 15px; } .student-metrics button > span { font-size: 11px; } .student-repair-list > button { gap: 9px; } .student-row-arrow { display: none; } }
</style>
