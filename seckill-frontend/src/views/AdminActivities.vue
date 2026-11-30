<template>
  <div class="page">
    <h2>活动管理</h2>
    <p class="subtitle">仅管理员可见：新建活动、发布预热。新建只写数据库，发布后才写 Redis 库存。</p>

    <div v-if="businessMetrics" class="business-metrics">
      <div class="metric-card">
        <div class="metric-label">GMV</div>
        <div class="metric-value">¥{{ money(businessMetrics.overall.gmv) }}</div>
        <div class="metric-sub">已支付/已完成订单金额</div>
      </div>
      <div class="metric-card">
        <div class="metric-label">支付率</div>
        <div class="metric-value">{{ pct(businessMetrics.overall.paymentRate) }}</div>
        <div class="metric-sub">{{ businessMetrics.overall.paidOrders }} / {{ businessMetrics.overall.createdOrders }}</div>
      </div>
      <div class="metric-card">
        <div class="metric-label">售罄率</div>
        <div class="metric-value">{{ pct(businessMetrics.overall.sellThroughRate) }}</div>
        <div class="metric-sub">sold / total</div>
      </div>
      <div class="metric-card">
        <div class="metric-label">取消率</div>
        <div class="metric-value">{{ pct(businessMetrics.overall.cancelRate) }}</div>
        <div class="metric-sub">已取消 / 创建订单</div>
      </div>
      <div class="metric-card">
        <div class="metric-label">退款率</div>
        <div class="metric-value">{{ pct(businessMetrics.overall.refundRate) }}</div>
        <div class="metric-sub">已退款 / 已支付</div>
      </div>
      <div class="metric-card">
        <div class="metric-label">待处理差异</div>
        <div class="metric-value">{{ businessMetrics.overall.openDiffCount }}</div>
        <div class="metric-sub">OPEN 对账差异</div>
      </div>
    </div>

    <!-- 新建活动表单 -->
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
      <button :disabled="creating" @click="onCreate">{{ creating ? '创建中...' : '创建活动' }}</button>
      <p class="tip">创建成功后活动出现在下方列表里，还需要点「发布预热」才会写 Redis 库存、开始秒杀。</p>
    </div>

    <!-- 活动列表 -->
    <p v-if="loading">加载中...</p>
    <p v-if="!loading && activities.length === 0">还没有活动，先在上面新建一个吧</p>
    <div v-if="!loading && activities.length > 0" class="card">
      <table class="admin-table">
        <thead>
          <tr>
            <th>ID</th>
            <th>活动名称</th>
            <th>秒杀价</th>
            <th>库存</th>
            <th>业务</th>
            <th>生命周期</th>
            <th>运行状态</th>
            <th>时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in activities" :key="a.id">
            <td>{{ a.id }}</td>
            <td>{{ a.name }}</td>
            <td><span class="price">¥{{ a.seckillPrice }}</span> <span class="origin-price">¥{{ a.originalPrice }}</span></td>
            <td>{{ a.availableStock }} / {{ a.initialStock }}</td>
            <td>
              <div v-if="activityMetricsMap.get(a.id)" class="metric-cell">
                <span>¥{{ money(activityMetricsMap.get(a.id).gmv) }}</span>
                <small>支付 {{ pct(activityMetricsMap.get(a.id).paymentRate) }}</small>
              </div>
              <span v-else class="muted">—</span>
            </td>
            <td><span class="badge" :class="lifecycleCls(a.lifecycleStatus)">{{ lifecycleText(a.lifecycleStatus) }}</span></td>
            <td><span class="badge" :class="statusCls(a.status)">{{ statusText(a.status) }}</span></td>
            <td class="time-cell">{{ a.startTime }}<br />~ {{ a.endTime }}</td>
            <td>
              <template v-if="a.lifecycleStatus === 'PENDING_APPROVAL'">
                <button class="btn-small" :disabled="processingId === a.id" @click="onApprove(a)">通过</button>
                <button class="btn-small secondary" :disabled="processingId === a.id" @click="onReject(a)">拒绝</button>
              </template>
              <button v-else-if="a.lifecycleStatus === 'APPROVED'" class="btn-small" :disabled="processingId === a.id" @click="onPublish(a)">
                {{ processingId === a.id ? '发布中...' : '发布预热' }}
              </button>
              <span v-else-if="a.lifecycleStatus === 'PUBLISHED'" class="muted">已发布</span>
              <span v-else class="muted">待运营提交</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, onMounted } from 'vue'
