<template>
  <div class="page page--wide gov-page">
    <p class="admin-eyebrow">Admin / Governance</p>
    <h1 class="admin-title">知识 <em>治理工作台</em></h1>

    <div class="gov-tabs" role="tablist" aria-label="知识治理功能页签">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        class="btn btn--sm"
        :class="{ 'btn--primary': activeTab === tab.key }"
        type="button"
        role="tab"
        :aria-selected="activeTab === tab.key"
        @click="switchTab(tab.key)"
      >
        {{ tab.label }}
      </button>
    </div>

    <!-- 总览 / 规则覆盖 -->
    <template v-if="activeTab === 'overview'">
      <div v-if="overviewLoading" class="admin-empty">正在加载治理总览…</div>
      <div v-else-if="overviewError" class="admin-empty">{{ overviewError }}</div>
      <template v-else-if="overview">
        <div class="gov-cards">
          <div class="gov-card gov-card--accent">
            <p class="gov-card__label">规则覆盖率</p>
            <p class="gov-card__value">{{ overview.rules.coverageRate }}%</p>
            <p class="gov-card__note">
              已覆盖 {{ overview.rules.ingredientCovered }} / {{ overview.rules.ingredientTotal }} 种有效成分
              （未覆盖 {{ overview.rules.ingredientUncovered }} 种）
            </p>
          </div>
          <div class="gov-card">
            <p class="gov-card__label">规则审核</p>
            <p class="gov-card__value">{{ overview.rules.ruleApproved }}</p>
            <p class="gov-card__note">
              已通过 / 共 {{ overview.rules.ruleTotal }} 条 · 待审 {{ overview.rules.rulePending }} · 驳回
              {{ overview.rules.ruleRejected }}
            </p>
          </div>
          <div class="gov-card">
            <p class="gov-card__label">来源核验</p>
            <p class="gov-card__value">{{ overview.sources.sourceActive }}</p>
            <p class="gov-card__note">
              启用来源 / 共 {{ overview.sources.sourceTotal }} 个 · 药品来源待核验
              {{ overview.sources.drugSourcePending }} · 成分来源待核验
              {{ overview.sources.ingredientSourcePending }}
            </p>
          </div>
          <div class="gov-card">
            <p class="gov-card__label">药品图片完整性</p>
            <p class="gov-card__value">{{ overview.images.withImage }} / {{ overview.images.drugTotal }}</p>
            <p class="gov-card__note">
              缺图 {{ overview.images.missingImage }} · 占位图 {{ overview.images.placeholderImage }}
            </p>
          </div>
          <div class="gov-card">
            <p class="gov-card__label">导入批次</p>
            <p class="gov-card__value">{{ overview.imports.batchTotal }}</p>
            <p class="gov-card__note">
              成功 {{ overview.imports.successCount }} · 部分 {{ overview.imports.partialCount }} · 失败
              {{ overview.imports.failedCount }} · 进行中 {{ overview.imports.runningCount }}
            </p>
          </div>
        </div>

        <section class="gov-section">
          <div class="gov-section__head">
            <h2>未覆盖 APPROVED 规则的成分</h2>
            <span class="mono admin-row__sub">按关联药品数排序 · 最多展示 30 项</span>
          </div>
          <p class="admin-note">
            未被任何已通过规则覆盖的成分不会在筛查中产生命中；可前往「规则审核」新建规则并补全来源核验。
          </p>
          <div v-if="!overview.uncoveredIngredients.length" class="admin-empty">所有有效成分均已被已通过规则覆盖。</div>
          <div v-else class="admin-table">
            <div class="admin-row admin-row--head" :style="uncoveredGrid">
              <span>成分</span>
              <span>类型</span>
              <span>关联药品数</span>
              <span>状态</span>
              <span>建议</span>
            </div>
            <div v-for="item in overview.uncoveredIngredients" :key="item.ingredientId" class="admin-row" :style="uncoveredGrid">
              <span>
                <span class="admin-row__main">{{ item.standardName }}</span>
                <span class="admin-row__sub">{{ item.englishName || '—' }} · #{{ item.ingredientId }}</span>
              </span>
              <span class="admin-row__mono">{{ item.ingredientType === 'EXCIPIENT' ? '辅料' : '有效成分' }}</span>
              <span class="admin-row__mono">{{ item.drugCount }}</span>
              <span>
                <span class="tag" :class="item.recordStatus === 1 ? 'tag--ok' : 'tag--off'">
                  {{ item.recordStatus === 1 ? '启用' : '停用' }}
                </span>
              </span>
              <span class="admin-row__sub">补充成分-过敏原规则与来源依据</span>
            </div>
          </div>
        </section>

        <section class="gov-section">
          <div class="gov-section__head">
            <h2>近期知识变更</h2>
            <button class="btn btn--ghost btn--sm" type="button" @click="switchTab('audit')">查看全部审计 →</button>
          </div>
          <div v-if="!overview.recentAuditLogs.length" class="admin-empty">暂无审计记录。</div>
          <div v-else class="gov-timeline">
            <div v-for="log in overview.recentAuditLogs" :key="log.auditId" class="gov-timeline__row">
              <span class="mono admin-row__sub">{{ formatDateTime(log.createdAt) }}</span>
              <b>{{ log.operatorName || `管理员#${log.operatorUserId}` }}</b>
              <span class="tag" :class="operationTagClass(log.operationType)">{{ operationLabel(log.operationType) }}</span>
              <span class="admin-row__sub">{{ log.entityType }} #{{ log.entityId }} · {{ log.changeReason || '—' }}</span>
            </div>
          </div>
        </section>
      </template>
    </template>

    <!-- 导入队列 -->
    <template v-else-if="activeTab === 'imports'">
      <section class="gov-section gov-upload">
        <div class="gov-section__head">
          <h2>上传知识文件</h2>
          <span class="mono admin-row__sub">CSV / XLSX / XLS · ≤10 MB · 最多 5000 行</span>
        </div>
        <div class="admin-inline gov-upload__row">
          <div class="field">
            <label class="field__label" for="gov-import-type">导入类型</label>
            <select id="gov-import-type" v-model="uploadType" class="input">
              <option value="GRAPH">知识图谱（GRAPH）</option>
              <option value="INSTRUCTION">说明书段落（INSTRUCTION）</option>
            </select>
          </div>
          <div class="field">
            <label class="field__label" for="gov-import-file">选择文件</label>
            <input
              id="gov-import-file"
              ref="fileInput"
              class="input"
              type="file"
              accept=".csv,.xlsx,.xls"
              @change="onFileChange"
            />
          </div>
          <button class="btn btn--primary btn--sm" type="button" :disabled="uploading || !selectedFile" @click="uploadImport">
            {{ uploading ? '导入中…' : '上传并导入' }}
          </button>
        </div>
        <p class="admin-note">
          导入先全量校验再单事务写入；批次保留原始文件，失败批次可重试并保留重试链路。APPROVED 规则/来源必须有依据。
        </p>
      </section>

      <form class="admin-toolbar" @submit.prevent="applyBatchFilter">
        <div class="field">
          <label class="field__label" for="gov-batch-status">批次状态</label>
          <select id="gov-batch-status" v-model="batchStatus" class="input">
            <option value="">全部</option>
            <option value="SUCCESS">成功</option>
            <option value="PARTIAL">部分成功</option>
            <option value="FAILED">失败</option>
            <option value="RUNNING">进行中</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="gov-batch-type">导入类型</label>
          <select id="gov-batch-type" v-model="batchType" class="input">
            <option value="">全部</option>
            <option value="GRAPH">知识图谱</option>
            <option value="INSTRUCTION">说明书段落</option>
          </select>
        </div>
        <div class="admin-toolbar__spacer" />
        <button class="btn btn--ghost btn--sm" type="button" @click="resetBatchFilter">重置</button>
        <button class="btn btn--sm" type="submit">筛选</button>
      </form>

      <div v-if="batchesLoading" class="admin-empty">正在加载导入批次…</div>
      <div v-else-if="batchesError" class="admin-empty">{{ batchesError }}</div>
      <div v-else-if="!batches.length" class="admin-empty">暂无导入批次。</div>
      <template v-else>
        <p class="admin-note">共 {{ batchTotal }} 个批次 · 第 {{ batchPage }} / {{ batchPages }} 页</p>
        <div class="admin-table">
          <div class="admin-row admin-row--head" :style="batchGrid">
            <span>批次</span>
            <span>文件 / 类型</span>
            <span>结果</span>
            <span>操作人 / 时间</span>
            <span>重试链</span>
            <span>操作</span>
          </div>
          <div v-for="batch in batches" :key="batch.batchId" class="admin-row" :style="batchGrid">
            <span class="admin-row__mono">#{{ batch.batchId }}</span>
            <span>
              <span class="admin-row__main">{{ batch.fileName }}</span>
              <span class="admin-row__sub">{{ batch.importType }}</span>
            </span>
            <span>
              <span class="tag" :class="batchStatusClass(batch.status)">{{ batchStatusLabel(batch.status) }}</span>
              <span class="admin-row__sub">
                总 {{ batch.totalRows }} · 成功 {{ batch.successRows }} · 跳过 {{ batch.skippedRows }} · 失败
                {{ batch.failedRows }}
              </span>
            </span>
            <span>
              <span class="admin-row__sub">{{ batch.operatorName || `管理员#${batch.operatorUserId || '—'}` }}</span>
              <span class="admin-row__sub mono">{{ formatDateTime(batch.startedAt) }}</span>
            </span>
            <span class="admin-row__sub">
              <template v-if="batch.retryOfBatchId">重试自 #{{ batch.retryOfBatchId }} · 第 {{ batch.retryCount }} 次</template>
              <template v-else>首次导入</template>
            </span>
            <span class="admin-row__actions">
              <button class="btn btn--ghost btn--xs" type="button" @click="openErrors(batch)">错误明细</button>
              <button
                v-if="batch.failedRows > 0"
                class="btn btn--ghost btn--xs"
                type="button"
                @click="downloadErrors(batch)"
              >
                下载错误 CSV
              </button>
              <button
                v-if="batch.canRetry"
                class="btn btn--primary btn--xs"
                type="button"
                :disabled="retryingId === batch.batchId"
                @click="retryBatch(batch)"
              >
                {{ retryingId === batch.batchId ? '重试中…' : '重试' }}
              </button>
            </span>
          </div>
        </div>
        <div class="admin-pager">
          <button class="btn btn--ghost btn--sm" :disabled="batchesLoading || batchPage <= 1" @click="goBatchPage(batchPage - 1)">上一页</button>
          <span class="admin-pager__info">{{ batchPage }} / {{ batchPages }}</span>
          <button class="btn btn--ghost btn--sm" :disabled="batchesLoading || batchPage >= batchPages" @click="goBatchPage(batchPage + 1)">下一页</button>
        </div>
      </template>
    </template>

    <!-- 来源核验看板 -->
    <template v-else-if="activeTab === 'sources'">
      <div v-if="overview" class="gov-cards gov-cards--compact">
        <div class="gov-card">
          <p class="gov-card__label">药品来源 · 已核验</p>
          <p class="gov-card__value">{{ overview.sources.drugSourceVerified }}</p>
          <p class="gov-card__note">待核验 {{ overview.sources.drugSourcePending }} · 已驳回 {{ overview.sources.drugSourceRejected }}</p>
        </div>
        <div class="gov-card">
          <p class="gov-card__label">成分来源 · 已核验</p>
          <p class="gov-card__value">{{ overview.sources.ingredientSourceVerified }}</p>
          <p class="gov-card__note">待核验 {{ overview.sources.ingredientSourcePending }} · 已驳回 {{ overview.sources.ingredientSourceRejected }}</p>
        </div>
        <div class="gov-card">
          <p class="gov-card__label">知识来源</p>
          <p class="gov-card__value">{{ overview.sources.sourceActive }} / {{ overview.sources.sourceTotal }}</p>
          <p class="gov-card__note">启用 / 全部来源</p>
        </div>
      </div>

      <form class="admin-toolbar" @submit.prevent="applySourceFilter">
        <div class="field">
          <label class="field__label" for="gov-source-type">关联类型</label>
          <select id="gov-source-type" v-model="sourceLinkType" class="input">
            <option value="">全部</option>
            <option value="DRUG">药品来源</option>
            <option value="INGREDIENT">成分来源</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="gov-source-status">核验状态</label>
          <select id="gov-source-status" v-model="sourceVerifiedStatus" class="input">
            <option value="PENDING">待核验</option>
            <option value="VERIFIED">已核验</option>
            <option value="REJECTED">已驳回</option>
            <option value="">全部</option>
          </select>
        </div>
        <div class="admin-toolbar__spacer" />
        <router-link class="btn btn--ghost btn--sm" to="/admin/reference?tab=drugs">去药品管理 →</router-link>
        <router-link class="btn btn--ghost btn--sm" to="/admin/reference">去基础数据 →</router-link>
        <button class="btn btn--sm" type="submit">筛选</button>
      </form>

      <div v-if="sourceLinksLoading" class="admin-empty">正在加载来源关联…</div>
      <div v-else-if="sourceLinksError" class="admin-empty">{{ sourceLinksError }}</div>
      <div v-else-if="!sourceLinks.length" class="admin-empty">没有符合条件的来源关联。</div>
      <template v-else>
        <p class="admin-note">共 {{ sourceLinksTotal }} 条 · 第 {{ sourcePage }} / {{ sourcePages }} 页</p>
        <div class="admin-table">
          <div class="admin-row admin-row--head" :style="sourceGrid">
            <span>对象</span>
            <span>来源</span>
            <span>条目定位</span>
            <span>主要来源</span>
            <span>核验状态</span>
            <span>核验时间</span>
          </div>
          <div v-for="link in sourceLinks" :key="`${link.linkType}-${link.linkId}`" class="admin-row" :style="sourceGrid">
            <span>
              <span class="admin-row__main">{{ link.entityName || `#${link.entityId}` }}</span>
              <span class="admin-row__sub">{{ link.linkType === 'DRUG' ? '药品' : '成分' }} · {{ link.linkType }} #{{ link.entityId }}</span>
            </span>
            <span>
              <span class="admin-row__main">{{ link.sourceName || `来源 #${link.sourceId}` }}</span>
              <span class="admin-row__sub">{{ link.sourceType || '—' }}</span>
            </span>
            <span class="admin-row__sub">{{ link.sourceItemRef || '—' }}</span>
            <span class="admin-row__mono">{{ link.isPrimary === 1 ? '是' : '否' }}</span>
            <span class="tag" :class="verifiedTagClass(link.verifiedStatus)">{{ verifiedLabel(link.verifiedStatus) }}</span>
            <span class="admin-row__sub mono">{{ formatDateTime(link.verifiedAt) }}</span>
          </div>
        </div>
        <div class="admin-pager">
          <button class="btn btn--ghost btn--sm" :disabled="sourceLinksLoading || sourcePage <= 1" @click="goSourcePage(sourcePage - 1)">上一页</button>
          <span class="admin-pager__info">{{ sourcePage }} / {{ sourcePages }}</span>
          <button class="btn btn--ghost btn--sm" :disabled="sourceLinksLoading || sourcePage >= sourcePages" @click="goSourcePage(sourcePage + 1)">下一页</button>
        </div>
      </template>
    </template>

    <!-- 药品图片完整性 -->
    <template v-else-if="activeTab === 'images'">
      <div v-if="overview" class="gov-cards gov-cards--compact">
        <div class="gov-card">
          <p class="gov-card__label">药品总数</p>
          <p class="gov-card__value">{{ overview.images.drugTotal }}</p>
          <p class="gov-card__note">全部入库药品（含停用/无图）</p>
        </div>
        <div class="gov-card">
          <p class="gov-card__label">已配置图片</p>
          <p class="gov-card__value">{{ overview.images.withImage }}</p>
          <p class="gov-card__note">常见药品页仅展示带图药品</p>
        </div>
        <div class="gov-card gov-card--warn">
          <p class="gov-card__label">缺失图片</p>
          <p class="gov-card__value">{{ overview.images.missingImage }}</p>
          <p class="gov-card__note">image_url 为空</p>
        </div>
        <div class="gov-card gov-card--warn">
          <p class="gov-card__label">占位图</p>
          <p class="gov-card__value">{{ overview.images.placeholderImage }}</p>
          <p class="gov-card__note">含 placeholder 字样</p>
        </div>
      </div>

      <form class="admin-toolbar" @submit.prevent="applyImageFilter">
        <div class="field">
          <label class="field__label" for="gov-image-issue">问题类型</label>
          <select id="gov-image-issue" v-model="imageIssueType" class="input">
            <option value="ALL">全部问题</option>
            <option value="MISSING">缺失图片</option>
            <option value="PLACEHOLDER">占位图</option>
          </select>
        </div>
        <div class="admin-toolbar__spacer" />
        <router-link class="btn btn--ghost btn--sm" to="/admin/reference?tab=drugs">去药品管理补充图片 →</router-link>
        <button class="btn btn--sm" type="submit">筛选</button>
      </form>

      <div v-if="imageLoading" class="admin-empty">正在加载图片完整性问题…</div>
      <div v-else-if="imageError" class="admin-empty">{{ imageError }}</div>
      <div v-else-if="!imageIssues.length" class="admin-empty">没有符合条件的图片问题。</div>
      <template v-else>
        <p class="admin-note">共 {{ imageTotal }} 种药品存在图片问题 · 第 {{ imagePage }} / {{ imagePages }} 页</p>
        <div class="admin-table">
          <div class="admin-row admin-row--head" :style="imageGrid">
            <span>#</span>
            <span>药品</span>
            <span>状态</span>
            <span>问题类型</span>
            <span>当前 image_url</span>
          </div>
          <div v-for="item in imageIssues" :key="item.drugId" class="admin-row" :style="imageGrid">
            <span class="admin-row__mono">{{ item.drugId }}</span>
            <span>
              <span class="admin-row__main">{{ item.genericName }}</span>
              <span class="admin-row__sub">{{ item.brandName || '—' }}</span>
            </span>
            <span>
              <span class="tag" :class="item.drugStatus === 1 ? 'tag--ok' : 'tag--off'">{{ item.drugStatus === 1 ? '有效' : '停用' }}</span>
            </span>
            <span class="tag" :class="item.issueType === 'PLACEHOLDER' ? 'tag--pending' : 'tag--rejected'">
              {{ item.issueType === 'PLACEHOLDER' ? '占位图' : '缺失图片' }}
            </span>
            <span class="admin-row__sub">{{ item.imageUrl || '（空）' }}</span>
          </div>
        </div>
        <div class="admin-pager">
          <button class="btn btn--ghost btn--sm" :disabled="imageLoading || imagePage <= 1" @click="goImagePage(imagePage - 1)">上一页</button>
          <span class="admin-pager__info">{{ imagePage }} / {{ imagePages }}</span>
          <button class="btn btn--ghost btn--sm" :disabled="imageLoading || imagePage >= imagePages" @click="goImagePage(imagePage + 1)">下一页</button>
        </div>
      </template>
    </template>

    <!-- 审计日志 -->
    <template v-else-if="activeTab === 'audit'">
      <form class="admin-toolbar gov-audit-filter" @submit.prevent="applyAuditFilter">
        <div class="field">
          <label class="field__label" for="gov-audit-entity">实体类型</label>
          <select id="gov-audit-entity" v-model="auditFilter.entityType" class="input">
            <option value="">全部</option>
            <option value="RULE">RULE 规则</option>
            <option value="DRUG">DRUG 药品</option>
            <option value="INGREDIENT">INGREDIENT 成分</option>
            <option value="ALLERGEN">ALLERGEN 过敏原</option>
            <option value="SOURCE">SOURCE 来源</option>
            <option value="DRUG_SOURCE">DRUG_SOURCE 药品来源</option>
            <option value="INGREDIENT_SOURCE">INGREDIENT_SOURCE 成分来源</option>
            <option value="DRUG_ALIAS">DRUG_ALIAS 药品别名</option>
            <option value="INGREDIENT_ALIAS">INGREDIENT_ALIAS 成分别名</option>
            <option value="ALLERGEN_ALIAS">ALLERGEN_ALIAS 过敏原别名</option>
            <option value="DRUG_INGREDIENT">DRUG_INGREDIENT 药品成分</option>
            <option value="EXTERNAL_IMPORT">EXTERNAL_IMPORT 外部导入</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="gov-audit-op">操作类型</label>
          <select id="gov-audit-op" v-model="auditFilter.operationType" class="input">
            <option value="">全部</option>
            <option value="INSERT">INSERT 新增</option>
            <option value="UPDATE">UPDATE 更新</option>
            <option value="REVIEW">REVIEW 审核</option>
            <option value="REVERT">REVERT 回滚</option>
            <option value="DELETE">DELETE 删除</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="gov-audit-entity-id">实体 ID</label>
          <input id="gov-audit-entity-id" v-model.trim="auditFilter.entityId" class="input" type="number" min="1" placeholder="可选" />
        </div>
        <div class="field">
          <label class="field__label" for="gov-audit-keyword">关键词</label>
          <input id="gov-audit-keyword" v-model.trim="auditFilter.keyword" class="input" type="search" placeholder="原因 / 快照内容" />
        </div>
        <div class="field">
          <label class="field__label" for="gov-audit-from">开始日期</label>
          <input id="gov-audit-from" v-model="auditFilter.from" class="input" type="date" />
        </div>
        <div class="field">
          <label class="field__label" for="gov-audit-to">结束日期</label>
          <input id="gov-audit-to" v-model="auditFilter.to" class="input" type="date" />
        </div>
        <div class="admin-toolbar__spacer" />
        <button class="btn btn--ghost btn--sm" type="button" :disabled="auditLoading" @click="resetAuditFilter">重置</button>
        <button class="btn btn--ghost btn--sm" type="button" :disabled="auditExporting" @click="exportAudits">
          {{ auditExporting ? '导出中…' : '导出 CSV' }}
        </button>
        <button class="btn btn--sm" type="submit">检索</button>
      </form>

      <div v-if="auditLoading" class="admin-empty">正在检索审计日志…</div>
      <div v-else-if="auditError" class="admin-empty">{{ auditError }}</div>
      <div v-else-if="!auditRows.length" class="admin-empty">没有符合条件的审计记录。</div>
      <template v-else>
        <p class="admin-note">共 {{ auditTotal }} 条 · 第 {{ auditPage }} / {{ auditPages }} 页（按时间倒序）</p>
        <div class="admin-table">
          <div class="admin-row admin-row--head" :style="auditGrid">
            <span>#</span>
            <span>时间 / 操作人</span>
            <span>实体</span>
            <span>操作</span>
            <span>变更原因</span>
            <span>快照</span>
          </div>
          <div v-for="log in auditRows" :key="log.auditId" class="admin-row" :style="auditGrid">
            <span class="admin-row__mono">{{ log.auditId }}</span>
            <span>
              <span class="admin-row__sub mono">{{ formatDateTime(log.createdAt) }}</span>
              <span class="admin-row__sub">{{ log.operatorName || `管理员#${log.operatorUserId}` }}</span>
            </span>
            <span>
              <span class="admin-row__main">{{ log.entityType }}</span>
              <span class="admin-row__sub">#{{ log.entityId }}</span>
            </span>
            <span>
              <span class="tag" :class="operationTagClass(log.operationType)">{{ operationLabel(log.operationType) }}</span>
            </span>
            <span class="admin-row__sub">{{ log.changeReason || '—' }}</span>
            <span class="admin-row__actions">
              <button class="btn btn--ghost btn--xs" type="button" @click="openAuditDetail(log)">查看快照</button>
            </span>
          </div>
        </div>
        <div class="admin-pager">
          <button class="btn btn--ghost btn--sm" :disabled="auditLoading || auditPage <= 1" @click="goAuditPage(auditPage - 1)">上一页</button>
          <span class="admin-pager__info">{{ auditPage }} / {{ auditPages }}</span>
          <button class="btn btn--ghost btn--sm" :disabled="auditLoading || auditPage >= auditPages" @click="goAuditPage(auditPage + 1)">下一页</button>
        </div>
      </template>
    </template>

    <!-- 错误明细对话框 -->
    <AdminDialog v-model="errorDialogOpen" :title="`导入错误明细 · 批次 #${errorBatch?.batchId || ''}`" eyebrow="Import Errors" width="820px">
      <div v-if="errorLoading" class="admin-empty">正在读取错误明细…</div>
      <div v-else-if="!errorRows.length" class="admin-empty">该批次没有错误记录。</div>
      <div v-else class="admin-table">
        <div class="admin-row admin-row--head" :style="errorGrid">
          <span>行号</span>
          <span>字段</span>
          <span>错误码</span>
          <span>说明</span>
          <span>级别</span>
        </div>
        <div v-for="(err, idx) in errorRows" :key="idx" class="admin-row" :style="errorGrid">
          <span class="admin-row__mono">{{ err.rowNo }}</span>
          <span class="admin-row__mono">{{ err.columnName || '—' }}</span>
          <span class="admin-row__mono">{{ err.errorCode }}</span>
          <span class="admin-row__sub">{{ err.errorMessage }}</span>
          <span class="tag" :class="err.severity === 'ERROR' ? 'tag--rejected' : 'tag--pending'">{{ err.severity }}</span>
        </div>
      </div>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="errorDialogOpen = false">关闭</button>
        <button v-if="errorBatch?.failedRows > 0" class="btn btn--primary btn--sm" type="button" @click="downloadErrors(errorBatch)">
          下载错误 CSV
        </button>
      </template>
    </AdminDialog>

    <!-- 审计快照对话框 -->
    <AdminDialog v-model="auditDetailOpen" :title="`审计快照 · #${auditDetail?.auditId || ''}`" eyebrow="Audit Snapshot" width="820px">
      <template v-if="auditDetail">
        <div class="gov-audit-meta">
          <span><b>操作：</b>{{ operationLabel(auditDetail.operationType) }} · {{ auditDetail.entityType }} #{{ auditDetail.entityId }}</span>
          <span><b>操作人：</b>{{ auditDetail.operatorName || `管理员#${auditDetail.operatorUserId}` }}</span>
          <span><b>时间：</b>{{ formatDateTime(auditDetail.createdAt) }}</span>
          <span v-if="auditDetail.changeReason"><b>原因：</b>{{ auditDetail.changeReason }}</span>
        </div>
        <div class="gov-json-grid">
          <div>
            <p class="gov-json-cap mono">BEFORE</p>
            <pre class="gov-json">{{ prettyJson(auditDetail.beforeData) }}</pre>
          </div>
          <div>
            <p class="gov-json-cap mono">AFTER</p>
            <pre class="gov-json">{{ prettyJson(auditDetail.afterData) }}</pre>
          </div>
        </div>
      </template>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="auditDetailOpen = false">关闭</button>
      </template>
    </AdminDialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminDialog from '../../components/AdminDialog.vue'
