// DEC-057 回归：BUG-056 建档入口缺失/import 缺失被静默吞掉；BUG-057 邀请抽屉模板缺失
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

vi.mock('../api', () => ({
  createFamilyInvite: vi.fn(),
  createProfile: vi.fn(),
  deleteAllergy: vi.fn(),
  listAllergies: vi.fn(),
  listFamilyMembers: vi.fn(),
  listProfiles: vi.fn(),
  listScreenings: vi.fn(),
  acceptFamilyInvite: vi.fn(),
  revokeFamilyMember: vi.fn(),
  updateFamilyPermission: vi.fn(),
  updateFamilyRemark: vi.fn(),
  updateProfile: vi.fn()
}))

vi.mock('../stores/auth', () => ({ auth: { user: { userId: 2 } } }))

vi.mock('../stores/session', async () => {
  const { reactive } = await import('vue')
  const session = reactive({ profileId: null, spectrum: null, searchHistory: [] })
  return {
    session,
    setActiveProfile: vi.fn((id) => {
      session.profileId = id ? Number(id) : null
    })
  }
})

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), info: vi.fn(), warning: vi.fn() },
  ElMessageBox: { prompt: vi.fn(), confirm: vi.fn() }
}))

import ProfileView from './ProfileView.vue'
import {
  createFamilyInvite,
  createProfile,
  listAllergies,
  listFamilyMembers,
  listProfiles,
  listScreenings,
  updateFamilyRemark
} from '../api'
import { session, setActiveProfile } from '../stores/session'
import { ElMessage, ElMessageBox } from 'element-plus'

const drawerStub = {
  props: ['modelValue', 'title', 'size'],
  template: '<div v-if="modelValue" class="drawer-stub"><slot /></div>'
}
const dialogStub = {
  props: ['modelValue', 'title', 'width'],
  template: '<div v-if="modelValue" class="dialog-stub"><slot /><slot name="footer" /></div>'
}

function mountView() {
  return mount(ProfileView, {
    global: {
      stubs: {
        'el-drawer': drawerStub,
        'el-dialog': dialogStub,
        'router-link': { template: '<a><slot /></a>' },
        AllergenModal: true
      }
    }
  })
}

function findButton(wrapper, text, scope = null) {
  const root = scope ? wrapper.find(scope) : wrapper
  return root.findAll('button').find((b) => b.text().includes(text))
}

const existingProfile = {
  profileId: 1,
  profileName: '我的档案',
  relationToOwner: 'SELF',
  isDefault: 1,
  profileStatus: 1,
  permission: 'OWNER'
}

beforeEach(() => {
  vi.clearAllMocks()
  session.profileId = null
  listProfiles.mockResolvedValue([existingProfile])
  listAllergies.mockResolvedValue([])
  listScreenings.mockResolvedValue({ items: [] })
  listFamilyMembers.mockResolvedValue([])
})

afterEach(() => {
  vi.restoreAllMocks()
})

