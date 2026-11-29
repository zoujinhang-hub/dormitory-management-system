<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { api } from './api.js'
import { categoryText, date, downloadCsv, pageItems, statusText } from './ui.js'
import AppDialog from './components/AppDialog.vue'
import ListPager from './components/ListPager.vue'
import RepairDetail from './components/RepairDetail.vue'
import WorkflowPages from './components/WorkflowPages.vue'

const user = ref(null)
const page = ref('overview')
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const loginForm = reactive({ username: 'admin', password: 'Admin123!' })
const summary = ref({ students: 0, rooms: 0, beds: 0, occupied: 0, openRepairs: 0, notices: 0 })
const rooms = ref([])
const students = ref([])
const studentRoom = ref('')
const studentAssigned = ref('')
const studentActive = ref('')
const roomBuilding = ref('')
const roomOccupancy = ref('')
const repairCategory = ref('')
const repairFrom = ref('')
const repairTo = ref('')
const pagination = reactive({ rooms: 1, students: 1, repairs: 1 })
const pageSize = reactive({ rooms: 5, students: 5, repairs: 5 })
const studentKeyword = ref('')
const filteredStudents = computed(() => {
  const keyword = studentKeyword.value.trim().toLowerCase()
  return students.value.filter(student =>
    student.username.toLowerCase().includes(keyword) ||
    student.displayName.toLowerCase().includes(keyword)
  )
    .filter(student => (!studentRoom.value || String(student.roomId) === studentRoom.value)
      && (!studentAssigned.value || (studentAssigned.value === 'yes' ? student.roomId != null : student.roomId == null))
      && (!studentActive.value || student.active === (studentActive.value === 'yes')))
})
const repairs = ref([])
const repairStatus = ref('')
const notices = ref([])
const modal = ref(null)
const form = reactive({})
const profileForm = reactive({ nickname: '' })
const profileMessage = ref('')
const roomForm = reactive({ roomId: '', reason: '' })
const roomOptions = ref([])
const roomOptionsLoading = ref(false)
const roomSaving = ref(false)
const roomMessage = ref('')
const roomError = ref('')
const roomPending = ref(false)
const passwordForm = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })
const passwordSaving = ref(false)
const passwordError = ref('')
const loginMessage = ref('')
const messages = ref([])
const selectedRepairId = ref(null)
const detail = ref(null)
const studentAction = ref(null)
const actionReason = ref('')
const actionError = ref('')
const actionBusy = ref(false)
const workflowTarget = ref(null)
let authEpoch = 0

const isAdmin = computed(() => user.value?.role === 'ADMIN')
const userName = computed(() => user.value?.nickname || user.value?.displayName || '')
const pageNames = { overview: '工作总览', rooms: '宿舍空间', students: '学生档案', repairs: '报修工单', notices: '公告通知', applications: '住宿申请', messages: '消息中心', history: '住宿历史', statistics: '统计报表', profile: '个人中心' }
const navigation = computed(() => [
  { key: 'overview', label: '工作总览', code: '01' },
  { key: 'rooms', label: isAdmin.value ? '宿舍空间' : '我的宿舍', code: '02' },
  ...(isAdmin.value ? [{ key: 'students', label: '学生档案', code: '03' }] : []),
  { key: 'repairs', label: '报修工单', code: isAdmin.value ? '04' : '03' },
  { key: 'notices', label: '公告通知', code: isAdmin.value ? '05' : '04' },
  { key: 'applications', label: '住宿申请' },
  { key: 'messages', label: '消息中心' },
  { key: 'history', label: '住宿历史' },
  ...(isAdmin.value ? [{ key: 'statistics', label: '统计报表' }] : []),
  { key: 'profile', label: '个人中心' },
].map((item, index) => ({ ...item, code: String(index + 1).padStart(2, '0') })))
const unreadMessages = computed(() => messages.value.filter(message => !message.read).length)
const roomMap = computed(() => Object.fromEntries(rooms.value.map(room => [room.id, `${room.building} · ${room.number}`])))
const pendingRepairs = computed(() => repairs.value.filter(repair => repair.status !== 'COMPLETED'))
const filteredRepairs = computed(() => repairs.value.filter(repair =>
  (!repairStatus.value || repair.status === repairStatus.value)
    && (!repairCategory.value || repair.category === repairCategory.value)
    && (!repairFrom.value || repair.createdAt.slice(0, 10) >= repairFrom.value)
    && (!repairTo.value || repair.createdAt.slice(0, 10) <= repairTo.value)
))
const filteredRooms = computed(() => rooms.value.filter(room => (!roomBuilding.value || room.building === roomBuilding.value)
  && (!roomOccupancy.value || (roomOccupancy.value === 'available' ? room.occupied < room.capacity : room.occupied >= room.capacity))))
const buildingOptions = computed(() => [...new Set(rooms.value.map(room => room.building))])
const visibleRooms = computed(() => pageItems(filteredRooms.value, pagination.rooms, pageSize.rooms))
const visibleStudents = computed(() => pageItems(filteredStudents.value, pagination.students, pageSize.students))
const visibleRepairs = computed(() => pageItems(filteredRepairs.value, pagination.repairs, pageSize.repairs))
watch([roomBuilding, roomOccupancy], () => { pagination.rooms = 1 })
watch([studentKeyword, studentRoom, studentAssigned, studentActive], () => { pagination.students = 1 })
watch([repairStatus, repairCategory, repairFrom, repairTo], () => { pagination.repairs = 1 })

