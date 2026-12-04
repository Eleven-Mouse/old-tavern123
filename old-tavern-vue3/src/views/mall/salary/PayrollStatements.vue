<template>
  <section class="payroll-page">
    <header class="payroll-heading">
      <div
        ><span class="payroll-eyebrow">薪酬报表</span
        ><h1>{{ paymentsOnly ? '发放记录' : '出杯与工资' }}</h1
        ><p>实际工时 × 时薪 ＋ 当晚最高档奖金，零杯照常计薪，月度不封顶。</p></div
      >
      <div class="heading-actions">
        <el-date-picker
          v-model="month"
          type="month"
          value-format="YYYY-MM"
          format="YYYY年MM月"
          :clearable="false"
          :disabled="busy"
          aria-label="选择营业月"
          @change="changeMonth"
        />
        <template v-if="!paymentsOnly">
          <el-button v-if="has('salary:report:query') && has('salary:report:export')" :disabled="busy || !workspaceLoaded" @click="exportMonth">导出本月工资</el-button>
        </template>
        <el-button
          v-if="!paymentsOnly && has('salary:statement:manage')"
          type="primary"
          size="large"
          :disabled="busy"
          @click="openGenerate"
          ><Icon icon="ep:plus" />生成工资单</el-button
        >
      </div>
    </header>
    <div class="payroll-metrics" v-loading="listLoading">
      <div class="metric-card"
        ><span class="metric-icon mint"><Icon icon="ep:wallet" /></span
        ><div
          ><span>已确认工资及奖励</span><strong>{{ money(summary.total) }}</strong></div
        ></div
      >
      <div class="metric-card"
        ><span class="metric-icon blue"><Icon icon="ep:document-checked" /></span
        ><div
          ><span>已登记发放</span><strong>{{ money(summary.paid) }}</strong></div
        ></div
      >
      <div class="metric-card"
        ><span class="metric-icon amber"><Icon icon="ep:clock" /></span
        ><div
          ><span>待登记发放</span><strong>{{ money(summary.remaining) }}</strong></div
        ></div
      >
      <div class="metric-card"
        ><span class="metric-icon rose"><Icon icon="ep:user" /></span
        ><div
          ><span>待处理工资单</span><strong>{{ summary.pending }}<small>份</small></strong></div
        ></div
      >
    </div>
    <p v-if="!paymentsOnly" class="summary-note">实际出杯按本营业月出品流水统计，不受工资启用时间影响；计薪杯数按工资生效范围统计。金额按工资单汇总，补录后需重新核算才能更新工资。</p>
    <p class="summary-note"
      >概览仅统计已确认金额，草稿金额为预计；社媒奖励单独列项。未生成不代表零元工资，发放登记不代表自动核验到账。{{
        summary.overpaid ? `另有 ${summary.overpaid} 个员工期间存在超额登记，需人工核对。` : ''
      }}</p
    >
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <el-alert v-if="rosterWarning" :title="rosterWarning" type="warning" :closable="false" />
    <el-alert v-if="factsWarning" :title="factsWarning" type="warning" :closable="false" />
    <el-alert v-if="productionWarning" :title="productionWarning" type="warning" :closable="false" />
    <div v-if="pendingPayment" class="payroll-notice notice-warning"
      ><Icon icon="ep:warning-filled" /><span class="notice-text"
        >上次发放登记结果待核对，请先处理原请求。</span
      ><el-button link :disabled="busy" @click="open(pendingPayment.statementId)"
        >查看原工资单</el-button
      ><el-button
        v-if="has('salary:payment:manage')"
        link
        :disabled="busy"
        @click="resolvePendingPayment"
        >查验登记结果</el-button
      ></div
    >
    <button
      v-else-if="summary.pending && !paymentsOnly"
      class="payroll-notice notice-warning notice-button"
      :disabled="busy"
      @click="showTodo"
      ><Icon icon="ep:warning-filled" /><span class="notice-text"
        >{{ summary.pending }} 份工资单待核对、审核或处理异议</span
      ><b>查看待办 →</b></button
    >
    <div class="payroll-list">
      <div class="payroll-toolbar">
        <el-tabs v-model="filter" class="payroll-tabs" @tab-change="page = 1"
          ><el-tab-pane v-for="tab in tabs" :key="`${tab.name}:${tab.count}`" :name="tab.name"
            ><template #label
              >{{ tab.label }}<span class="tab-count">{{ tab.count }}</span></template
            ></el-tab-pane
          ></el-tabs
        >
        <div class="list-filters"
          ><el-input
            v-model="keyword"
            clearable
            placeholder="搜索员工姓名"
            aria-label="搜索员工姓名"
            @input="page = 1"
            ><template #prefix><Icon icon="ep:search" /></template></el-input
          ><el-select v-if="paymentsOnly" v-model="paymentFilter" aria-label="发放进度" @change="page = 1"
            ><el-option label="全部发放进度" value="all" /><el-option
              v-for="key in ['unpaid', 'partial', 'paid', 'review']"
              :key="key"
              :label="paymentLabels[key]"
              :value="key" /></el-select
          ><el-tooltip content="刷新工资单"
            ><el-button circle :loading="busy" aria-label="刷新工资单" @click="load"
              ><Icon icon="ep:refresh" /></el-button></el-tooltip
        ></div>
      </div>
      <el-table
        :data="pagedRows"
        v-loading="listLoading"
        row-key="rowKey"
        :row-class-name="tableRowClass"
        @row-click="openRow"
      >
        <el-table-column label="员工" min-width="170"
          ><template #default="{ row }"
            ><div class="employee-cell"
              ><span class="employee-avatar">{{ row.employeeName.slice(0, 1) }}</span
              ><div
                ><strong>{{ row.employeeName }}</strong
                ><small
                  >{{ row.month }} ·
                  {{ row.status === 'UNGENERATED' ? '尚未生成工资单' : paymentsOnly ? `第${row.revision}版` : '月度汇总（含补差）' }}</small
                ></div
              ></div
            ></template
          ></el-table-column
        >
        <el-table-column v-if="!paymentsOnly" label="确认工时" width="110" align="right"><template #default="{ row }">{{ monthlyFact(row.employeeId)?.workedHours ?? '—' }}<small v-if="monthlyFact(row.employeeId)?.pendingRecords || monthlyFact(row.employeeId)?.missingAttendanceDays" class="issue-count">待补出勤资料</small></template></el-table-column>
        <el-table-column v-if="!paymentsOnly" label="实际出杯" width="120" align="right"><template #default="{ row }">{{ actualProduction(row.employeeId)?.cupCount ?? '—' }}<el-button v-if="productionRows && has('order:production-cups:query')" link :type="actualProduction(row.employeeId)?.pendingQuantity ? 'danger' : 'primary'" @click.stop="reviewEmployee = { id: row.employeeId, name: row.employeeName }">{{ actualProduction(row.employeeId)?.pendingQuantity ? `${actualProduction(row.employeeId)?.pendingQuantity}份待核对` : '出杯明细' }}</el-button></template></el-table-column>
        <el-table-column v-if="!paymentsOnly" label="计薪杯数" width="100" align="right"><template #default="{ row }">{{ monthlyFact(row.employeeId)?.cupCount ?? '—' }}</template></el-table-column>
        <el-table-column label="基础工资" min-width="120" align="right"
          ><template #default="{ row }">{{ displayAmount(row.baseAmount) }}</template></el-table-column
        >
        <el-table-column label="阶梯奖金" min-width="115" align="right"
          ><template #default="{ row }">{{ displayAmount(row.tierAmount) }}</template></el-table-column
        >
        <el-table-column label="社媒奖励" min-width="110" align="right"
          ><template #default="{ row }">{{ displayAmount(row.rewardAmount) }}</template></el-table-column
        >
        <el-table-column label="工资与奖励合计" min-width="140" align="right"
          ><template #default="{ row }"
            ><strong class="row-total">{{ displayAmount(row.totalAmount) }}</strong></template
          ></el-table-column
        >
        <el-table-column label="核算状态" width="115"
          ><template #default="{ row }"
            ><el-tag
              :type="
                row.status === 'FROZEN' ? 'success' : ['DRAFT', 'UNGENERATED'].includes(row.status) ? 'info' : 'warning'
              "
              effect="light"
              >{{ stageLabels[stage(row)] }}</el-tag
            ><small v-if="row.openIssues" class="issue-count"
              >{{ row.openIssues }}条待处理异议</small
            ></template
          ></el-table-column
        >
        <el-table-column v-if="paymentsOnly" label="发放进度" width="110"
          ><template #default="{ row }"
            ><el-tag :type="paymentTag(row)" effect="light">{{
              paymentLabels[paymentState(row)]
            }}</el-tag></template
          ></el-table-column
        >
        <el-table-column label="" width="72" fixed="right"
          ><template #default="{ row }"
            ><el-button v-if="row.id != null" link type="primary" :disabled="busy" @click.stop="open(row.id)"
              >详情</el-button
            ><el-button v-else-if="has('salary:statement:manage')" link type="primary" :disabled="busy" @click.stop="openRow(row)">生成</el-button></template
          ></el-table-column
        >
        <template #empty
          ><el-empty
            :description="
              error
                ? '暂时无法读取，请刷新重试'
                : keyword || filter !== 'all' || paymentFilter !== 'all'
                  ? '当前筛选下没有工资单'
                  : '本月暂无工资单，确认出勤后可生成'
            "
            :image-size="85"
        /></template>
      </el-table>
      <footer class="list-footer"
        ><el-button link type="primary" @click="rulesVisible = true"
          >查看计薪规则<Icon icon="ep:arrow-right" /></el-button
        ><el-pagination
          v-model:current-page="page"
          :page-size="10"
          :total="filteredRows.length"
          layout="total, prev, pager, next"
          small
      /></footer>
    </div>

    <el-drawer
      v-model="visible"
      class="payroll-drawer"
      modal-class="payroll-overlay"
      size="min(880px, 100vw)"
      :before-close="beforeClose"
      @closed="closeDetail"
    >
      <template #header
        ><div
          ><h2>员工工资明细</h2
          ><p>{{
            selected
              ? `${selected.statement.month} · 第${selected.statement.revision}版${selected.statement.revision > 1 ? '补差' : ''}`
              : '正在读取…'
          }}</p></div
        ></template
      >
      <div v-if="selected" class="payroll-detail">
        <div class="mb-16px">
          <el-button v-for="row in employeeStatements" :key="row.id" :type="row.id === selected.statement.id ? 'primary' : 'default'" :disabled="busy" @click="open(row.id)">第{{ row.revision }}版{{ row.revision > 1 ? '补差' : '' }} · {{ stageLabels[stage(row)] }}{{ row.openIssues ? ' · 待处理异议' : '' }}</el-button>
          <el-button v-if="has('salary:statement:manage')" :disabled="busy" @click="employeeId = selected.statement.employeeId; openGenerate()">重新核算 / 补差</el-button>
        </div>
        <el-alert v-if="error" :title="error" type="error" :closable="false" />
        <div class="detail-employee"
          ><span class="employee-avatar large">{{
            selected.statement.employeeName.slice(0, 1)
          }}</span
          ><strong>{{ selected.statement.employeeName }}</strong
          ><el-tag :type="selected.statement.status === 'FROZEN' ? 'success' : 'warning'">{{
            stageLabels[detailStage]
          }}</el-tag></div
        >
        <el-steps :active="step" finish-status="success" align-center
          ><el-step title="生成" /><el-step title="核对" /><el-step title="确认" /><el-step
            title="发放登记"
        /></el-steps>
        <div class="detail-amount"
          ><span>本单应结算{{ selected.statement.revision > 1 ? '（补差）' : '' }}</span
          ><strong>{{ money(selected.statement.totalAmount) }}</strong
          ><div class="detail-amount-split"
            ><div
              ><span>本单已登记发放</span><b>{{ money(selected.paidAmount) }}</b></div
            ><div
              ><span>本单剩余待登记</span><b>{{ money(statementRemaining) }}</b></div
            ></div
          ></div
        >
        <p class="detail-hint"
          >该员工本营业月累计待发：{{ money(selected.periodOutstanding)
          }}{{
            selected.periodOutstanding < 0 ? '（存在超额登记，需人工核对）' : ''
          }}。发放登记需同时核对本单与本月余额。</p
        >
        <dl class="amount-breakdown"
          ><div
            ><dt>工时工资{{ selected.statement.revision > 1 ? '补差' : '' }}</dt
            ><dd>{{ money(selected.statement.baseAmount) }}</dd></div
          ><div
            ><dt>阶梯奖金{{ selected.statement.revision > 1 ? '补差' : '' }}</dt
            ><dd>{{ money(selected.statement.tierAmount) }}</dd></div
          ><div
            ><dt>活动奖励</dt><dd>{{ money(selected.statement.rewardAmount) }}</dd></div
          ></dl
        >
        <el-collapse class="mb-16px"><el-collapse-item title="查看实际上下班与时薪" name="attendance">
          <el-table :data="snapshot.attendance || []" size="small"><el-table-column label="实际上班" min-width="170"><template #default="{ row }">{{ displayTime(row.startTime) }}</template></el-table-column><el-table-column label="实际下班" min-width="170"><template #default="{ row }">{{ displayTime(row.endTime) }}</template></el-table-column><el-table-column prop="hourlyRate" label="时薪（元）" width="110" /></el-table>
        </el-collapse-item></el-collapse>
        <el-tabs v-model="detailTab" class="detail-tabs">
          <el-tab-pane label="核算明细" name="daily"
            ><el-table :data="snapshot.daily || []" size="small"
              ><el-table-column prop="statDate" label="营业日" min-width="105" /><el-table-column
                prop="workedHours"
                label="工时"
                width="70"
              /><el-table-column prop="cupCount" label="杯数" width="65" /><el-table-column
                label="工资"
                min-width="100"
                align="right"
                ><template #default="{ row }">{{
                  money(row.baseAmount)
                }}</template></el-table-column
              ><el-table-column label="奖金" min-width="95" align="right"
                ><template #default="{ row }">{{
                  money(row.tierAmount)
                }}</template></el-table-column
              ><el-table-column label="当晚合计" min-width="100" align="right"><template #default="{ row }">{{ displayAmount(row.totalAmount) }}</template></el-table-column></el-table
            ><p class="detail-hint"
              >来源截止营业日：{{
                snapshot.cutoff || '—'
              }}。按06:00切分营业日，零出杯正常计工时工资。{{
                snapshot.previousStatements?.length
                  ? `已扣除此前${snapshot.previousStatements.length}张已确认工资单金额，本单只结算差额。`
                  : ''
              }}</p
            ></el-tab-pane
          >
          <el-tab-pane label="出品记录" name="production"
            ><el-table :data="snapshot.production || []" size="small"
              ><el-table-column
                prop="businessDate"
                label="营业日"
                min-width="110" /><el-table-column
                prop="orderId"
                label="订单编号" /><el-table-column
                prop="itemId"
                label="明细编号" /><el-table-column
                prop="quantity"
                label="完成数量" /><el-table-column
                prop="unitName"
                label="单位"
                width="60" /></el-table
          ></el-tab-pane>
          <el-tab-pane label="社媒奖励" name="rewards"
            ><el-table :data="snapshot.rewards || []" size="small"
              ><el-table-column
                prop="businessDate"
                label="发生营业日"
                min-width="110"
              /><el-table-column
                prop="activityTitle"
                label="活动"
                min-width="130"
              /><el-table-column label="审核通过奖励" min-width="120" align="right"
                ><template #default="{ row }">{{
                  money(row.rewardAmount)
                }}</template></el-table-column
              ></el-table
            ><p class="detail-hint"
              >按提交时奖励标准计奖，仅纳入审核通过且尚未结算的奖励。</p
            ></el-tab-pane
          >
          <el-tab-pane label="操作记录" name="history"
            ><div v-for="entry in selected.entries" :key="entry.id" class="history-entry"
              ><span class="history-dot"></span
              ><div
                ><strong>{{ actions[entry.action] || entry.action }}</strong
                ><p>{{ entry.reason }}</p
                ><small
                  >{{ employeeName(entry.operatorId) }} · {{ displayTime(entry.createTime) }}</small
                ><p v-if="entry.amount != null"
                  >{{ money(entry.amount) }} · {{ entry.paidDate || '' }} ·
                  {{ entry.reference || '' }}</p
                ><el-button
                  v-if="
                    entry.action === 'ISSUE' &&
                    !resolved(entry.id) &&
                    has('salary:statement:approve')
                  "
                  link
                  type="primary"
                  :disabled="busy"
                  @click="prepareAction(`issues/${entry.id}/resolve`, '记录异议处理结果')"
                  >处理异议</el-button
                ><el-button
                  v-if="
                    entry.action === 'PAY' && !resolved(entry.id) && has('salary:payment:manage')
                  "
                  link
                  type="danger"
                  :disabled="busy"
                  @click="prepareAction(`reverse/${entry.id}`, '冲正误登记')"
                  >冲正误登记</el-button
                ></div
              ></div
            ></el-tab-pane
          >
        </el-tabs>
        <div v-if="selected.openIssues" class="payroll-notice notice-warning"
          ><Icon icon="ep:warning-filled" /><span class="notice-text"
            >{{ selected.openIssues }}条异议尚未处理</span
          ><el-button link @click="detailTab = 'history'">查看异议</el-button></div
        >
        <div v-if="recentPayment" class="recent-payment"
          ><h3>最近发放记录</h3
          ><span
            >{{ recentPayment.paidDate }}<el-tag type="success" size="small">已登记</el-tag
            ><b>{{ money(recentPayment.amount!) }}</b></span
          ><p>{{ recentPayment.reference }}</p></div
        >
      </div>
      <el-skeleton v-else :rows="8" animated />
      <template #footer
        ><div class="drawer-footer"
          ><small>请核对实际支付后登记</small
          ><div
            ><el-button :disabled="busy" @click="visible = false">关闭</el-button
            ><template v-if="selected"
              ><el-button
                v-if="selected.statement.status === 'DRAFT' && has('salary:statement:manage')"
                type="primary"
                :disabled="busy"
                @click="prepareAction('submit', '提交员工核对')"
                >提交核对</el-button
              ><el-button
                v-if="selected.statement.status === 'REVIEW' && has('salary:statement:manage')"
                :disabled="busy"
                @click="prepareAction('return', '退回工资草稿')"
                >退回</el-button
              ><el-button
                v-if="selected.statement.status === 'REVIEW' && has('salary:statement:approve')"
                type="primary"
                :disabled="busy || selected.openIssues > 0"
                @click="prepareAction('approve', '审核确认工资单')"
                >审核确认</el-button
              ><el-button v-if="canPay" type="primary" :disabled="busy" @click="openPayment">{{
                pendingPayment ? '继续核对原登记' : '登记实际发放'
              }}</el-button></template
            ></div
          ></div
        ></template
      >
    </el-drawer>

    <el-dialog
      v-model="generateVisible"
      title="生成工资单"
      width="min(460px, 94vw)"
      :close-on-click-modal="false"
      :before-close="beforeClose"
    >
      <el-form label-position="top" @submit.prevent="generate"
        ><el-form-item label="计薪员工" required
          ><el-select v-model="employeeId" filterable placeholder="选择员工" :disabled="busy"
            ><el-option
              v-for="u in employees"
              :key="u.id"
              :value="u.id"
              :label="u.nickname" /></el-select></el-form-item
        ><el-form-item label="核算营业月" required
          ><el-date-picker
            v-model="generateMonth"
            type="month"
            value-format="YYYY-MM"
            :disabled="busy" /></el-form-item></el-form
      ><p class="detail-hint"
        >仅核算已完整结束的营业日；已确认工资后再次生成时，只计算补差及未结算奖励。</p
      ><el-alert v-if="error" :title="error" type="error" :closable="false" /><template #footer
        ><el-button :disabled="busy" @click="generateVisible = false">取消</el-button
        ><el-button type="primary" :loading="busy" @click="generate"
          >生成 / 更新草稿</el-button
        ></template
      >
    </el-dialog>
    <el-dialog
      v-model="paymentVisible"
      title="登记实际发放"
      width="min(500px, 94vw)"
      :close-on-click-modal="false"
      :before-close="beforeClose"
    >
      <p v-if="selected" class="payment-context"
        >{{ selected.statement.employeeName }} · {{ selected.statement.month
        }}<strong>本次最多可登记 {{ money(maxPayment) }}</strong></p
      >
      <el-form label-position="top" @submit.prevent="pay"
        ><el-form-item label="实际发放金额（元）" required
          ><el-input-number
            v-model="payment.amount"
            :min="0.01"
            :max="Math.max(0.01, maxPayment)"
            :precision="2"
            :controls="false"
            :disabled="busy || !!pendingPayment" /></el-form-item
        ><el-form-item label="实际支付日期" required
          ><el-date-picker
            v-model="payment.paidDate"
            value-format="YYYY-MM-DD"
            :disabled-date="futureDate"
            :disabled="busy || !!pendingPayment" /></el-form-item
        ><el-form-item label="支付渠道及凭证编号" required
          ><el-input
            v-model="payment.reference"
            maxlength="200"
            placeholder="例如：银行转账，流水号…"
            :disabled="busy || !!pendingPayment" /></el-form-item
        ><el-form-item label="登记说明" required
          ><el-input
            v-model="reason"
            type="textarea"
            maxlength="500"
            :rows="2"
            placeholder="请填写实际发放情况"
            :disabled="busy || !!pendingPayment" /></el-form-item></el-form
      ><p class="detail-hint"
        >此操作只登记已发生的线下支付，不自动转账或核验到账。{{
          pendingPayment ? '将沿用原请求编号和参数。' : ''
        }}</p
      ><el-alert v-if="error" :title="error" type="error" :closable="false" /><template #footer
        ><el-button :disabled="busy" @click="paymentVisible = false">关闭</el-button
        ><el-button type="primary" :loading="busy" @click="pay">{{
          pendingPayment ? '核对原登记结果' : '确认登记'
        }}</el-button></template
      >
    </el-dialog>
    <el-dialog
      v-model="actionVisible"
      :title="actionTitle"
      width="min(460px, 94vw)"
      :close-on-click-modal="false"
      :before-close="beforeClose"
      ><p class="detail-hint">{{
        actionPath === 'approve'
          ? '审核后锁定金额与来源，后续修改通过补差处理。'
          : '本次操作将保留人员、时间及原因记录。'
      }}</p
      ><el-input
        v-model="reason"
        type="textarea"
        :rows="3"
        maxlength="500"
        placeholder="请填写操作原因或核对结论"
        :disabled="busy"
      /><el-alert v-if="error" :title="error" type="error" :closable="false" /><template #footer
        ><el-button :disabled="busy" @click="actionVisible = false">取消</el-button
        ><el-button type="primary" :loading="busy" @click="confirmAction">确认</el-button></template
      ></el-dialog
    >
    <el-dialog v-model="rulesVisible" title="计薪规则" width="min(560px, 94vw)"
      ><div class="payroll-rules"
        ><p><b>工时工资</b>实际确认工时 × 上班时有效时薪，零出杯正常计薪。</p
        ><p
          ><b>主调阶梯奖金</b>当晚30 / 60 / 100杯对应100 / 200 /
          300元，只取最高档，不叠加，月度不封顶。按员工已配置的主调资格计奖。</p
        ><p><b>营业日</b>当天06:00至次日06:00，跨分界工时按实际时长拆分。</p
        ><p
          ><b>活动奖励与补差</b
          >审核通过才计奖，同一奖励只结算一次。确认后新单仅结算差额，负数补差需人工核对。</p
        ><p><b>消费提成</b>归属消费和个人复购只统计业绩，提成规则未定，未计入工资。</p></div
      ></el-dialog
    >
    <ProductionReview v-if="reviewEmployee" :key="`${reviewEmployee.id}:${month}`" :employee-id="reviewEmployee.id" :employee-name="reviewEmployee.name" :month="month" @close="reviewEmployee = undefined" @corrected="load" />
  </section>