describe('ProfileView 建档入口（BUG-056）', () => {
  it('已有档案时仍显示「新建档案」入口，可创建家属档案', async () => {
    createProfile.mockResolvedValue({ profileId: 9 })
    const wrapper = mountView()
    await flushPromises()

    const entry = findButton(wrapper, '新建档案')
    expect(entry).toBeTruthy()
    await entry.trigger('click')

    const dialog = wrapper.find('.dialog-stub')
    expect(dialog.exists()).toBe(true)
    await dialog.find('input').setValue('妈妈的过敏档案')
    await dialog.find('select').setValue('PARENT')
    await findButton(wrapper, '创建', '.dialog-stub').trigger('click')
    await flushPromises()

    expect(createProfile).toHaveBeenCalledWith({
      profileName: '妈妈的过敏档案',
      relationToOwner: 'PARENT',
      remark: null,
      isDefault: 0
    })
    expect(setActiveProfile).toHaveBeenCalledWith(9)
  })

  it('无档案时「建立我的主档案」真正调用 createProfile（import 缺失回归）', async () => {
    listProfiles.mockResolvedValue([])
    ElMessageBox.prompt.mockResolvedValue({ value: '我的过敏档案' })
    createProfile.mockResolvedValue({ profileId: 5 })
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => {})

    const wrapper = mountView()
    await flushPromises()
    await findButton(wrapper, '建立我的主档案').trigger('click')
    await flushPromises()

    expect(createProfile).toHaveBeenCalledWith({
      profileName: '我的过敏档案',
      relationToOwner: 'SELF',
      remark: '主档案',
      isDefault: 1
    })
    expect(errorSpy).not.toHaveBeenCalled()
  })

  it('创建失败不再静默：真实错误会留下 console.error 痕迹', async () => {
    listProfiles.mockResolvedValue([])
    ElMessageBox.prompt.mockResolvedValue({ value: '我的过敏档案' })
    createProfile.mockRejectedValue(new Error('boom'))
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => {})

    const wrapper = mountView()
    await flushPromises()
    await findButton(wrapper, '建立我的主档案').trigger('click')
    await flushPromises()

    expect(errorSpy).toHaveBeenCalled()
  })
})

describe('ProfileView 家属邀请抽屉（BUG-057）', () => {
  it('点击「生成邀请码」打开抽屉，生成后展示邀请码', async () => {
    createFamilyInvite.mockResolvedValue({ inviteCode: 'TEST-INVITE-CODE', expireSeconds: 86400 })
    const wrapper = mountView()
    await flushPromises()

    await findButton(wrapper, '生成邀请码').trigger('click')
    const drawer = wrapper.find('.drawer-stub')
    expect(drawer.exists()).toBe(true)

    await findButton(wrapper, '生成邀请码', '.drawer-stub').trigger('click')
    await flushPromises()

    expect(createFamilyInvite).toHaveBeenCalledWith(1, { permissionCode: 'VIEW', expireMinutes: 1440 })
    expect(wrapper.find('.invite-code').element.value).toBe('TEST-INVITE-CODE')
  })

  it('可选择可编辑权限与 7 小时有效期', async () => {
    createFamilyInvite.mockResolvedValue({ inviteCode: 'CODE-2', expireSeconds: 2419200 })
    const wrapper = mountView()
    await flushPromises()

    await findButton(wrapper, '生成邀请码').trigger('click')
    const selects = wrapper.find('.drawer-stub').findAll('select')
    await selects[0].setValue('EDIT')
    await selects[1].setValue('420')
    await findButton(wrapper, '生成邀请码', '.drawer-stub').trigger('click')
    await flushPromises()

    expect(createFamilyInvite).toHaveBeenCalledWith(1, { permissionCode: 'EDIT', expireMinutes: 420 })
  })
})

// DEC-058：BUG-059 HTTP 非安全上下文 clipboard 缺失导致一键复制失效；家属备注
describe('ProfileView 邀请码复制降级（BUG-059）', () => {
  async function openDrawerWithCode(wrapper) {
    createFamilyInvite.mockResolvedValue({ inviteCode: 'COPY-CODE', expireSeconds: 86400 })
    await findButton(wrapper, '生成邀请码').trigger('click')
    await findButton(wrapper, '生成邀请码', '.drawer-stub').trigger('click')
    await flushPromises()
  }

  it('clipboard 可用时走 navigator.clipboard', async () => {
    const writeText = vi.fn().mockResolvedValue()
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true })
    const wrapper = mountView()
    await flushPromises()
    await openDrawerWithCode(wrapper)

    await findButton(wrapper, '复制邀请码', '.drawer-stub').trigger('click')
    await flushPromises()

    expect(writeText).toHaveBeenCalledWith('COPY-CODE')
    expect(ElMessage.success).toHaveBeenCalledWith('邀请码已复制')
    Object.defineProperty(navigator, 'clipboard', { value: undefined, configurable: true })
  })

  it('HTTP 环境无 clipboard 时降级 execCommand 并提示成功', async () => {
    Object.defineProperty(navigator, 'clipboard', { value: undefined, configurable: true })
    document.execCommand = vi.fn().mockReturnValue(true)
    const wrapper = mountView()
    await flushPromises()
    await openDrawerWithCode(wrapper)

    await findButton(wrapper, '复制邀请码', '.drawer-stub').trigger('click')
    await flushPromises()

    expect(document.execCommand).toHaveBeenCalledWith('copy')
    expect(ElMessage.success).toHaveBeenCalledWith('邀请码已复制')
  })

  it('降级也失败时诚实提示手动复制', async () => {
    Object.defineProperty(navigator, 'clipboard', { value: undefined, configurable: true })
    document.execCommand = vi.fn().mockReturnValue(false)
    const wrapper = mountView()
    await flushPromises()
    await openDrawerWithCode(wrapper)

    await findButton(wrapper, '复制邀请码', '.drawer-stub').trigger('click')
    await flushPromises()

    expect(ElMessage.info).toHaveBeenCalled()
    expect(ElMessage.success).not.toHaveBeenCalledWith('邀请码已复制')
  })
})

