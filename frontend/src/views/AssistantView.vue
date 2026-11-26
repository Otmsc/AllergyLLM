<template>
  <div>
    <h2 class="page-title">AI 助手 · 小医仙</h2>
    <p class="page-desc">负责把规则结果解释成易懂的话，不参与风险判定，也不给出具体用药剂量。</p>

    <div class="section-card">
      <div class="ai-panel">
        <img src="/ai-assistant.png" alt="AI 助手小医仙" style="width: 120px; height: 120px" />
        <div style="flex: 1">
          <div style="font-weight: 700; font-size: 16px; margin-bottom: 6px">小医仙能做什么</div>
          <ul class="sub" style="margin: 0; padding-left: 18px">
            <li>用通俗语言解释本次筛查命中的成分、过敏原与匹配依据。</li>
            <li>根据风险等级给出就医与用药沟通提醒。</li>
            <li>说明未命中规则、药品歧义、成分缺失等情况的含义。</li>
          </ul>
        </div>
      </div>
    </div>

    <div class="section-card">
      <div class="section-head"><h3>能力边界</h3></div>
      <el-alert type="warning" :closable="false" show-icon title="AI 不改变规则引擎给出的风险等级，也不会输出“安全”结论" />
      <ul class="sub" style="margin: 14px 0 0; padding-left: 18px">
        <li>风险等级只由知识库中 APPROVED 的规则计算，AI 仅做解释。</li>
        <li>AI 不提供具体药物剂量、替代用药或诊断建议。</li>
        <li>AI 服务异常时，筛查结果仍然完整可用，页面会展示降级提示。</li>
      </ul>
    </div>

    <div class="section-card">
      <div class="section-head"><h3>功能状态</h3></div>
      <el-timeline>
        <el-timeline-item timestamp="已上线" type="success">规则引擎筛查与结果页（阶段 3、4）</el-timeline-item>
        <el-timeline-item timestamp="计划中" type="primary">AI 辅助解释接口与对话式追问（阶段 5）</el-timeline-item>
        <el-timeline-item timestamp="计划中" type="info">管理端知识库审核与统计（阶段 6）</el-timeline-item>
      </el-timeline>
    </div>

    <div class="disclaimer">
      AI 解释仅供理解参考，不构成诊断或用药建议；如有疑问请咨询医生或药师。
    </div>
  </div>
</template>