import { getAdminActivities, getBusinessMetrics, createActivity, publishActivity, approveActivity, rejectActivity } from '../api/admin'

const activities = ref([])
const loading = ref(true)
const creating = ref(false)
const processingId = ref(null)
const businessMetrics = ref(null)

const activityMetricsMap = computed(() => {
  const map = new Map()
  const list = businessMetrics.value && businessMetrics.value.activities
  if (list) {
    for (const item of list) {
      map.set(item.activityId, item)
    }
  }
  return map
})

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

// 后端状态码 → 中文
function statusText(status) {
  if (status === 'NOT_STARTED') return '未开始'
  if (status === 'RUNNING') return '进行中'
  if (status === 'ENDED') return '已结束'
  return status || '未知'
}

function statusCls(status) {
  if (status === 'NOT_STARTED') return 'amber'
  if (status === 'RUNNING') return 'green'
  if (status === 'ENDED') return 'gray'
  return 'gray'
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

// datetime-local 的值是 "2026-11-18T15:30"，后端要 "2026-11-18 15:30:00"
function toBackendTime(value) {
  if (!value) return ''
  return value.replace('T', ' ') + ':00'
}

async function loadList() {
  loading.value = true
  try {
    // 活动列表和运维指标一起拉；指标挂了也不影响列表显示
    const [list, biz] = await Promise.all([
      getAdminActivities(),
      getBusinessMetrics().catch(() => null)
    ])
    activities.value = list
    businessMetrics.value = biz
  } catch (e) {
    // 失败提示已由请求拦截器弹出
  } finally {
    loading.value = false
  }
}

function pct(value) {
  return (Number(value || 0) * 100).toFixed(1) + '%'
}

function money(value) {
  return Number(value || 0).toFixed(2)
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
    await createActivity({
      name: form.value.name,
      productId: Number(form.value.productId),
      originalPrice: Number(form.value.originalPrice),
      seckillPrice: Number(form.value.seckillPrice),
      initialStock: Number(form.value.initialStock),
      availableStock: Number(form.value.availableStock || form.value.initialStock),
      startTime: toBackendTime(form.value.startTime),
      endTime: toBackendTime(form.value.endTime)
    })
    alert('活动创建成功，记得点「发布预热」')
    form.value = { name: '', productId: '', originalPrice: '', seckillPrice: '', initialStock: '', availableStock: '', startTime: '', endTime: '' }
    await loadList()
  } catch (e) {
    // 失败提示已由请求拦截器弹出
  } finally {
    creating.value = false
  }
}

async function onPublish(a) {
  if (!confirm('确定要发布预热活动「' + a.name + '」吗？发布后库存 ' + a.availableStock + ' 件将写入 Redis，开始秒杀。')) {
    return
  }
  processingId.value = a.id
  try {
    const result = await publishActivity(a.id)
    alert('发布成功，库存 ' + (result && result.stock) + ' 件已写入 Redis')
    await loadList()
  } catch (e) {
    // 已发布 / 未确认等失败提示已由请求拦截器弹出
  } finally {
    processingId.value = null
  }
}

async function onApprove(a) {
  if (!confirm('确定通过活动「' + a.name + '」的审批吗？')) return
  processingId.value = a.id
  try {
    await approveActivity(a.id)
    alert('审批已通过，可以发布预热了')
    await loadList()
  } catch (e) {
    // 错误提示由请求拦截器处理
  } finally {
    processingId.value = null
  }
}

async function onReject(a) {
  const remark = prompt('请输入拒绝原因（可留空）：', '')
  if (remark === null) return
  processingId.value = a.id
  try {
    await rejectActivity(a.id, remark)
    alert('已拒绝该活动')
    await loadList()
  } catch (e) {
    // 错误提示由请求拦截器处理
  } finally {
    processingId.value = null
  }
}

onMounted(loadList)
</script>