async function refresh() {
  const epoch = authEpoch
  const [currentUser, roomData, repairData, noticeData, messageData] = await Promise.all([
    api('/me'), api('/rooms'), api('/repairs'), api('/notices'), api('/messages'),
  ])
  if (epoch !== authEpoch || !user.value) return
  user.value = currentUser
  rooms.value = roomData
  repairs.value = repairData
  notices.value = noticeData
  messages.value = messageData
  if (isAdmin.value) {
    const [summaryData, studentData] = await Promise.all([api('/summary'), api('/students')])
    if (epoch !== authEpoch) return
    summary.value = summaryData
    students.value = studentData
  }
}

async function signIn() {
  error.value = ''
  loginMessage.value = ''
  saving.value = true
  try {
    user.value = await api('/login', { method: 'POST', body: JSON.stringify(loginForm) })
    page.value = 'overview'
    repairStatus.value = ''
    repairCategory.value = ''
    repairFrom.value = ''
    repairTo.value = ''
    studentKeyword.value = ''
    studentRoom.value = ''
    studentAssigned.value = ''
    studentActive.value = ''
    roomBuilding.value = ''
    roomOccupancy.value = ''
    Object.keys(pagination).forEach(key => { pagination[key] = 1 })
    await refresh()
  } catch (e) {
    error.value = e.message
  } finally {
    saving.value = false
  }
}

async function signOut() {
  try { await api('/logout', { method: 'POST' }) } catch (_) { /* The local session may already have expired. */ }
  clearSession()
}

function clearSession() {
  authEpoch++
  user.value = null
  error.value = ''
  rooms.value = []
  students.value = []
  repairs.value = []
  notices.value = []
  messages.value = []
  roomOptions.value = []
  roomOptionsLoading.value = false
  roomPending.value = false
  modal.value = null
  selectedRepairId.value = null
  detail.value = null
  studentAction.value = null
}

function resetProfile() {
  profileForm.nickname = userName.value
  profileMessage.value = ''
  error.value = ''
}

function navigate(key) {
  page.value = key
  error.value = ''
  workflowTarget.value = null
  if (key === 'profile') {
    resetProfile()
    roomForm.roomId = user.value.roomId ?? ''
    roomForm.reason = ''
    roomMessage.value = ''
    roomError.value = ''
    passwordError.value = ''
    Object.keys(passwordForm).forEach(key => { passwordForm[key] = '' })
    if (!isAdmin.value) loadRoomOptions()
  }
  refresh().catch(e => { if (user.value) error.value = e.message })
}

async function loadRoomOptions() {
  const epoch = authEpoch
  roomOptionsLoading.value = true
  roomError.value = ''
  try {
    const [options, applications] = await Promise.all([api('/me/available-rooms'), api('/room-applications')])
    if (epoch !== authEpoch) return
    roomOptions.value = options
    roomPending.value = applications.some(item => item.status === 'PENDING')
    if (!roomOptions.value.some(room => room.id === roomForm.roomId)) {
      roomForm.roomId = user.value.roomId ?? ''
    }
  } catch (e) {
    if (epoch === authEpoch) {
      roomOptions.value = []
      roomError.value = e.message
    }
  } finally {
    if (epoch === authEpoch) roomOptionsLoading.value = false
  }
}

async function saveRoom() {
  if (roomSaving.value || saving.value || passwordSaving.value) return
  roomSaving.value = true
  roomMessage.value = ''
  roomError.value = ''
  try {
    await api('/room-applications', {
      method: 'POST', body: JSON.stringify({ roomId: Number(roomForm.roomId), reason: roomForm.reason.trim() }),
    })
    roomPending.value = true
    roomMessage.value = '住宿申请已提交，审批通过后生效。可在“住宿申请”查看进度。'
    roomForm.reason = ''
    await refresh()
    await loadRoomOptions()
  } catch (e) {
    roomError.value = e.message
  } finally {
    roomSaving.value = false
  }
}

async function saveProfile() {
  if (saving.value || roomSaving.value || passwordSaving.value) return
  error.value = ''
  profileMessage.value = ''
  saving.value = true
  try {
    user.value = await api('/me', {
      method: 'PATCH', body: JSON.stringify({ nickname: profileForm.nickname.trim() }),
    })
    profileForm.nickname = userName.value
    profileMessage.value = '昵称已更新。'
  } catch (e) {
    error.value = e.message
  } finally {
    saving.value = false
  }
}

async function changePassword() {
  if (passwordSaving.value || saving.value || roomSaving.value) return
  passwordError.value = ''
  if (passwordForm.newPassword !== passwordForm.confirmPassword) { passwordError.value = '两次新密码不一致。'; return }
  passwordSaving.value = true
  try {
    await api('/me/password', { method: 'PATCH', body: JSON.stringify(passwordForm) })
    clearSession()
    loginForm.password = ''
    loginMessage.value = '密码已修改，请使用新密码重新登录。'
    Object.keys(passwordForm).forEach(key => { passwordForm[key] = '' })
  } catch (e) { passwordError.value = e.message }
  finally { passwordSaving.value = false }
}

