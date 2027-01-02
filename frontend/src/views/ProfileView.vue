<template>
  <div class="page">

    <div v-if="loading" class="sheet">
      <div class="skeleton">
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
      </div>
    </div>

    <div v-else-if="!profile" class="state">
      <h2 class="state__title">还没有档案</h2>
      <p class="state__text">
        没有过敏记录时，系统无法判断药品是否与你冲突。建立一份主档案，至少录入一条真实过敏史后再去查药。
      </p>
      <div class="state__actions">
        <button class="btn btn--primary" type="button" :disabled="creating" @click="createFirstProfile">
          {{ creating ? '创建中…' : '建立我的主档案' }}
        </button>
      </div>
    </div>

    <template v-else>
      <header class="filehead">
        <div>
          <h1>{{ profile.profileName }} · {{ relationLabel }}</h1>
          <div class="meta">
            <span>档案号 YA-P-{{ String(profile.profileId).padStart(4, '0') }}</span>
            <span>状态 {{ profileStatusText }}</span>
            <span>{{ profile.permission !== 'OWNER' ? '共享档案' : (profile.isDefault === 1 ? '默认档案' : '附属档案') }}</span>
            <span>完整度 {{ completeness }}%</span>
            <span v-if="profile.remark">备注 {{ profile.remark }}</span>
          </div>
        </div>
        <div class="fno">
          <strong>{{ confirmedCount }} / {{ allergies.length }}</strong>
          已核验过敏原
          <button v-if="canEditProfile" class="btn btn--solid" type="button" @click="openAdd">＋ 新增过敏原</button>
          <button v-if="isProfileOwner" class="link-quiet" type="button" @click="renameProfile">重命名档案</button>
        </div>
      </header>

      <p v-if="completenessHint" class="filehint">{{ completenessHint }}。</p>

      <div v-if="profiles.length" class="profiles">
        <span class="profiles__cap mono">{{ profiles.length > 1 ? '切换档案' : '我的档案' }}</span>
        <button
          v-for="item in profiles"
          :key="item.profileId"
          class="profiles__opt"
          :class="{ 'is-current': item.profileId === profile.profileId }"
          type="button"
          @click="switchProfile(item)"
        >
          {{ item.profileName }}
          <small class="mono">{{ profileShortLabel(item) }}</small>
        </button>
        <button class="profiles__opt profiles__new" type="button" @click="openCreateProfile">
          ＋ 新建档案
        </button>
      </div>

      <div class="allerg-list">
        <div v-if="!allergies.length" class="empty-ledger">
          <h3>还没有过敏记录</h3>
          <p>没有记录时，系统无法判断药品是否与你冲突。请先添加至少一条真实过敏史。</p>
          <button v-if="canEditProfile" class="btn btn--ghost btn--sm" type="button" @click="openAdd">添加第一条过敏记录</button>
        </div>

        <div v-for="(item, index) in allergies" :key="item.profileAllergyId" class="allerg">
          <span class="allerg__no">A-{{ String(index + 1).padStart(2, '0') }}</span>
          <span class="allerg__nm">
            {{ item.allergenName }}
            <small>{{ item.reactionDesc || '未记录具体反应' }}</small>
          </span>
          <span class="allerg__src">
            {{ item.confirmedDate || '时间未填' }}<br />{{ SOURCE_TYPE_TEXT[item.sourceType] || item.sourceType || '来源未填' }}
          </span>
          <span class="allerg__lv">
            <b><i class="dot" :class="sevDot(item.severityCode)"></i>{{ severityText(item) }}</b>
            <span>{{ RECORD_STATUS_TEXT[item.recordStatus] || item.recordStatus || '状态未填' }}</span>
            <span v-if="canEditProfile" class="allerg__ops">
              <button class="link-quiet" type="button" @click="openEdit(item)">编辑</button>
              <button class="link-quiet link-quiet--danger" type="button" @click="removeAllergy(item)">删除</button>
            </span>
          </span>
        </div>
      </div>

      <div class="notice">
        <b>没列出，不等于不过敏。</b>
        <p>
          档案只记录你<strong>已经确认</strong>的过敏史。首次使用某类药后出现皮疹、面肿、呼吸不畅，
          请在 24 小时内补录；未录入的过敏原不会被任何一次筛查命中。记录来源与严重程度决定命中时的风险分级。
        </p>
      </div>

      <div class="changelog">
        <p class="changelog__cap">ARCHIVE · 档案变更</p>
        <div v-for="(item, index) in allergies" :key="`chg-${item.profileAllergyId}`" class="chg">
          <span class="chg__v">A-{{ String(index + 1).padStart(2, '0') }}</span>
          <span class="chg__d mono">{{ item.confirmedDate || '时间未填' }}</span>
          <span class="chg__t">
            录入「{{ item.allergenName }}」，来源 {{ SOURCE_TYPE_TEXT[item.sourceType] || '未填' }}，
            严重程度 {{ severityMeta(item.severityCode).label }}，{{ RECORD_STATUS_TEXT[item.recordStatus] || '状态未填' }}
          </span>
        </div>
        <p v-if="!allergies.length" class="tiny">暂无档案变更记录。</p>
      </div>

      <div class="lower-grid">
        <section class="lower-block">
          <div class="lower-head">
            <h2>最近筛查</h2>
            <router-link class="link-quiet" to="/records">全部记录 →</router-link>
          </div>
          <p v-if="!recent.length" class="tiny">还没有筛查记录。</p>
          <router-link
            v-for="item in recent"
            :key="item.screeningId"
            class="recent-row"
            :to="`/result/${item.screeningId}`"
          >
            <span class="recent-row__main">
              <strong>{{ item.drugName || item.inputDrugName }}</strong>
              <small class="mono">{{ shortDate(item.createdAt) }}　·　{{ item.strength || '规格未记录' }}</small>
            </span>
            <span class="tag" :class="riskTagClass(item)">{{ riskTagText(item) }}</span>
          </router-link>
          <router-link class="btn btn--solid" style="margin-top: 14px" to="/search">去查一盒药</router-link>
        </section>

        <section class="lower-block">
          <div class="lower-head">
            <h2>家庭档案</h2>
            <span class="tag tag--mid">{{ familyPermissionText({ permissionCode: isProfileOwner ? 'OWNER' : profile.permission }) }}</span>
            <router-link class="link-quiet" to="/family">家庭照护 →</router-link>
          </div>

          <div class="family-tools">
            <button
              v-if="isProfileOwner"
              class="btn btn--ghost btn--sm"
              type="button"
              @click="openInvite"
            >
              ＋ 生成邀请码
            </button>
            <label class="paste-invite">
              <span>粘贴邀请码加入家属档案</span>
              <div class="paste-row">
                <input
                  v-model="acceptCode"
                  class="input"
                  type="text"
                  placeholder="把收到的邀请码粘贴到这里"
                  :disabled="accepting"
                />
                <button
                  class="btn btn--primary btn--sm"
                  type="button"
                  :disabled="!acceptCode.trim() || accepting"
                  @click="doAcceptInvite"
                >
                  {{ accepting ? '加入中…' : '加入' }}
                </button>
              </div>
            </label>
          </div>

          <div class="family-list">
            <p v-if="familyLoading" class="tiny">正在读取绑定成员…</p>
            <p v-else-if="!members.length" class="tiny family-empty">
              还没有绑定成员。档案所有者可以生成邀请码，家属粘贴即可加入；被邀请的家属默认只读，可查看档案内容但不能修改。
            </p>
            <div v-else class="member-list">
              <div v-for="m in members" :key="m.accessId || ('owner-' + m.userId)" class="member-row">
                <div class="member-row__main">
                  <div class="member-row__title">
                    <b>{{ m.username || `用户 #${m.userId}` }}</b>
                    <span v-if="m.memberRemark" class="member-remark" title="家属备注">{{ m.memberRemark }}</span>
                    <span class="tag" :class="familyPermissionClass(m)">{{ familyPermissionText(m) }}</span>
                    <span v-if="m.permissionCode !== 'OWNER' && m.accessStatus === 0" class="tag tag--unknown">已撤销</span>
                    <span v-else-if="m.permissionCode !== 'OWNER' && m.expired" class="tag tag--high">已过期</span>
                  </div>
                  <p class="tiny">
                    <template v-if="m.phone">{{ m.phone }} · </template>
                    <template v-if="m.grantedAt">
                      {{ formatMemberDate(m.grantedAt) }} · {{ m.grantedByName ? `由 ${m.grantedByName} 授权` : '档案所有者' }}
                    </template>
                    <template v-else>档案所有者</template>
                    <template v-if="m.permissionCode !== 'OWNER'">
                      · {{ m.expired ? '已过期' : (m.expiresAt ? `有效期至 ${formatMemberDate(m.expiresAt)}` : '长期有效') }}
                    </template>
                  </p>
                </div>
                <div v-if="isProfileOwner && m.permissionCode !== 'OWNER' && m.accessStatus === 1" class="member-row__ops">
                  <select class="input input--mini" :value="m.permissionCode"
                    @change="(e) => changePermission(m.accessId, e.target.value)">
                    <option value="VIEW">只读</option>
                    <option value="EDIT">可编辑</option>
                  </select>
                  <button class="link-quiet" type="button" @click="editRemark(m)">备注</button>
                  <router-link v-if="m.expired" class="link-quiet" to="/family">续期</router-link>
                  <button class="link-quiet link-quiet--danger" type="button"
                    @click="removeMember(m.accessId, m.username || `用户 #${m.userId}`)">
                    移除
                  </button>
                </div>
                <div v-else-if="m.permissionCode !== 'OWNER' && m.accessStatus === 1 && m.userId === auth.user?.userId" class="member-row__ops">
                  <button class="link-quiet link-quiet--danger" type="button"
                    @click="removeMember(m.accessId, '自己的共享')">
                    退出共享
                  </button>
                </div>
              </div>
            </div>
          </div>
        </section>
      </div>
    </template>


    <AllergenModal
      v-model="modalOpen"
      :profile-id="profile?.profileId || null"
      :record="editing"
      @saved="reload"
    />

    <!-- 家属邀请抽屉：脚本逻辑早已存在，模板此前缺失导致按钮无反应（BUG-057） -->
    <el-drawer v-model="inviteDrawer" title="生成家属邀请码" size="min(380px, 92vw)" append-to-body>
      <div class="invite-form">
        <p class="tiny">
          邀请码用于让家属访问「{{ profile?.profileName }}」的过敏档案。
          只读权限仅可查看；可编辑权限还能代录过敏记录。请只把邀请码发给你信任的家属。
          邀请码为一次性随机码：被接受后即失效；撤销共享后未使用的邀请码同步作废。
        </p>
        <label class="invite-field">
          <span>家属权限</span>
          <select v-model="invitePermission" class="input">
            <option value="VIEW">只读</option>
            <option value="EDIT">可编辑</option>
          </select>
        </label>
        <label class="invite-field">
          <span>有效期</span>
          <select v-model.number="inviteExpireMinutes" class="input">
            <option :value="5">5 分钟</option>
            <option :value="60">1 小时</option>
            <option :value="420">7 小时</option>
            <option :value="1440">24 小时</option>
          </select>
        </label>
        <button
          class="btn btn--primary btn--block"
          type="button"
          :disabled="inviteGenerating"
          @click="generateInvite"
        >
          {{ inviteGenerating ? '生成中…' : '生成邀请码' }}
        </button>
        <div v-if="generatedInvite" class="invite-result">
          <p class="tiny">邀请码（{{ generatedInviteExpiresAt }} 前有效）：</p>
          <textarea
            class="input invite-code"
            readonly
            rows="5"
            :value="generatedInvite"
            @focus="$event.target.select()"
          ></textarea>
          <button class="btn btn--ghost btn--sm" type="button" @click="copyInviteCode">复制邀请码</button>
        </div>
      </div>
    </el-drawer>

    <!-- 新建档案对话框：已有档案的用户此前没有任何建档入口（BUG-056） -->
    <el-dialog v-model="createDialogOpen" title="新建档案" width="min(420px, 92vw)" append-to-body>
      <div class="invite-form">
        <label class="invite-field">
          <span>档案名称</span>
          <input
            v-model.trim="createForm.profileName"
            class="input"
            type="text"
            maxlength="50"
            placeholder="例如：妈妈的过敏档案"
          />
        </label>
        <label class="invite-field">
          <span>与本人关系</span>
          <select v-model="createForm.relationToOwner" class="input">
            <option value="SELF">本人</option>
            <option value="PARENT">父母</option>
            <option value="CHILD">子女</option>
            <option value="SPOUSE">配偶</option>
            <option value="OTHER">其他</option>
          </select>
        </label>
        <p class="tiny">为家属单独建档后，查药和筛查时可切换到对应档案，避免用本人过敏史误判家属用药。</p>
      </div>
      <template #footer>
        <button class="btn btn--ghost" type="button" @click="createDialogOpen = false">取消</button>
        <button
          class="btn btn--primary"
          type="button"
          :disabled="creating || !createForm.profileName.trim()"
          @click="submitCreateProfile"
        >
          {{ creating ? '创建中…' : '创建' }}
        </button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AllergenModal from '../components/AllergenModal.vue'
