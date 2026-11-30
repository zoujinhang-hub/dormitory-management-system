<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { api } from '../api.js'
import { applicationText, date, downloadCsv, pageItems, residenceText, statusText } from '../ui.js'
import AppDialog from './AppDialog.vue'
import ListPager from './ListPager.vue'
const props = defineProps({ page: String, user: Object, targetId: Number })
const emit = defineEmits(['changed', 'open', 'profile'])
const rows = ref([])
const statistics = ref(null)
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const filter = ref('')
const keyword = ref('')
const listPage = ref(1)
const size = ref(5)
const decision = ref(null)
const decisionForm = reactive({ note: '' })
const decisionError = ref('')
const isAdmin = computed(() => props.user.role === 'ADMIN')
const titles = { applications: '住宿申请', messages: '消息中心', history: '住宿历史', statistics: '统计报表' }
const subtitles = { applications: '申请、审批与处理结果，完整记录每一次住宿调整。', messages: '查看报修、住宿申请与校园公告的最新消息。', history: '按时间查看入住、调宿与退宿记录。', statistics: '从实际住宿和报修记录中了解平台运行情况。' }
const filtered = computed(() => rows.value.filter(item => {
  const matches = !filter.value || (props.page === 'applications' ? item.status === filter.value
    : props.page === 'history' ? item.action === filter.value : !item.read)
  const text = [item.id, item.username, item.studentName, item.reason, item.title, item.content].join(' ').toLowerCase()
  return matches && text.includes(keyword.value.trim().toLowerCase())
}))
const visible = computed(() => pageItems(filtered.value, listPage.value, size.value))
const monthMax = computed(() => Math.max(1, ...(statistics.value?.months || []).flatMap(item => [item.submitted, item.completed])))

async function load() {
  const current = props.page
  error.value = ''
  loading.value = true
  try {
    const result = await api({ applications: '/room-applications', messages: '/messages', history: '/residence-history', statistics: '/statistics' }[current])
    if (props.page !== current) return
    if (current === 'statistics') statistics.value = result
    else rows.value = result
    if (props.targetId) {
      const index = filtered.value.findIndex(item => item.id === props.targetId)
      if (index >= 0) listPage.value = Math.floor(index / size.value) + 1
    }
  } catch (e) { if (props.page === current) error.value = e.message }
  finally { if (props.page === current) loading.value = false }
}