function openTarget(target) {
  if (target.type === 'REPAIR') { selectedRepairId.value = target.id; return }
  const destination = { APPLICATION: 'applications', HISTORY: 'history', NOTICE: 'notices' }[target.type]
  if (!destination) return
  navigate(destination)
  workflowTarget.value = target.id
  if (target.type === 'NOTICE') {
    const notice = notices.value.find(item => item.id === target.id)
    if (notice) detail.value = { kind: 'notice', item: notice }
    else error.value = '这条公告已被删除。'
  }
}

async function refreshSafely() {
  try { await refresh() } catch (e) { error.value = e.message }
}

function openStudentAction(kind, student) {
  studentAction.value = { kind, student }
  actionReason.value = ''
  actionError.value = ''
}
async function performStudentAction() {
  actionBusy.value = true
  actionError.value = ''
  try {
    const { kind, student } = studentAction.value
    await api(`/students/${student.id}/${kind === 'checkout' ? 'checkout' : 'active'}`, {
      method: kind === 'checkout' ? 'POST' : 'PATCH', body: JSON.stringify(kind === 'checkout' ? { reason: actionReason.value.trim() } : { active: !student.active }),
    })
    studentAction.value = null
    detail.value = null
    await refresh()
  } catch (e) { actionError.value = e.message }
  finally { actionBusy.value = false }
}

function exportList(kind) {
  if (!isAdmin.value) return
  if (kind === 'rooms') downloadCsv('宿舍筛选结果.csv', ['楼栋', '房间号', '床位数', '已入住', '空床位'], filteredRooms.value.map(room => [room.building, room.number, room.capacity, room.occupied, room.capacity - room.occupied]))
  if (kind === 'students') downloadCsv('学生筛选结果.csv', ['学号', '姓名', '宿舍', '账号状态'], filteredStudents.value.map(student => [student.username, student.displayName, roomMap.value[student.roomId] || '未分配', student.active ? '启用' : '停用']))
  if (kind === 'repairs') downloadCsv('报修筛选结果.csv', ['编号', '学生', '宿舍', '类型', '描述', '状态', '提交时间', '完成时间', '处理说明', '评分'], filteredRepairs.value.map(repair => [repair.id, repair.studentName, repair.roomName, categoryText[repair.category], repair.description, statusText[repair.status], date(repair.createdAt), date(repair.completedAt), repair.treatmentNote, repair.rating]))
}

function openModal(kind, item = null) {
  error.value = ''
  Object.keys(form).forEach(key => delete form[key])
  if (kind === 'room') Object.assign(form, { building: item?.building || '', number: item?.number || '', capacity: item?.capacity || 4 })
  if (kind === 'student') Object.assign(form, { username: item?.username || '', displayName: item?.displayName || '', roomId: item?.roomId ?? '', password: '' })
  if (kind === 'notice') Object.assign(form, { title: item?.title || '', content: item?.content || '' })
  if (kind === 'repair') Object.assign(form, { description: '', category: 'OTHER' })
  modal.value = { kind, id: item?.id || null }
}

async function saveModal() {
  if (!modal.value) return
  error.value = ''
  saving.value = true
  try {
    const { kind, id } = modal.value
    const paths = { room: 'rooms', student: 'students', notice: 'notices', repair: 'repairs' }
    const payload = { ...form }
    if (kind === 'student') payload.roomId = payload.roomId === '' ? null : Number(payload.roomId)
    await api(`/${paths[kind]}${id ? `/${id}` : ''}`, {
      method: id ? 'PUT' : 'POST', body: JSON.stringify(payload),
    })
    modal.value = null
    await refresh()
  } catch (e) {
    error.value = e.message
  } finally {
    saving.value = false
  }
}

async function remove(kind, item) {
  if (!window.confirm(`确定删除“${item.title || item.displayName || item.number}”吗？`)) return
  error.value = ''
  try {
    await api(`/${kind}/${item.id}`, { method: 'DELETE' })
    await refresh()
  } catch (e) {
    error.value = e.message
  }
}

function advance(repair) { selectedRepairId.value = repair.id }

onMounted(async () => {
  try {
    user.value = await api('/me')
    await refresh()
  } catch (_) { user.value = null }
  finally { loading.value = false }
})
</script>