import {
  createFamilyInvite,
  createProfile,
  deleteAllergy,
  listAllergies,
  listFamilyMembers,
  listProfiles,
  listScreenings,
  acceptFamilyInvite,
  revokeFamilyMember,
  updateFamilyPermission,
  updateFamilyRemark,
  updateProfile
} from '../api'
import { auth } from '../stores/auth'
import { session, setActiveProfile } from '../stores/session'
import { RELATION_LABEL } from '../utils/format'
import {
  RECORD_STATUS_TEXT,
  SOURCE_TYPE_TEXT,
  isNoKnownMatch,
  riskMeta,
  riskTagText,
  severityMeta,
  shortDate
} from '../utils/risk'

const loading = ref(false)
const creating = ref(false)
const profiles = ref([])
const allergies = ref([])
const recent = ref([])
const modalOpen = ref(false)
const editing = ref(null)

const profile = computed(
  () => profiles.value.find((item) => item.profileId === session.profileId) || profiles.value[0] || null
)
const relationLabel = computed(() => {
  const current = profile.value
  if (!current) return '本人'
  if (current.permission === 'OWNER') {
    return RELATION_LABEL[current.relationToOwner] || current.relationToOwner || '本人'
  }
  return current.permission === 'EDIT' ? '共享 · 可编辑' : '共享 · 只读'
})
const isProfileOwner = computed(() => profile.value?.permission === 'OWNER')
const canEditProfile = computed(
  () => profile.value?.permission === 'OWNER' || profile.value?.permission === 'EDIT'
)