</template>

<script setup lang="ts">
import * as Api from '@/api/mall/order/payrollStatements'
import * as WorkApi from '@/api/mall/order/workPayroll'
import * as ProductionApi from '@/api/mall/order/productionStatistics'
import ProductionReview from './ProductionReview.vue'
import download from '@/utils/download'
import { getSimpleUserList, type UserVO } from '@/api/system/user'
import { useUserStore } from '@/store/modules/user'
import { cents, money, checked, stage, paymentState, summarize } from './payrollPresentation'
import { payrollEmployees, type PayrollDisplayRow } from './employeeRoster'
const props = withDefaults(defineProps<{ paymentsOnly?: boolean }>(), { paymentsOnly: false })
const user = useUserStore(),
  message = useMessage()
const has = (p: string) => user.getPermissions.some((v) => v === '*:*:*' || v === p)
const today = new Date()
if (today.getHours() < 6) today.setDate(today.getDate() - 1)
const initialMonth = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}`
const employees = ref<UserVO[]>([]),
  employeeId = ref<number>(),
  month = ref(initialMonth),
  generateMonth = ref(initialMonth),
  rows = ref<Api.WorkspaceRow[]>([])
const workspaceLoaded = ref(false), rosterWarning = ref('')
const reviewEmployee = ref<{ id: number; name: string }>()
const facts = ref<WorkApi.PayrollReport>(), factsWarning = ref('')
const productionRows = ref<ProductionApi.ProductionRow[]>(), productionWarning = ref('')
const actualProduction = (id: number) => productionRows.value?.filter(row => row.makerId === id)
  .reduce((total, row) => ({ cupCount: total.cupCount + row.cupCount, pendingQuantity: total.pendingQuantity + row.pendingQuantity }), { cupCount: 0, pendingQuantity: 0 })
const monthlyFact = (id: number) => facts.value?.monthly.find(row => row.makerId === id)
const employeeStatements = computed(() => rows.value.filter(row => row.employeeId === selected.value?.statement.employeeId).sort((a, b) => a.revision - b.revision))
const exportMonth = () => run(async () => {
  const file = await Api.exportStatements({ month: month.value })
  if (!disposed) download.excel(file, `工资与出杯-${month.value}.xlsx`)
})
const selected = ref<Api.Detail>(),
  visible = ref(false),
  busy = ref(false),
  listLoading = ref(false),
  error = ref(''),
  reason = ref('')
const generateVisible = ref(false),
  paymentVisible = ref(false),
  actionVisible = ref(false),
  rulesVisible = ref(false)
const keyword = ref(''),
  filter = ref('all'),
  paymentFilter = ref('all'),
  page = ref(1),
  detailTab = ref('daily'),
  actionPath = ref(''),
  actionTitle = ref('')
const payment = reactive({ amount: undefined as number | undefined, paidDate: '', reference: '' })
const stageLabels: Record<string, string> = {
  uncreated: '未生成',
  draft: '草稿',
  todo: '待处理',
  check: '待核对',
  approve: '待审核',
  frozen: '已确认'
}
const paymentLabels: Record<string, string> = {
  uncreated: '未生成',
  unfrozen: '待确认',
  unpaid: '未登记',
  partial: '部分登记',
  paid: '已登记',
  review: '需核对',
  none: '无需发放'
}
const actions: Record<string, string> = {
  GENERATE: '生成工资单',
  SUBMIT: '提交核对',
  RETURN: '退回',
  APPROVE: '审核确认',
  ISSUE: '员工异议',
  CHECKED: '员工核对',
  RESOLVE: '异议处理',
  PAY: '发放登记',
  REVERSE: '发放冲正',
  CANCEL_PAY: '撤销未入账登记请求'
}
const sourceRows = computed(() =>
  !workspaceLoaded.value ? [] : props.paymentsOnly
    ? rows.value.filter((r) => r.status === 'FROZEN').map(row => ({ ...row, rowKey: `statement:${row.id}` }))
    : payrollEmployees(employees.value, rows.value, month.value)
)
const summary = computed(() => summarize(rows.value))
const tabs = computed(() => [
  { name: 'all', label: '全部', count: sourceRows.value.length },
  ...(!props.paymentsOnly
    ? ['uncreated', 'todo', 'frozen'].map((name) => ({
        name,
        label: stageLabels[name],
        count: sourceRows.value.filter((r) => name === 'todo' ? r.id != null && (r.status !== 'FROZEN' || r.openIssues > 0) : stage(r) === name).length
      }))
    : [])
])
const filteredRows = computed(() =>
  sourceRows.value.filter(
    (r) =>
      (!keyword.value.trim() || r.employeeName.includes(keyword.value.trim())) &&
      (filter.value === 'all' ||
        (filter.value === 'todo' && r.id != null && (r.status !== 'FROZEN' || r.openIssues > 0)) ||
        stage(r) === filter.value) &&
      (paymentFilter.value === 'all' || paymentState(r) === paymentFilter.value)
  )
)
const pagedRows = computed(() => filteredRows.value.slice((page.value - 1) * 10, page.value * 10))
const snapshot = computed(() => {
  try {
    return JSON.parse(selected.value?.statement.snapshot || '{}')
  } catch {
    return {}
  }
})
const detailStage = computed(() =>
  selected.value
    ? stage({ ...selected.value.statement, checked: checked(selected.value.entries) })
    : 'draft'
)
const statementRemaining = computed(() =>
  selected.value
    ? (cents(selected.value.statement.totalAmount) - cents(selected.value.paidAmount)) / 100
    : 0
)
const maxPayment = computed(() =>
  selected.value
    ? Math.max(0, Math.min(statementRemaining.value, selected.value.periodOutstanding))
    : 0
)
const canPay = computed(
  () =>
    !!selected.value &&
    selected.value.statement.status === 'FROZEN' &&
    has('salary:payment:manage') &&
    selected.value.openIssues === 0 &&
    (maxPayment.value > 0 || !!pendingPayment.value)
)
const step = computed(() =>
  !selected.value || selected.value.statement.status === 'DRAFT'
    ? 0
    : selected.value.statement.status === 'REVIEW'
      ? detailStage.value === 'approve'
        ? 2
        : 1
      : statementRemaining.value <= 0 && selected.value.statement.totalAmount >= 0
        ? 4
        : 3
)
const resolved = (id: number) => selected.value?.entries.some((e) => e.reversedEntryId === id)
const recentPayment = computed(() =>
  [...(selected.value?.entries || [])].reverse().find((e) => e.action === 'PAY' && !resolved(e.id))
)
const paymentTag = (row: PayrollDisplayRow) =>
  (({ paid: 'success', partial: 'warning', review: 'danger' })[paymentState(row)] || 'info') as
    | 'success'
    | 'warning'
    | 'danger'
    | 'info'
const tableRowClass = ({ row }: { row: PayrollDisplayRow }) =>
  selected.value?.statement.id === row.id ? 'selected-payroll-row' : ''
const employeeName = (id: number) =>
  employees.value.find((e) => e.id === id)?.nickname || `员工${id}`
const displayTime = (value: string | number) =>
  value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '—'
const futureDate = (value: Date) => value.getTime() > Date.now()
const displayAmount = (value: number | null) => value == null ? '—' : money(value)
let generation = 0,
  detailGeneration = 0,
  disposed = false
const run = async (job: () => Promise<void>) => {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    await job()
  } catch {
    if (!disposed)
      error.value = '操作未完成，请核对状态、权限与来源后重试；发放结果未知时请保留原登记请求。'
  } finally {
    if (!disposed) busy.value = false
  }
}
const loadRows = async () => {
  rows.value = []
  facts.value = undefined; factsWarning.value = ''
  productionRows.value = undefined; productionWarning.value = ''
  workspaceLoaded.value = false; employees.value = []; rosterWarning.value = ''
  listLoading.value = true
  const request = ++generation
  try {
    const startDate = `${month.value}-01`, endDate = `${month.value}-${new Date(Number(month.value.slice(0, 4)), Number(month.value.slice(5)), 0).getDate()}`
    const [workspaceResult, employeeResult, factResult, productionResult] = await Promise.allSettled([
      Api.workspace(month.value), getSimpleUserList(),
      props.paymentsOnly ? Promise.resolve(undefined) : WorkApi.getPayrollReport({ startDate, endDate, period: 'month' }),
      !props.paymentsOnly && has('order:production-cups:query') ? ProductionApi.getProductionStatistics({ startDate, endDate }) : Promise.resolve(undefined)
    ])
    if (disposed || request !== generation) return
    if (employeeResult.status === 'fulfilled') employees.value = employeeResult.value
    else rosterWarning.value = '员工名录读取失败，仅显示已有工资单；请刷新后查看完整员工名单。'
    if (factResult.status === 'fulfilled') {
      facts.value = factResult.value
      if (facts.value?.legacyQuantity) factsWarning.value = '部分出品使用旧营业日分界，须人工核对，未自动计入有效杯数。'
    }
    else factsWarning.value = '工时与计薪杯数读取失败，暂显示“—”；工资单金额仍以已保存记录为准。'
    if (!props.paymentsOnly) {
      if (!has('order:production-cups:query')) productionWarning.value = '缺少出品记录查询权限，实际出杯暂显示“—”，请联系管理员核对授权。'
      else if (productionResult.status === 'fulfilled') productionRows.value = productionResult.value?.rows
      else productionWarning.value = '实际出杯读取失败，暂显示“—”；请刷新重试，不代表没有出杯记录。'
    }
    if (workspaceResult.status === 'rejected') throw workspaceResult.reason
    const data = workspaceResult.value
    data.forEach((r) => {
      cents(r.totalAmount)
      cents(r.baseAmount)
      cents(r.tierAmount)
      cents(r.rewardAmount)
      cents(r.paidAmount)
    })
    if (!disposed && request === generation) { rows.value = data; workspaceLoaded.value = true }
  } finally {
    if (request === generation) listLoading.value = false
  }
}
const load = () => run(loadRows)
const changeMonth = () => {
  page.value = 1
  return load()
}
const showTodo = () => { filter.value = 'todo'; page.value = 1 }
const refreshDetail = async (id: number) => {
  const request = ++detailGeneration,
    data = await Api.detail(id)
  if (!disposed && request === detailGeneration && visible.value) selected.value = data
}
const closeDetail = () => {
  detailGeneration++
  selected.value = undefined
  detailTab.value = 'daily'
}
const beforeClose = (done: () => void) => {
  if (busy.value) message.warning('正在处理，请稍候')
  else done()
}
const open = (id: number) =>
  run(async () => {
    if (pendingPayment.value && pendingPayment.value.statementId !== id) {
      error.value = '请先核对上次发放登记结果'
      return
    }
    selected.value = undefined
    reason.value = ''
    visible.value = true
    detailTab.value = 'daily'
    Object.assign(
      payment,
      pendingPayment.value?.data || { amount: undefined, paidDate: '', reference: '' }
    )
    reason.value = pendingPayment.value?.data.reason || ''
    await refreshDetail(id)
  })
const openGenerate = () => {
  generateMonth.value = month.value
  error.value = ''
  generateVisible.value = true
}
const openRow = (row: PayrollDisplayRow) => {
  if (row.id != null) return open(row.id)
  if (has('salary:statement:manage')) { employeeId.value = row.employeeId; openGenerate() }
}
const generate = () => {
  if (!employeeId.value || !generateMonth.value) return message.warning('请选择员工与营业月')
  const input = { employeeId: employeeId.value, month: generateMonth.value }
  return run(async () => {
    const row = await Api.generate(input)
    month.value = input.month
    generateVisible.value = false
    filter.value = 'all'
    page.value = 1
    await loadRows()
    visible.value = true
    await refreshDetail(row.id)
  })
}
const prepareAction = (path: string, title: string) => {
  actionPath.value = path
  actionTitle.value = title
  reason.value = ''
  error.value = ''
  actionVisible.value = true
}
const transition = (action: string) => {
  if (!selected.value || !reason.value.trim()) return message.warning('请填写说明')
  const row = selected.value.statement,
    note = reason.value.trim()
  return run(async () => {
    await Api.action(row.id, action, row.version, note)
    actionVisible.value = false
    await refreshDetail(row.id)
    await loadRows()
  })
}
const confirmAction = () =>
  actionPath.value.startsWith('reverse/')
    ? reverse(Number(actionPath.value.split('/')[1]))
    : transition(actionPath.value)
const requestId = () => crypto.randomUUID()
const pendingKey = `payroll-payment:${user.getUser.id}`
const pendingPayment = ref<{ statementId: number; data: Parameters<typeof Api.pay>[1] }>()
try {
  const saved = localStorage.getItem(pendingKey)
  if (saved) pendingPayment.value = JSON.parse(saved)
} catch {
  error.value = '上次发放请求读取失败，请先人工核对发放记录'
}
const resolvePendingPayment = () =>
  run(async () => {
    const pending = pendingPayment.value
    if (!pending) return
    const result = await Api.resolvePaymentRequest(pending.statementId, {
      requestId: pending.data.requestId,
      reason: '人工查验原发放登记结果，未入账则终止原请求'
    })
    localStorage.removeItem(pendingKey)
    pendingPayment.value = undefined
    if (visible.value) await refreshDetail(pending.statementId)
    await loadRows()
    message.warning(
      result === 'PAY'
        ? '原请求已入账，请核对发放记录，勿重复登记'
        : '原请求未入账且已终止；实际支付情况请人工核对后再登记'
    )
  })
const openPayment = () => {
  if (!selected.value) return
  if (pendingPayment.value) {
    Object.assign(payment, pendingPayment.value.data)
    reason.value = pendingPayment.value.data.reason
  } else {
    Object.assign(payment, { amount: undefined, paidDate: '', reference: '' })
    reason.value = ''
  }
  error.value = ''
  paymentVisible.value = true
}
const pay = () => {
  if (!selected.value) return
  const id = selected.value.statement.id
  if (pendingPayment.value && pendingPayment.value.statementId !== id)
    return message.warning('请先核对上次发放登记结果')
  if (
    !pendingPayment.value &&
    (!payment.amount ||
      payment.amount <= 0 ||
      !payment.paidDate ||
      !payment.reference.trim() ||
      !reason.value.trim())
  )
    return message.warning('请填写实际金额、支付日期、凭证编号和说明')
  if (!pendingPayment.value && payment.amount! > maxPayment.value)
    return message.warning('登记金额超过当前可发金额，请重新核对')
  return run(async () => {
    if (!pendingPayment.value) {
      const pending = {
        statementId: id,
        data: {
          requestId: requestId(),
          amount: payment.amount!,
          paidDate: payment.paidDate,
          reference: payment.reference.trim(),
          reason: reason.value.trim()
        }
      }
      localStorage.setItem(pendingKey, JSON.stringify(pending))
      pendingPayment.value = pending
    }
    await Api.pay(id, pendingPayment.value.data)
    localStorage.removeItem(pendingKey)
    pendingPayment.value = undefined
    payment.amount = undefined
    paymentVisible.value = false
    await refreshDetail(id)
    await loadRows()
  })
}
const reverseRequests = new Map<number, { requestId: string; reason: string }>()
const reverse = (entryId: number) => {
  if (!selected.value || !reason.value.trim()) return message.warning('请填写冲正原因')
  const id = selected.value.statement.id
  if (!reverseRequests.has(entryId))
    reverseRequests.set(entryId, { requestId: requestId(), reason: reason.value.trim() })
  return run(async () => {
    await Api.reverse(id, entryId, reverseRequests.get(entryId)!)
    reverseRequests.delete(entryId)
    actionVisible.value = false
    await refreshDetail(id)
    await loadRows()
  })
}
onMounted(() => run(loadRows))
onBeforeUnmount(() => {
  disposed = true
  generation++
  detailGeneration++
})
</script>

<style scoped lang="scss" src="./payroll-statements.scss"></style>
