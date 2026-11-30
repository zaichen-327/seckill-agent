<template>
  <div class="page">
    <h2>运营活动</h2>
    <p class="subtitle">运营创建活动并提交审批；审批和发布由管理员完成。</p>

    <div class="card admin-form">
      <h3>新建活动</h3>
      <div class="form-grid">
        <div>
          <label>活动名称</label>
          <input v-model="form.name" placeholder="例如：iPhone 15 Pro 秒杀" />
        </div>
        <div>
          <label>商品 ID</label>
          <input v-model="form.productId" type="number" min="1" placeholder="例如：1" />
        </div>
        <div>
          <label>原价（元）</label>
          <input v-model="form.originalPrice" type="number" min="0" step="0.01" placeholder="例如：8999" />
        </div>
        <div>
          <label>秒杀价（元）</label>
          <input v-model="form.seckillPrice" type="number" min="0" step="0.01" placeholder="例如：4999" />
        </div>
        <div>
          <label>初始库存（件）</label>
          <input v-model="form.initialStock" type="number" min="1" placeholder="例如：100" @input="form.availableStock = form.initialStock" />
        </div>
        <div>
          <label>可售库存（件）</label>
          <input v-model="form.availableStock" type="number" min="1" placeholder="默认等于初始库存" />
        </div>
        <div>
          <label>开始时间</label>
          <input v-model="form.startTime" type="datetime-local" />
        </div>
        <div>
          <label>结束时间</label>
          <input v-model="form.endTime" type="datetime-local" />
        </div>
      </div>
      <button :disabled="creating" @click="onCreate">{{ creating ? '创建中...' : '创建草稿' }}</button>
      <p class="tip">创建后是草稿，需要点「提交审批」，管理员通过后才能发布。</p>
    </div>

    <p v-if="loading">加载中...</p>
    <div v-if="!loading" class="card">
      <p v-if="activities.length === 0" class="tip">还没有活动。</p>
      <table v-else class="admin-table">
        <thead>
          <tr>
            <th>ID</th>
            <th>名称</th>
            <th>秒杀价</th>
            <th>库存</th>
            <th>生命周期</th>
            <th>运行状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in activities" :key="a.id">
            <td>{{ a.id }}</td>
            <td>{{ a.name }}</td>
            <td><span class="price">¥{{ a.seckillPrice }}</span></td>
            <td>{{ a.availableStock }} / {{ a.initialStock }}</td>
            <td><span class="badge" :class="lifecycleCls(a.lifecycleStatus)">{{ lifecycleText(a.lifecycleStatus) }}</span></td>
            <td><span class="badge" :class="statusCls(a.status)">{{ statusText(a.status) }}</span></td>
            <td>
              <button v-if="a.lifecycleStatus === 'DRAFT' || a.lifecycleStatus === 'REJECTED'"
                      class="btn-small" :disabled="processingId === a.id" @click="onSubmit(a)">
                {{ a.lifecycleStatus === 'REJECTED' ? '重新提交' : '提交审批' }}
              </button>
              <span v-else class="muted">{{ actionText(a.lifecycleStatus) }}</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { getOperatorActivities, createOperatorActivity, submitOperatorActivity } from '../api/operator'

const activities = ref([])
const loading = ref(true)
const creating = ref(false)
const processingId = ref(null)

const form = ref({
  name: '',
  productId: '',
  originalPrice: '',
  seckillPrice: '',
  initialStock: '',
  availableStock: '',
  startTime: '',
  endTime: ''
})

function toBackendTime(value) {
  if (!value) return ''
  return value.replace('T', ' ') + ':00'
}

function lifecycleText(status) {
  const map = {
    DRAFT: '草稿',
    PENDING_APPROVAL: '待审批',
    APPROVED: '已通过',
    REJECTED: '已拒绝',
    PUBLISHED: '已发布',
    CANCELLED: '已取消'
  }
  return map[status] || status || '未知'
}

function lifecycleCls(status) {
  if (status === 'PENDING_APPROVAL') return 'amber'
  if (status === 'APPROVED' || status === 'PUBLISHED') return 'green'
  if (status === 'REJECTED') return 'red'
  return 'gray'
}

function statusText(status) {
  if (status === 'NOT_STARTED') return '未开始'
  if (status === 'RUNNING') return '进行中'
  if (status === 'ENDED') return '已结束'
  return status || '未知'
}

function statusCls(status) {
  if (status === 'NOT_STARTED') return 'amber'
  if (status === 'RUNNING') return 'green'
  return 'gray'
}

function actionText(status) {
  if (status === 'PENDING_APPROVAL') return '等待管理员审批'
  if (status === 'APPROVED') return '等待管理员发布'
  if (status === 'PUBLISHED') return '已发布'
  return '—'
}

async function loadList() {
  loading.value = true
  try {
    activities.value = await getOperatorActivities()
  } finally {
    loading.value = false
  }
}

async function onCreate() {
  if (!form.value.name || !form.value.productId || !form.value.originalPrice
    || !form.value.seckillPrice || !form.value.initialStock
    || !form.value.startTime || !form.value.endTime) {
    alert('请把表单填完整')
    return
  }
  if (new Date(form.value.endTime) <= new Date(form.value.startTime)) {
    alert('结束时间必须晚于开始时间')
    return
  }
  creating.value = true
  try {
    await createOperatorActivity({
      name: form.value.name,
      productId: Number(form.value.productId),
      originalPrice: Number(form.value.originalPrice),
      seckillPrice: Number(form.value.seckillPrice),
      initialStock: Number(form.value.initialStock),
      availableStock: Number(form.value.availableStock || form.value.initialStock),
      startTime: toBackendTime(form.value.startTime),
      endTime: toBackendTime(form.value.endTime)
    })
    alert('活动草稿已创建，记得提交审批')
    form.value = { name: '', productId: '', originalPrice: '', seckillPrice: '', initialStock: '', availableStock: '', startTime: '', endTime: '' }
    await loadList()
  } finally {
    creating.value = false
  }
}

async function onSubmit(a) {
  if (!confirm('确定把活动「' + a.name + '」提交审批吗？')) return
  processingId.value = a.id
  try {
    await submitOperatorActivity(a.id)
    alert('已提交审批')
    await loadList()
  } finally {
    processingId.value = null
  }
}

onMounted(loadList)
</script>