<template>
  <div v-if="loading" class="boot-screen">正在打开住宿服务平台…</div>

  <div v-else-if="!user" class="login-shell">
    <section class="login-story">
      <div class="wordmark">CAMPUS / LIVING</div>
      <div class="story-main">
        <span class="eyebrow light">校园空间 · 服务协作</span>
        <h1>让每一间宿舍，<br><em>都有回应。</em></h1>
        <p>入住信息、报修工单与校园通知，集中在一个清晰的工作台。</p>
      </div>
      <div class="story-footer">校园住宿服务平台 <span>课堂演示版 / 2026</span></div>
    </section>
    <section class="login-panel">
      <div class="login-card">
        <span class="eyebrow">WELCOME BACK</span>
        <h2>登录工作台</h2>
        <p class="muted">使用演示账号体验管理员或学生视角。</p>
        <form @submit.prevent="signIn" class="form-stack">
          <p v-if="loginMessage" class="account-success" role="status">{{ loginMessage }}</p>
          <label>账号<input v-model.trim="loginForm.username" autocomplete="username" required placeholder="请输入账号"></label>
          <label>密码<input v-model="loginForm.password" type="password" autocomplete="current-password" required placeholder="请输入密码"></label>
          <p v-if="error" class="inline-error" role="alert">{{ error }}</p>
          <button class="primary wide" :disabled="saving">{{ saving ? '正在登录…' : '进入平台' }} <span aria-hidden="true">↗</span></button>
        </form>
        <div class="demo-accounts">
          <span>演示账号</span>
          <button @click="loginForm.username='admin';loginForm.password='Admin123!'">管理员 · admin</button>
          <button @click="loginForm.username='2026001';loginForm.password='Student123!'">学生 · 2026001</button>
        </div>
      </div>
    </section>
  </div>

  <div v-else class="app-shell">
    <aside class="sidebar">
      <div class="brand"><div class="brand-kicker">CAMPUS / LIVING</div><strong>校园住宿<br>服务平台</strong></div>
      <div class="sidebar-label">工作空间 <span>WORKSPACE</span></div>
      <nav aria-label="主导航">
        <button v-for="item in navigation" :key="item.key" :class="['nav-item', { active: page === item.key }]" @click="navigate(item.key)">
          <span class="nav-code">{{ item.code }}</span><span>{{ item.label }}</span><span v-if="item.key === 'messages' && unreadMessages" class="nav-badge">{{ unreadMessages > 99 ? '99+' : unreadMessages }}</span><span class="nav-arrow">↗</span>
        </button>
      </nav>
      <div class="sidebar-bottom">
        <div class="side-note"><span class="side-note-dot"></span> 演示环境已就绪</div>
        <div class="profile"><div class="avatar">{{ Array.from(userName)[0] }}</div><div><strong>{{ userName }}</strong><small>{{ isAdmin ? '宿舍管理员' : '在校学生' }}</small></div></div>
        <button class="logout" :disabled="saving || roomSaving || passwordSaving || actionBusy" @click="signOut">退出登录 <span>↗</span></button>
      </div>
    </aside>

    <main class="content">
      <header class="topbar"><span>校园住宿 / {{ pageNames[page] }}</span><span class="topbar-right">{{ isAdmin ? '管理端' : '学生端' }} <i></i> 2026 学年</span></header>
      <div class="content-inner">
        <div v-if="error" class="global-error" role="alert">{{ error }} <button @click="error=''" aria-label="关闭提示">×</button></div>

        <WorkflowPages v-if="['applications', 'messages', 'history', 'statistics'].includes(page)" :page="page" :user="user" :target-id="workflowTarget" @changed="refreshSafely" @open="openTarget" @profile="navigate('profile')" />
        <template v-else-if="page === 'overview'">
          <div class="page-heading"><div><span class="eyebrow">OVERVIEW / 01</span><h1>{{ isAdmin ? '今日工作，一目了然。' : '你好，' + userName + '。' }}</h1><p>{{ isAdmin ? '查看住宿情况，及时跟进需要处理的报修。' : '你的宿舍、报修和校园通知都在这里。' }}</p></div><span class="heading-index">01 / {{ String(navigation.length).padStart(2, '0') }}</span></div>
          <template v-if="isAdmin">
            <div class="metric-grid">
              <article class="metric"><span>在住学生</span><strong>{{ summary.occupied }}<small> / {{ summary.students }}</small></strong><footer>已分配宿舍人数</footer></article>
              <article class="metric"><span>宿舍房间</span><strong>{{ summary.rooms }}</strong><footer>共 {{ summary.beds }} 个床位</footer></article>
              <article class="metric urgent"><span>待处理报修</span><strong>{{ summary.openRepairs }}</strong><footer>需要及时跟进</footer></article>
              <article class="metric"><span>公告通知</span><strong>{{ summary.notices }}</strong><footer>已发布通知</footer></article>
            </div>
          </template>
          <div class="overview-columns">
            <section class="panel"><div class="panel-head"><div><span class="eyebrow">SERVICE DESK</span><h2>{{ isAdmin ? '最近报修' : '我的报修' }}</h2></div><button class="text-action" @click="page='repairs'">查看全部 ↗</button></div>
              <div v-if="repairs.length" class="compact-list"><div v-for="repair in repairs.slice(0, 4)" :key="repair.id" class="compact-row"><span class="row-number">#{{ String(repair.id).padStart(3, '0') }}</span><div><strong>{{ repair.description }}</strong><small>{{ repair.roomName }} · {{ date(repair.createdAt) }}</small></div><span :class="['status', repair.status.toLowerCase()]">{{ statusText[repair.status] }}</span></div></div>
              <div v-else class="empty">还没有报修记录。</div>
            </section>
            <section class="panel notice-preview"><div class="panel-head"><div><span class="eyebrow">CAMPUS BOARD</span><h2>最新通知</h2></div><button class="text-action" @click="page='notices'">查看全部 ↗</button></div>
              <div v-if="notices.length" class="notice-highlight"><span>{{ date(notices[0].createdAt) }}</span><h3>{{ notices[0].title }}</h3><p>{{ notices[0].content }}</p></div><div v-else class="empty">还没有发布通知。</div>
            </section>
          </div>
          <section v-if="!isAdmin" class="my-room-card"><div><span class="eyebrow">MY ROOM</span><h2>{{ rooms[0] ? `${rooms[0].building} · ${rooms[0].number}` : '暂未分配宿舍' }}</h2><p>{{ rooms[0] ? `当前入住 ${rooms[0].occupied} / ${rooms[0].capacity} 人` : '请联系宿舍管理员完成分配。' }}</p></div><button class="primary" @click="openModal('repair')">提交报修 ↗</button></section>
        </template>

        <template v-else-if="page === 'rooms'">
          <div class="page-heading"><div><span class="eyebrow">SPACES / 02</span><h1>{{ isAdmin ? '宿舍空间' : '我的宿舍' }}</h1><p>房间与床位信息，保持清晰可查。</p></div><button v-if="isAdmin" class="primary" @click="openModal('room')">＋ 新增宿舍</button></div>
          <div v-if="isAdmin" class="filter-bar form-stack"><label>楼栋<select v-model="roomBuilding"><option value="">全部楼栋</option><option v-for="building in buildingOptions" :key="building" :value="building">{{ building }}</option></select></label><label>床位情况<select v-model="roomOccupancy"><option value="">全部</option><option value="available">有空床位</option><option value="full">已满员</option></select></label><button class="outline" :disabled="!filteredRooms.length" @click="exportList('rooms')">导出筛选结果</button></div>
          <div v-if="filteredRooms.length" class="room-grid"><article v-for="room in visibleRooms" :key="room.id" class="room-card"><div class="room-card-top"><span>{{ room.building }}</span><span class="room-id">ROOM / {{ String(room.id).padStart(3, '0') }}</span></div><h2>{{ room.number }}</h2><div class="occupancy"><div><span :style="{ width: `${100 * room.occupied / room.capacity}%` }"></span></div><small>{{ room.occupied }} / {{ room.capacity }} 人入住</small></div><div v-if="isAdmin" class="card-actions"><button @click="detail = { kind: 'room', item: room }">查看入住</button><button @click="openModal('room',room)">编辑</button><button @click="remove('rooms',room)">删除</button></div></article></div>
          <div v-else class="empty large">{{ rooms.length ? '没有符合条件的宿舍。' : isAdmin ? '还没有宿舍，点击“新增宿舍”开始。' : '你还没有分配宿舍。' }}</div>
          <ListPager v-if="isAdmin" v-model:page="pagination.rooms" v-model:size="pageSize.rooms" :total="filteredRooms.length" />
        </template>

        <template v-else-if="page === 'students' && isAdmin">
          <div class="page-heading"><div><span class="eyebrow">RESIDENTS / 03</span><h1>学生档案</h1><p>管理学生账号、姓名与入住宿舍。</p></div><button class="primary" @click="openModal('student')">＋ 新增学生</button></div>
          <div class="form-stack filter-bar">
            <label>
              搜索学生
              <input
                v-model="studentKeyword"
                type="search"
                placeholder="输入学号或姓名"
              >
            </label>
            <label>宿舍<select v-model="studentRoom"><option value="">全部宿舍</option><option v-for="room in rooms" :key="room.id" :value="String(room.id)">{{ room.building }} · {{ room.number }}</option></select></label>
            <label>分配情况<select v-model="studentAssigned"><option value="">全部</option><option value="yes">已分配</option><option value="no">未分配</option></select></label>
            <label>账号状态<select v-model="studentActive"><option value="">全部</option><option value="yes">启用</option><option value="no">停用</option></select></label>
            <button class="outline" :disabled="!filteredStudents.length" @click="exportList('students')">导出筛选结果</button>
          </div>
          <p class="muted">共找到 {{ filteredStudents.length }} 名学生</p>
          <div class="table-panel"><table><thead><tr><th>学号 / 账号</th><th>学生姓名</th><th>入住宿舍</th><th>状态</th><th>操作</th></tr></thead><tbody><tr v-for="student in visibleStudents" :key="student.id"><td class="mono">{{ student.username }}</td><td><strong>{{ student.displayName }}</strong></td><td>{{ roomMap[student.roomId] || '未分配' }}</td><td>{{ student.active ? '启用' : '停用' }}</td><td class="student-actions"><button class="table-action" @click="detail = { kind: 'student', item: student }">详情</button><button class="table-action" @click="openModal('student',student)">编辑</button><button v-if="student.roomId != null" class="table-action" @click="openStudentAction('checkout', student)">退宿</button><button class="table-action" :disabled="student.active && student.roomId != null" :title="student.active && student.roomId != null ? '请先办理退宿' : ''" @click="openStudentAction('active', student)">{{ student.active ? '停用' : '启用' }}</button><button class="table-action danger" @click="remove('students',student)">删除</button></td></tr></tbody></table><div v-if="!filteredStudents.length" class="empty" style="text-align: center">
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       {{ students.length ? '没有找到匹配的学生。' : '还没有学生档案。' }}
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     </div></div>
          <ListPager v-model:page="pagination.students" v-model:size="pageSize.students" :total="filteredStudents.length" />
        </template>
        <template v-else-if="page === 'repairs'">
          <div class="page-heading"><div><span class="eyebrow">SERVICE DESK / {{ isAdmin ? '04' : '03' }}</span><h1>报修工单</h1><p>{{ isAdmin ? '按状态跟进每一项住宿问题。' : '提交问题后，可以在这里查看处理进度。' }}</p></div><button v-if="!isAdmin" class="primary" @click="openModal('repair')">＋ 提交报修</button></div>
          <div class="form-stack filter-bar">
            <label>工单状态
              <select v-model="repairStatus">
                <option value="">全部</option>
                <option v-for="(label, status) in statusText" :key="status" :value="status">{{ label }}</option>
              </select>
            </label>
            <label>报修类型<select v-model="repairCategory"><option value="">全部类型</option><option v-for="(label, value) in categoryText" :key="value" :value="value">{{ label }}</option></select></label>
            <label>开始日期<input v-model="repairFrom" type="date" :max="repairTo || undefined"></label>
            <label>结束日期<input v-model="repairTo" type="date" :min="repairFrom || undefined"></label>
            <button v-if="isAdmin" class="outline" :disabled="!filteredRepairs.length" @click="exportList('repairs')">导出筛选结果</button>
          </div>
          <p v-if="repairFrom && repairTo && repairFrom > repairTo" class="inline-error section-error" role="alert">开始日期不能晚于结束日期。</p>
          <div class="section-meta"><span>{{ isAdmin ? '全部工单' : '我的工单' }} · 当前显示 {{ filteredRepairs.length }} 条</span><span>共 {{ repairs.length }} 条记录 · {{ pendingRepairs.length }} 条待完成</span></div>
          <div v-if="filteredRepairs.length" class="repair-list"><article v-for="repair in visibleRepairs" :key="repair.id" class="repair-card"><div class="repair-index">#{{ String(repair.id).padStart(3, '0') }}</div><div class="repair-main"><div class="repair-title"><h2>{{ repair.description }}</h2><span :class="['status', repair.status.toLowerCase()]">{{ statusText[repair.status] }}</span></div><p>{{ categoryText[repair.category] }} · {{ repair.roomName }} <template v-if="isAdmin">· {{ repair.studentName }}</template> · {{ date(repair.createdAt) }}</p></div><div class="repair-actions"><button class="outline" @click="selectedRepairId = repair.id">查看详情</button><button v-if="isAdmin && repair.status !== 'COMPLETED'" class="outline" @click="advance(repair)">处理工单 ↗</button><button v-else-if="!isAdmin && repair.status === 'COMPLETED' && !repair.rating" class="outline" @click="selectedRepairId = repair.id">评价维修</button></div></article></div>
          <div v-else class="empty large">{{ repairs.length ? '当前状态下没有报修工单。' : '还没有报修工单。' }}</div>
          <ListPager v-model:page="pagination.repairs" v-model:size="pageSize.repairs" :total="filteredRepairs.length" />
        </template>

        <template v-else-if="page === 'notices'">
          <div class="page-heading"><div><span class="eyebrow">BULLETIN / {{ isAdmin ? '05' : '04' }}</span><h1>公告通知</h1><p>重要消息，准确传达到每一位住宿学生。</p></div><button v-if="isAdmin" class="primary" @click="openModal('notice')">＋ 发布通知</button></div>
          <div v-if="notices.length" class="notice-list"><article v-for="notice in notices" :key="notice.id"><div class="notice-date">{{ date(notice.createdAt) }}</div><div><h2>{{ notice.title }}</h2><p>{{ notice.content }}</p></div><div v-if="isAdmin" class="notice-actions"><button @click="openModal('notice',notice)">编辑</button><button @click="remove('notices',notice)">删除</button></div></article></div><div v-else class="empty large">还没有公告通知。</div>
        </template>

        <template v-else-if="page === 'profile'">
          <div class="page-heading"><div><span class="eyebrow">MY ACCOUNT</span><h1>个人中心</h1><p>{{ isAdmin ? '查看账号信息，管理昵称和登录密码。' : '查看账号信息，管理昵称、登录密码与住宿申请。' }}</p></div></div>
          <div class="account-grid">
            <section class="panel" aria-labelledby="account-heading">
              <div class="panel-head"><div><span class="eyebrow">ACCOUNT DETAILS</span><h2 id="account-heading">账号信息</h2></div></div>
              <div class="account-identity"><div class="avatar account-avatar" aria-hidden="true">{{ Array.from(userName)[0] }}</div><div><strong>{{ userName }}</strong><span>{{ isAdmin ? '宿舍管理员' : '在校学生' }}</span></div></div>
              <dl class="account-details">
                <div><dt>登录账号</dt><dd class="mono">{{ user.username }}</dd></div>
                <div><dt>姓名</dt><dd>{{ user.displayName }}</dd></div>
                <div><dt>账号角色</dt><dd>{{ isAdmin ? '管理员' : '学生' }}</dd></div>
                <div v-if="!isAdmin"><dt>入住宿舍</dt><dd>{{ roomMap[user.roomId] || '暂未分配' }}</dd></div>
              </dl>
            </section>
            <section class="panel" aria-labelledby="nickname-heading">
              <div class="panel-head"><div><span class="eyebrow">PERSONAL SETTINGS</span><h2 id="nickname-heading">修改昵称</h2></div></div>
              <form class="form-stack" @submit.prevent="saveProfile">
                <label>昵称<input v-model.trim="profileForm.nickname" @input="profileMessage = ''" autocomplete="nickname" required maxlength="40" placeholder="请输入你的昵称" aria-describedby="nickname-hint"></label>
                <p id="nickname-hint" class="account-hint">最多 40 个字符，用于侧栏与欢迎语展示，不影响登录账号或学生姓名。</p>
                <p v-if="profileMessage" class="account-success" role="status">{{ profileMessage }}</p>
                <div class="account-actions"><button type="button" class="outline" @click="resetProfile" :disabled="saving || roomSaving || passwordSaving">恢复当前昵称</button><button type="submit" class="primary" :disabled="saving || roomSaving || passwordSaving || !profileForm.nickname.trim() || profileForm.nickname.trim() === userName">{{ saving ? '正在保存…' : '保存修改' }}</button></div>
              </form>
            </section>
            <section class="panel" aria-labelledby="password-heading">
              <div class="panel-head"><div><span class="eyebrow">ACCOUNT SECURITY</span><h2 id="password-heading">修改密码</h2></div></div>
              <form class="form-stack" @submit.prevent="changePassword"><label>当前密码<input v-model="passwordForm.currentPassword" type="password" autocomplete="current-password" required></label><label>新密码<input v-model="passwordForm.newPassword" type="password" autocomplete="new-password" required minlength="8" maxlength="72" placeholder="至少 8 位，不能与当前密码相同"></label><label>确认新密码<input v-model="passwordForm.confirmPassword" type="password" autocomplete="new-password" required minlength="8" maxlength="72"></label><p class="account-hint">修改成功后需重新登录，其他已登录的会话也将失效。</p><p v-if="passwordError" class="inline-error" role="alert">{{ passwordError }}</p><div class="account-actions"><button class="primary" :disabled="passwordSaving || saving || roomSaving">{{ passwordSaving ? '正在修改…' : '修改密码并重新登录' }}</button></div></form>
            </section>
            <section v-if="!isAdmin" class="panel" aria-labelledby="room-settings-heading">
              <div class="panel-head"><div><span class="eyebrow">ROOM SETTINGS</span><h2 id="room-settings-heading">申请入住 / 调宿</h2></div><button class="text-action" @click="navigate('applications')">查看申请记录 ↗</button></div>
              <p class="account-current-room">当前宿舍：{{ roomMap[user.roomId] || '暂未分配' }}</p>
              <form class="form-stack" @submit.prevent="saveRoom">
                <label>目标宿舍
                  <select v-model="roomForm.roomId" required :disabled="roomOptionsLoading || roomSaving || saving" aria-describedby="room-settings-hint" @change="roomMessage = ''">
                    <option value="" disabled>{{ roomOptionsLoading ? '正在加载可选宿舍…' : '请选择宿舍' }}</option>
                    <option v-for="room in roomOptions" :key="room.id" :value="room.id">{{ room.building }} · {{ room.number }}（{{ room.occupied }}/{{ room.capacity }} 人入住）{{ room.id === user.roomId ? ' · 当前宿舍' : '' }}</option>
                  </select>
                </label>
                <label>申请原因<textarea v-model.trim="roomForm.reason" required maxlength="500" rows="3" placeholder="请说明申请入住或调整宿舍的原因" :disabled="roomSaving || roomPending"></textarea></label>
                <p id="room-settings-hint" class="account-hint">审批通过后才会更新宿舍，审批时再次检查空床位；历史报修保留原来的宿舍记录。</p>
                <p v-if="roomPending" class="account-success" role="status">你已有一条待审批申请，请到“住宿申请”查看或撤回。</p>
                <p v-if="!roomOptionsLoading && !roomOptions.length && !roomError" class="account-hint">暂无可选择的宿舍，请联系管理员添加宿舍或调整床位。</p>
                <p v-if="roomError" class="inline-error" role="alert">{{ roomError }}</p>
                <p v-if="roomMessage" class="account-success" role="status">{{ roomMessage }}</p>
                <div class="account-actions"><button type="button" class="outline" @click="loadRoomOptions" :disabled="roomOptionsLoading || roomSaving || saving || passwordSaving">{{ roomOptionsLoading ? '正在加载…' : '刷新宿舍列表' }}</button><button type="submit" class="primary" :disabled="roomOptionsLoading || roomSaving || saving || passwordSaving || roomPending || !roomForm.reason.trim() || !roomForm.roomId || roomForm.roomId === user.roomId || !roomOptions.some(room => room.id === roomForm.roomId)">{{ roomSaving ? '正在提交…' : '提交住宿申请' }}</button></div>
              </form>
            </section>
          </div>
        </template>
      </div>
    </main>
  </div>

  <div v-if="modal" class="modal-backdrop" @click.self="modal=null"><div class="modal-card" role="dialog" aria-modal="true" :aria-label="modal.kind"><div class="modal-head"><div><span class="eyebrow">CAMPUS / LIVING</span><h2>{{ {room: modal.id ? '编辑宿舍' : '新增宿舍', student: modal.id ? '编辑学生' : '新增学生', notice: modal.id ? '编辑通知' : '发布通知', repair: '提交报修'}[modal.kind] }}</h2></div><button @click="modal=null" aria-label="关闭">×</button></div>
    <form @submit.prevent="saveModal" class="form-stack modal-form">
      <template v-if="modal.kind==='room'"><label>楼栋<input v-model.trim="form.building" required maxlength="80" placeholder="例如：东区 1 栋"></label><label>房间号<input v-model.trim="form.number" required maxlength="30" placeholder="例如：101"></label><label>床位数<input v-model.number="form.capacity" type="number" min="1" max="12" required></label></template>
      <template v-if="modal.kind==='student'"><label>学号 / 登录账号<input v-model.trim="form.username" required maxlength="50"></label><label>学生姓名<input v-model.trim="form.displayName" required maxlength="80"></label><label>{{ modal.id ? '重置密码（留空则不修改）' : '初始密码（至少 8 位）' }}<input v-model="form.password" type="password" :required="!modal.id" minlength="8" autocomplete="new-password"></label><label>入住宿舍<select v-model="form.roomId"><option value="">暂不分配</option><option v-for="room in rooms" :key="room.id" :value="room.id">{{ room.building }} · {{ room.number }}（{{ room.occupied }}/{{ room.capacity }}）</option></select></label></template>
      <template v-if="modal.kind==='notice'"><label>通知标题<input v-model.trim="form.title" required maxlength="200"></label><label>通知内容<textarea v-model.trim="form.content" required maxlength="2000" rows="5"></textarea></label></template>
      <template v-if="modal.kind==='repair'"><label>报修类型<select v-model="form.category" required><option v-for="(label, value) in categoryText" :key="value" :value="value">{{ label }}</option></select></label><label>问题描述<textarea v-model.trim="form.description" required maxlength="500" rows="5" placeholder="请写明故障位置与具体情况"></textarea></label></template>
      <p v-if="error" class="inline-error" role="alert">{{ error }}</p>
      <div class="modal-actions"><button type="button" class="outline" @click="modal=null">取消</button><button class="primary" :disabled="saving">{{ saving ? '正在保存…' : '确认保存' }}</button></div>
    </form></div></div>
  <RepairDetail v-if="selectedRepairId" :id="selectedRepairId" :user="user" @close="selectedRepairId = null" @updated="refreshSafely" />
  <AppDialog v-if="detail" :title="detail.kind === 'room' ? '宿舍入住详情' : detail.kind === 'student' ? '学生详情' : detail.item.title" @close="detail = null">
    <template v-if="detail.kind === 'room'"><h3>{{ detail.item.building }} · {{ detail.item.number }}</h3><p class="muted">{{ detail.item.occupied }} / {{ detail.item.capacity }} 人入住</p><div class="table-panel"><table><thead><tr><th>学号</th><th>姓名</th><th>状态</th></tr></thead><tbody><tr v-for="student in students.filter(student => student.roomId === detail.item.id)" :key="student.id"><td>{{ student.username }}</td><td>{{ student.displayName }}</td><td>{{ student.active ? '启用' : '停用' }}</td></tr></tbody></table><div v-if="!students.some(student => student.roomId === detail.item.id)" class="empty centered">暂无学生入住。</div></div></template>
    <template v-else-if="detail.kind === 'student'"><dl class="account-details"><div><dt>学号</dt><dd>{{ detail.item.username }}</dd></div><div><dt>姓名</dt><dd>{{ detail.item.displayName }}</dd></div><div><dt>宿舍</dt><dd>{{ roomMap[detail.item.roomId] || '未分配' }}</dd></div><div><dt>状态</dt><dd>{{ detail.item.active ? '启用' : '停用' }}</dd></div></dl><button class="outline" @click="detail = null; navigate('history')">查看住宿历史</button></template>
    <template v-else><p class="muted">{{ date(detail.item.createdAt) }}</p><p class="record-note">{{ detail.item.content }}</p></template>
  </AppDialog>
  <AppDialog v-if="studentAction" :title="studentAction.kind === 'checkout' ? '办理退宿' : studentAction.student.active ? '停用账号' : '启用账号'" :busy="actionBusy" @close="studentAction = null">
    <p>{{ studentAction.student.displayName }} · {{ studentAction.student.username }}</p><form class="form-stack" @submit.prevent="performStudentAction"><label v-if="studentAction.kind === 'checkout'">退宿原因<textarea v-model.trim="actionReason" required maxlength="500" rows="3" placeholder="例如：毕业离校"></textarea></label><p v-else class="muted">{{ studentAction.student.active ? '停用后将禁止登录并使现有登录失效，业务历史会保留。' : '启用后，学生可使用原账号密码重新登录。' }}</p><p v-if="actionError" class="inline-error" role="alert">{{ actionError }}</p><button class="primary" :disabled="actionBusy">{{ actionBusy ? '正在处理…' : '确认操作' }}</button></form>
  </AppDialog>
</template>