const profileStatusText = computed(() => {
  const status = profile.value?.profileStatus
  if (!status || status === 1 || status === 'ACTIVE' || status === 'NORMAL') return '已建立'
  return String(status)
})

const confirmedCount = computed(
  () => allergies.value.filter((item) => item.recordStatus === 'CONFIRMED').length
)

const completeness = computed(() => {
  if (!allergies.value.length) return 0
  let filled = 0
  for (const item of allergies.value) {
    if (item.severityCode && item.severityCode !== 'UNKNOWN') filled += 1
    if (item.reactionDesc) filled += 1
    if (item.confirmedDate || item.recordStatus === 'CONFIRMED') filled += 1
  }
  return Math.round((filled / (allergies.value.length * 3)) * 100)
})

const completenessHint = computed(() => {
  if (!allergies.value.length) return '还没有过敏记录，添加后才能参与药品成分比对'
  if (completeness.value === 100) return '档案信息完整，可以逐项比对了'
  return ''
})

function severityText(item) {
  if (item.recordStatus === 'RULED_OUT') return '已排除 · 不参与筛查'
  if (String(item.reactionDesc || '').includes('休克')) return '曾致休克'
  const meta = severityMeta(item.severityCode)
  return item.recordStatus === 'CONFIRMED' ? meta.label : `${meta.label} · 未确认`
}

