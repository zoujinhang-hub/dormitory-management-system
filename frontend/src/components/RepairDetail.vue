<script setup>
import { onMounted, reactive, ref } from 'vue'
import { api } from '../api.js'
import { categoryText, date, statusText } from '../ui.js'
import AppDialog from './AppDialog.vue'
const props = defineProps({ id: Number, user: Object })
const emit = defineEmits(['close', 'updated'])
const detail = ref(null)
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const form = reactive({ note: '', rating: 5, comment: '' })
async function load() {
  error.value = ''
  loading.value = true
  try { detail.value = await api(`/repairs/${props.id}`) } catch (e) { error.value = e.message }
  finally { loading.value = false }
}
async function advance() {
  error.value = ''
  busy.value = true
  try {
    await api(`/repairs/${props.id}/status`, { method: 'PATCH', body: JSON.stringify({ status: detail.value.repair.status === 'SUBMITTED' ? 'PROCESSING' : 'COMPLETED', note: form.note.trim() }) })
    form.note = ''
    await load()
    emit('updated')
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
async function review() {
  error.value = ''
  busy.value = true
  try {
    await api(`/repairs/${props.id}/review`, { method: 'POST', body: JSON.stringify({ rating: form.rating, comment: form.comment.trim() }) })
    await load()
    emit('updated')
  } catch (e) { error.value = e.message }
  finally { busy.value = false }
}
onMounted(load)
</script>

<template>
  <AppDialog :title="`报修详情 #${id}`" :busy="busy" @close="emit('close')">
    <p v-if="error" class="inline-error" role="alert">{{ error }}</p>
    <button v-if="error" class="outline" :disabled="loading || busy" @click="load">重新加载工单</button>
    <div v-if="loading" class="empty" role="status">正在加载工单…</div>
    <template v-else-if="detail">
      <div class="detail-summary"><span :class="['status', detail.repair.status.toLowerCase()]">{{ statusText[detail.repair.status] }}</span><span>{{ categoryText[detail.repair.category] }}</span></div>
      <h3 class="detail-description">{{ detail.repair.description }}</h3>
      <dl class="account-details"><div><dt>报修人</dt><dd>{{ detail.repair.studentName }}</dd></div><div><dt>报修宿舍</dt><dd>{{ detail.repair.roomName }}</dd></div><div><dt>提交时间</dt><dd>{{ date(detail.repair.createdAt) }}</dd></div><div v-if="detail.repair.completedAt"><dt>完成时间</dt><dd>{{ date(detail.repair.completedAt) }}</dd></div><div v-if="detail.repair.treatmentNote"><dt>处理说明</dt><dd>{{ detail.repair.treatmentNote }}</dd></div></dl>
      <h3 class="detail-section-title">处理记录</h3>
      <ol v-if="detail.events.length" class="event-list"><li v-for="event in detail.events" :key="event.id"><div><strong>{{ statusText[event.status] }} · {{ event.operatorName }}</strong><time>{{ date(event.createdAt) }}</time></div><p>{{ event.note }}</p></li></ol>
      <p v-else class="muted">此工单尚无处理记录。</p>
      <form v-if="user.role === 'ADMIN' && detail.repair.status !== 'COMPLETED'" class="form-stack detail-form" @submit.prevent="advance">
        <label>处理说明<textarea v-model="form.note" maxlength="1000" :required="detail.repair.status === 'PROCESSING'" rows="3" :placeholder="detail.repair.status === 'PROCESSING' ? '请填写维修内容与处理结果' : '可填写检查安排或受理说明'"></textarea></label>
        <button class="primary" :disabled="busy">{{ busy ? '正在保存…' : detail.repair.status === 'SUBMITTED' ? '受理工单' : '完成维修' }}</button>
      </form>
      <div v-if="detail.repair.rating" class="review-result"><strong>学生评价：{{ detail.repair.rating }} / 5 分</strong><p>{{ detail.repair.reviewComment || '未填写文字评价' }}</p></div>
      <form v-else-if="user.role === 'STUDENT' && detail.repair.status === 'COMPLETED'" class="form-stack detail-form" @submit.prevent="review">
        <h3>评价本次维修</h3><label>满意度<select v-model.number="form.rating"><option v-for="score in 5" :key="score" :value="score">{{ score }} 分</option></select></label><label>评价内容<textarea v-model="form.comment" rows="3" maxlength="500" placeholder="可以反馈维修效果与服务体验"></textarea></label><button class="primary" :disabled="busy">{{ busy ? '正在提交…' : '提交评价' }}</button>
      </form>
    </template>
  </AppDialog>
</template>