import {
  adminDownloadImportErrors,
  adminExportAuditLogs,
  adminGetGovernanceOverview,
  adminGetImportBatch,
  adminImportKnowledge,
  adminListAuditLogs,
  adminListGovernanceSourceLinks,
  adminListImageIssues,
  adminListImportBatches,
  adminRetryImportBatch
} from '../../api'
import { downloadTextFile } from '../../utils/care'
import { formatDateTime } from '../../utils/format'

const tabs = [
  { key: 'overview', label: '规则覆盖与总览' },
  { key: 'imports', label: '导入批次队列' },
  { key: 'sources', label: '来源核验看板' },
  { key: 'images', label: '药品图片完整性' },
  { key: 'audit', label: '审计日志' }
]
const activeTab = ref('overview')

// ---------------- 总览 ----------------
const overview = ref(null)
const overviewLoading = ref(false)
const overviewError = ref('')

async function loadOverview() {
  overviewLoading.value = true
  overviewError.value = ''
  try {
    overview.value = await adminGetGovernanceOverview()
  } catch (e) {
    overviewError.value = e?.response?.data?.message || '治理总览加载失败'
  } finally {
    overviewLoading.value = false
  }
}

// ---------------- 导入批次 ----------------
const fileInput = ref(null)
const selectedFile = ref(null)
const uploadType = ref('GRAPH')
const uploading = ref(false)
const batches = ref([])
const batchTotal = ref(0)
const batchPage = ref(1)
const batchSize = 20
const batchStatus = ref('')
const batchType = ref('')
const batchApplied = ref({ status: '', type: '' })
const batchesLoading = ref(false)
const batchesError = ref('')
const retryingId = ref(null)
const batchPages = computed(() => Math.max(1, Math.ceil(batchTotal.value / batchSize)))