describe('ProfileView 家属备注（DEC-058）', () => {
  const member = {
    accessId: 10,
    userId: 5,
    username: '家属甲',
    phone: null,
    permissionCode: 'VIEW',
    memberRemark: '妈妈',
    accessStatus: 1,
    grantedAt: '2026-12-07T10:00:00',
    grantedByName: 'demo'
  }

  it('成员行展示备注，所有者可通过「备注」按钮修改', async () => {
    listFamilyMembers.mockResolvedValue([member])
    updateFamilyRemark.mockResolvedValue({ ...member, memberRemark: '外婆' })
    ElMessageBox.prompt.mockResolvedValue({ value: '外婆' })
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.find('.member-remark').text()).toBe('妈妈')
    await findButton(wrapper, '备注', '.member-row__ops').trigger('click')
    await flushPromises()

    expect(ElMessageBox.prompt).toHaveBeenCalled()
    expect(updateFamilyRemark).toHaveBeenCalledWith(1, 10, '外婆')
  })

  it('留空保存清除备注；取消不调用接口', async () => {
    listFamilyMembers.mockResolvedValue([member])
    updateFamilyRemark.mockResolvedValue({ ...member, memberRemark: null })
    ElMessageBox.prompt.mockResolvedValueOnce({ value: '  ' })
    const wrapper = mountView()
    await flushPromises()

    await findButton(wrapper, '备注', '.member-row__ops').trigger('click')
    await flushPromises()
    expect(updateFamilyRemark).toHaveBeenCalledWith(1, 10, '')

    ElMessageBox.prompt.mockRejectedValueOnce('cancel')
    await findButton(wrapper, '备注', '.member-row__ops').trigger('click')
    await flushPromises()
    expect(updateFamilyRemark).toHaveBeenCalledTimes(1)
  })
})

describe('ProfileView 过敏记录状态（DEC-080 RULED_OUT 展示）', () => {
  it('已排除记录显示「已排除 · 不参与筛查」且不计入已核验数量', async () => {
    listAllergies.mockResolvedValue([
      {
        profileAllergyId: 1,
        allergenId: 10,
        allergenName: '青霉素类',
        reactionDesc: '皮疹',
        severityCode: 'MEDIUM',
        recordStatus: 'CONFIRMED',
        sourceType: 'CLINICAL_RECORD',
        confirmedDate: '2026-10-01'
      },
      {
        profileAllergyId: 2,
        allergenId: 11,
        allergenName: '磺胺类',
        reactionDesc: '瘙痒',
        severityCode: 'LOW',
        recordStatus: 'RULED_OUT',
        sourceType: 'SELF_REPORTED',
        confirmedDate: '2026-09-01'
      }
    ])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('已排除 · 不参与筛查')
    expect(wrapper.text()).toContain('1 / 2')
  })
})