function sevDot(code) {
  const meta = severityMeta(code)
  if (meta.tone === 'red') return 'dot--high'
  if (meta.tone === 'orange' || meta.tone === 'amber') return 'dot--mid'
  return 'dot--low'
}

function riskTagClass(item) {
  if (isNoKnownMatch(item)) return 'tag--safe'
  const tone = riskMeta(item).tone
  if (tone === 'red') return 'tag--high'
  if (tone === 'orange' || tone === 'yellow') return 'tag--mid'
  return 'tag--unknown'
}

function switchProfile(item) {
  if (!item || item.profileId === profile.value?.profileId) return
  setActiveProfile(item.profileId)
}

async function reload() {
  loading.value = true
  try {
    profiles.value = (await listProfiles()) || []
    if (!profiles.value.length) {
      allergies.value = []
      recent.value = []
      return
    }
    if (!profiles.value.some((item) => item.profileId === session.profileId)) {
      const preferred = profiles.value.find((item) => item.isDefault === 1) || profiles.value[0]
      setActiveProfile(preferred.profileId)
    }
    const profileId = profile.value?.profileId
    const [allergyList, page] = await Promise.all([
      listAllergies(profileId),
      listScreenings(profileId, 1, 3)
    ])
    allergies.value = allergyList || []
    recent.value = page?.items || []
    window.dispatchEvent(new Event('profiles-changed'))
  } catch {
    // 错误提示与登录跳转由 http 拦截器统一处理，避免未处理的 Promise 拒绝
  } finally {
    loading.value = false
  }
}