function onFileChange(event) {
  selectedFile.value = event.target.files?.[0] || null
}

async function uploadImport() {
  if (!selectedFile.value) {
    ElMessage.warning('请先选择要导入的文件')
    return
  }
  uploading.value = true
  try {
    const res = await adminImportKnowledge(selectedFile.value, uploadType.value)
    ElMessage.success(
      `导入完成：${batchStatusLabel(res?.status)}（成功 ${res?.successRows ?? 0} 行，失败 ${res?.failedRows ?? 0} 行）`
    )
    selectedFile.value = null
    if (fileInput.value) fileInput.value.value = ''
    await Promise.all([loadBatches(1), loadOverview()])
  } catch {
    /* 错误提示由拦截器统一处理 */
  } finally {
    uploading.value = false
  }
}

async function loadBatches(page = batchPage.value) {
  batchesLoading.value = true
  batchesError.value = ''
  try {
    const params = { page, size: batchSize }
    if (batchApplied.value.status) params.status = batchApplied.value.status
    if (batchApplied.value.type) params.type = batchApplied.value.type
    const data = await adminListImportBatches(params)
    batches.value = data?.items || []
    batchTotal.value = data?.total ?? 0
    batchPage.value = page
  } catch (e) {
    batchesError.value = e?.response?.data?.message || '导入批次加载失败'
    batches.value = []
    batchTotal.value = 0
  } finally {
    batchesLoading.value = false
  }
}

