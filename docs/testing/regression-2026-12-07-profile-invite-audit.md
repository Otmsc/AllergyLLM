# 回归测试记录：家属邀请码/新建档案修复 + 全项目功能重审（DEC-057，0.10.7，2026-12-07）

## 1. 背景与缺陷

用户报「用户端无法生成家属邀请码，同时无法新建档案」，要求重新审核整个项目并测试每一项功能（含管理员端）。取证确认三个真实缺陷：

| 编号 | 级别 | 现象 | 根因 |
| --- | --- | --- | --- |
| BUG-056 | P1 | 点「建立我的主档案」无反应；已有档案的用户没有任何新建入口 | `ProfileView.vue` 调用 `createProfile` 但从未 import → ReferenceError 被 catch 静默吞掉；新建按钮仅在无档案时渲染 |
| BUG-057 | P1 | 点「＋ 生成邀请码」无反应 | 邀请抽屉脚本逻辑齐全（inviteDrawer/generateInvite/copyInviteCode），但模板从未存在（git 22abf66 起即缺失） |
| BUG-058 | P1 | 删除被筛查引用过的过敏记录返回 500（code=50001） | `screening_detail.profile_allergy_id` 外键引用该记录，直接 deleteById 触发 FK 约束（生产日志 `fk_detail_profile_allergy` 实证）；全量审计清理阶段真实命中 |

后端 API 本身正常：探针 CREATE/INVITE/MEMBERS/DELETE 全 200（relationToOwner 合法枚举 SELF/PARENT/CHILD/SPOUSE/OTHER；expireHours 最长 672=28 天）。

## 2. 修复内容

- `frontend/src/views/ProfileView.vue`：
  - 补 `createProfile` import；
  - 档案切换条常显（`v-if="profiles.length"`）+「＋ 新建档案」按钮，新增 el-dialog 建档表单（名称 maxlength 50 + 关系 select，isDefault:0，成功后 setActiveProfile+reload）；
  - 新增 el-drawer 邀请抽屉（权限 VIEW/EDIT、有效期 24/168/672h、生成按钮防重复、邀请码 textarea + 复制 + 到期时间）；
  - createFirstProfile/submitCreateProfile 的 catch 区分用户取消（'cancel'/'close'）与真实错误（console.error）；
  - watch session.profileId 同时 reload()+loadMembers()（修切换档案后成员列表不刷新）。
- `backend/src/main/java/com/hnucm/allergy/profile/ProfileService.java`：注入 `ScreeningDetailMapper`，`deleteAllergy` 先 `lambdaUpdate().eq(profileAllergyId).set(null)` 解除筛查明细引用再 deleteById（沿用 MedicationService.deleteMedication 既有模式，明细快照字段保留筛查历史）。
- `backend/pom.xml`：0.10.6 → **0.10.7**。
- 新增测试：`frontend/src/views/ProfileView.test.js`（5 项）、`ProfileServiceTest.deleteAllergyShouldDetachScreeningDetailsBeforeDelete`（InOrder 断言先置空再删除）。

## 3. 回归结果（全部真实执行）

| 套件 | 结果 | 说明 |
| --- | --- | --- |
| 后端 `mvn package` | **250/250**（43 类，failures=0 errors=0） | 基线 249 + BUG-058 回归 1 例；日志 `backend/.run/dec057-mvn2.log` |
| 前端 `npx vitest run` | **67/67**（12 文件） | 基线 62 + ProfileView.test.js 5 例 |
| 全功能 API 审计 `backend/.run/audit_full_057.mjs` | **78/78** | 第一轮 66/78：11 项为探针参数/响应字段错误（D4 reportSource 须 USER/FAMILY/OTHER、H6 ingredientType 须 ACTIVE/EXCIPIENT、G10 audit 必带 conversationId、G2 响应字段 documents、H18 PageView items、H10–H14 为 H6 级联），1 项为真实 BUG-058；修正探针+部署 0.10.7 后第二轮全过，报告 `audit_full_057_report.json` |
| 浏览器专项 `backend/.run/browser_test_057.mjs` | **12/12** | 新建档案入口/对话框建档/档案切换/邀请抽屉生成 JWT 邀请码/过敏弹窗/切回原档案/admin 三页冒烟/API 清理；第一轮 11/12 为测试选择器缺 `.allergen-drawer`（弹窗实际正常），修正后全过；截图 `backend/.run/shots057/` |
| 浏览器全链路 `backend/.run/browser_test3.mjs` | **9/9**（0 problems） | 第一轮 8/9 为断言写死旧 bundle 名 index-FDxT8IYW.js，更新为 index-CZmaffxd.js 后全过 |
| 生产验证 `scripts/verify_prod_0105.mjs` | **21/21** | 含静态资源实拉、RAG 命中、KNOWLEDGE_BASE 科普、RISK_SCREENING HIGH、外部增强、SSE 160 事件、审计/401/403 边界 |