function openAdd() {
  if (!profile.value) return
  editing.value = null
  modalOpen.value = true
}

function openEdit(item) {
  editing.value = item
  modalOpen.value = true
}

async function removeAllergy(item) {
  try {
    await ElMessageBox.confirm(
      `删除「${item.allergenName}」这条过敏记录？删除后它将不再参与比对。`,
      '删除过敏记录',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  await deleteAllergy(profile.value.profileId, item.profileAllergyId)
  ElMessage.success('已删除')
  reload()
}

async function renameProfile() {
  try {
    const { value } = await ElMessageBox.prompt('档案名称', '重命名档案', {
      inputValue: profile.value.profileName,
      inputValidator: (val) => (val && val.trim() ? true : '名称不能为空'),
      confirmButtonText: '保存',
      cancelButtonText: '取消'
    })
    await updateProfile(profile.value.profileId, {
      profileName: value.trim(),
      relationToOwner: profile.value.relationToOwner || 'SELF',
      remark: profile.value.remark || null,
      isDefault: profile.value.isDefault
    })
    ElMessage.success('已更新档案名称')
    reload()
  } catch {
    /* 取消 */
  }
}

async function createFirstProfile() {
  try {
    const { value } = await ElMessageBox.prompt('给这份档案起个名字', '建立主档案', {
      inputValue: '我的过敏档案',
      inputValidator: (val) => (val && val.trim() ? true : '名称不能为空'),
      confirmButtonText: '创建',
      cancelButtonText: '取消'
    })
    creating.value = true
    const created = await createProfile({
      profileName: value.trim(),
      relationToOwner: 'SELF',
      remark: '主档案',
      isDefault: 1
    })
    setActiveProfile(created.profileId)
    ElMessage.success('档案已建立，请添加过敏记录')
    modalOpen.value = true
    await reload()
  } catch (err) {
    // 只忽略用户取消；真实错误必须留下痕迹，避免再次静默失败（BUG-056）
    if (err !== 'cancel' && err !== 'close') console.error('[profile] 创建主档案失败', err)
  } finally {
    creating.value = false
  }
}

const createDialogOpen = ref(false)
const createForm = ref({ profileName: '', relationToOwner: 'OTHER' })

function openCreateProfile() {
  createForm.value = { profileName: '', relationToOwner: 'OTHER' }
  createDialogOpen.value = true
}

async function submitCreateProfile() {
  const name = createForm.value.profileName.trim()
  if (!name) return
  creating.value = true
  try {
    const created = await createProfile({
      profileName: name,
      relationToOwner: createForm.value.relationToOwner,
      remark: null,
      isDefault: 0
    })
    createDialogOpen.value = false
    setActiveProfile(created.profileId)
    ElMessage.success('档案已建立，请添加过敏记录')
    await reload()
  } catch (err) {
    console.error('[profile] 新建档案失败', err)
  } finally {
    creating.value = false
  }
}

watch(
  () => session.profileId,
  () => {
    reload()
    loadMembers().catch(() => {})
  }
)

// -------------------- 家属绑定 --------------------
const familyLoading = ref(false)
const members = ref([])
const inviteDrawer = ref(false)
const invitePermission = ref('VIEW')
const inviteExpireMinutes = ref(24 * 60)
const generatedInvite = ref(null)
const generatedInviteExpiresAt = ref('')
const inviteGenerating = ref(false)
const acceptCode = ref('')
const accepting = ref(false)

async function loadMembers(force = false) {
  if (!session.profileId) return
  familyLoading.value = true
  try {
    const data = await listFamilyMembers(session.profileId)
    members.value = data?.items ?? data ?? []
  } finally {
    familyLoading.value = false
  }
}

function openInvite() {
  invitePermission.value = 'VIEW'
  inviteExpireMinutes.value = 24 * 60
  generatedInvite.value = null
  inviteDrawer.value = true
}

async function generateInvite() {
  if (!profile.value) return
  inviteGenerating.value = true
  try {
    const res = await createFamilyInvite(profile.value.profileId, {
      permissionCode: invitePermission.value,
      expireMinutes: inviteExpireMinutes.value
    })
    generatedInvite.value = res?.inviteCode
    const expires = new Date(Date.now() + (res?.expireSeconds ?? inviteExpireMinutes.value * 60) * 1000)
    generatedInviteExpiresAt.value = expires.toLocaleString('zh-CN', {
      year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit'
    })
    ElMessage.success('邀请码已生成，可复制发送给家属')
  } catch {
    /* 错误已由拦截器提示 */
  } finally {
    inviteGenerating.value = false
  }
}

async function copyInviteCode() {
  if (!generatedInvite.value) return
  try {
    if (!navigator.clipboard?.writeText) throw new Error('clipboard unavailable')
    await navigator.clipboard.writeText(generatedInvite.value)
    ElMessage.success('邀请码已复制')
  } catch {
    // HTTP 非安全上下文没有 navigator.clipboard（BUG-059），沿用 ResultView 的降级复制
    const area = document.createElement('textarea')
    area.value = generatedInvite.value
    area.setAttribute('readonly', '')
    area.style.position = 'fixed'
    area.style.opacity = '0'
    document.body.appendChild(area)
    area.select()
    let ok = false
    try {
      ok = document.execCommand('copy')
    } catch {
      ok = false
    }
    document.body.removeChild(area)
    if (ok) {
      ElMessage.success('邀请码已复制')
    } else {
      ElMessage.info('自动复制失败，请长按或全选邀请码后手动复制')
    }
  }
}

async function doAcceptInvite() {
  if (accepting.value) return
  if (!acceptCode.value?.trim()) {
    ElMessage.warning('请粘贴邀请码')
    return
  }
  accepting.value = true
  try {
    const result = await acceptFamilyInvite({ inviteCode: acceptCode.value.trim() })
    ElMessage.success(`已加入「${result.profileName || '家属档案'}」`)
    acceptCode.value = ''
    await loadMembers()
    await reload()
  } catch {
    /* 错误已由拦截器提示 */
  } finally {
    accepting.value = false
  }
}

async function changePermission(accessId, permissionCode) {
  if (!profile.value) return
  try {
    await updateFamilyPermission(profile.value.profileId, accessId, permissionCode)
    ElMessage.success('已更新家属权限')
    await loadMembers()
  } catch {
    /* 错误已由拦截器提示 */
  }
}

async function editRemark(member) {
  if (!profile.value) return
  let value
  try {
    const res = await ElMessageBox.prompt(
      `为「${member.username || `用户 #${member.userId}`}」设置备注，例如：妈妈。留空保存可清除备注。`,
      '家属备注',
      {
        inputValue: member.memberRemark || '',
        inputPlaceholder: '最长 50 个字符，可留空',
        confirmButtonText: '保存',
        cancelButtonText: '取消',
        inputValidator: (v) => (v || '').trim().length <= 50 || '备注最长 50 个字符'
      }
    )
    value = (res?.value || '').trim()
  } catch {
    return // 用户取消
  }
  try {
    await updateFamilyRemark(profile.value.profileId, member.accessId, value)
    ElMessage.success(value ? '备注已保存' : '备注已清除')
    await loadMembers()
  } catch {
    /* 错误已由拦截器提示 */
  }
}

async function removeMember(accessId, memberLabel) {
  try {
    await ElMessageBox.confirm(`确认移除 ${memberLabel} 的访问？移除后对方将无法再查看此档案。`, '撤销授权', {
      type: 'warning', confirmButtonText: '移除', cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await revokeFamilyMember(accessId)
    ElMessage.success('已移除')
    await loadMembers()
  } catch {
    /* 错误已由拦截器提示 */
  }
}

onMounted(() => { reload(); loadMembers().catch(() => {}) })

function profileShortLabel(item) {
  if (item.permission === 'OWNER') {
    return item.isDefault === 1 ? '主' : RELATION_LABEL[item.relationToOwner] || '档'
  }
  return item.permission === 'EDIT' ? '共享·可编辑' : '共享·只读'
}

function familyPermissionText(m) {
  if (m.permissionCode === 'OWNER') return '档案所有者'
  if (m.permissionCode === 'EDIT') return '可编辑照护者'
  return '只读亲属'
}

function familyPermissionClass(m) {
  if (m.permissionCode === 'OWNER') return 'tag--high'
  if (m.permissionCode === 'EDIT') return 'tag--mid'
  return 'tag--safe'
}

function formatMemberDate(value) {
  if (!value) return ''
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return String(value).slice(0, 10)
  const date = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
  const raw = String(value)
  if (!raw.includes('T')) return date
  return `${date} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}
</script>

<style scoped>
.eyebrow {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 20px;
  font-family: var(--f-mono);
  font-size: calc(10.5px * var(--fs-scale));
  letter-spacing: 0.18em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.eyebrow::after {
  content: "";
  flex: 1;
  height: 1px;
  background: var(--line);
}

/* ---------- 档案页头 ---------- */
.filehead {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 24px;
  align-items: end;
  padding-bottom: 16px;
  border-bottom: 2px solid var(--ink);
}

.filehead h1 {
  font-size: var(--t-h1);
  overflow-wrap: anywhere;
}

.filehead .meta {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  gap: 0 18px;
  font-family: var(--f-mono);
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.fno {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 2px;
  text-align: right;
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
  line-height: 1.7;
}

.fno strong {
  display: block;
  font-size: calc(22px * var(--fs-scale));
  font-weight: 400;
  letter-spacing: 0.02em;
  color: var(--ink);
  line-height: 1.2;
}

.fno .btn {
  margin: 10px 0 4px;
  font-family: var(--f-sans);
  font-size: calc(12px * var(--fs-scale));
}

.fno .link-quiet {
  font-family: var(--f-sans);
  font-size: calc(11.5px * var(--fs-scale));
}

.filehint {
  margin-top: 10px;
  font-family: var(--f-mono);
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
}

.profiles {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 12px 0;
  border-bottom: 1px solid var(--line);
}

.profiles__cap {
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.14em;
  color: var(--ink-3);
  margin-right: 4px;
}

.profiles__opt {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  padding: 5px 10px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink-2);
  font-size: calc(12px * var(--fs-scale));
  cursor: pointer;
}

.profiles__opt small {
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

.profiles__opt.is-current {
  border-color: var(--ink);
  background: var(--paper-2);
  color: var(--ink);
  font-weight: 600;
}

.profiles__new {
  border-style: dashed;
  color: var(--ink-3);
}

.profiles__new:hover {
  border-color: var(--ink);
  color: var(--ink);
}

/* ---------- 邀请抽屉 / 新建档案对话框 ---------- */
.invite-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.invite-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: calc(12.5px * var(--fs-scale));
  color: var(--ink-2);
}

.invite-field > span {
  font-weight: 600;
}

.invite-result {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}

.invite-code {
  font-family: var(--f-mono);
  font-size: calc(11px * var(--fs-scale));
  word-break: break-all;
  resize: none;
}

.member-remark {
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding: 1px 7px;
  border: 1px dashed var(--line-2);
  border-radius: 2px;
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-2);
  background: var(--paper-2);
}

/* ---------- 家庭档案成员列表（DEC-058 补齐 DEC-057 遗漏的样式） ---------- */
.family-tools {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px 18px;
  padding: 12px 0;
}

.paste-invite {
  flex: 1;
  min-width: 240px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: calc(11.5px * var(--fs-scale));
  color: var(--ink-3);
}

.paste-row {
  display: flex;
  gap: 8px;
}

.paste-row .input {
  flex: 1;
  min-width: 0;
}

.family-empty {
  padding: 6px 0 12px;
}

.member-list {
  border-top: 1px solid var(--line);
}

.member-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px 16px;
  padding: 10px 0;
  border-bottom: 1px solid var(--line);
}

.member-row__main {
  min-width: 0;
}

.member-row__title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: calc(13px * var(--fs-scale));
}

.member-row__ops {
  display: flex;
  align-items: center;
  gap: 12px;
}

.member-row__ops .input--mini {
  width: auto;
}

/* ---------- 过敏清单 ---------- */
.allerg-list {
  border-top: 1px solid var(--line);
  margin-top: 6px;
}

.allerg {
  display: grid;
  grid-template-columns: 40px minmax(0, 1fr) 190px 200px;
  gap: 16px;
  align-items: start;
  padding: 14px 0;
  border-bottom: 1px solid var(--line);
}

.allerg__no {
  padding-top: 3px;
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

.allerg__nm {
  font-size: calc(15px * var(--fs-scale));
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.allerg__nm small {
  display: block;
  margin-top: 4px;
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.6;
  color: var(--ink-3);
}

.allerg__src {
  padding-top: 3px;
  font-family: var(--f-mono);
  font-size: calc(10.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

.allerg__lv {
  padding-top: 2px;
  font-family: var(--f-mono);
  font-size: calc(10.5px * var(--fs-scale));
  line-height: 1.6;
  color: var(--ink-3);
}

.allerg__lv b {
  display: block;
  margin-bottom: 3px;
  font-family: var(--f-sans);
  font-size: calc(12.5px * var(--fs-scale));
  font-weight: 600;
  color: var(--ink);
}

.allerg__lv b .dot {
  margin-right: 5px;
  vertical-align: 1px;
}

.allerg__ops {
  display: flex;
  gap: 12px;
  margin-top: 6px;
  font-family: var(--f-sans);
}

.allerg__ops .link-quiet {
  font-size: calc(11.5px * var(--fs-scale));
}

.empty-ledger {
  padding: 28px 0 10px;
}

.empty-ledger h3 {
  font-size: calc(1.1rem * var(--fs-scale));
}

.empty-ledger p {
  margin: 8px 0 16px;
  max-width: 60ch;
  font-size: calc(0.875rem * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

/* ---------- 诚实性提示 ---------- */
.notice {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 16px;
  align-items: start;
  margin-top: 32px;
  padding: 16px;
  border: 1px dashed var(--line-2);
  background: rgba(251, 249, 243, 0.7);
}

.notice b {
  font-family: var(--f-display);
  font-size: calc(15px * var(--fs-scale));
  white-space: nowrap;
}

.notice p {
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.75;
  color: var(--ink-2);
}

/* ---------- 档案变更 ---------- */
.changelog {
  margin-top: 40px;
  border-top: 1px solid var(--line);
  padding-top: 12px;
}

.changelog__cap {
  margin-bottom: 6px;
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.16em;
  color: var(--ink-3);
}

.chg {
  display: grid;
  grid-template-columns: 40px 92px minmax(0, 1fr);
  gap: 16px;
  padding: 10px 0;
  border-bottom: 1px dotted var(--line-2);
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-2);
}

.chg__v {
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

.chg__d {
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
}

/* ---------- 下方两块 ---------- */
.lower-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.25fr) minmax(260px, 0.75fr);
  gap: 32px;
  margin-top: 40px;
  align-items: start;
}

.lower-block {
  min-width: 0;
  border-top: 2px solid var(--ink);
  padding-top: 12px;
}

.lower-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.lower-head h2 {
  font-size: calc(1.05rem * var(--fs-scale));
}

.recent-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px solid var(--line);
  color: var(--ink);
}

.recent-row:hover {
  background: var(--paper-2);
}

.recent-row__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.recent-row__main strong {
  font-size: calc(13.5px * var(--fs-scale));
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.recent-row__main small {
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

.lower-block--sealed {
  border-top-style: dashed;
  border-top-color: var(--line-2);
}

.sealed__text {
  margin: 8px 0 14px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.75;
  color: var(--ink-3);
}

/* ---------- 响应式 ---------- */
@media (max-width: 980px) {
  .lower-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .allerg {
    grid-template-columns: 32px minmax(0, 1fr);
    row-gap: 6px;
  }

  .allerg__src,
  .allerg__lv {
    grid-column: 2;
    padding-top: 0;
  }
}

@media (max-width: 560px) {
  .filehead {
    grid-template-columns: minmax(0, 1fr);
  }

  .fno {
    align-items: flex-start;
    text-align: left;
    margin-top: 8px;
  }

  .notice {
    grid-template-columns: minmax(0, 1fr);
    gap: 8px;
  }

  .chg {
    grid-template-columns: 40px minmax(0, 1fr);
    row-gap: 2px;
  }

  .chg__d {
    text-align: right;
  }

  .chg__t {
    grid-column: 1 / -1;
  }
}
</style>