function applyBatchFilter() {
  batchApplied.value = { status: batchStatus.value, type: batchType.value }
  loadBatches(1)
}

function resetBatchFilter() {
  batchStatus.value = ''
  batchType.value = ''
  applyBatchFilter()
}

function goBatchPage(target) {
  if (batchesLoading.value || target < 1 || target > batchPages.value || target === batchPage.value) return
  loadBatches(target)
}

async function retryBatch(batch) {
  try {
    await ElMessageBox.confirm(
      `将使用批次 #${batch.batchId} 保留的原始文件重新校验并导入，生成新批次；确认重试？`,
      '重试导入',
      { type: 'warning', confirmButtonText: '重试', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  retryingId.value = batch.batchId
  try {
    const res = await adminRetryImportBatch(batch.batchId)
    ElMessage.success(`重试完成：${batchStatusLabel(res?.status)}（新批次 #${res?.batchId}）`)
    await Promise.all([loadBatches(1), loadOverview()])
  } catch {
    /* 错误提示由拦截器统一处理 */
  } finally {
    retryingId.value = null
  }
}

const errorDialogOpen = ref(false)
const errorBatch = ref(null)
const errorRows = ref([])
const errorLoading = ref(false)

async function openErrors(batch) {
  errorBatch.value = batch
  errorRows.value = []
  errorDialogOpen.value = true
  errorLoading.value = true
  try {
    const detail = await adminGetImportBatch(batch.batchId)
    errorRows.value = detail?.errors || []
  } catch {
    errorRows.value = []
  } finally {
    errorLoading.value = false
  }
}

async function downloadErrors(batch) {
  if (!batch) return
  try {
    const content = await adminDownloadImportErrors(batch.batchId)
    downloadTextFile(`knowledge-import-${batch.batchId}-errors.csv`, String(content || ''), 'text/csv;charset=utf-8')
    ElMessage.success('错误明细已下载')
  } catch {
    /* 错误提示由拦截器统一处理 */
  }
}

// ---------------- 来源核验 ----------------
const sourceLinkType = ref('')
const sourceVerifiedStatus = ref('PENDING')
const sourceLinks = ref([])
const sourceLinksTotal = ref(0)
const sourcePage = ref(1)
const sourceSize = 20
const sourceApplied = ref({ linkType: '', verifiedStatus: 'PENDING' })
const sourceLinksLoading = ref(false)
const sourceLinksError = ref('')
const sourcePages = computed(() => Math.max(1, Math.ceil(sourceLinksTotal.value / sourceSize)))

async function loadSourceLinks(page = sourcePage.value) {
  sourceLinksLoading.value = true
  sourceLinksError.value = ''
  try {
    const params = { page, size: sourceSize }
    if (sourceApplied.value.linkType) params.linkType = sourceApplied.value.linkType
    if (sourceApplied.value.verifiedStatus) params.verifiedStatus = sourceApplied.value.verifiedStatus
    const data = await adminListGovernanceSourceLinks(params)
    sourceLinks.value = data?.items || []
    sourceLinksTotal.value = data?.total ?? 0
    sourcePage.value = page
  } catch (e) {
    sourceLinksError.value = e?.response?.data?.message || '来源关联加载失败'
    sourceLinks.value = []
    sourceLinksTotal.value = 0
  } finally {
    sourceLinksLoading.value = false
  }
}

function applySourceFilter() {
  sourceApplied.value = {
    linkType: sourceLinkType.value,
    verifiedStatus: sourceVerifiedStatus.value
  }
  loadSourceLinks(1)
}

function goSourcePage(target) {
  if (sourceLinksLoading.value || target < 1 || target > sourcePages.value || target === sourcePage.value) return
  loadSourceLinks(target)
}

// ---------------- 图片完整性 ----------------
const imageIssueType = ref('ALL')
const imageIssues = ref([])
const imageTotal = ref(0)
const imagePage = ref(1)
const imageSize = 20
const imageApplied = ref('ALL')
const imageLoading = ref(false)
const imageError = ref('')
const imagePages = computed(() => Math.max(1, Math.ceil(imageTotal.value / imageSize)))

async function loadImageIssues(page = imagePage.value) {
  imageLoading.value = true
  imageError.value = ''
  try {
    const data = await adminListImageIssues({ issueType: imageApplied.value, page, size: imageSize })
    imageIssues.value = data?.items || []
    imageTotal.value = data?.total ?? 0
    imagePage.value = page
  } catch (e) {
    imageError.value = e?.response?.data?.message || '图片问题列表加载失败'
    imageIssues.value = []
    imageTotal.value = 0
  } finally {
    imageLoading.value = false
  }
}

function applyImageFilter() {
  imageApplied.value = imageIssueType.value
  loadImageIssues(1)
}

function goImagePage(target) {
  if (imageLoading.value || target < 1 || target > imagePages.value || target === imagePage.value) return
  loadImageIssues(target)
}

// ---------------- 审计日志 ----------------
const auditRows = ref([])
const auditTotal = ref(0)
const auditPage = ref(1)
const auditSize = 20
const auditLoading = ref(false)
const auditError = ref('')
const auditExporting = ref(false)
const auditFilter = reactive({
  entityType: '',
  operationType: '',
  entityId: '',
  keyword: '',
  from: '',
  to: ''
})
const auditApplied = ref({ entityType: '', operationType: '', entityId: '', keyword: '', from: '', to: '' })
const auditPages = computed(() => Math.max(1, Math.ceil(auditTotal.value / auditSize)))

function auditParams(includePaging = true) {
  const params = {}
  const applied = auditApplied.value
  if (applied.entityType) params.entityType = applied.entityType
  if (applied.operationType) params.operationType = applied.operationType
  if (applied.entityId) params.entityId = Number(applied.entityId)
  if (applied.keyword) params.keyword = applied.keyword
  if (applied.from) params.from = applied.from
  if (applied.to) params.to = applied.to
  if (includePaging) {
    params.page = auditPage.value
    params.size = auditSize
  }
  return params
}

async function loadAudits(page = auditPage.value) {
  auditLoading.value = true
  auditError.value = ''
  auditPage.value = page
  try {
    const data = await adminListAuditLogs(auditParams(true))
    auditRows.value = data?.items || []
    auditTotal.value = data?.total ?? 0
  } catch (e) {
    auditError.value = e?.response?.data?.message || '审计日志加载失败'
    auditRows.value = []
    auditTotal.value = 0
  } finally {
    auditLoading.value = false
  }
}

function applyAuditFilter() {
  auditApplied.value = { ...auditFilter }
  loadAudits(1)
}

function resetAuditFilter() {
  auditFilter.entityType = ''
  auditFilter.operationType = ''
  auditFilter.entityId = ''
  auditFilter.keyword = ''
  auditFilter.from = ''
  auditFilter.to = ''
  applyAuditFilter()
}

function goAuditPage(target) {
  if (auditLoading.value || target < 1 || target > auditPages.value || target === auditPage.value) return
  loadAudits(target)
}

async function exportAudits() {
  auditExporting.value = true
  try {
    const content = await adminExportAuditLogs(auditParams(false))
    downloadTextFile('knowledge-audit-logs.csv', String(content || ''), 'text/csv;charset=utf-8')
    ElMessage.success('审计日志已导出')
  } catch {
    /* 错误提示由拦截器统一处理 */
  } finally {
    auditExporting.value = false
  }
}

const auditDetailOpen = ref(false)
const auditDetail = ref(null)

function openAuditDetail(log) {
  auditDetail.value = log
  auditDetailOpen.value = true
}

function prettyJson(text) {
  if (!text) return '（无快照）'
  try {
    return JSON.stringify(JSON.parse(text), null, 2)
  } catch {
    return String(text)
  }
}

// ---------------- 标签/样式 ----------------
const BATCH_STATUS_LABEL = { RUNNING: '进行中', SUCCESS: '成功', PARTIAL: '部分成功', FAILED: '失败' }
const VERIFIED_LABEL = { VERIFIED: '已核验', PENDING: '待核验', REJECTED: '已驳回' }
const OPERATION_LABEL = { INSERT: '新增', UPDATE: '更新', REVIEW: '审核', REVERT: '回滚', DELETE: '删除' }

function batchStatusLabel(status) {
  return BATCH_STATUS_LABEL[status] || status || '—'
}

function batchStatusClass(status) {
  if (status === 'SUCCESS') return 'tag--ok'
  if (status === 'PARTIAL') return 'tag--pending'
  if (status === 'FAILED') return 'tag--rejected'
  return 'tag--off'
}

function verifiedLabel(status) {
  return VERIFIED_LABEL[status] || status || '—'
}

function verifiedTagClass(status) {
  if (status === 'VERIFIED') return 'tag--ok'
  if (status === 'REJECTED') return 'tag--rejected'
  return 'tag--pending'
}

function operationLabel(type) {
  return OPERATION_LABEL[type] || type || '—'
}

function operationTagClass(type) {
  if (type === 'REVIEW') return 'tag--ok'
  if (type === 'REVERT') return 'tag--pending'
  if (type === 'DELETE') return 'tag--rejected'
  return 'tag--pending'
}

const uncoveredGrid = {
  gridTemplateColumns: 'minmax(180px, 1.4fr) 90px 100px 80px minmax(180px, 1.4fr)'
}
const batchGrid = {
  gridTemplateColumns: '70px minmax(170px, 1.4fr) minmax(150px, 1.1fr) 140px 130px 190px'
}
const sourceGrid = {
  gridTemplateColumns: 'minmax(170px, 1.2fr) minmax(170px, 1.2fr) 140px 70px 90px 130px'
}
const imageGrid = {
  gridTemplateColumns: '50px minmax(180px, 1.3fr) 70px 100px minmax(190px, 1.6fr)'
}
const auditGrid = {
  gridTemplateColumns: '50px 150px 110px 80px minmax(160px, 1.4fr) 90px'
}
const errorGrid = {
  gridTemplateColumns: '60px 110px 150px minmax(200px, 1.6fr) 80px'
}

function switchTab(key) {
  if (activeTab.value === key) return
  activeTab.value = key
  if (key === 'overview') loadOverview()
  else if (key === 'imports') loadBatches(1)
  else if (key === 'sources') {
    if (!overview.value) loadOverview()
    loadSourceLinks(1)
  } else if (key === 'images') {
    if (!overview.value) loadOverview()
    loadImageIssues(1)
  } else if (key === 'audit') loadAudits(1)
}

onMounted(async () => {
  await loadOverview()
})
</script>

<style scoped>
.gov-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 16px 0 18px;
}

.gov-cards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
  gap: 10px;
  margin-bottom: 18px;
}

.gov-cards--compact {
  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
}

.gov-card {
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--card);
}