审计覆盖面（78 项）：认证与 401/403 边界、档案 CRUD 与跨用户拒访、过敏 CRUD、规则引擎筛查（青霉素×阿莫西林 HIGH/MATCHED）、用药/反应 CRUD、家属全链路（邀请→admin 接受→VIEW 读可写拒→升 EDIT 可写→撤销→拒访→自邀拒）、知识图谱查询、RAG search/reindex（120 文档/1245 分段）、Agent 非流式+SSE（92 事件完整结束）、会话越权拒、管理端 stats/users/drugs/ingredients/allergens/规则审核（新建→待审→拒绝）/用药记录/对话审计（列表+消息+工具标记+保留策略 90 天）/rag sources/documents/reindex/agent audit/普通用户访问审计 403。

## 4. 部署与数据清理

- 前端：生产构建（VITE_BASE=/yaoanjian/ VITE_API_BASE=/yaoanjian/api）→ bundle **index-CZmaffxd.js**（1,222,977B）tar 上传 + `redeploy_frontend_057.sh`：新 JS 200、旧 index-FDxT8IYW.js 404、公网 index 200。
- 后端：`allergy-platform-0.10.7.jar`（62,977,055B）scp + `prod_upgrade_0107.sh`（.env APP_VERSION=0.10.7 → `deploy.sh up` 自动预备份）→ backend/nginx 容器 **0.10.7 healthy**，mysql 未动，**无表结构变更**。
- 测试数据清理：第二轮审计与浏览器测试数据经 API 全部清理成功（过敏删除 200 即 BUG-058 生产验证）。第一轮残留（profile 2/3/4、allergy 2、screening 9/10+明细、drug 230/231+关联、ingredient 495、allergen 123/124、规则 164、会话 41/42）经 `cleanup_dec057_leftovers.sh` 精确删除：删除前全库 mysqldump 备份 `pre-dec057-cleanup-20261207-172633.sql`（6,422,884B），DELETE 全部带 DEC057 标记/ID+状态守卫，按外键安全顺序执行。清理后核验：**demo 仅档案 1（名"1"）、过敏记录 1 条、筛查 ≤8、会话 35–40 用户数据全部保留**，DEC057 测试行归零。
- 审计中 allergen 停用一次 409（40901）取证为清理脚本与第一轮残留重名（「过敏原标准名称已被其他记录使用」唯一性约束正确生效），非产品缺陷。

## 5. 踩坑记录

- 单测中 MyBatis-Plus `lambdaUpdate` 报 `can not find lambda cache for this entity [ScreeningDetail]`：纯 Mockito 单测不会初始化 TableInfo，需按既有 `AdminMedicationServiceTest` 模式在 `@BeforeAll` 用 `TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ...), Entity.class)` 初始化（本次初始化 ScreeningDetail 与 UserProfile）。
- 「按钮没反应」类问题优先查模板与 import：本轮两个 P1 都是「脚本逻辑在、入口/模板缺失」，happy path 接口探针全绿也发现不了，必须真实浏览器点击验证。
- 浏览器断言不要写死构建哈希与组件内部类名：bundle 名随构建变化（改为当轮实际值），自定义弹窗根类是 `.allergen-drawer` 而非 el-dialog。

## 6. 已知限制

- `/api/assistant/status` 显示 TEMPLATE 为旧模板问答接口状态，真实 AI 走 `/api/ai/agent/**`，非缺陷。
- 邀请码为 JWT 无表存储，过期/撤销依赖签名与 profile_access 状态，本轮未做邀请码过期时刻的长时等待实测（expireHours 参数校验已测）。
- IDE 8080 需 Rebuild 后重启才加载 0.10.7；承接限制不变（自签名 IP 证书、备份同盘、本地哈希嵌入待语义 Key、VectorRetriever 全量 DB 读取待优化）。