function openDecision(item, approved) {
  decision.value = { item, approved }
  decisionForm.note = ''
  decisionError.value = ''
}
async function submitDecision() {
  busy.value = true
  decisionError.value = ''
  try {
    await api(`/room-applications/${decision.value.item.id}/decision`, { method: 'PATCH', body: JSON.stringify({ approved: decision.value.approved, note: decisionForm.note.trim() }) })
    decision.value = null
    await load()
    emit('changed')
  } catch (e) { decisionError.value = e.message }
  finally { busy.value = false }
}
async function withdraw(item) {
  if (!window.confirm('确认撤回这条住宿申请？')) return
  busy.value = true
  try {
    await api(`/room-applications/${item.id}/withdraw`, { method: 'PATCH' })
    await load()
    emit('changed')
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
async function openMessage(item) {
  busy.value = true
  try {
    await api(`/messages/${item.id}/read`, { method: 'PATCH' })
    item.read = true
    emit('changed')
    emit('open', { type: item.targetType, id: item.targetId })
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
async function readAll() {
  busy.value = true
  try { await api('/messages/read-all', { method: 'PATCH' }); await load(); emit('changed') }
  catch (e) { error.value = e.message }
  finally { busy.value = false }
}
function exportHistory() {
  downloadCsv('住宿历史.csv', ['学号', '姓名', '操作', '原宿舍', '目标宿舍', '操作人', '原因', '时间'], filtered.value.map(item =>
    [item.username, item.studentName, residenceText[item.action], item.fromRoomName, item.toRoomName, item.operatorName, item.reason, date(item.createdAt)]))
}
watch([filter, keyword], () => { listPage.value = 1 })
watch(() => props.page, () => {
  rows.value = []
  statistics.value = null
  filter.value = ''
  keyword.value = ''
  listPage.value = 1
  decision.value = null
  load()
}, { immediate: true })
watch(() => props.targetId, load)
</script>

<template>
  <div class="page-heading"><div><span class="eyebrow">CAMPUS SERVICES</span><h1>{{ titles[page] }}</h1><p>{{ subtitles[page] }}</p></div><div class="heading-actions"><button class="outline" :disabled="loading || busy" @click="load">刷新</button><button v-if="page === 'applications' && !isAdmin" class="primary" @click="emit('profile')">申请入住 / 调宿</button><button v-if="page === 'messages'" class="outline" :disabled="loading || busy || !rows.some(item => !item.read)" @click="readAll">全部标为已读</button></div></div>
  <p v-if="error" class="inline-error section-error" role="alert">{{ error }}</p>
  <div v-if="loading" class="page-skeleton" role="status" aria-label="正在加载页面"><div v-for="n in 3" :key="n" aria-hidden="true"><span></span><i></i></div></div>
  <template v-else-if="page === 'statistics' && statistics">
    <div class="metric-grid statistics-metrics"><article class="metric"><span>启用学生账号</span><strong>{{ statistics.activeStudents }}</strong><footer>停用账号 {{ statistics.inactiveStudents }} 个</footer></article><article class="metric"><span>平均处理时长</span><strong>{{ statistics.timedRepairs ? statistics.averageHours : '—' }}<small v-if="statistics.timedRepairs"> 小时</small></strong><footer>依据 {{ statistics.timedRepairs }} 条有完成时间的工单</footer></article><article class="metric"><span>工单总量</span><strong>{{ statistics.statuses.reduce((sum, item) => sum + item.count, 0) }}</strong><footer>来源于实际报修记录</footer></article></div>
    <section class="panel statistics-panel"><div class="panel-head"><h2>楼栋入住情况</h2></div><div v-if="statistics.buildings.length" class="table-panel"><table><thead><tr><th>楼栋</th><th>房间数</th><th>床位数</th><th>已入住</th><th>空床位</th><th>入住率</th></tr></thead><tbody><tr v-for="item in statistics.buildings" :key="item.building"><td>{{ item.building }}</td><td>{{ item.rooms }}</td><td>{{ item.beds }}</td><td>{{ item.occupied }}</td><td>{{ item.vacant }}</td><td><div class="stat-occupancy"><span :style="{ width: `${item.beds ? 100 * item.occupied / item.beds : 0}%` }"></span></div>{{ item.beds ? Math.round(100 * item.occupied / item.beds) : 0 }}%</td></tr></tbody></table></div><p v-else class="empty">暂无宿舍数据。</p></section>
    <div class="statistics-columns"><section class="panel"><div class="panel-head"><h2>近六个月报修</h2></div><div class="chart-legend"><span>深绿：提交</span><span>浅绿：完成</span></div><div v-for="item in statistics.months" :key="item.month" class="month-row"><strong>{{ item.month }}</strong><div><div class="chart-line"><span class="chart-track"><i :style="{ width: `${100 * item.submitted / monthMax}%` }"></i></span><span>提交 {{ item.submitted }}</span></div><div class="chart-line completed"><span class="chart-track"><i :style="{ width: `${100 * item.completed / monthMax}%` }"></i></span><span>完成 {{ item.completed }}</span></div></div></div></section><section class="panel"><div class="panel-head"><h2>工单状态分布</h2></div><dl class="account-details"><div v-for="item in statistics.statuses" :key="item.status"><dt>{{ statusText[item.status] }}</dt><dd>{{ item.count }} 条</dd></div></dl><p class="account-current-room">早期工单若没有完成时间，不纳入平均处理时长。</p></section></div>
  </template>
  <template v-else-if="page !== 'statistics'">
    <div class="filter-bar form-stack"><label>关键词<input v-model="keyword" type="search" :placeholder="page === 'messages' ? '搜索消息标题或内容' : '搜索编号、学号、姓名或原因'"></label><label>状态 / 类型<select v-model="filter"><option value="">全部</option><template v-if="page === 'applications'"><option v-for="(label, value) in applicationText" :key="value" :value="value">{{ label }}</option></template><template v-else-if="page === 'history'"><option v-for="(label, value) in residenceText" :key="value" :value="value">{{ label }}</option></template><option v-else value="unread">仅未读</option></select></label><button v-if="page === 'history' && isAdmin" class="outline" :disabled="!filtered.length" @click="exportHistory">导出筛选结果</button></div>
    <template v-if="page === 'applications'">
      <div v-if="filtered.length" class="application-list"><article v-for="item in visible" :key="item.id" :class="['panel application-card', { 'record-highlight': item.id === targetId }]"><div class="record-heading"><h2>#{{ item.id }} · {{ item.studentName }} <small>{{ item.username }}</small></h2><span :class="['status', item.status.toLowerCase()]">{{ applicationText[item.status] }}</span></div><p class="residence-route">{{ item.fromRoomName }} → {{ item.toRoomName }}</p><p class="record-note">申请原因：{{ item.reason }}</p><p class="muted">申请时间：{{ date(item.createdAt) }}</p><div v-if="item.status !== 'PENDING'" class="review-result"><strong>{{ item.reviewerName }} · {{ date(item.handledAt) }}</strong><p>{{ item.reviewNote }}</p></div><div v-if="item.status === 'PENDING'" class="account-actions"><template v-if="isAdmin"><button class="outline" :disabled="busy" @click="openDecision(item, false)">拒绝</button><button class="primary" :disabled="busy" @click="openDecision(item, true)">通过申请</button></template><button v-else class="outline" :disabled="busy" @click="withdraw(item)">撤回申请</button></div></article></div>
      <div v-else class="empty large">{{ rows.length ? '没有匹配的住宿申请。' : '暂无住宿申请。' }}</div>
    </template>
    <template v-else-if="page === 'messages'">
      <div v-if="filtered.length" class="message-list"><button v-for="item in visible" :key="item.id" :class="['message-row', { unread: !item.read }]" :disabled="busy" @click="openMessage(item)"><div><strong>{{ item.title }} <span v-if="!item.read" class="unread-label">未读</span></strong><p>{{ item.content }}</p></div><time>{{ date(item.createdAt) }}</time></button></div><div v-else class="empty large">{{ rows.length ? '没有匹配的消息。' : '暂无消息。' }}</div>
    </template>
    <template v-else-if="page === 'history'">
      <div v-if="filtered.length" class="table-panel"><table><thead><tr><th v-if="isAdmin">学生</th><th>类型</th><th>原宿舍</th><th>目标宿舍</th><th>操作人</th><th>原因</th><th>时间</th></tr></thead><tbody><tr v-for="item in visible" :key="item.id" :class="{ 'record-highlight': item.id === targetId }"><td v-if="isAdmin">{{ item.studentName }}<small class="cell-meta">{{ item.username }}</small></td><td>{{ residenceText[item.action] }}</td><td>{{ item.fromRoomName }}</td><td>{{ item.toRoomName }}</td><td>{{ item.operatorName }}</td><td class="wrap-cell">{{ item.reason }}</td><td>{{ date(item.createdAt) }}</td></tr></tbody></table></div><div v-else class="empty large">{{ rows.length ? '没有匹配的住宿记录。' : '暂无住宿历史；功能启用后的入住、调宿、退宿会记录在这里。' }}</div>
    </template>
    <ListPager v-model:page="listPage" v-model:size="size" :total="filtered.length" />
  </template>
  <AppDialog v-if="decision" :title="decision.approved ? '通过住宿申请' : '拒绝住宿申请'" :busy="busy" @close="decision = null">
    <p>{{ decision.item.studentName }}：{{ decision.item.fromRoomName }} → {{ decision.item.toRoomName }}</p><form class="form-stack" @submit.prevent="submitDecision"><label>处理说明<textarea v-model.trim="decisionForm.note" required maxlength="500" rows="4" placeholder="填写处理意见，学生会收到结果通知"></textarea></label><p v-if="decisionError" class="inline-error" role="alert">{{ decisionError }}</p><button class="primary" :disabled="busy">{{ busy ? '正在处理…' : '确认处理' }}</button></form>
  </AppDialog>
</template>