.gov-card--accent {
  border-color: var(--ink);
  box-shadow: 3px 3px 0 var(--line-2);
}

.gov-card--warn .gov-card__value {
  color: var(--red-deep);
}

.gov-card__label {
  margin: 0 0 6px;
  font-size: calc(11px * var(--fs-scale));
  letter-spacing: 0.05em;
  color: var(--ink-3);
}

.gov-card__value {
  margin: 0 0 6px;
  font-family: var(--f-mono);
  font-size: calc(1.55rem * var(--fs-scale));
  line-height: 1.1;
  color: var(--ink);
}

.gov-card__note {
  margin: 0;
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.6;
  color: var(--ink-3);
}

.gov-section {
  margin-bottom: 20px;
}

.gov-section__head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.gov-section__head h2 {
  margin: 0;
  font-size: calc(1.05rem * var(--fs-scale));
  font-weight: 600;
}

.gov-upload {
  padding: 14px 16px;
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--card);
}

.gov-upload__row {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px;
}

.gov-upload__row .field {
  min-width: 200px;
}

.gov-timeline {
  display: grid;
  gap: 0;
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--card);
}

.gov-timeline__row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 9px 12px;
  border-bottom: 1px dashed var(--line);
  font-size: calc(12.5px * var(--fs-scale));
}

.gov-timeline__row:last-child {
  border-bottom: 0;
}

.gov-audit-filter {
  align-items: flex-end;
}

.gov-audit-meta {
  display: grid;
  gap: 4px;
  margin-bottom: 12px;
  font-size: calc(12.5px * var(--fs-scale));
  color: var(--ink-2);
}

.gov-json-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.gov-json-cap {
  margin: 0 0 4px;
  font-size: calc(10.5px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--ink-3);
}

.gov-json {
  margin: 0;
  padding: 10px;
  max-height: 320px;
  overflow: auto;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--paper);
  font-family: var(--f-mono);
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.55;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

@media (max-width: 760px) {
  .gov-json-grid {
    grid-template-columns: 1fr;
  }
}
</style>
