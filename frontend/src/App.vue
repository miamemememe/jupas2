<template>
  <div class="app-shell">
    <!-- 极光渐变毛玻璃导航栏 -->
    <nav class="top-navbar">
      <div class="nav-left">
        <div class="brand-chip" @click="activeTab = 'top20'">
          <span class="brand-mark">RP</span>
          <span class="brand-name"><span class="brand-r">Right</span><span class="brand-p">Pick</span></span>
        </div>
        <div class="nav-tabs-wrap">
          <button :class="['nav-tab', { active: activeTab === 'top20' }]" @click="activeTab = 'top20'">
            {{ t('navTop20') }}
          </button>
          <button :class="['nav-tab', { active: activeTab === 'gap' }]" @click="activeTab = 'gap'">
            {{ t('navGap') }}
          </button>
          <button :class="['nav-tab', { active: activeTab === 'eligible' }]" @click="activeTab = 'eligible'">
            {{ t('navEligible') }} <span class="tab-count">{{ filteredEligibleItems.length }}</span>
          </button>
          <button
            v-if="currentUser && currentUser.role === 'ADMIN'"
            :class="['nav-tab admin-tab-btn', { active: activeTab === 'admin' }]"
            @click="openAdminTab"
          >
            {{ t('navAdmin') }}
          </button>
        </div>
      </div>
      <div class="nav-right">
        <div class="lang-switch" role="group" aria-label="Language Switcher">
          <button
            v-for="opt in LANG_OPTIONS"
            :key="opt.code"
            :class="['lang-btn', { active: lang === opt.code }]"
            @click="setLang(opt.code)"
          >{{ opt.label }}</button>
        </div>
        <button class="btn sm ghost-btn" @click="showProfilesDrawer = true">
          {{ t('savedCombos') }} ({{ savedProfiles.length }})
        </button>
        <span class="status-dot" :class="{ busy: loading }" :title="loading ? t('calculating') : t('ready')"></span>
        <div v-if="currentUser" class="user-bar">
          <span class="user-badge">{{ currentUser.username }}</span>
          <button class="btn sm ghost-btn" @click="handleLogout">{{ t('logoutBtn') }}</button>
        </div>
        <button v-else class="btn sm primary-outline" @click="openAuthModal('login')">
          {{ t('loginBtn') }}
        </button>
      </div>
    </nav>

    <div v-if="errorMsg" class="error-banner">
      <span>{{ errorMsg }}</span>
      <button class="btn-close" @click="errorMsg = ''">×</button>
    </div>

    <!-- 独立三大输入板块工作台：成绩 / 偏好 / 人格 + 重新计算 -->
    <section class="bento-inputs">
      <!-- 板块 1：DSE 成绩 -->
      <div class="bento-card bento-grades" @click="openInputDrawer('grades')">
        <div class="bento-head">
          <div class="bento-title-row">
            <span class="bento-dot dot-indigo"></span>
            <span class="bento-title">{{ t('secGrades') }}</span>
            <span class="bento-badge">{{ subjectList.length }}{{ t('subjectsUnit') }}</span>
            <span v-if="activeSavedProfileName" class="ctx-profile-tag">{{ activeSavedProfileName }}</span>
          </div>
          <button class="bento-edit-btn" @click.stop="openInputDrawer('grades')">{{ t('editGradesBtn') }}</button>
        </div>
        <div class="bento-pills">
          <span v-for="subj in subjectList" :key="subj" class="ctx-pill">
            {{ subj }} <strong>{{ grades[subj] }}</strong>
          </span>
          <span v-if="!subjectList.length" class="muted-text">{{ t('noSubjectsTip') }}</span>
        </div>
      </div>

      <!-- 板块 2：职业与学科偏好 -->
      <div class="bento-card bento-prefs" @click="openInputDrawer('prefs')">
        <div class="bento-head">
          <div class="bento-title-row">
            <span class="bento-dot dot-sky"></span>
            <span class="bento-title">{{ t('secPrefs') }}</span>
          </div>
          <button class="bento-edit-btn" @click.stop="openInputDrawer('prefs')">{{ t('editPrefsBtn') }}</button>
        </div>
        <div class="bento-pills">
          <span v-for="(p, idx) in selectedTopPriorities" :key="p" class="ctx-pill sky-pill">
            #{{ idx + 1 }} {{ priorityLabel(p) }}
          </span>
          <span v-for="d in selectedPlanDisciplines" :key="d" class="ctx-pill violet-pill">
            {{ disciplineLabel(d) }}
          </span>
          <span v-if="!selectedTopPriorities.length && !selectedPlanDisciplines.length" class="muted-text">
            {{ t('noPrefsTip') }}
          </span>
        </div>
      </div>

      <!-- 板块 3：WSC-IRE 六型人格 + 主操作 -->
      <div class="bento-card bento-personality" @click="openInputDrawer('personality')">
        <div class="bento-head">
          <div class="bento-title-row">
            <span class="bento-dot dot-coral"></span>
            <span class="bento-title">{{ t('secPersonality') }}</span>
            <span v-if="usePersonality" class="ctx-meta-tag">{{ t('personalityOn') }}</span>
          </div>
          <button class="bento-edit-btn" @click.stop="openInputDrawer('personality')">{{ t('editPersonalityBtn') }}</button>
        </div>
        <div class="bento-pills">
          <template v-if="usePersonality">
            <span v-for="tr in personalityTraits" :key="tr.code" class="ctx-pill coral-pill">
              {{ tr.code }} <strong>{{ personalityScores[tr.code] }}</strong>
            </span>
          </template>
          <span v-else class="muted-text">{{ t('personalityOffTip') }}</span>
        </div>
      </div>

      <div class="bento-cta">
        <button class="btn grad-primary recalc-big" @click="runAll" :disabled="loading || !subjectList.length">
          <span class="cta-sparkle">✦</span>
          {{ loading ? t('calculating') : t('recalc') }}
        </button>
      </div>
    </section>

    <div v-if="simSummary" class="info-banner ripple-banner">
      <span>
        <strong>{{ t('rippleTitle') }}</strong>{{ simSummary.headline }}
        <span v-if="simSummary.statusChanges?.length">；{{ simSummary.statusChanges.join('；') }}</span>
      </span>
      <button class="btn-close-dark" @click="simSummary = null">×</button>
    </div>

    <!-- 右侧推拉框 1：分板块输入抽屉（成绩 | 偏好 | 人格） -->
    <div v-if="showInputDrawer" class="drawer-mask" @click.self="showInputDrawer = false">
      <aside class="drawer-panel">
        <div class="drawer-head grad-head">
          <div>
            <h3>{{ t('drawerInputTitle') }}</h3>
          </div>
          <button class="btn-close dark" @click="showInputDrawer = false">×</button>
        </div>
        <div class="drawer-seg-tabs">
          <button :class="['seg-tab', { active: inputDrawerTab === 'grades' }]" @click="inputDrawerTab = 'grades'">
            {{ t('secGrades') }} ({{ subjectList.length }})
          </button>
          <button :class="['seg-tab', { active: inputDrawerTab === 'prefs' }]" @click="inputDrawerTab = 'prefs'">
            {{ t('secPrefs') }}
          </button>
          <button :class="['seg-tab', { active: inputDrawerTab === 'personality' }]" @click="inputDrawerTab = 'personality'">
            {{ t('secPersonality') }}
          </button>
        </div>
        <div class="drawer-body">
          <!-- 分段 1：DSE 成绩 -->
          <template v-if="inputDrawerTab === 'grades'">
            <div class="drawer-section">
              <div class="drawer-section-title">{{ t('quickPresets') }}</div>
              <div class="preset-bar">
                <button
                  v-for="p in subjectPresets"
                  :key="p.id"
                  :class="['preset-pill', { active: activePresetId === p.id }]"
                  :disabled="loading"
                  @click="applyPreset(p)"
                >{{ presetLabel(p) }}</button>
              </div>
            </div>

            <div class="drawer-section">
              <div class="drawer-section-head">
                <span class="drawer-section-title">{{ t('subjectsAndGrades') }}</span>
                <button class="btn sm ghost-btn" @click="clearSubjects" :disabled="loading || !subjectList.length">{{ t('clear') }}</button>
              </div>
              <div class="add-subject-bar">
                <select v-model="newSubject" class="text-input">
                  <option value="" disabled>{{ t('selectSubjectPlaceholder') }}</option>
                  <option v-for="opt in availableSubjects" :key="opt.code" :value="opt.code">
                    {{ opt.label }} ({{ opt.code }})
                  </option>
                </select>
                <select v-model="newGrade" class="text-input grade-select">
                  <option v-for="g in gradeOptions" :key="g" :value="g">{{ g }}</option>
                </select>
                <button class="btn sm grad-sky" @click="addSubject" :disabled="!newSubject">{{ t('add') }}</button>
              </div>
              <div v-if="subjectList.length" class="grades-grid drawer-grades">
                <div v-for="subj in subjectList" :key="subj" class="grade-chip">
                  <div class="chip-top">
                    <span class="subj-name">{{ subjectLabel(subj) }}</span>
                    <button class="chip-del" :title="t('removeSubjectTip')" @click="removeSubject(subj)">×</button>
                  </div>
                  <select
                    class="grade-inline-select full"
                    :value="grades[subj]"
                    :disabled="loading"
                    @change="onDirectGradeChange(subj, $event.target.value)"
                  >
                    <option v-for="g in gradeOptions" :key="g" :value="g">{{ g }}</option>
                  </select>
                </div>
              </div>
            </div>
          </template>

          <!-- 分段 2：职业与学科偏好 -->
          <template v-else-if="inputDrawerTab === 'prefs'">
            <div class="drawer-section">
              <div class="drawer-section-title">{{ t('workPrioritiesTitle') }}</div>
              <div class="priority-bar">
                <label
                  v-for="item in priorityOptions"
                  :key="item"
                  class="check-pill"
                  :class="{ checked: selectedTopPriorities.includes(item) }"
                >
                  <input
                    type="checkbox"
                    :value="item"
                    v-model="selectedTopPriorities"
                    :disabled="!selectedTopPriorities.includes(item) && selectedTopPriorities.length >= 3"
                    @change="onPriorityChange"
                  />
                  <span>{{ priorityLabel(item) }}</span>
                </label>
              </div>
            </div>
            <div class="drawer-section">
              <div class="drawer-section-head">
                <span class="drawer-section-title">{{ t('disciplinePrompt') }}</span>
                <button v-if="selectedPlanDisciplines.length" class="btn sm ghost-btn" @click="selectedPlanDisciplines = []">{{ t('clearDiscipline') }}</button>
              </div>
              <div class="preset-bar">
                <button
                  v-for="d in disciplineOptions.filter(x => x.value !== 'all')"
                  :key="d.value"
                  :class="['preset-pill', { active: selectedPlanDisciplines.includes(d.value) }]"
                  @click="togglePlanDiscipline(d.value)"
                >{{ disciplineLabel(d.value) }}</button>
              </div>
            </div>
          </template>

          <!-- 分段 3：WSC-IRE 六型人格 -->
          <template v-else>
            <div class="drawer-section">
              <div class="personality-head">
                <label class="personality-toggle">
                  <input type="checkbox" v-model="usePersonality" @change="runAll" />
                  <span>{{ t('enablePersonality') }}</span>
                </label>
                <div class="personality-presets" v-if="usePersonality">
                  <button
                    v-for="pp in personalityPresets"
                    :key="pp.name"
                    type="button"
                    class="preset-mini"
                    @click="applyPersonalityPreset(pp.scores)"
                  >{{ lz(pp.name) }}</button>
                </div>
              </div>
              <div v-if="usePersonality" class="personality-grid">
                <div v-for="tr in personalityTraits" :key="tr.code" class="trait-item">
                  <div class="trait-label">
                    <span>{{ traitLabel(tr.code) }}</span>
                    <strong class="score-num">{{ personalityScores[tr.code] }}</strong>
                  </div>
                  <input
                    type="range"
                    min="0"
                    max="100"
                    step="5"
                    v-model.number="personalityScores[tr.code]"
                    @input="onPersonalityInput"
                  />
                </div>
              </div>
              <p v-else class="saved-empty">{{ t('personalityOffTip') }}</p>
            </div>
          </template>
        </div>
        <div class="drawer-foot">
          <button class="btn ghost-btn" @click="showInputDrawer = false">{{ t('close') }}</button>
          <button class="btn grad-primary" :disabled="loading || !subjectList.length" @click="runAll(); showInputDrawer = false">
            {{ t('applyAndRecalc') }}
          </button>
        </div>
      </aside>
    </div>

    <!-- 右侧推拉框 2：保存组合管理 -->
    <div v-if="showProfilesDrawer" class="drawer-mask" @click.self="showProfilesDrawer = false">
      <aside class="drawer-panel">
        <div class="drawer-head">
          <div>
            <h3>{{ t('drawerProfilesTitle') }}</h3>
            <span class="modal-sub">{{ currentUser ? t('cloudSync') : t('localCache') }} · {{ t('autoLoadHint') }}</span>
          </div>
          <button class="btn-close dark" @click="showProfilesDrawer = false">×</button>
        </div>
        <div class="drawer-body">
          <div class="drawer-section">
            <div class="drawer-section-title">{{ t('saveCurrentInput') }}</div>
            <input
              v-model="saveProfileName"
              class="text-input full-input"
              :placeholder="t('profileNamePlaceholder')"
              maxlength="40"
              @keyup.enter="handleSaveProfile(false)"
            />
            <div class="row-gap" style="margin-top: 8px;">
              <button class="btn sm orange" :disabled="savingProfile || !subjectList.length" @click="handleSaveProfile(false)">
                {{ t('saveAsNew') }}
              </button>
              <button
                v-if="activeSavedProfileId"
                class="btn sm"
                :disabled="savingProfile || !subjectList.length"
                @click="handleSaveProfile(true)"
              >
                {{ t('overwriteCurrent') }}
              </button>
            </div>
          </div>

          <div class="drawer-section">
            <div class="drawer-section-title">{{ t('savedListTitle') }} ({{ savedProfiles.length }})</div>
            <div v-if="savedProfiles.length" class="drawer-profile-list">
              <div
                v-for="sp in savedProfiles"
                :key="sp.id"
                :class="['drawer-profile-card', { active: activeSavedProfileId === sp.id }]"
              >
                <div class="dp-top">
                  <div>
                    <span v-if="sp.isLastUsed" class="default-tag">{{ t('defaultTag') }}</span>
                    <strong>{{ sp.profileName }}</strong>
                  </div>
                  <span class="saved-meta">{{ Object.keys(sp.payload?.grades || {}).length }} {{ t('subjectsUnit') }}</span>
                </div>
                <div class="dp-preview">
                  <span v-for="(g, k) in (sp.payload?.grades || {})" :key="k" class="dp-subj">{{ k }}:{{ g }}</span>
                </div>
                <div class="dp-actions">
                  <button class="btn sm orange" @click="applySavedProfile(sp); showProfilesDrawer = false">{{ t('apply') }}</button>
                  <button class="btn sm" @click="openProfileDetail(sp)">{{ t('viewDetail') }}</button>
                  <button class="btn sm danger-outline" @click="handleDeleteProfile(sp)">{{ t('delete') }}</button>
                </div>
              </div>
            </div>
            <p v-else class="saved-empty">{{ t('noSavedProfiles') }}</p>
          </div>
        </div>
        <div class="drawer-foot">
          <button class="btn" @click="showProfilesDrawer = false">{{ t('close') }}</button>
        </div>
      </aside>
    </div>

    <!-- 功能 A：落差分析（简洁表格 + 抽屉查看详情 + 浮窗 AI 追问） -->
    <section v-if="activeTab === 'gap'" class="card glass-card">
      <div class="row-gap">
        <label class="field-label">{{ t('targetCodesLabel') }}</label>
        <input v-model="targetCodesText" class="text-input grow" :placeholder="DEFAULT_TARGET_CODES" @keyup.enter="runGapOnly" />
        <button class="btn grad-sky" @click="runGapOnly" :disabled="loading">{{ t('analyzeTargets') }}</button>
      </div>

      <div v-if="gapResults.length" class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>JUPAS</th>
              <th>{{ t('colUniProg') }}</th>
              <th>{{ t('colWeightedTotal') }}</th>
              <th>{{ t('colMedLq') }}</th>
              <th>{{ t('colStatus') }}</th>
              <th style="text-align:right;">{{ t('colFormulaShort') }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in gapResults" :key="item.jupasCode" class="clickable-row" @click="openDetailDrawer(item)">
              <td><strong class="code-tag">{{ item.jupasCode }}</strong></td>
              <td>
                <span class="uni-tag">{{ item.institution }}</span>
                <span class="prog-name-txt">{{ progName(item) }}</span>
              </td>
              <td><strong class="score-num">{{ item.weightedTotal ?? t('pendingConfig') }}</strong></td>
              <td>{{ item.median ?? '-' }} / {{ item.lowerQuartile ?? '-' }}</td>
              <td>
                <div class="status-row">
                  <span :class="['badge', item.gapStatus]">{{ formatStatus(item.gapStatus) }}</span>
                  <span v-if="item.gapToMedian != null" :class="['badge', gapDiffClass(item.gapToMedian)]">
                    {{ formatGapDiff(item.gapToMedian) }}
                  </span>
                  <span v-if="item.professionalBoostApplied" class="badge orange-soft">{{ t('proBoostTag') }}</span>
                </div>
              </td>
              <td style="text-align:right; white-space:nowrap;">
                <button class="btn sm ghost-btn" @click.stop="openDetailDrawer(item)">{{ t('detailBtn') }}</button>
                <button class="btn sm btn-ai-pill" @click.stop="openAiFloat(item)">✦ {{ t('aiAskBtn') }}</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else class="empty-tip">{{ t('emptyGapTip') }}</p>
    </section>

    <!-- 功能 C：Top 20 推荐方案（简洁卡片 + 右侧抽屉详情 + 浮窗 AI 追问） -->
    <section v-if="activeTab === 'top20'" class="card glass-card">
      <div class="sort-mode-bar">
        <span class="field-label">{{ t('sortModeLabel') }}</span>
        <button
          v-for="m in sortModes"
          :key="m.value"
          :class="['mode-pill', { active: top20SortMode === m.value }]"
          :disabled="loading"
          @click="changeTop20Mode(m.value)"
        >{{ m.label }}</button>
      </div>
      <div class="discipline-bar">
        <span class="field-label">{{ t('disciplinePrompt') }}</span>
        <button
          v-for="d in disciplineOptions.filter(x => x.value !== 'all')"
          :key="d.value"
          :class="['preset-pill', { active: selectedPlanDisciplines.includes(d.value) }]"
          @click="togglePlanDiscipline(d.value)"
        >{{ disciplineLabel(d.value) }}</button>
        <button
          v-if="selectedPlanDisciplines.length"
          class="quick-chip"
          @click="selectedPlanDisciplines = []"
        >{{ t('clearDiscipline') }}</button>
      </div>
      <div v-if="displayedTop20.length" class="prog-list">
        <div
          v-for="(item, idx) in displayedTop20"
          :key="item.jupasCode"
          class="prog-item"
          @click="openDetailDrawer(item)"
        >
          <div class="prog-header">
            <div class="prog-title">
              <span :class="['rank-num', { top3: idx < 3 }]">#{{ idx + 1 }}</span>
              <strong class="code-tag">{{ item.jupasCode }}</strong>
              <span class="uni-tag">{{ item.institution }}</span>
              <span class="prog-name-txt">{{ progName(item) }}</span>
              <span v-if="item.professionalBoostApplied" class="badge orange-soft">{{ t('proBoostTag') }}</span>
            </div>
            <div class="prog-right">
              <span :class="['badge', item.gapStatus]">{{ formatStatus(item.gapStatus) }}</span>
              <span class="score-pill">
                {{ item.weightedTotal ?? '-' }} / {{ t('medianShort') }} {{ item.median ?? '-' }}
              </span>
              <span v-if="item.selectivityPct != null" class="sel-pill">
                {{ t('selectivityShort') }} {{ Math.round(item.selectivityPct) }}%
              </span>
              <span v-if="item.compositeRankScore != null" class="fit-pill">
                {{ t('matchShort') }} {{ item.compositeRankScore }}
              </span>
              <button class="btn sm ghost-btn" @click.stop="openDetailDrawer(item)">{{ t('detailBtn') }}</button>
              <button class="btn sm btn-ai-pill" @click.stop="openAiFloat(item)">✦ {{ t('aiAskBtn') }}</button>
            </div>
          </div>
        </div>
      </div>
      <p v-else class="empty-tip">{{ t('emptyTop20Tip') }}</p>
    </section>

    <!-- 功能 D：合资格清单（取消行内展开，统一右侧抽屉查看） -->
    <section v-if="activeTab === 'eligible'" class="card glass-card">
      <div class="filter-bar">
        <input v-model="filterInstitution" class="text-input" :placeholder="t('filterUniPlaceholder')" @keyup.enter="loadEligible" />
        <select v-model="filterDiscipline" class="text-input">
          <option v-for="d in disciplineOptions" :key="d.value" :value="d.value">{{ disciplineLabel(d.value) }}</option>
        </select>
        <select v-model="sortBy" class="text-input" @change="loadEligible">
          <option value="selectivity">{{ t('sortEligSelectivity') }}</option>
          <option value="best_fit">{{ t('sortEligBestFit') }}</option>
          <option value="institution">{{ t('sortEligInstitution') }}</option>
        </select>
        <button class="btn grad-sky" @click="loadEligible" :disabled="loading">{{ t('filterBtn') }}</button>
      </div>
      <div v-if="filteredEligibleItems.length" class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>JUPAS</th>
              <th>{{ t('colUni') }}</th>
              <th>{{ t('colProg') }}</th>
              <th>{{ t('colScoreMed') }}</th>
              <th>{{ t('colSelectivity') }}</th>
              <th>{{ t('colStatus') }}</th>
              <th style="text-align:right;">{{ t('colFormulaShort') }}</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in filteredEligibleItems"
              :key="item.jupasCode"
              class="clickable-row"
              @click="openDetailDrawer(item)"
            >
              <td><strong class="code-tag">{{ item.jupasCode }}</strong></td>
              <td><span class="uni-tag">{{ item.institution }}</span></td>
              <td class="prog-name-txt">{{ progName(item) }}</td>
              <td><strong class="score-num">{{ item.weightedTotal ?? '-' }}</strong> / {{ item.median ?? '-' }}</td>
              <td>{{ item.selectivityPct != null ? Math.round(item.selectivityPct) + '%' : '-' }}</td>
              <td><span :class="['badge', item.gapStatus]">{{ formatStatus(item.gapStatus) }}</span></td>
              <td style="text-align:right; white-space:nowrap;">
                <button class="btn sm ghost-btn" @click.stop="openDetailDrawer(item)">{{ t('detailBtn') }}</button>
                <button class="btn sm btn-ai-pill" @click.stop="openAiFloat(item)">✦ {{ t('aiAskBtn') }}</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else class="empty-tip">{{ t('emptyEligibleTip') }}</p>
    </section>

    <!-- 管理员后台（仅 ADMIN 账号登录可见：草稿审批回写、画像批量导入、脱敏问卷查看） -->
    <section v-if="activeTab === 'admin' && currentUser && currentUser.role === 'ADMIN'" class="card admin-panel">
      <div class="section-head">
        <h2>{{ t('adminTitle') }}</h2>
        <div class="admin-subtabs">
          <button :class="['btn sm', { orange: adminSubTab === 'programmes' }]" @click="adminSubTab = 'programmes'; loadAdminProgrammes()">
            {{ t('adminTabProgs') }}
          </button>
          <button :class="['btn sm', { orange: adminSubTab === 'drafts' }]" @click="adminSubTab = 'drafts'; loadAdminDrafts()">
            {{ t('adminTabDrafts') }}
          </button>
          <button :class="['btn sm', { orange: adminSubTab === 'profiles' }]" @click="adminSubTab = 'profiles'">
            {{ t('adminTabProfiles') }}
          </button>
          <button :class="['btn sm', { orange: adminSubTab === 'questionnaires' }]" @click="adminSubTab = 'questionnaires'; loadAdminQuestionnaires()">
            {{ t('adminTabQuestionnaires') }}
          </button>
        </div>
      </div>

      <div v-if="adminNotice" class="info-banner">
        <span>{{ adminNotice }}</span>
        <button class="btn-close-dark" @click="adminNotice = ''">×</button>
      </div>
      <div v-if="adminError" class="error-banner">
        <span>{{ adminError }}</span>
        <button class="btn-close" @click="adminError = ''">×</button>
      </div>

      <!-- 子模块 0：非技术人员友好的课程收生要求、计分公式与科目权重结构化管理 -->
      <div v-if="adminSubTab === 'programmes'">
        <div class="admin-toolbar">
          <div class="row-gap">
            <input v-model="progFilterKw" class="text-input sm-input" placeholder="搜索 JUPAS 代码或课程名..." @keyup.enter="loadAdminProgrammes" />
            <select v-model="progFilterInst" class="text-input sm-input" @change="loadAdminProgrammes">
              <option value="">全部院校</option>
              <option v-for="inst in ['HKU','CUHK','HKUST','PolyU','CityU','HKBU','LU','EdUHK','HKMU']" :key="inst" :value="inst">{{ inst }}</option>
            </select>
            <button class="btn sm blue" :disabled="adminLoading" @click="loadAdminProgrammes">搜索</button>
          </div>
          <div class="row-gap">
            <button class="btn sm" @click="exportProgrammesCsv" :disabled="!adminProgrammes.length">
              一键导出 CSV（Excel 可编辑）
            </button>
            <label class="btn sm orange file-upload-btn">
              一键导入 / 更新 (CSV / JSON)
              <input type="file" accept=".csv,.json,text/csv,application/json" style="display:none" @change="onBulkProgrammeFileChange" />
            </label>
            <button class="btn sm blue" @click="openEditProgrammeModal(null)">+ 新增课程</button>
          </div>
        </div>

        <p class="modal-sub" style="margin-bottom: 10px;">
          共 {{ adminProgrammes.length }} 门课程。点击「一键导出 CSV」可用 Excel 批量修改收生要求、计分公式（1~37）及各科权重，保存为 UTF-8 CSV 后点击「一键导入 / 更新」即实时生效。
        </p>

        <div class="table-scroll" v-if="adminProgrammes.length">
          <table class="data-table">
            <thead>
              <tr>
                <th>JUPAS</th>
                <th>院校 / 课程名称</th>
                <th>{{ t('colFormula') }}</th>
                <th>中位 / 下四分位</th>
                <th>最低要求 (中/英/数/M)</th>
                <th>加权科目 (≠1.0)</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="p in adminProgrammes" :key="p.jupasCode">
                <td><strong class="code-tag">{{ p.jupasCode }}</strong></td>
                <td><span class="uni-tag">{{ p.institution }}</span> {{ p.nameZh || p.nameEn }}</td>
                <td>#{{ p.calculationMethodId }} {{ p.calculationMethodName }}</td>
                <td>{{ p.median ?? '-' }} / {{ p.lowerQuartile ?? '-' }}</td>
                <td>{{ p.minChi }}/{{ p.minEng }}/{{ p.minMathCp }}/{{ p.minM1M2 }}</td>
                <td><span class="modal-sub">{{ summarizeNonOneWeights(p.weights) }}</span></td>
                <td>
                  <button class="btn sm" @click="openEditProgrammeModal(p)">编辑</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-tip">暂无匹配课程，请点击搜索或切换院校。</p>
      </div>

      <!-- 子模块 1：草稿审核与主表事务回写 -->
      <div v-if="adminSubTab === 'drafts'">
        <div class="admin-toolbar">
          <div class="row-gap">
            <label class="field-label">状态筛选：</label>
            <select v-model="draftStatusFilter" class="text-input sm-input" @change="loadAdminDrafts">
              <option value="DRAFT">待审核 (DRAFT)</option>
              <option value="APPROVED">已通过 (APPROVED)</option>
              <option value="REJECTED">已驳回 (REJECTED)</option>
            </select>
            <button class="btn sm" :disabled="adminLoading" @click="loadAdminDrafts">刷新列表</button>
          </div>
          <button class="btn sm blue" @click="showCreateDraft = !showCreateDraft">
            {{ showCreateDraft ? '收起表单' : '+ 提报新变更草稿' }}
          </button>
        </div>

        <div v-if="showCreateDraft" class="admin-form-box">
          <h4>提报课程变更草稿（通过审核后将事务性回写主表）</h4>
          <div class="admin-form-grid">
            <div>
              <label class="modal-label">JUPAS 代码 *</label>
              <input v-model="draftForm.jupasCode" class="text-input full-input" placeholder="如：JS6004" />
            </div>
            <div>
              <label class="modal-label">院校（新增课程必填）</label>
              <input v-model="draftForm.institution" class="text-input full-input" placeholder="如：HKU / CUHK" />
            </div>
            <div>
              <label class="modal-label">课程中文名</label>
              <input v-model="draftForm.nameZh" class="text-input full-input" placeholder="留空表示不修改" />
            </div>
            <div>
              <label class="modal-label">计分规则 ID（1~37）</label>
              <input v-model="draftForm.calculationMethodId" type="number" class="text-input full-input" placeholder="留空表示不修改" />
            </div>
            <div>
              <label class="modal-label">中位数 (Median)</label>
              <input v-model="draftForm.median" type="number" step="0.1" class="text-input full-input" placeholder="如：29.5" />
            </div>
            <div>
              <label class="modal-label">下四分位 (Lower Quartile)</label>
              <input v-model="draftForm.lowerQuartile" type="number" step="0.1" class="text-input full-input" placeholder="如：28.0" />
            </div>
            <div class="span-2">
              <label class="modal-label">官方来源链接（可选）</label>
              <input v-model="draftForm.sourceUrl" class="text-input full-input" placeholder="https://www.jupas.edu.hk/..." />
            </div>
            <div class="span-2">
              <label class="modal-label">科目加权 JSON（可选，如 {"eng": 2.0, "math_cp": 1.5}）</label>
              <input v-model="draftForm.subjectWeightsText" class="text-input full-input" placeholder='{"eng": 2.0, "math_cp": 1.5}' />
            </div>
          </div>
          <div class="admin-form-actions">
            <button class="btn orange sm" :disabled="adminLoading" @click="submitNewDraft">提交草稿</button>
          </div>
        </div>

        <div v-if="adminDrafts.length" class="draft-list">
          <div v-for="d in adminDrafts" :key="d.draftId" class="draft-card">
            <div class="draft-head">
              <div>
                <strong class="code-tag">{{ d.jupasCode }}</strong>
                <span :class="['badge', d.reviewStatus === 'APPROVED' ? 'safe' : (d.reviewStatus === 'REJECTED' ? 'reach' : 'borderline')]">
                  {{ d.reviewStatus }}
                </span>
                <span class="modal-sub">草稿 #{{ d.draftId }}</span>
                <span v-if="d.reviewer" class="modal-sub"> · 审核人：{{ d.reviewer }}</span>
              </div>
              <div v-if="d.reviewStatus === 'DRAFT'" class="row-gap">
                <button class="btn sm orange" :disabled="adminLoading" @click="handleReviewDraft(d.draftId, 'APPROVE')">
                  通过并回写主表
                </button>
                <button class="btn sm danger-outline" :disabled="adminLoading" @click="handleReviewDraft(d.draftId, 'REJECT')">
                  驳回
                </button>
              </div>
            </div>
            <p v-if="d.sourceUrl" class="detail-line">来源：<a :href="d.sourceUrl" target="_blank" rel="noopener">{{ d.sourceUrl }}</a></p>
            <div class="draft-json-grid">
              <div>
                <div class="modal-label">变更内容（payloadJson）</div>
                <pre class="json-pre">{{ prettyJson(d.payloadJson) }}</pre>
              </div>
              <div v-if="d.diffSummaryJson">
                <div class="modal-label">差异摘要（diffSummaryJson）</div>
                <pre class="json-pre">{{ prettyJson(d.diffSummaryJson) }}</pre>
              </div>
            </div>
          </div>
        </div>
        <p v-else class="empty-tip">当前状态下暂无草稿记录。</p>
      </div>

      <!-- 子模块 2：专业问卷画像批量导入与查询 -->
      <div v-if="adminSubTab === 'profiles'" class="admin-profiles-pane">
        <div class="admin-form-box">
          <h4>批量导入 / 更新专业多维属性画像（JSON 数组）</h4>
          <div class="row-gap" style="margin-bottom: 8px;">
            <input type="file" accept=".json,application/json" @change="onProfileJsonFileChange" />
            <span class="modal-sub">可选择本地 JSON 文件，或直接在下方粘贴数组</span>
          </div>
          <textarea
            v-model="profileUpsertJson"
            class="text-input full-input json-textarea"
            rows="6"
            placeholder='[{"jupasCode":"JS6004","sampleSize":12,"graduateSampleSize":3,"attributes":{"interest_field":{"工程與科技":8.5}}}]'
          ></textarea>
          <div class="admin-form-actions">
            <button class="btn orange sm" :disabled="adminLoading" @click="submitProfileUpsert">一键批量导入</button>
          </div>
        </div>

        <div class="admin-form-box">
          <h4>查询单门课程已入库画像</h4>
          <div class="row-gap">
            <input v-model="profileLookupCode" class="text-input sm-input" placeholder="输入 JUPAS 代码，如 JS4412" @keyup.enter="lookupAdminProfile" />
            <button class="btn sm blue" :disabled="adminLoading" @click="lookupAdminProfile">查询画像</button>
          </div>
          <pre v-if="profileLookupResult" class="json-pre" style="margin-top: 10px;">{{ JSON.stringify(profileLookupResult, null, 2) }}</pre>
        </div>
      </div>

      <!-- 子模块 3：{{ t('adminTabQuestionnaires') }}查看 -->
      <div v-if="adminSubTab === 'questionnaires'">
        <div class="admin-toolbar">
          <div class="row-gap">
            <input v-model="qFilterCode" class="text-input sm-input" placeholder="按 JUPAS 代码筛选" />
            <input v-model="qFilterYear" class="text-input sm-input" placeholder="按入学年份筛选" />
            <button class="btn sm blue" :disabled="adminLoading" @click="loadAdminQuestionnaires">查询脱敏样本</button>
          </div>
          <span class="modal-sub">共 {{ adminQuestionnaires.length }} 条（PII 隐私字段已由后端自动脱敏）</span>
        </div>
        <table v-if="adminQuestionnaires.length" class="data-table">
          <thead>
            <tr>
              <th>ID</th>
              <th>匿名/脱敏姓名</th>
              <th>脱敏邮箱</th>
              <th>{{ t('colUniProg') }}</th>
              <th>JUPAS</th>
              <th>入学年份</th>
              <th>六型人格 (W/S/C/I/R/E)</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="q in adminQuestionnaires" :key="q.id">
              <td>{{ q.id }}</td>
              <td>{{ q.maskedName || '-' }}</td>
              <td><code>{{ q.maskedEmail }}</code></td>
              <td>{{ q.universityName || '-' }} · {{ q.programmeFullName || '-' }}</td>
              <td><strong class="code-tag">{{ q.jupasCode || '-' }}</strong></td>
              <td>{{ q.entryYear || '-' }}</td>
              <td>{{ [q.personalityW, q.personalityS, q.personalityC, q.personalityI, q.personalityR, q.personalityE].map(v => v ?? '-').join(' / ') }}</td>
            </tr>
          </tbody>
        </table>
        <p v-else class="empty-tip">暂无符合条件的问卷样本。</p>
      </div>
    </section>

    <!-- 课程收生要求、计分公式与科目权重可视化编辑弹窗（非技术人员零 JSON 编辑） -->
    <div v-if="editProgModalOpen" class="modal-mask" @click.self="editProgModalOpen = false">
      <div class="modal-card wide-modal">
        <div class="modal-head">
          <h3>{{ editProgIsNew ? '新增 JUPAS 课程' : '编辑课程：' + editProgForm.jupasCode }}</h3>
          <button class="btn-close dark" @click="editProgModalOpen = false">×</button>
        </div>
        <div class="modal-body">
          <div class="admin-form-grid">
            <div>
              <label class="modal-label">JUPAS 代码 *</label>
              <input v-model="editProgForm.jupasCode" class="text-input full-input" :disabled="!editProgIsNew" placeholder="如：JS6004" />
            </div>
            <div>
              <label class="modal-label">院校 *</label>
              <input v-model="editProgForm.institution" class="text-input full-input" placeholder="如：HKU / CUHK" />
            </div>
            <div>
              <label class="modal-label">中文名称</label>
              <input v-model="editProgForm.nameZh" class="text-input full-input" />
            </div>
            <div>
              <label class="modal-label">英文名称</label>
              <input v-model="editProgForm.nameEn" class="text-input full-input" />
            </div>
            <div class="span-2">
              <label class="modal-label">计分公式（1~37 标准化规则）</label>
              <select v-model.number="editProgForm.calculationMethodId" class="text-input full-input">
                <option v-for="m in adminMethods" :key="m.id" :value="m.id">#{{ m.id }} · {{ m.name }}</option>
              </select>
            </div>
            <div>
              <label class="modal-label">中位数 (Median)</label>
              <input v-model="editProgForm.median" type="number" step="0.1" class="text-input full-input" />
            </div>
            <div>
              <label class="modal-label">下四分位 (Lower Quartile)</label>
              <input v-model="editProgForm.lowerQuartile" type="number" step="0.1" class="text-input full-input" />
            </div>
          </div>

          <div class="drawer-section" style="margin-top: 8px;">
            <div class="drawer-section-title">最低收生要求（Minimum Requirements）</div>
            <div class="weight-grid">
              <div><label class="modal-label">中文最低</label><input v-model.number="editProgForm.minChi" type="number" min="0" max="7" class="text-input full-input" /></div>
              <div><label class="modal-label">英文最低</label><input v-model.number="editProgForm.minEng" type="number" min="0" max="7" class="text-input full-input" /></div>
              <div><label class="modal-label">数学最低</label><input v-model.number="editProgForm.minMathCp" type="number" min="0" max="7" class="text-input full-input" /></div>
              <div><label class="modal-label">M1/M2 最低</label><input v-model.number="editProgForm.minM1M2" type="number" min="0" max="7" class="text-input full-input" /></div>
            </div>
            <div class="admin-form-grid">
              <div><label class="modal-label">选修要求 1</label><input v-model="editProgForm.elective1" class="text-input full-input" placeholder='如：subj="BIO" or "CHEM", low=3' /></div>
              <div><label class="modal-label">选修要求 2</label><input v-model="editProgForm.elective2" class="text-input full-input" /></div>
            </div>
          </div>

          <div class="drawer-section" style="margin-top: 8px;">
            <div class="drawer-section-title">科目比重（Weighting，默认 1.0）</div>
            <div class="weight-grid">
              <div v-for="col in adminWeightCols" :key="col.key">
                <label class="modal-label">{{ col.label }}</label>
                <input v-model.number="editProgForm.weights[col.key]" type="number" step="0.05" min="0" max="5" class="text-input full-input" />
              </div>
            </div>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn" @click="editProgModalOpen = false">取消</button>
          <button class="btn orange" :disabled="adminLoading" @click="saveEditedProgramme">
            {{ adminLoading ? '保存中...' : '保存并立即生效' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 登录 / 注册弹窗 -->
    <div v-if="showAuthModal" class="modal-mask" @click.self="showAuthModal = false">
      <div class="modal-card">
        <div class="modal-head">
          <h3>{{ authMode === 'login' ? t('loginModalTitle') : t('registerModalTitle') }}</h3>
          <button class="btn-close dark" @click="showAuthModal = false">×</button>
        </div>
        <div class="auth-tabs">
          <button :class="['auth-tab', { active: authMode === 'login' }]" @click="authMode = 'login'; authError = ''">登录</button>
          <button :class="['auth-tab', { active: authMode === 'register' }]" @click="authMode = 'register'; authError = ''">注册</button>
        </div>
        <div v-if="authError" class="auth-err">{{ authError }}</div>
        <div class="modal-body">
          <template v-if="authMode === 'login'">
            <label class="modal-label">用户名或邮箱</label>
            <input v-model="authForm.account" class="text-input full-input" placeholder="请输入用户名或邮箱" @keyup.enter="submitAuth" />
            <label class="modal-label">密码</label>
            <input v-model="authForm.password" type="password" class="text-input full-input" placeholder="请输入密码" @keyup.enter="submitAuth" />
          </template>
          <template v-else>
            <label class="modal-label">用户名（3~32 位）</label>
            <input v-model="authForm.username" class="text-input full-input" placeholder="输入用户名" />
            <label class="modal-label">邮箱</label>
            <input v-model="authForm.email" type="email" class="text-input full-input" placeholder="name@example.com" />
            <label class="modal-label">密码（至少 6 位）</label>
            <input v-model="authForm.password" type="password" class="text-input full-input" placeholder="设置登录密码" @keyup.enter="submitAuth" />
          </template>
        </div>
        <div class="modal-foot">
          <button class="btn" @click="showAuthModal = false">取消</button>
          <button class="btn orange" :disabled="authLoading" @click="submitAuth">
            {{ authLoading ? t('submitting') : (authMode === 'login' ? t('submitLogin') : t('submitRegister')) }}
          </button>
        </div>
      </div>
    </div>

    <!-- 保存组合详情弹窗 -->
    <div v-if="detailProfile" class="modal-mask" @click.self="detailProfile = null">
      <div class="modal-card wide-modal">
        <div class="modal-head">
          <div>
            <h3>{{ detailProfile.profileName }}</h3>
            <span class="modal-sub">
              {{ detailProfile.isLastUsed ? '当前默认（最近使用）' : '已保存组合' }} ·
              {{ currentUser ? '云端账号保存' : '浏览器本地缓存' }}
              <template v-if="detailProfile.updatedAt"> · 更新于 {{ formatDateTime(detailProfile.updatedAt) }}</template>
            </span>
          </div>
          <button class="btn-close dark" @click="detailProfile = null">×</button>
        </div>
        <div class="modal-body detail-grid">
          <div class="detail-section">
            <h4>DSE 科目与成绩（{{ Object.keys(detailProfile.payload?.grades || {}).length }} 科）</h4>
            <div class="detail-tags">
              <span v-for="(g, subj) in (detailProfile.payload?.grades || {})" :key="subj" class="detail-tag">
                {{ subjectLabel(subj) }}：<strong>{{ g }}</strong>
              </span>
            </div>
          </div>
          <div class="detail-section">
            <h4>工作元素排位前 3</h4>
            <div class="detail-tags">
              <span v-for="(p, idx) in (detailProfile.payload?.selectedTopPriorities || [])" :key="p" class="detail-tag alt">
                #{{ idx + 1 }} {{ p }}
              </span>
              <span v-if="!(detailProfile.payload?.selectedTopPriorities || []).length" class="muted-text">未设置</span>
            </div>
          </div>
          <div class="detail-section">
            <h4>六型人格配置（{{ detailProfile.payload?.usePersonality ? '已启用' : '未启用' }}）</h4>
            <div v-if="detailProfile.payload?.personalityScores" class="detail-tags">
              <span v-for="(val, k) in detailProfile.payload.personalityScores" :key="k" class="detail-tag">
                {{ k }}：<strong>{{ val }}</strong>
              </span>
            </div>
          </div>
          <div class="detail-section">
            <h4>意向 JUPAS 代码与排序方案</h4>
            <p class="detail-line">意向代码：<code>{{ detailProfile.payload?.targetCodesText || DEFAULT_TARGET_CODES }}</code></p>
            <p class="detail-line">Top 20 排序模式：<code>{{ detailProfile.payload?.top20SortMode || 'best_fit' }}</code></p>
          </div>
        </div>
        <div class="modal-foot">
          <button class="btn danger-outline" @click="handleDeleteProfile(detailProfile); detailProfile = null">删除组合</button>
          <div class="foot-right">
            <button class="btn" @click="detailProfile = null">关闭</button>
            <button class="btn orange" @click="applySavedProfile(detailProfile); detailProfile = null">立即套用并算分</button>
          </div>
        </div>
      </div>
    </div>

    <!-- 右侧抽屉 3：课程计分与录取详情（替代行内/右侧展开） -->
    <div v-if="detailCourse" class="drawer-mask" @click.self="detailCourse = null">
      <aside class="drawer-panel wide-drawer">
        <div class="drawer-head grad-head">
          <div>
            <div class="detail-head-tags">
              <strong class="code-tag">{{ detailCourse.jupasCode }}</strong>
              <span class="uni-tag">{{ detailCourse.institution }}</span>
              <span :class="['badge', detailCourse.gapStatus]">{{ formatStatus(detailCourse.gapStatus) }}</span>
            </div>
            <h3 style="margin-top:6px;">{{ progName(detailCourse) }}</h3>
          </div>
          <button class="btn-close dark" @click="detailCourse = null">×</button>
        </div>

        <div class="drawer-body">
          <!-- 顶部渐变指标卡 -->
          <div class="detail-kpi-grid">
            <div class="detail-kpi kpi-indigo">
              <span class="kpi-label">{{ t('colWeightedTotal') }}</span>
              <strong class="kpi-val">{{ detailCourse.weightedTotal ?? t('pendingConfig') }}</strong>
            </div>
            <div class="detail-kpi kpi-sky">
              <span class="kpi-label">{{ t('colMedLq') }}</span>
              <strong class="kpi-val">{{ detailCourse.median ?? '-' }} / {{ detailCourse.lowerQuartile ?? '-' }}</strong>
            </div>
            <div class="detail-kpi kpi-violet">
              <span class="kpi-label">{{ t('selectivityShort') }}</span>
              <strong class="kpi-val">{{ detailCourse.selectivityPct != null ? Math.round(detailCourse.selectivityPct) + '%' : '-' }}</strong>
            </div>
            <div class="detail-kpi kpi-coral">
              <span class="kpi-label">{{ t('matchShort') }}</span>
              <strong class="kpi-val">{{ detailCourse.compositeRankScore ?? '-' }}</strong>
            </div>
          </div>

          <div class="formula-banner" v-if="detailCourse.formulaBreakdown">
            <div class="formula-title">
              {{ t('formulaHeaderPrefix') }} ({{ t('formulaRuleLabel') }}: {{ lz(detailCourse.calculationMethodName) }} · {{ t('formulaOrderNote') }})
            </div>
            <code class="formula-expr">{{ lz(detailCourse.formulaBreakdown) }}</code>
          </div>

          <div v-if="detailCourse.steps && detailCourse.steps.length" class="drawer-section">
            <div class="drawer-section-title">{{ t('stepDetailTitle') }}</div>
            <div class="table-wrap">
              <table class="data-table compact-table">
                <thead>
                  <tr>
                    <th>{{ t('colSubject') }}</th>
                    <th>{{ t('colRawGrade') }}</th>
                    <th>{{ t('colConverted') }}</th>
                    <th>{{ t('colWeight') }}</th>
                    <th>{{ t('colWeighted') }}</th>
                    <th>{{ t('colRole') }}</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="s in detailCourse.steps" :key="s.subject + '_' + s.role">
                    <td><strong>{{ s.subject }}</strong></td>
                    <td>{{ s.rawGrade }}</td>
                    <td>{{ s.convertedScore }}</td>
                    <td>×{{ s.weight }}</td>
                    <td><strong class="score-num">{{ s.weightedScore }}</strong></td>
                    <td><span class="badge">{{ formatRoleZh(s.role) }}</span></td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>

          <div class="explain-grid">
            <div class="explain-item"><strong>{{ t('gapFormulaTitle') }}</strong>{{ buildGapFormulaZh(detailCourse) }}</div>
            <div class="explain-item"><strong>{{ t('selectivityFormulaTitle') }}</strong>{{ buildSelectivityFormulaZh(detailCourse) }}</div>
            <div class="explain-item"><strong>{{ t('matchFormulaTitle') }}</strong>{{ buildMatchFormulaZh(detailCourse) }}</div>
          </div>

          <div v-if="detailCourse.notes && detailCourse.notes.length" class="formula-notes">
            <strong>{{ t('systemNotesLabel') }}</strong>{{ lz(detailCourse.notes.join('；')) }}
          </div>
        </div>

        <div class="drawer-foot between-foot">
          <button class="btn grad-ai" @click="openAiFloat(detailCourse)">
            ✦ {{ t('askAiAboutCourse') }}
          </button>
          <button class="btn ghost-btn" @click="detailCourse = null">{{ t('close') }}</button>
        </div>
      </aside>
    </div>

    <!-- 右下角 AI 升学顾问追问浮窗 -->
    <div class="ai-float-anchor">
      <div v-if="aiFloatOpen" class="ai-float-window">
        <div class="ai-float-head">
          <div>
            <div class="ai-float-title">✦ {{ t('aiFloatTitle') }}</div>
            <div class="ai-float-sub">{{ t('aiFloatSub') }}</div>
          </div>
          <div class="ai-head-actions">
            <button
              v-if="aiActiveCourse"
              class="ai-head-btn"
              @click="clearChat(aiActiveCourse.jupasCode)"
              :title="t('clearChat')"
            >{{ t('clearChat') }}</button>
            <button class="ai-head-btn close-x" @click="aiFloatOpen = false">×</button>
          </div>
        </div>

        <div class="ai-course-bar">
          <select v-model="aiActiveCode" class="ai-course-select">
            <option value="" disabled>{{ t('aiSelectCourse') }}</option>
            <option v-for="c in aiCourseOptions" :key="c.jupasCode" :value="c.jupasCode">
              {{ c.jupasCode }} · {{ c.institution }} · {{ progName(c) }}
            </option>
          </select>
          <div v-if="aiActiveCourse" class="ai-course-meta">
            <span :class="['badge', aiActiveCourse.gapStatus]">{{ formatStatus(aiActiveCourse.gapStatus) }}</span>
            <span class="ai-score-mini">{{ aiActiveCourse.weightedTotal ?? '-' }} / {{ t('medianShort') }} {{ aiActiveCourse.median ?? '-' }}</span>
          </div>
        </div>

        <div class="ai-float-messages" ref="aiMessagesEl">
          <template v-if="aiActiveCourse">
            <div v-if="!getMessages(aiActiveCourse).length && !aiLoading[aiActiveCourse.jupasCode]" class="ai-empty-state">
              <p>{{ t('aiWelcomeTip') }}</p>
              <button class="btn sm grad-ai" @click="fetchAiAdvice(aiActiveCourse)">
                ✦ {{ t('aiQuickSummaryBtn') }}
              </button>
            </div>
            <div
              v-for="(m, midx) in getMessages(aiActiveCourse)"
              :key="midx"
              :class="['float-msg', m.role]"
            >
              <div class="float-bubble">{{ m.content }}</div>
            </div>
            <div v-if="aiLoading[aiActiveCourse.jupasCode]" class="float-msg assistant">
              <div class="float-bubble typing">{{ t('chatThinking') }}</div>
            </div>
          </template>
          <div v-else class="ai-empty-state">
            <p>{{ t('aiNoCourseTip') }}</p>
          </div>
        </div>

        <div v-if="aiActiveCourse" class="ai-float-quick">
          <button
            v-for="q in quickQuestions"
            :key="q"
            class="quick-chip"
            :disabled="aiLoading[aiActiveCourse.jupasCode]"
            @click="sendFollowUp(aiActiveCourse, q)"
          >{{ q }}</button>
        </div>

        <div class="ai-float-input-row">
          <input
            v-model="aiFloatInput"
            class="ai-float-input"
            :placeholder="t('chatPlaceholder')"
            :disabled="!aiActiveCourse || aiLoading[aiActiveCourse.jupasCode]"
            @keyup.enter="submitFloatQuestion"
          />
          <button
            class="btn grad-ai ai-send-btn"
            :disabled="!aiActiveCourse || aiLoading[aiActiveCourse.jupasCode] || !aiFloatInput.trim()"
            @click="submitFloatQuestion"
          >{{ t('sendBtn') }}</button>
        </div>
      </div>

      <button class="ai-fab" @click="toggleAiFloat">
        <span class="ai-fab-icon">✦</span>
        <span>{{ t('aiFabLabel') }}</span>
      </button>
    </div>

    <footer class="disclaimer">
      {{ t('disclaimerDefault') }}
    </footer>
  </div>
</template>

<script setup>
import { reactive, ref, computed, onMounted, nextTick } from 'vue'
import { jupasApi, authApi, authStorage, adminApi } from './api'
import { LANG_STORAGE_KEY, LANG_OPTIONS, MESSAGES, SUBJECT_NAMES, PRIORITY_LABELS, TRAIT_LABELS, DISCIPLINE_LABELS, PRESET_LABELS, QUICK_QUESTIONS, formatRoleI18n, localizeZh } from './i18n'


// =========================================================================
// 多语言切换（繁體 zh-HK / 简体 zh-CN / English en）
// =========================================================================
try { localStorage.removeItem('rp_lang') } catch {}
const savedLang = localStorage.getItem(LANG_STORAGE_KEY)
const lang = ref(['zh-HK', 'zh-CN', 'en'].includes(savedLang) ? savedLang : 'zh-HK')
function setLang(code) {
  lang.value = code
  localStorage.setItem(LANG_STORAGE_KEY, code)
}
function t(key) {
  return MESSAGES[lang.value]?.[key] ?? MESSAGES['zh-HK']?.[key] ?? key
}
function lz(text) {
  return localizeZh(text, lang.value)
}
function progName(item) {
  if (!item) return ''
  if (lang.value === 'en') return item.nameEn || item.nameZh || item.jupasCode
  return lz(item.nameZh || item.nameEn || item.jupasCode)
}
function disciplineLabel(val) {
  return DISCIPLINE_LABELS[val]?.[lang.value] || val
}
function presetLabel(preset) {
  return PRESET_LABELS[preset.id]?.[lang.value] || lz(preset.name)
}
function priorityLabel(p) {
  return PRIORITY_LABELS[p]?.[lang.value] || p
}
function traitLabel(code) {
  return TRAIT_LABELS[code]?.[lang.value] || code
}

const activeTab = ref('top20')
const loading = ref(false)
const errorMsg = ref('')
const disclaimer = ref('')
const DEFAULT_TARGET_CODES = 'JS6004,JS6054,JS4412'
const targetCodesText = ref('')
const filterInstitution = ref('')
const filterDiscipline = ref('all')
const selectedPlanDisciplines = ref([])
function togglePlanDiscipline(val) {
  const idx = selectedPlanDisciplines.value.indexOf(val)
  if (idx >= 0) selectedPlanDisciplines.value.splice(idx, 1)
  else selectedPlanDisciplines.value.push(val)
}
const disciplineOptions = [
  { value: 'all',      label: '全部学科范畴', keywords: [] },
  { value: 'business', label: '商科 / 金融 / 会计', keywords: ['工商', '商學', '金融', '會計', '經濟', '市場', '管理', '銀行', '保險', '精算', '環球商業', '商業', '酒店', '旅遊'] },
  { value: 'eng_it',   label: '工程 / 电脑 / 科技', keywords: ['工學', '工程', '計算機', '電腦', '資訊', '數據', '人工智能', '科技', '機械', '電子', '土木', '航空', '創新'] },
  { value: 'medical',  label: '医疗 / 护理 / 健康', keywords: ['醫學', '中醫', '中藥', '護理', '藥劑', '牙醫', '獸醫', '生物醫學', '復康', '物理治療', '職業治療', '放射', '視光', '健康', '營養', '公共衛生', '言語'] },
  { value: 'science',  label: '理学 / 数学 / 生命', keywords: ['理學', '科研', '數學', '物理', '化學', '生物', '地球', '環境', '天文', '統計'] },
  { value: 'arts',     label: '人文 / 语言 / 传理', keywords: ['文學', '中文', '中國語言', '英文', '英語', '翻譯', '歷史', '哲學', '宗教', '藝術', '音樂', '新聞', '傳理', '電影', '媒體', '創意', '文化', '人類學'] },
  { value: 'soc_law',  label: '社科 / 法律 / 教育', keywords: ['社會', '心理', '政治', '政政', '地理', '法律', '法學', '教育', '體育', '犯罪', '輔導'] },
  { value: 'arch',     label: '建筑 / 测量 / 设计', keywords: ['建築', '測量', '園境', '城市', '設計', '房地產', '地產'] }
]
const sortBy = ref('selectivity')
const usePersonality = ref(false)
const personalityTraits = [
  { code: 'W', label: '务实执行 (W)' },
  { code: 'S', label: '社交助人 (S)' },
  { code: 'C', label: '创意表达 (C)' },
  { code: 'I', label: '探究分析 (I)' },
  { code: 'R', label: '规范条理 (R)' },
  { code: 'E', label: '领导开拓 (E)' }
]
const personalityScores = reactive({ W: 70, S: 70, C: 70, I: 70, R: 70, E: 70 })
const personalityPresets = [
  { name: '探究理科型 (I/R高)', scores: { W: 40, S: 20, C: 30, I: 95, R: 90, E: 30 } },
  { name: '商业领袖型 (E/W高)', scores: { W: 90, S: 60, C: 40, I: 50, R: 60, E: 95 } },
  { name: '助人社科型 (S/C高)', scores: { W: 30, S: 95, C: 85, I: 40, R: 30, E: 40 } },
  { name: '重置均衡',           scores: { W: 70, S: 70, C: 70, I: 70, R: 70, E: 70 } }
]
let personalityTimer = null
function onPersonalityInput() {
  if (personalityTimer) clearTimeout(personalityTimer)
  personalityTimer = setTimeout(() => {
    runAll()
  }, 180)
}
function applyPersonalityPreset(scores) {
  Object.assign(personalityScores, scores)
  runAll()
}
const top20SortMode = ref('best_fit')
const sortModes = computed(() => [
  { value: 'best_fit',    label: t('sortBestFit') },
  { value: 'selectivity', label: t('sortSelectivity') },
  { value: 'safe_first',  label: t('sortSafeFirst') },
  { value: 'stretch',     label: t('sortStretch') }
])

const priorityOptions = ['高薪', '成為專業人士', '快樂', '工作與生活平衡', '準時下班', '壓力低', '應用過往知識']
const selectedTopPriorities = ref(['成為專業人士'])

const allSubjectCatalog = [
  { code: 'CHI',     label: '中国语文' },
  { code: 'ENG',     label: '英国语文' },
  { code: 'MATH_CP', label: '数学' },
  { code: 'LS_CSD',  label: '公民与社会发展' },
  { code: 'MATH_M1', label: '数学 M1' },
  { code: 'MATH_M2', label: '数学 M2' },
  { code: 'PHY',     label: '物理' },
  { code: 'CHEM',    label: '化学' },
  { code: 'BIO',     label: '生物' },
  { code: 'ECON',    label: '经济' },
  { code: 'BAFS',    label: '企会财 BAFS' },
  { code: 'ICT',     label: '资讯及通讯科技 ICT' },
  { code: 'GEOG',    label: '地理' },
  { code: 'HIST',    label: '历史' },
  { code: 'CHIST',   label: '中国历史' },
  { code: 'CLIT',    label: '中国文学' },
  { code: 'LITENG',  label: '英语文学' },
  { code: 'ERS',     label: '伦理与宗教' },
  { code: 'THS',     label: '旅游与款待' },
  { code: 'VA',      label: '视觉艺术' },
  { code: 'MUSIC',   label: '音乐' },
  { code: 'PE',      label: '体育' },
  { code: 'DAT',     label: '设计与应用科技' }
]
const gradeOptions = ['5**', '5*', '5', '4', '3', '2', '1', 'U', 'Attained']

const subjectPresets = [
  {
    id: 'default_sci',
    name: '默认 · 经典理科 (物化生)',
    grades: { CHI: '5', ENG: '5', MATH_CP: '5', PHY: '5', CHEM: '5', BIO: '5' }
  },
  {
    id: 'eng_it',
    name: '理工 / 工程 IT (M2+物+ICT)',
    grades: { CHI: '5', ENG: '5', MATH_CP: '5', MATH_M2: '5', PHY: '5', ICT: '5' }
  },
  {
    id: 'business',
    name: '商科 / 金融 (M1+经济+BAFS)',
    grades: { CHI: '5', ENG: '5', MATH_CP: '5', MATH_M1: '5', ECON: '5', BAFS: '5' }
  },
  {
    id: 'arts_law',
    name: '文社 / 法政 (中史+世史+地理)',
    grades: { CHI: '5', ENG: '5', MATH_CP: '5', CHIST: '5', HIST: '5', GEOG: '5' }
  },
  {
    id: 'med_top',
    name: '医科组合 (物化生+M2)',
    grades: { CHI: '5', ENG: '5', MATH_CP: '5', MATH_M2: '5', BIO: '5', CHEM: '5', PHY: '5' }
  }
]

const activePresetId = ref('default_sci')
const grades = reactive({ ...subjectPresets[0].grades })

function applyPreset(preset) {
  activePresetId.value = preset.id
  const prevGrades = { ...grades }
  Object.keys(grades).forEach(k => delete grades[k])
  Object.entries(preset.grades).forEach(([k, defaultGrade]) => {
    grades[k] = prevGrades[k] !== undefined ? prevGrades[k] : defaultGrade
  })
  simSummary.value = null
  runAll()
}
const newSubject = ref('')
const newGrade = ref('5')

const subjectList = computed(() => Object.keys(grades))
const availableSubjects = computed(() => allSubjectCatalog.filter(s => !(s.code in grades)))

function subjectLabel(code) {
  const localized = SUBJECT_NAMES[code]?.[lang.value]
  if (localized) return `${localized} (${code})`
  const found = allSubjectCatalog.find(s => s.code === code)
  return found ? `${found.label} (${code})` : code
}

function addSubject() {
  if (!newSubject.value) return
  grades[newSubject.value] = newGrade.value
  newSubject.value = ''
  activePresetId.value = 'custom'
}

function removeSubject(code) {
  delete grades[code]
  activePresetId.value = 'custom'
  if (!subjectList.value.length) {
    gapResults.value = []
    top20Results.value = []
    eligibleItems.value = []
    simSummary.value = null
  }
}

function clearSubjects() {
  Object.keys(grades).forEach(k => delete grades[k])
  activePresetId.value = 'custom'
  gapResults.value = []
  top20Results.value = []
  eligibleItems.value = []
  simSummary.value = null
}

async function onDirectGradeChange(subj, val) {
  const prevGrade = grades[subj]
  const prevEligibleCount = eligibleItems.value.length
  const prevGapMap = {}
  gapResults.value.forEach(item => { prevGapMap[item.jupasCode] = item.gapStatus })

  grades[subj] = val
  activePresetId.value = 'custom'
  await runAll()

  const newEligibleCount = eligibleItems.value.length
  const delta = newEligibleCount - prevEligibleCount
  const deltaText = delta > 0
    ? `合资格学科 +${delta} 个（现 ${newEligibleCount} 个）`
    : (delta < 0 ? `合资格学科 ${delta} 个（现 ${newEligibleCount} 个）` : `合资格学科维持 ${newEligibleCount} 个`)

  const statusChanges = []
  gapResults.value.forEach(item => {
    const oldSt = prevGapMap[item.jupasCode]
    if (oldSt && oldSt !== item.gapStatus) {
      statusChanges.push(`${item.jupasCode} 由「${formatStatus(oldSt)}」变为「${formatStatus(item.gapStatus)}」`)
    }
  })
  simSummary.value = {
    headline: `${subjectLabel(subj)} 由 ${prevGrade} 调整为 ${val} 后，${deltaText}`,
    statusChanges
  }
}

const gapResults = ref([])
const top20Results = ref([])
const eligibleItems = ref([])
const weightProfile = ref(null)
const simSummary = ref(null)
const expanded = reactive({})
const inputDrawerTab = ref('grades')
const detailCourse = ref(null)
const aiFloatOpen = ref(false)
const aiActiveCode = ref('')
const aiFloatInput = ref('')
const aiMessagesEl = ref(null)

function openInputDrawer(tab = 'grades') {
  inputDrawerTab.value = tab
  showInputDrawer.value = true
}

function openDetailDrawer(item) {
  detailCourse.value = item
}

const aiCourseOptions = computed(() => {
  const seen = new Set()
  const out = []
  const addList = (arr) => {
    for (const c of (arr || [])) {
      if (c && c.jupasCode && !seen.has(c.jupasCode)) {
        seen.add(c.jupasCode)
        out.push(c)
      }
    }
  }
  if (detailCourse.value) addList([detailCourse.value])
  addList(top20Results.value)
  addList(gapResults.value)
  addList(eligibleItems.value)
  return out
})

const aiActiveCourse = computed(() => {
  if (!aiCourseOptions.value.length) return null
  if (aiActiveCode.value) {
    const found = aiCourseOptions.value.find(c => c.jupasCode === aiActiveCode.value)
    if (found) return found
  }
  return aiCourseOptions.value[0]
})

function scrollAiToBottom() {
  nextTick(() => {
    if (aiMessagesEl.value) {
      aiMessagesEl.value.scrollTop = aiMessagesEl.value.scrollHeight
    }
  })
}

function openAiFloat(item = null) {
  if (item && item.jupasCode) {
    aiActiveCode.value = item.jupasCode
  } else if (!aiActiveCode.value && aiCourseOptions.value.length) {
    aiActiveCode.value = aiCourseOptions.value[0].jupasCode
  }
  aiFloatOpen.value = true
  scrollAiToBottom()
}

function toggleAiFloat() {
  if (!aiFloatOpen.value) {
    openAiFloat(detailCourse.value || null)
  } else {
    aiFloatOpen.value = false
  }
}

async function submitFloatQuestion() {
  const course = aiActiveCourse.value
  const q = (aiFloatInput.value || '').trim()
  if (!course || !q) return
  aiFloatInput.value = ''
  await sendFollowUp(course, q)
  scrollAiToBottom()
}
const aiLoading = reactive({})
const chatOpen = reactive({})
const chatHistories = reactive({})
const chatInputs = reactive({})
const quickQuestions = computed(() => QUICK_QUESTIONS[lang.value] || QUICK_QUESTIONS['zh-HK'])

function getMessages(item) {
  const code = item.jupasCode
  if (!chatHistories[code]) {
    chatHistories[code] = item.aiAdvice ? [{ role: 'assistant', content: item.aiAdvice }] : []
  }
  return chatHistories[code]
}

function clearChat(code) {
  chatHistories[code] = []
  chatOpen[code] = false
}

function matchesDisciplineValues(item, values) {
  if (!values || !values.length) return true
  const text = (item.nameZh || '')
  return values.some(v => {
    const opt = disciplineOptions.find(d => d.value === v)
    return opt && opt.keywords.some(kw => text.includes(kw))
  })
}

const displayedTop20 = computed(() => {
  if (!selectedPlanDisciplines.value.length) return top20Results.value
  const pool = eligibleItems.value.filter(
    e => e.weightedTotal != null && e.median != null && e.median > 0 && e.selectivityPct != null
      && matchesDisciplineValues(e, selectedPlanDisciplines.value)
  )
  const byBest = (a, b) => (b.selectivityPct ?? 0) - (a.selectivityPct ?? 0)
  const byFit = (a, b) => (b.compositeRankScore ?? -1) - (a.compositeRankScore ?? -1) || byBest(a, b)
  const mode = top20SortMode.value
  if (mode === 'selectivity') {
    const realistic = pool.filter(e => e.gapStatus === 'safe' || e.gapStatus === 'borderline' || (e.weightedTotal / e.median) >= 0.85)
    return (realistic.length >= 6 ? realistic : pool).slice().sort(byBest).slice(0, 20)
  }
  if (mode === 'safe_first') {
    return pool.filter(e => e.gapStatus === 'safe').sort(byBest).slice(0, 20)
  }
  if (mode === 'stretch') {
    const bdr = pool.filter(e => e.gapStatus === 'borderline').sort(byBest)
    if (bdr.length >= 20) return bdr.slice(0, 20)
    const picked = new Set(bdr.map(x => x.jupasCode))
    const extra = pool.filter(e => e.gapStatus === 'below_target' && !picked.has(e.jupasCode) && (e.weightedTotal / e.median) >= 0.88).sort(byBest)
    return [...bdr, ...extra].slice(0, 20)
  }
  // best_fit: 冲稳保（6冲 + 8稳 + 6保）
  const chong = pool.filter(e => e.gapStatus === 'borderline').sort(byFit).slice(0, 6)
  const safeAll = pool.filter(e => e.gapStatus === 'safe')
  const wen = safeAll.filter(e => (e.weightedTotal / e.median) <= 1.12).sort(byFit).slice(0, 8)
  const picked = new Set()
  const merged = []
  for (const x of [...chong, ...wen]) {
    if (!picked.has(x.jupasCode)) { picked.add(x.jupasCode); merged.push(x) }
  }
  for (const x of safeAll.filter(e => !picked.has(e.jupasCode)).sort(byFit)) {
    if (merged.length >= 20) break
    picked.add(x.jupasCode); merged.push(x)
  }
  if (merged.length < 20) {
    for (const x of pool.filter(e => !picked.has(e.jupasCode)).sort(byFit)) {
      if (merged.length >= 20) break
      picked.add(x.jupasCode); merged.push(x)
    }
  }
  return merged
})

const filteredEligibleItems = computed(() => {
  if (filterDiscipline.value === 'all') return eligibleItems.value
  const opt = disciplineOptions.find(d => d.value === filterDiscipline.value)
  if (!opt || !opt.keywords.length) return eligibleItems.value
  return eligibleItems.value.filter(item => {
    const text = (item.nameZh || '')
    return opt.keywords.some(kw => text.includes(kw))
  })
})

function gapDiffClass(diff) {
  if (diff > 0) return 'safe'
  if (diff < 0) return 'below_target'
  return 'borderline'
}

function formatGapDiff(diff) {
  const rounded = Math.round(diff * 100) / 100
  if (lang.value === 'en') {
    if (rounded > 0) return `+${rounded} above`
    if (rounded < 0) return `${Math.abs(rounded)} below`
    return 'At median'
  }
  if (lang.value === 'zh-CN') {
    if (rounded > 0) return `高出 +${rounded} 分`
    if (rounded < 0) return `欠 ${Math.abs(rounded)} 分`
    return '刚好达中位'
  }
  if (rounded > 0) return `高出 +${rounded} 分`
  if (rounded < 0) return `欠 ${Math.abs(rounded)} 分`
  return '剛好達中位'
}

function formatStatus(s) { return formatStatusZh(s) }

function buildInput(includeAi = false, overrideCodes = null) {
  const rawCodes = (targetCodesText.value || '').trim() || DEFAULT_TARGET_CODES
  const codes = overrideCodes ?? rawCodes.split(/[,，\s]+/).map(s => s.trim().toUpperCase()).filter(Boolean).slice(0, 20)
  const workPriorityRanks = {}
  selectedTopPriorities.value.forEach((p, idx) => { workPriorityRanks[p] = idx + 1 })
  return {
    grades: { ...grades },
    personalityScores: usePersonality.value ? { ...personalityScores } : null,
    dimensionScores: null,
    workPriorityRanks,
    targetJupasCodes: codes,
    includeAiAdvice: includeAi
  }
}

async function runGapOnly() {
  if (!subjectList.value.length) { errorMsg.value = '请先添加至少一门 DSE 科目成绩。'; return }
  loading.value = true
  errorMsg.value = ''
  try {
    const gapRes = await jupasApi.gapAnalysis(buildInput(false))
    gapResults.value = gapRes.results || []
    disclaimer.value = gapRes.disclaimer || disclaimer.value
  } catch (err) {
    errorMsg.value = '意向分析失败：' + (err?.response?.data?.message || err.message || '请确认后端 8080 端口运行中')
  } finally {
    loading.value = false
  }
}

async function runAll() {
  if (!subjectList.value.length) { errorMsg.value = '请先添加至少一门 DSE 科目成绩。'; return }
  loading.value = true
  errorMsg.value = ''
  try {
    const input = buildInput(false)
    const [gapRes, topRes] = await Promise.all([
      jupasApi.gapAnalysis(input),
      jupasApi.top20(input, top20SortMode.value)
    ])
    gapResults.value = gapRes.results || []
    top20Results.value = topRes.top20 || []
    weightProfile.value = topRes.weightProfile || null
    disclaimer.value = topRes.disclaimer || gapRes.disclaimer || disclaimer.value
    await loadEligible()
  } catch (err) {
    errorMsg.value = 'API 调用失败：' + (err?.response?.data?.message || err.message || '请确认 Java 后端已在 8080 端口启动')
  } finally {
    loading.value = false
  }
}

function buildWorkPriorityRanks() {
  const ranks = {}
  selectedTopPriorities.value.forEach((p, idx) => { ranks[p] = idx + 1 })
  return ranks
}

async function fetchAiAdvice(item) {
  const code = item.jupasCode
  chatOpen[code] = true
  aiLoading[code] = true
  errorMsg.value = ''
  try {
    const res = await jupasApi.aiChat({
      jupasCode: code,
      grades: { ...grades },
      workPriorityRanks: buildWorkPriorityRanks(),
      history: [],
      question: ''
    })
    const ans = res?.answer || '未返回建议，请检查 LLM_API_KEY 配置。'
    item.aiAdvice = ans
    chatHistories[code] = [{ role: 'assistant', content: ans }]
    scrollAiToBottom()
  } catch (err) {
    errorMsg.value = `生成 ${code} AI 建议失败：` + (err?.response?.data?.message || err.message)
  } finally {
    aiLoading[code] = false
  }
}

async function sendFollowUp(item, presetQuestion = null) {
  const code = item.jupasCode
  const q = (presetQuestion ?? chatInputs[code] ?? '').trim()
  if (!q || aiLoading[code]) return

  chatOpen[code] = true
  const history = [...getMessages(item)]
  chatHistories[code].push({ role: 'user', content: q })
  if (!presetQuestion) chatInputs[code] = ''

  aiLoading[code] = true
  errorMsg.value = ''
  try {
    const workPriorityRanks = {}
    selectedTopPriorities.value.forEach((p, idx) => { workPriorityRanks[p] = idx + 1 })
    const res = await jupasApi.aiChat({
      jupasCode: code,
      grades: { ...grades },
      workPriorityRanks,
      history,
      question: q
    })
    chatHistories[code].push({ role: 'assistant', content: res.answer || '暂未收到回复。' })
    scrollAiToBottom()
  } catch (err) {
    const msg = err?.response?.data?.message || err.message
    chatHistories[code].push({ role: 'assistant', content: '追问失败：' + msg })
  } finally {
    aiLoading[code] = false
  }
}

async function adjustSubject(subj, delta) {
  if (loading.value) return
  loading.value = true
  errorMsg.value = ''
  try {
    const res = await jupasApi.simulate({
      baseInput: buildInput(false),
      adjustments: { [subj]: delta }
    })
    Object.assign(grades, res.adjustedGrades)
    simSummary.value = { newlyEligibleCount: res.newlyEligibleCount }
    const input = buildInput(false)
    const [gapRes, topRes] = await Promise.all([
      jupasApi.gapAnalysis(input),
      jupasApi.top20(input, top20SortMode.value)
    ])
    gapResults.value = gapRes.results || []
    top20Results.value = topRes.top20 || []
    weightProfile.value = topRes.weightProfile || null
    await loadEligible()
  } catch (err) {
    errorMsg.value = '模拟调用失败：' + (err?.response?.data?.message || err.message)
  } finally {
    loading.value = false
  }
}

async function loadEligible() {
  try {
    const res = await jupasApi.eligible({
      studentInput: buildInput(false),
      institution: filterInstitution.value || null,
      categoryId: null,
      sortBy: sortBy.value
    })
    eligibleItems.value = res.items || []
  } catch (err) {
    errorMsg.value = '筛选合资格清单失败：' + (err?.response?.data?.message || err.message)
  }
}


async function changeTop20Mode(mode) {
  top20SortMode.value = mode
  if (!subjectList.value.length) return
  loading.value = true
  errorMsg.value = ''
  try {
    const topRes = await jupasApi.top20(buildInput(false), mode)
    top20Results.value = topRes.top20 || []
    weightProfile.value = topRes.weightProfile || weightProfile.value
  } catch (err) {
    errorMsg.value = '切换排序方案失败：' + (err?.response?.data?.message || err.message)
  } finally {
    loading.value = false
  }
}

function toggleExpand(code) {
  expanded[code] = !expanded[code]
}

function formatRoleZh(role) {
  return formatRoleI18n(role, lang.value)
}

function formatStatusZh(status) {
  const keyMap = { safe: 'statusSafe', borderline: 'statusBorderline', below_target: 'statusReach', reach: 'statusReach', ineligible: 'statusIneligible', threshold_not_configured: 'statusUnknown', pending_config: 'statusUnknown', unknown: 'statusUnknown' }
  return keyMap[status] ? t(keyMap[status]) : (status || '-')
}

function buildGapFormulaZh(item) {
  if (item.weightedTotal == null || item.median == null) {
    if (lang.value === 'en') return 'Missing historical median or scoring rule; gap cannot be calculated.'
    return lang.value === 'zh-CN' ? '该课程暂缺历史中位数或计分条件，无法计算落差。' : '該課程暫缺歷史中位數或計分條件，無法計算落差。'
  }
  const diff = (item.weightedTotal - item.median).toFixed(2)
  const sign = Number(diff) >= 0 ? `+${diff}` : diff
  if (lang.value === 'en') {
    const lqTxt = item.lowerQuartile != null
      ? `LQ ${item.lowerQuartile} (borderline ≥ ${(item.lowerQuartile - 1.0).toFixed(2)})`
      : `No LQ (borderline = Median × 94% = ${(item.median * 0.94).toFixed(2)})`
    return `Weighted total ${item.weightedTotal} − Median ${item.median} = ${sign}; Safe ≥ ${item.median}, ${lqTxt} → Status: ${formatStatusZh(item.gapStatus)}.`
  }
  if (lang.value === 'zh-CN') {
    const lqTxt = item.lowerQuartile != null
      ? `下四分位 ${item.lowerQuartile}（边缘线 = ${item.lowerQuartile} − 1.0 = ${(item.lowerQuartile - 1.0).toFixed(2)}）`
      : `无下四分位，边缘线按中位数×94% = ${(item.median * 0.94).toFixed(2)}`
    return `你的加权总分 ${item.weightedTotal} − 参考中位数 ${item.median} = ${sign} 分；稳阵门槛 ≥ 中位数（${item.median}），${lqTxt} → 判定为「${formatStatusZh(item.gapStatus)}」。`
  }
  const lqTxt = item.lowerQuartile != null
    ? `下四分位 ${item.lowerQuartile}（邊緣線 = ${item.lowerQuartile} − 1.0 = ${(item.lowerQuartile - 1.0).toFixed(2)}）`
    : `無下四分位，邊緣線按中位數×94% = ${(item.median * 0.94).toFixed(2)}`
  return `你的加權總分 ${item.weightedTotal} − 參考中位數 ${item.median} = ${sign} 分；穩陣門檻 ≥ 中位數（${item.median}），${lqTxt} → 判定為「${formatStatusZh(item.gapStatus)}」。`
}

function buildSelectivityFormulaZh(item) {
  if (item.selectivityPct == null) {
    if (lang.value === 'en') return 'No cross-university selectivity available (missing median or max score).'
    return lang.value === 'zh-CN' ? '暂无跨校门槛率（缺少中位数或满分基准）。' : '暫無跨校門檻率（缺少中位數或滿分基準）。'
  }
  if (lang.value === 'en') {
    return `${Math.round(item.selectivityPct)}% (derived from Median ${item.median ?? '-'} ÷ Full 5** Max ${item.maxPossibleScore ?? '-'} normalized to a 7-point scale across 7-pt and 8.5-pt systems).`
  }
  if (lang.value === 'zh-CN') {
    return `门槛率 ${Math.round(item.selectivityPct)}%（由中位数 ${item.median ?? '-'} ÷ 该课程全 5** 满分 ${item.maxPossibleScore ?? '-'} 反推平均所需等效 DSE 等级，再 ÷ 7 × 100%，用以消除 7 分制与 8.5 分制差异）。`
  }
  return `門檻率 ${Math.round(item.selectivityPct)}%（由中位數 ${item.median ?? '-'} ÷ 該課程全 5** 滿分 ${item.maxPossibleScore ?? '-'} 反推平均所需等效 DSE 等級，再 ÷ 7 × 100%，用以消除 7 分制與 8.5 分制差異）。`
}

function buildMatchFormulaZh(item) {
  const parts = []
  if (lang.value === 'en') {
    if (item.compositeRankScore != null) parts.push(`Composite ${item.compositeRankScore}`)
    if (item.personalityFitPct != null) parts.push(`Personality Fit ${Math.round(item.personalityFitPct)}%`)
    if (item.attributeMatchPct != null) parts.push(`Survey Match ${Math.round(item.attributeMatchPct)}%`)
    if (item.professionalBoostApplied) parts.push('Professional/High-Salary Boost Applied')
    return parts.length ? parts.join(' | ') + ' (11-dim dynamic weighting + elective affinity).' : 'Computed from DSE fit and 11-dim base weights.'
  }
  const isCN = lang.value === 'zh-CN'
  if (item.compositeRankScore != null) parts.push((isCN ? '综合匹配分 ' : '綜合匹配分 ') + item.compositeRankScore)
  if (item.personalityFitPct != null) parts.push((isCN ? '六型人格契合度 ' : '六型人格契合度 ') + Math.round(item.personalityFitPct) + '%')
  if (item.attributeMatchPct != null) parts.push((isCN ? '问卷画像接近度 ' : '問卷畫像接近度 ') + Math.round(item.attributeMatchPct) + '%')
  if (item.professionalBoostApplied) parts.push(isCN ? '已触发「高薪／专业人士」11 维动态占重加权' : '已觸發「高薪／專業人士」11 維動態佔重加權')
  return parts.length
    ? parts.join(' ｜ ') + (isCN ? '（按 11 维动态占重加权平均，并结合选修科亲和度微调）。' : '（按 11 維動態佔重加權平均，並結合選修科親和度微調）。')
    : (isCN ? '按 DSE 成绩配合度与 11 维基础占重计算。' : '按 DSE 成績配合度與 11 維基礎佔重計算。')
}


// =========================================================================
// 登录认证 & 多套输入组合保存 / 本地缓存（默认恢复最后一次保存）
// =========================================================================
const LOCAL_PROFILES_KEY = 'rp_saved_profiles_v1'
const currentUser = ref(null)
const showAuthModal = ref(false)
const authMode = ref('login')
const authLoading = ref(false)
const authError = ref('')
const authForm = reactive({ account: '', username: '', email: '', password: '' })

const savedProfiles = ref([])
const activeSavedProfileId = ref(null)
const saveProfileName = ref('')
const savingProfile = ref(false)
const detailProfile = ref(null)
const showInputDrawer = ref(false)
const showProfilesDrawer = ref(false)
const activeSavedProfileName = computed(() => {
  const found = savedProfiles.value.find((p) => p.id === activeSavedProfileId.value)
  return found ? found.profileName : ''
})

function openAuthModal(mode = 'login') {
  authMode.value = mode
  authError.value = ''
  authForm.password = ''
  showAuthModal.value = true
}

function captureCurrentPayload() {
  return {
    grades: { ...grades },
    selectedTopPriorities: [...selectedTopPriorities.value],
    usePersonality: usePersonality.value,
    personalityScores: { ...personalityScores },
    targetCodesText: targetCodesText.value,
    top20SortMode: top20SortMode.value
  }
}

function applyPayloadSnapshot(payload) {
  if (!payload || typeof payload !== 'object') return
  if (payload.grades && typeof payload.grades === 'object' && Object.keys(payload.grades).length) {
    Object.keys(grades).forEach((k) => delete grades[k])
    Object.entries(payload.grades).forEach(([k, v]) => { grades[k] = v })
    activePresetId.value = ''
  }
  if (Array.isArray(payload.selectedTopPriorities)) {
    selectedTopPriorities.value = [...payload.selectedTopPriorities]
  }
  if (typeof payload.usePersonality === 'boolean') {
    usePersonality.value = payload.usePersonality
  }
  if (payload.personalityScores && typeof payload.personalityScores === 'object') {
    Object.assign(personalityScores, payload.personalityScores)
  }
  if (typeof payload.targetCodesText === 'string') {
    targetCodesText.value = payload.targetCodesText
  }
  if (typeof payload.top20SortMode === 'string') {
    top20SortMode.value = payload.top20SortMode
  }
}

function loadLocalProfiles() {
  try {
    const raw = localStorage.getItem(LOCAL_PROFILES_KEY)
    const parsed = raw ? JSON.parse(raw) : []
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

function persistLocalProfiles(list) {
  try {
    localStorage.setItem(LOCAL_PROFILES_KEY, JSON.stringify(list))
  } catch { /* ignore quota error */ }
}

async function refreshSavedProfiles(applyLastUsed = false) {
  if (currentUser.value) {
    try {
      const res = await authApi.listProfiles()
      savedProfiles.value = res.items || []
      const last = res.lastUsedProfile || savedProfiles.value.find((p) => p.isLastUsed) || savedProfiles.value[0]
      if (applyLastUsed && last) {
        activeSavedProfileId.value = last.id
        saveProfileName.value = last.profileName
        applyPayloadSnapshot(last.payload)
      }
      return
    } catch {
      // 回退本地
    }
  }
  const local = loadLocalProfiles()
  savedProfiles.value = local
  const last = local.find((p) => p.isLastUsed) || local[0]
  if (applyLastUsed && last) {
    activeSavedProfileId.value = last.id
    saveProfileName.value = last.profileName
    applyPayloadSnapshot(last.payload)
  }
}

async function handleSaveProfile(overwriteCurrent = false) {
  const name = (saveProfileName.value || '').trim() || `组合 ${savedProfiles.value.length + 1}`
  const payload = captureCurrentPayload()
  savingProfile.value = true
  errorMsg.value = ''
  try {
    if (currentUser.value) {
      const saved = await authApi.saveProfile({
        id: overwriteCurrent ? activeSavedProfileId.value : null,
        profileName: name,
        payload
      })
      activeSavedProfileId.value = saved.id
      saveProfileName.value = saved.profileName
      await refreshSavedProfiles(false)
    } else {
      const now = new Date().toISOString()
      const list = loadLocalProfiles().map((p) => ({ ...p, isLastUsed: false }))
      if (overwriteCurrent && activeSavedProfileId.value != null) {
        const idx = list.findIndex((p) => p.id === activeSavedProfileId.value)
        if (idx >= 0) {
          list[idx] = { ...list[idx], profileName: name, payload, isLastUsed: true, updatedAt: now }
        } else {
          const id = 'local_' + Date.now()
          list.unshift({ id, profileName: name, payload, isLastUsed: true, createdAt: now, updatedAt: now })
          activeSavedProfileId.value = id
        }
      } else {
        const id = 'local_' + Date.now()
        list.unshift({ id, profileName: name, payload, isLastUsed: true, createdAt: now, updatedAt: now })
        activeSavedProfileId.value = id
      }
      persistLocalProfiles(list)
      saveProfileName.value = name
      savedProfiles.value = list
    }
  } catch (err) {
    errorMsg.value = '保存组合失败：' + (err?.response?.data?.message || err.message)
  } finally {
    savingProfile.value = false
  }
}

async function applySavedProfile(sp) {
  if (!sp) return
  activeSavedProfileId.value = sp.id
  saveProfileName.value = sp.profileName
  applyPayloadSnapshot(sp.payload)
  if (currentUser.value && typeof sp.id === 'number') {
    try {
      await authApi.activateProfile(sp.id)
      await refreshSavedProfiles(false)
    } catch { /* ignore */ }
  } else {
    const list = loadLocalProfiles().map((p) => ({ ...p, isLastUsed: p.id === sp.id }))
    persistLocalProfiles(list)
    savedProfiles.value = list
  }
  await runAll()
}

async function handleDeleteProfile(sp) {
  if (!sp) return
  try {
    if (currentUser.value && typeof sp.id === 'number') {
      await authApi.deleteProfile(sp.id)
      if (activeSavedProfileId.value === sp.id) activeSavedProfileId.value = null
      await refreshSavedProfiles(false)
    } else {
      const list = loadLocalProfiles().filter((p) => p.id !== sp.id)
      if (list.length && !list.some((p) => p.isLastUsed)) list[0].isLastUsed = true
      persistLocalProfiles(list)
      if (activeSavedProfileId.value === sp.id) activeSavedProfileId.value = null
      savedProfiles.value = list
    }
  } catch (err) {
    errorMsg.value = '删除组合失败：' + (err?.response?.data?.message || err.message)
  }
}

function openProfileDetail(sp) {
  detailProfile.value = sp
}

function formatDateTime(val) {
  if (!val) return ''
  return String(val).replace('T', ' ').slice(0, 19)
}

async function submitAuth() {
  authLoading.value = true
  authError.value = ''
  try {
    const res = authMode.value === 'login'
      ? await authApi.login({ account: authForm.account, password: authForm.password })
      : await authApi.register({ username: authForm.username, email: authForm.email, password: authForm.password })
    authStorage.setToken(res.token)
    currentUser.value = res.user
    showAuthModal.value = false
    await refreshSavedProfiles(true)
    await runAll()
  } catch (err) {
    authError.value = err?.response?.data?.message || err.message || '认证失败'
  } finally {
    authLoading.value = false
  }
}

async function handleLogout() {
  try {
    await authApi.logout()
  } catch { /* ignore */ }
  authStorage.clearToken()
  currentUser.value = null
  activeSavedProfileId.value = null
  if (activeTab.value === 'admin') activeTab.value = 'top20'
  await refreshSavedProfiles(true)
  await runAll()
}

async function bootstrapApp() {
  if (authStorage.getToken()) {
    try {
      currentUser.value = await authApi.me()
    } catch {
      authStorage.clearToken()
      currentUser.value = null
    }
  }
  await refreshSavedProfiles(true)
  await runAll()
}


// =========================================================================
// 管理员后台（草稿审批回写、画像批量导入、脱敏问卷查看）
// =========================================================================
const adminSubTab = ref('programmes')
const adminLoading = ref(false)
const adminNotice = ref('')
const adminError = ref('')
const draftStatusFilter = ref('DRAFT')
const adminDrafts = ref([])
const showCreateDraft = ref(false)
const draftForm = reactive({
  jupasCode: '',
  institution: '',
  nameZh: '',
  calculationMethodId: '',
  median: '',
  lowerQuartile: '',
  sourceUrl: '',
  subjectWeightsText: ''
})
const profileUpsertJson = ref('')
const profileLookupCode = ref('')
const profileLookupResult = ref(null)
const qFilterCode = ref('')
const qFilterYear = ref('')
const adminQuestionnaires = ref([])

function openAdminTab() {
  activeTab.value = 'admin'
  adminNotice.value = ''
  adminError.value = ''
  if (adminSubTab.value === 'programmes') loadAdminProgrammes()
  else if (adminSubTab.value === 'drafts') loadAdminDrafts()
  else if (adminSubTab.value === 'questionnaires') loadAdminQuestionnaires()
}

function prettyJson(raw) {
  if (!raw) return ''
  try {
    return JSON.stringify(typeof raw === 'string' ? JSON.parse(raw) : raw, null, 2)
  } catch {
    return String(raw)
  }
}

async function loadAdminDrafts() {
  adminLoading.value = true
  adminError.value = ''
  try {
    adminDrafts.value = await adminApi.listDrafts(draftStatusFilter.value)
  } catch (err) {
    adminError.value = '加载草稿失败：' + (err?.response?.data?.message || err.message)
  } finally {
    adminLoading.value = false
  }
}

async function submitNewDraft() {
  const code = (draftForm.jupasCode || '').trim().toUpperCase()
  if (!code) {
    adminError.value = '请填写 JUPAS 代码'
    return
  }
  const payload = {}
  if (draftForm.institution.trim()) payload.institution = draftForm.institution.trim()
  if (draftForm.nameZh.trim()) payload.nameZh = draftForm.nameZh.trim()
  if (draftForm.calculationMethodId !== '' && draftForm.calculationMethodId != null) {
    payload.calculationMethodId = Number(draftForm.calculationMethodId)
  }
  if (draftForm.median !== '' && draftForm.median != null) payload.median = Number(draftForm.median)
  if (draftForm.lowerQuartile !== '' && draftForm.lowerQuartile != null) payload.lowerQuartile = Number(draftForm.lowerQuartile)
  if (draftForm.subjectWeightsText.trim()) {
    try {
      payload.subjectWeights = JSON.parse(draftForm.subjectWeightsText)
    } catch {
      adminError.value = '科目加权 JSON 格式错误，请检查引号与逗号'
      return
    }
  }
  if (!Object.keys(payload).length) {
    adminError.value = '请至少填写一项需要变更的字段'
    return
  }
  adminLoading.value = true
  adminError.value = ''
  adminNotice.value = ''
  try {
    await adminApi.createDraft({
      jupasCode: code,
      sourceUrl: draftForm.sourceUrl.trim() || null,
      payloadJson: JSON.stringify(payload),
      diffSummaryJson: JSON.stringify({ fields: Object.keys(payload), submittedBy: currentUser.value?.username || 'admin' })
    })
    adminNotice.value = `已提交 ${code} 变更草稿，请在待审核列表中审核并回写主表。`
    showCreateDraft.value = false
    Object.assign(draftForm, { jupasCode: '', institution: '', nameZh: '', calculationMethodId: '', median: '', lowerQuartile: '', sourceUrl: '', subjectWeightsText: '' })
    draftStatusFilter.value = 'DRAFT'
    await loadAdminDrafts()
  } catch (err) {
    adminError.value = '提交草稿失败：' + (err?.response?.data?.message || err.message)
  } finally {
    adminLoading.value = false
  }
}

async function handleReviewDraft(draftId, action) {
  adminLoading.value = true
  adminError.value = ''
  adminNotice.value = ''
  try {
    const res = await adminApi.reviewDraft(draftId, {
      action,
      reviewer: currentUser.value?.username || 'admin'
    })
    if (action === 'APPROVE') {
      const fields = (res.updatedFields || []).join(', ') || '无变更字段'
      adminNotice.value = `草稿 #${draftId}（${res.jupasCode}）已审核通过并事务性回写主表！更新字段：${fields}`
    } else {
      adminNotice.value = `草稿 #${draftId}（${res.jupasCode}）已驳回。`
    }
    await loadAdminDrafts()
  } catch (err) {
    adminError.value = '审核操作失败：' + (err?.response?.data?.message || err.message)
  } finally {
    adminLoading.value = false
  }
}

function onProfileJsonFileChange(evt) {
  const file = evt.target.files?.[0]
  if (!file) return
  const reader = new FileReader()
  reader.onload = () => {
    profileUpsertJson.value = String(reader.result || '')
  }
  reader.readAsText(file, 'utf-8')
}

async function submitProfileUpsert() {
  adminError.value = ''
  adminNotice.value = ''
  let parsed
  try {
    parsed = JSON.parse(profileUpsertJson.value)
    if (!Array.isArray(parsed)) throw new Error('必须为 JSON 数组')
  } catch (e) {
    adminError.value = 'JSON 解析失败：' + e.message
    return
  }
  adminLoading.value = true
  try {
    const res = await adminApi.upsertProfiles(parsed)
    adminNotice.value = `批量导入成功，共写入/更新 ${res.upsertedCount} 条专业画像。`
  } catch (err) {
    adminError.value = '批量导入失败：' + (err?.response?.data?.message || err.message)
  } finally {
    adminLoading.value = false
  }
}

async function lookupAdminProfile() {
  const code = (profileLookupCode.value || '').trim().toUpperCase()
  if (!code) return
  adminLoading.value = true
  adminError.value = ''
  profileLookupResult.value = null
  try {
    profileLookupResult.value = await adminApi.getProfile(code)
  } catch (err) {
    adminError.value = '查询画像失败：' + (err?.response?.data?.message || err.message)
  } finally {
    adminLoading.value = false
  }
}

async function loadAdminQuestionnaires() {
  adminLoading.value = true
  adminError.value = ''
  try {
    const res = await adminApi.listQuestionnaires({
      jupasCode: qFilterCode.value.trim() || undefined,
      entryYear: qFilterYear.value.trim() || undefined
    })
    adminQuestionnaires.value = res.items || []
  } catch (err) {
    adminError.value = '查询问卷样本失败：' + (err?.response?.data?.message || err.message)
  } finally {
    adminLoading.value = false
  }
}


// 课程收生要求、计分公式与科目权重结构化管理 + 一键 CSV/JSON 导入导出
const adminWeightCols = [
  { key: 'chi', label: '中文' }, { key: 'eng', label: '英文' }, { key: 'math_cp', label: '数学' },
  { key: 'math_m1', label: 'M1' }, { key: 'math_m2', label: 'M2' }, { key: 'bio', label: '生物' },
  { key: 'chem', label: '化学' }, { key: 'phy', label: '物理' }, { key: 'econ', label: '经济' },
  { key: 'geog', label: '地理' }, { key: 'hist', label: '世史' }, { key: 'chist', label: '中史' },
  { key: 'clit', label: '中文本' }, { key: 'liteng', label: '英文本' }, { key: 'ers', label: '伦宗' }, { key: 'ths', label: '旅款' }
]
const progFilterKw = ref('')
const progFilterInst = ref('')
const adminProgrammes = ref([])
const adminMethods = ref([])
const editProgModalOpen = ref(false)
const editProgIsNew = ref(false)
const editProgForm = reactive({
  jupasCode: '', institution: '', nameZh: '', nameEn: '', calculationMethodId: 1,
  upperQuartile: '', median: '', lowerQuartile: '', disciplineType: '',
  minChi: 0, minEng: 0, minMathCp: 0, minM1M2: 0, elective1: '', elective2: '', elective3: '',
  weights: {}
})

async function loadAdminProgrammes() {
  adminLoading.value = true
  adminError.value = ''
  try {
    const res = await adminApi.listAdminProgrammes({
      institution: progFilterInst.value || undefined,
      keyword: progFilterKw.value.trim() || undefined
    })
    adminProgrammes.value = res.items || []
    adminMethods.value = res.methods || []
  } catch (err) {
    adminError.value = '加载课程配置失败：' + (err?.response?.data?.message || err.message)
  } finally {
    adminLoading.value = false
  }
}

function summarizeNonOneWeights(weights) {
  if (!weights) return '全 1.0'
  const list = Object.entries(weights)
    .filter(([, v]) => v != null && Number(v) !== 1)
    .map(([k, v]) => `${k.toUpperCase()}×${v}`)
  return list.length ? list.join('、') : '全 1.0'
}

function openEditProgrammeModal(p) {
  editProgIsNew.value = !p
  const baseWeights = {}
  adminWeightCols.forEach((c) => { baseWeights[c.key] = p?.weights?.[c.key] != null ? Number(p.weights[c.key]) : 1.0 })
  Object.assign(editProgForm, {
    jupasCode: p?.jupasCode || '',
    institution: p?.institution || '',
    nameZh: p?.nameZh || '',
    nameEn: p?.nameEn || '',
    calculationMethodId: p?.calculationMethodId || 1,
    upperQuartile: p?.upperQuartile ?? '',
    median: p?.median ?? '',
    lowerQuartile: p?.lowerQuartile ?? '',
    disciplineType: p?.disciplineType || '',
    minChi: p?.minChi ?? 0,
    minEng: p?.minEng ?? 0,
    minMathCp: p?.minMathCp ?? 0,
    minM1M2: p?.minM1M2 ?? 0,
    elective1: p?.elective1 || '',
    elective2: p?.elective2 || '',
    elective3: p?.elective3 || '',
    weights: baseWeights
  })
  editProgModalOpen.value = true
}

async function saveEditedProgramme() {
  const code = (editProgForm.jupasCode || '').trim().toUpperCase()
  if (!code) { adminError.value = '请填写 JUPAS 代码'; return }
  adminLoading.value = true
  adminError.value = ''
  adminNotice.value = ''
  try {
    await adminApi.upsertAdminProgramme(code, {
      jupasCode: code,
      institution: editProgForm.institution,
      nameZh: editProgForm.nameZh,
      nameEn: editProgForm.nameEn,
      calculationMethodId: Number(editProgForm.calculationMethodId),
      upperQuartile: editProgForm.upperQuartile === '' ? null : Number(editProgForm.upperQuartile),
      median: editProgForm.median === '' ? null : Number(editProgForm.median),
      lowerQuartile: editProgForm.lowerQuartile === '' ? null : Number(editProgForm.lowerQuartile),
      disciplineType: editProgForm.disciplineType,
      minChi: Number(editProgForm.minChi || 0),
      minEng: Number(editProgForm.minEng || 0),
      minMathCp: Number(editProgForm.minMathCp || 0),
      minM1M2: Number(editProgForm.minM1M2 || 0),
      elective1: editProgForm.elective1,
      elective2: editProgForm.elective2,
      elective3: editProgForm.elective3,
      weights: { ...editProgForm.weights }
    })
    editProgModalOpen.value = false
    adminNotice.value = `课程 ${code} 的收生要求、计分公式与科目比重已保存并立即生效。`
    await loadAdminProgrammes()
  } catch (err) {
    adminError.value = '保存课程失败：' + (err?.response?.data?.message || err.message)
  } finally {
    adminLoading.value = false
  }
}

function csvEscape(v) {
  if (v == null) return ''
  const s = String(v)
  return /[",\r\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s
}

function exportProgrammesCsv() {
  const headers = [
    'jupasCode', 'institution', 'nameZh', 'nameEn', 'calculationMethodId',
    'upperQuartile', 'median', 'lowerQuartile', 'disciplineType',
    'minChi', 'minEng', 'minMathCp', 'minM1M2', 'elective1', 'elective2', 'elective3',
    ...adminWeightCols.map((c) => c.key)
  ]
  const lines = [headers.join(',')]
  for (const p of adminProgrammes.value) {
    const row = [
      p.jupasCode, p.institution, p.nameZh, p.nameEn, p.calculationMethodId,
      p.upperQuartile ?? '', p.median ?? '', p.lowerQuartile ?? '', p.disciplineType ?? '',
      p.minChi ?? 0, p.minEng ?? 0, p.minMathCp ?? 0, p.minM1M2 ?? 0,
      p.elective1 ?? '', p.elective2 ?? '', p.elective3 ?? '',
      ...adminWeightCols.map((c) => p.weights?.[c.key] ?? 1)
    ]
    lines.push(row.map(csvEscape).join(','))
  }
  const blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = 'jupas_programmes_config.csv'
  a.click()
  URL.revokeObjectURL(url)
}

function parseCsvRows(text) {
  const rows = []
  let row = [], cell = '', inQuotes = false
  const clean = text.replace(/^\uFEFF/, '')
  for (let i = 0; i < clean.length; i++) {
    const ch = clean[i]
    if (inQuotes) {
      if (ch === '"' && clean[i + 1] === '"') { cell += '"'; i++ }
      else if (ch === '"') inQuotes = false
      else cell += ch
    } else {
      if (ch === '"') inQuotes = true
      else if (ch === ',') { row.push(cell); cell = '' }
      else if (ch === '\r' || ch === '\n') {
        if (ch === '\r' && clean[i + 1] === '\n') i++
        row.push(cell); cell = ''
        if (row.some((c) => c.trim() !== '')) rows.push(row)
        row = []
      } else cell += ch
    }
  }
  if (cell !== '' || row.length) {
    row.push(cell)
    if (row.some((c) => c.trim() !== '')) rows.push(row)
  }
  return rows
}

function onBulkProgrammeFileChange(evt) {
  const file = evt.target.files?.[0]
  if (!file) return
  const reader = new FileReader()
  reader.onload = async () => {
    adminError.value = ''
    adminNotice.value = ''
    try {
      const content = String(reader.result || '')
      let payload = []
      if (file.name.toLowerCase().endsWith('.json')) {
        payload = JSON.parse(content)
        if (!Array.isArray(payload)) throw new Error('JSON 根结构必须为数组')
      } else {
        const rows = parseCsvRows(content)
        if (rows.length < 2) throw new Error('CSV 至少需要表头与 1 行数据')
        const headers = rows[0].map((h) => h.trim())
        const weightKeys = new Set(adminWeightCols.map((c) => c.key))
        const numOrNull = (v) => (v == null || String(v).trim() === '' ? null : Number(v))
        for (let r = 1; r < rows.length; r++) {
          const obj = {}
          const weights = {}
          headers.forEach((h, idx) => {
            const val = rows[r][idx] ?? ''
            if (weightKeys.has(h)) {
              const n = numOrNull(val)
              if (n != null && !Number.isNaN(n)) weights[h] = n
            } else {
              obj[h] = val.trim()
            }
          })
          if (!obj.jupasCode) continue
          payload.push({
            jupasCode: obj.jupasCode,
            institution: obj.institution || null,
            nameZh: obj.nameZh || null,
            nameEn: obj.nameEn || null,
            calculationMethodId: numOrNull(obj.calculationMethodId),
            upperQuartile: numOrNull(obj.upperQuartile),
            median: numOrNull(obj.median),
            lowerQuartile: numOrNull(obj.lowerQuartile),
            disciplineType: obj.disciplineType || null,
            minChi: numOrNull(obj.minChi),
            minEng: numOrNull(obj.minEng),
            minMathCp: numOrNull(obj.minMathCp),
            minM1M2: numOrNull(obj.minM1M2),
            elective1: obj.elective1 || null,
            elective2: obj.elective2 || null,
            elective3: obj.elective3 || null,
            weights
          })
        }
      }
      if (!payload.length) throw new Error('未解析到有效课程行')
      adminLoading.value = true
      const res = await adminApi.bulkUpsertAdminProgrammes(payload)
      adminNotice.value = `一键导入完成：新增 ${res.createdCount} 门、更新 ${res.updatedCount} 门` + (res.failedCount ? `、失败 ${res.failedCount} 门（${(res.errors || []).slice(0, 3).join('；')}）` : '，已全部实时生效。')
      await loadAdminProgrammes()
    } catch (err) {
      adminError.value = '一键导入失败：' + (err?.response?.data?.message || err.message)
    } finally {
      adminLoading.value = false
      evt.target.value = ''
    }
  }
  reader.readAsText(file, 'utf-8')
}

onMounted(bootstrapApp)
</script>

<style scoped>
:global(body) {
  margin: 0;
  background: #f7fafc;
  color: #1e293b;
}

.app-shell {
  max-width: 1120px;
  margin: 0 auto;
  padding: 20px 16px 36px;
  font-family: system-ui, -apple-system, "Segoe UI", sans-serif;
}

/* RightPick 品牌顶栏：干净白底 + 珊瑚粉橙(#F28482)到天蓝(#3DA5D9)渐变顶边 */
.topbar {
  background: #ffffff;
  border: 1px solid #e2edf5;
  border-top: 4px solid transparent;
  border-image: linear-gradient(90deg, #f28482 0%, #8e8bb2 50%, #3da5d9 100%) 1;
  border-radius: 14px;
  padding: 20px 24px;
  margin-bottom: 18px;
  box-shadow: 0 6px 20px rgba(61, 165, 217, 0.08);
}
.brand-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.brand-title {
  white-space: nowrap;
  margin: 0 0 4px;
  font-size: 28px;
  font-weight: 500;
  letter-spacing: 0.4px;
  display: flex;
  align-items: baseline;
  gap: 0;
}
.brand-right { color: #f28482; }
.brand-pick { color: #3da5d9; }
.brand-ver {
  margin-left: 10px;
  font-size: 13px;
  font-weight: 600;
  color: #3da5d9;
  background: #eef8fd;
  border: 1px solid #bae2f6;
  padding: 2px 9px;
  border-radius: 999px;
}
.sub { margin: 0; color: #64748b; font-size: 13.5px; }

.status-pill {
  background: #eef8fd;
  border: 1px solid #bae2f6;
  color: #2185b8;
  padding: 5px 13px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.status-pill.busy {
  background: #fff2f2;
  border-color: #fbc5c4;
  color: #e06765;
}

.error-banner {
  background: #fff2f2;
  border: 1px solid #f7b8b6;
  color: #c94a48;
  padding: 10px 14px;
  border-radius: 10px;
  margin-bottom: 14px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
}
.btn-close {
  border: none;
  background: transparent;
  color: #c94a48;
  font-size: 18px;
  cursor: pointer;
}

.card {
  background: #ffffff;
  border: 1px solid #e2edf5;
  border-radius: 14px;
  padding: 18px 20px;
  margin-bottom: 16px;
  box-shadow: 0 2px 10px rgba(61, 165, 217, 0.05);
}
.section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
}
.section-head h2 {
  margin: 0;
  font-size: 16px;
  color: #1e293b;
  border-left: 4px solid #f28482;
  padding-left: 10px;
}

.preset-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px dashed #d5ebf7;
}
.preset-pill {
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid #bae2f6;
  background: #ffffff;
  color: #2185b8;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s ease;
}
.preset-pill:hover:not(:disabled) {
  background: #eef8fd;
  border-color: #3da5d9;
}
.preset-pill.active {
  background: #f28482;
  border-color: #e86f6d;
  color: #ffffff;
}
.head-actions { display: flex; gap: 8px; align-items: center; }
.add-subject-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
}
.grade-select { min-width: 110px; }
.chip-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 6px;
}
.chip-del {
  border: none;
  background: transparent;
  color: #94a3b8;
  font-size: 16px;
  line-height: 1;
  cursor: pointer;
  padding: 0 2px;
}
.chip-del:hover { color: #e06765; }
.grade-inline-select.full { width: 100%; }
.grade-inline-select {
  border: 1px solid #f7b8b6;
  background: #ffffff;
  color: #e06765;
  font-weight: 700;
  font-size: 14px;
  border-radius: 6px;
  padding: 3px 6px;
  text-align: center;
  cursor: pointer;
}
.grades-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(152px, 1fr));
  gap: 10px;
}
.grade-chip {
  background: #fafdff;
  border: 1px solid #d5ebf7;
  border-radius: 10px;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.subj-name { font-size: 12px; font-weight: 600; color: #2b8cbf; }
.stepper { display: flex; align-items: center; justify-content: space-between; }
.grade-val { font-size: 18px; color: #e86f6d; }

.priority-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed #d5ebf7;
}
.priority-label { font-size: 12.5px; font-weight: 600; color: #334155; }
.check-pill {
  font-size: 12.5px;
  background: #eef8fd;
  color: #2185b8;
  border: 1px solid #bae2f6;
  padding: 5px 11px;
  border-radius: 999px;
  cursor: pointer;
  display: inline-flex;
  gap: 5px;
  align-items: center;
  transition: all 0.15s ease;
}
.check-pill.checked {
  background: #fff2f2;
  color: #d96260;
  border-color: #f28482;
  font-weight: 600;
}

/* 按钮：RightPick 珊瑚粉橙 + 天空蓝 */
.btn, .btn-mini, .btn-ai {
  border-radius: 8px;
  cursor: pointer;
  font-weight: 600;
  transition: all 0.15s ease;
}
.btn {
  padding: 8px 16px;
  font-size: 13px;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #2185b8;
}
.btn.orange {
  background: #f28482;
  color: #ffffff;
  border-color: #e86f6d;
}
.btn.orange:hover:not(:disabled) { background: #e06765; }
.btn.blue {
  background: #3da5d9;
  color: #ffffff;
  border-color: #2b8cbf;
}
.btn.blue:hover:not(:disabled) { background: #2b8cbf; }
.btn:disabled, .btn-mini:disabled, .btn-ai:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.btn-mini {
  padding: 3px 9px;
  font-size: 12px;
  border: 1px solid #bae2f6;
  background: #ffffff;
  color: #2b8cbf;
}
.btn-mini:hover:not(:disabled) {
  background: #f28482;
  border-color: #e86f6d;
  color: #ffffff;
}

.btn-ai {
  padding: 3px 10px;
  font-size: 12px;
  border: 1px solid #f7b8b6;
  background: #fff2f2;
  color: #d96260;
}
.btn-ai:hover:not(:disabled) {
  background: #f28482;
  color: #ffffff;
  border-color: #e86f6d;
}

.info-banner {
  margin-top: 10px;
  padding: 9px 13px;
  border-radius: 8px;
  font-size: 13px;
}
.info-banner.blue {
  background: #eef8fd;
  border-left: 4px solid #3da5d9;
  color: #1b6d96;
}
.info-banner.orange {
  background: #fff2f2;
  border-left: 4px solid #f28482;
  color: #b54846;
}

/* 标签页 */
.tabs { display: flex; gap: 8px; margin-bottom: 14px; flex-wrap: wrap; }
.tab {
  padding: 9px 18px;
  border-radius: 10px;
  border: 1px solid #d5ebf7;
  background: #ffffff;
  color: #2b8cbf;
  font-weight: 600;
  font-size: 13.5px;
  cursor: pointer;
}
.tab.active {
  background: linear-gradient(135deg, #f28482 0%, #3da5d9 100%);
  color: #ffffff;
  border-color: transparent;
  box-shadow: 0 3px 10px rgba(61, 165, 217, 0.25);
}

.row-gap, .filter-bar {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-bottom: 14px;
  flex-wrap: wrap;
}
.field-label { font-size: 13px; font-weight: 600; color: #334155; }
.text-input {
  padding: 7px 11px;
  border: 1px solid #bae2f6;
  border-radius: 8px;
  min-width: 220px;
  font-size: 13px;
  outline: none;
}
.text-input:focus {
  border-color: #f28482;
  box-shadow: 0 0 0 2px rgba(242, 132, 130, 0.18);
}
.grow { flex: 1; }

.data-table { width: 100%; border-collapse: collapse; font-size: 13px; }
.data-table th {
  background: #eef8fd;
  color: #1b6d96;
  font-weight: 700;
  padding: 10px 8px;
  text-align: left;
  border-bottom: 2px solid #bae2f6;
}
.data-table td {
  border-bottom: 1px solid #e2edf5;
  padding: 10px 8px;
  vertical-align: top;
}

.code-tag { color: #1b6d96; }
.uni-tag {
  display: inline-block;
  background: #eef8fd;
  color: #2185b8;
  font-size: 11.5px;
  font-weight: 700;
  padding: 2px 7px;
  border-radius: 6px;
  margin-right: 6px;
}
.score-num { color: #e86f6d; font-size: 14px; }

.status-row { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.badge {
  display: inline-block;
  padding: 2px 9px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  background: #e2e8f0;
  color: #334155;
}
.badge.safe { background: #e6f7ef; color: #15803d; }
.badge.borderline { background: #fff2f2; color: #d96260; }
.badge.below_target, .badge.ineligible { background: #fee2e2; color: #b91c1c; }
.badge.orange-soft { background: #fff2f2; color: #e06765; border: 1px solid #f7b8b6; }

.note-line { font-size: 12px; color: #64748b; margin-top: 4px; }
.advice-box {
  font-size: 12.5px;
  color: #1e293b;
  margin-top: 6px;
  background: #eef8fd;
  border-left: 3px solid #f28482;
  padding: 7px 10px;
  border-radius: 6px;
  line-height: 1.5;
}

.prog-item { border-bottom: 1px solid #e2edf5; padding: 12px 0; }
.prog-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  cursor: pointer;
}
.prog-title { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.rank-num {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 28px;
  height: 22px;
  border-radius: 6px;
  background: linear-gradient(135deg, #f28482 0%, #3da5d9 100%);
  color: #ffffff;
  font-size: 12px;
  font-weight: 700;
}
.prog-right { display: flex; align-items: center; gap: 12px; white-space: nowrap; }
.score-pill {
  background: #fff2f2;
  color: #d96260;
  border: 1px solid #f7b8b6;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 12.5px;
  font-weight: 700;
}
.sort-mode-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 14px;
  padding-bottom: 12px;
  border-bottom: 1px dashed #d5ebf7;
}
.mode-pill {
  padding: 6px 13px;
  border-radius: 999px;
  border: 1px solid #bae2f6;
  background: #ffffff;
  color: #2185b8;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
}
.mode-pill.active {
  background: #f28482;
  border-color: #e86f6d;
  color: #ffffff;
}
.sel-pill {
  background: #fff2f2;
  color: #c94a48;
  border: 1px solid #f7b8b6;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}
.fit-pill {
  background: #eef8fd;
  color: #1b6d96;
  border: 1px solid #bae2f6;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}
.link-toggle { color: #2b8cbf; font-size: 12.5px; font-weight: 600; }
.steps-box {
  margin-top: 10px;
  padding: 12px;
  background: #fafdff;
  border: 1px solid #d5ebf7;
  border-radius: 10px;
}

.muted, .empty-tip { color: #64748b; font-size: 13px; }
.disclaimer { text-align: center; font-size: 12px; color: #64748b; margin-top: 22px; }

/* RightPick AI 多轮追问对话窗 */
.chat-panel {
  margin-top: 8px;
  border: 1px solid #bae2f6;
  border-radius: 10px;
  background: #fafdff;
  padding: 10px 12px;
}
.chat-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  font-weight: 700;
  color: #1b6d96;
  padding-bottom: 6px;
  border-bottom: 1px solid #e2edf5;
  margin-bottom: 8px;
}
.chat-clear {
  border: none;
  background: transparent;
  color: #e06765;
  font-size: 11.5px;
  cursor: pointer;
}
.chat-messages {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 260px;
  overflow-y: auto;
  margin-bottom: 8px;
}
.chat-msg {
  display: flex;
  gap: 6px;
  align-items: flex-start;
  font-size: 12.5px;
  line-height: 1.5;
}
.chat-msg.user { flex-direction: row-reverse; }
.msg-role {
  flex-shrink: 0;
  font-size: 11px;
  font-weight: 700;
  padding: 2px 6px;
  border-radius: 6px;
  background: #eef8fd;
  color: #2185b8;
}
.chat-msg.user .msg-role {
  background: #fff2f2;
  color: #d96260;
}
.msg-bubble {
  background: #ffffff;
  border: 1px solid #d5ebf7;
  border-radius: 8px;
  padding: 6px 10px;
  color: #1e293b;
  white-space: pre-wrap;
  max-width: 88%;
}
.chat-msg.user .msg-bubble {
  background: #fff2f2;
  border-color: #f7b8b6;
  color: #7f2d2b;
}
.msg-bubble.typing {
  color: #64748b;
  font-style: italic;
}
.quick-prompts {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}
.quick-chip {
  font-size: 11.5px;
  padding: 3px 9px;
  border-radius: 999px;
  border: 1px solid #bae2f6;
  background: #ffffff;
  color: #2185b8;
  cursor: pointer;
}
.quick-chip:hover:not(:disabled) {
  background: #eef8fd;
  border-color: #3da5d9;
}
.chat-input-row {
  display: flex;
  gap: 6px;
}
.chat-input {
  flex: 1;
  padding: 6px 10px;
  font-size: 12.5px;
  border: 1px solid #bae2f6;
  border-radius: 8px;
  outline: none;
}
.chat-input:focus {
  border-color: #f28482;
}
.chat-send {
  padding: 6px 14px;
  font-size: 12.5px;
}

.personality-box {
  margin-top: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
}
.personality-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.personality-grid {
  margin-top: 10px;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(165px, 1fr));
  gap: 10px;
}
.trait-item {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 8px 10px;
  font-size: 13px;
}
.trait-top {
  display: flex;
  justify-content: space-between;
  margin-bottom: 4px;
}
.trait-item input[type="range"] {
  width: 100%;
  accent-color: #3DA5D9;
}
.ripple-banner {
  margin-top: 10px;
  background: #fff7ed;
  border: 1px solid #fed7aa;
  color: #9a3412;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.btn-close-dark {
  background: transparent;
  border: none;
  color: #9a3412;
  font-size: 18px;
  cursor: pointer;
  line-height: 1;
}
.discipline-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
  padding-top: 8px;
  border-top: 1px dashed #e2e8f0;
}

.formula-banner {
  background: #f0f7ff;
  border: 1px solid #cce3f8;
  border-radius: 8px;
  padding: 10px 12px;
  margin-bottom: 10px;
}
.formula-title {
  font-size: 12.5px;
  font-weight: 700;
  color: #1b365d;
  margin-bottom: 4px;
}
.formula-expr {
  display: block;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12.5px;
  color: #0f4c81;
  white-space: pre-wrap;
  word-break: break-word;
}
.explain-grid {
  display: grid;
  gap: 6px;
  margin-top: 10px;
  padding: 10px 12px;
  background: #f8fafc;
  border-left: 3px solid #2b8cbf;
  border-radius: 4px;
  font-size: 12.5px;
  line-height: 1.55;
  color: #334155;
}
.formula-notes {
  margin-top: 8px;
  font-size: 12px;
  color: #64748b;
}
.formula-mini {
  background: #f4f9ff;
  border: 1px solid #d7e8f8;
  border-radius: 6px;
  padding: 8px 10px;
  margin-bottom: 6px;
  font-size: 12px;
}
.formula-mini-head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  cursor: pointer;
}
.step-chip {
  display: inline-block;
  margin: 2px 6px 2px 0;
  padding: 2px 6px;
  background: #eef4fa;
  border-radius: 4px;
  font-size: 11.5px;
}
.btn-link {
  background: none;
  border: none;
  color: #2b8cbf;
  font-weight: 600;
  cursor: pointer;
  font-size: 12px;
  padding: 2px 4px;
}
.elig-expand-cell {
  background: #fafdff;
  padding: 12px !important;
}

.topbar-right { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.user-bar { display: flex; align-items: center; gap: 8px; }
.user-badge { background: #eff6ff; color: #1d4ed8; border: 1px solid #bfdbfe; padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; }
.btn.sm { padding: 5px 10px; font-size: 12px; }
.btn.primary-outline { background: #fff; color: #1d4ed8; border: 1px solid #93c5fd; }
.btn.danger-outline { background: #fff; color: #b91c1c; border: 1px solid #fecaca; }

.saved-profiles-box { margin: 12px 0; padding: 12px 14px; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 10px; }
.saved-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 10px; }
.save-form { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.sm-input { padding: 5px 10px; font-size: 12.5px; min-width: 190px; }
.saved-list { display: flex; flex-wrap: wrap; gap: 8px; }
.saved-chip { display: inline-flex; align-items: center; gap: 4px; background: #fff; border: 1px solid #cbd5e1; border-radius: 8px; padding: 4px 8px; font-size: 12.5px; }
.saved-chip.active { border-color: #3da5d9; background: #f0f9ff; }
.saved-name-btn { background: none; border: none; cursor: pointer; display: inline-flex; align-items: center; gap: 5px; color: #1e293b; padding: 0 4px 0 0; font-size: 12.5px; }
.default-tag { background: #dcfce7; color: #166534; font-size: 11px; padding: 1px 6px; border-radius: 999px; font-weight: 600; }
.saved-meta { color: #64748b; font-size: 11.5px; }
.chip-action { background: #f1f5f9; border: none; border-radius: 5px; padding: 2px 7px; font-size: 11.5px; cursor: pointer; color: #334155; }
.chip-action:hover { background: #e2e8f0; }
.chip-action.danger { color: #b91c1c; background: #fef2f2; }
.saved-empty { font-size: 12px; color: #64748b; }

.modal-mask { position: fixed; inset: 0; background: rgba(15, 23, 42, 0.48); display: flex; align-items: center; justify-content: center; z-index: 1000; padding: 16px; }
.modal-card { background: #fff; border-radius: 14px; width: 100%; max-width: 440px; box-shadow: 0 20px 45px rgba(15, 23, 42, 0.22); overflow: hidden; }
.modal-card.wide-modal { max-width: 600px; }
.modal-head { display: flex; justify-content: space-between; align-items: flex-start; padding: 16px 20px; border-bottom: 1px solid #e2e8f0; }
.modal-head h3 { margin: 0; font-size: 16px; color: #0f172a; }
.modal-sub { font-size: 12px; color: #64748b; }
.btn-close.dark { color: #475569; background: none; border: none; font-size: 20px; cursor: pointer; line-height: 1; }
.auth-tabs { display: flex; border-bottom: 1px solid #e2e8f0; }
.auth-tab { flex: 1; padding: 10px; border: none; background: #f8fafc; cursor: pointer; font-weight: 600; color: #64748b; }
.auth-tab.active { background: #fff; color: #0f172a; border-bottom: 2px solid #3da5d9; }
.auth-err { margin: 12px 20px 0; padding: 8px 12px; background: #fef2f2; color: #b91c1c; border-radius: 8px; font-size: 12.5px; }
.modal-body { padding: 16px 20px; display: flex; flex-direction: column; gap: 10px; max-height: 65vh; overflow-y: auto; }
.modal-label { font-size: 12.5px; font-weight: 600; color: #334155; }
.full-input { width: 100%; box-sizing: border-box; }
.auth-hint { margin: 4px 0 0; font-size: 12px; color: #64748b; line-height: 1.5; }
.modal-foot { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding: 12px 20px; border-top: 1px solid #e2e8f0; background: #f8fafc; }
.foot-right { display: flex; gap: 8px; }
.detail-section h4 { margin: 0 0 8px; font-size: 13px; color: #0f172a; }
.detail-tags { display: flex; flex-wrap: wrap; gap: 6px; }
.detail-tag { background: #f1f5f9; color: #1e293b; padding: 4px 9px; border-radius: 6px; font-size: 12.5px; }
.detail-tag.alt { background: #eff6ff; color: #1d4ed8; }
.detail-line { margin: 4px 0; font-size: 12.5px; color: #334155; }
.muted-text { font-size: 12px; color: #94a3b8; }

.admin-tab-btn { border-color: #93c5fd; color: #1d4ed8; }
.admin-subtabs { display: flex; gap: 6px; flex-wrap: wrap; }
.admin-toolbar { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; margin: 12px 0; }
.admin-form-box { background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 10px; padding: 14px; margin-bottom: 14px; }
.admin-form-box h4 { margin: 0 0 10px; font-size: 14px; color: #0f172a; }
.admin-form-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 10px; }
.admin-form-grid .span-2 { grid-column: span 2; }
.admin-form-actions { margin-top: 12px; display: flex; justify-content: flex-end; }
.draft-list { display: flex; flex-direction: column; gap: 12px; }
.draft-card { border: 1px solid #e2e8f0; border-radius: 10px; padding: 12px 14px; background: #fff; }
.draft-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 8px; }
.draft-json-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 10px; }
.json-pre { background: #0f172a; color: #e2e8f0; padding: 10px; border-radius: 8px; font-size: 12px; overflow-x: auto; max-height: 220px; margin: 4px 0 0; }
.json-textarea { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; }

.top-navbar { position: sticky; top: 0; z-index: 200; display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; background: rgba(255, 255, 255, 0.96); backdrop-filter: blur(8px); border: 1px solid #e2e8f0; border-radius: 12px; padding: 8px 14px; margin-bottom: 12px; box-shadow: 0 2px 8px rgba(15, 23, 42, 0.04); }
.nav-left { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.nav-right { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.nav-tab { background: transparent; border: none; border-radius: 8px; padding: 7px 13px; font-size: 13.5px; font-weight: 600; color: #475569; cursor: pointer; transition: all 0.15s; }
.nav-tab:hover { background: #f1f5f9; color: #0f172a; }
.nav-tab.active { background: #e0f2fe; color: #0369a1; box-shadow: inset 0 0 0 1px #bae6fd; }
.status-dot { width: 9px; height: 9px; border-radius: 50%; background: #22c55e; display: inline-block; }
.status-dot.busy { background: #f59e0b; animation: pulse 1s infinite; }
@keyframes pulse { 0%, 100% { opacity: 1; } 50% { opacity: 0.35; } }

.context-strip { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; background: #fff; border: 1px solid #e2e8f0; border-radius: 12px; padding: 10px 14px; margin-bottom: 14px; }
.context-pills { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; cursor: pointer; flex: 1; }
.ctx-pill { background: #f1f5f9; color: #1e293b; padding: 4px 9px; border-radius: 7px; font-size: 12.5px; }
.ctx-profile-tag { background: #dbeafe; color: #1d4ed8; padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; }
.ctx-meta-tag { background: #fef3c7; color: #92400e; padding: 4px 9px; border-radius: 999px; font-size: 12px; font-weight: 600; }
.context-actions { display: flex; align-items: center; gap: 6px; }

.drawer-mask { position: fixed; inset: 0; background: rgba(15, 23, 42, 0.42); z-index: 900; display: flex; justify-content: flex-end; }
.drawer-panel { width: 100%; max-width: 460px; height: 100%; background: #fff; box-shadow: -8px 0 30px rgba(15, 23, 42, 0.18); display: flex; flex-direction: column; }
.drawer-head { display: flex; justify-content: space-between; align-items: flex-start; padding: 16px 20px; border-bottom: 1px solid #e2e8f0; }
.drawer-head h3 { margin: 0; font-size: 16px; color: #0f172a; }
.drawer-body { flex: 1; overflow-y: auto; padding: 16px 20px; display: flex; flex-direction: column; gap: 18px; }
.drawer-foot { padding: 12px 20px; border-top: 1px solid #e2e8f0; background: #f8fafc; display: flex; justify-content: flex-end; gap: 8px; }
.drawer-section { display: flex; flex-direction: column; gap: 8px; }
.drawer-section-head { display: flex; justify-content: space-between; align-items: center; }
.drawer-section-title { font-size: 13px; font-weight: 700; color: #334155; }
.drawer-grades { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.drawer-profile-list { display: flex; flex-direction: column; gap: 10px; }
.drawer-profile-card { border: 1px solid #e2e8f0; border-radius: 10px; padding: 10px 12px; background: #fff; display: flex; flex-direction: column; gap: 8px; }
.drawer-profile-card.active { border-color: #3da5d9; background: #f0f9ff; }
.dp-top { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
.dp-preview { display: flex; flex-wrap: wrap; gap: 4px; }
.dp-subj { background: #f1f5f9; color: #475569; font-size: 11.5px; padding: 2px 6px; border-radius: 5px; }
.dp-actions { display: flex; gap: 6px; }

.table-scroll { overflow-x: auto; max-height: 560px; overflow-y: auto; border: 1px solid #e2e8f0; border-radius: 10px; }
.weight-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px; }
.file-upload-btn { display: inline-flex; align-items: center; cursor: pointer; }

.lang-switch { display: inline-flex; align-items: center; background: #f1f5f9; border: 1px solid #e2e8f0; border-radius: 8px; padding: 2px; gap: 2px; }
.lang-btn { border: none; background: transparent; color: #475569; font-size: 12px; font-weight: 600; padding: 3px 8px; border-radius: 6px; cursor: pointer; transition: all 0.15s; }
.lang-btn:hover { color: #0f172a; }
.lang-btn.active { background: #fff; color: #0284c7; box-shadow: 0 1px 3px rgba(15, 23, 42, 0.1); }

/* =========================================================================
   Aurora Gradient Redesign (Sky → Indigo → Violet + Coral Accent)
   ========================================================================= */
:global(body) {
  background: radial-gradient(circle at 12% 8%, rgba(14, 165, 233, 0.11), transparent 36%),
              radial-gradient(circle at 88% 12%, rgba(139, 92, 246, 0.10), transparent 38%),
              radial-gradient(circle at 75% 88%, rgba(242, 132, 130, 0.09), transparent 40%),
              linear-gradient(180deg, #f5f8ff 0%, #f8fafc 52%, #fdf7f8 100%) !important;
  min-height: 100vh;
}

.app-shell {
  max-width: 1200px;
  padding: 18px 18px 84px;
}

/* Navbar */
.top-navbar {
  background: rgba(255, 255, 255, 0.86) !important;
  backdrop-filter: blur(14px);
  border: 1px solid rgba(203, 213, 225, 0.72) !important;
  border-radius: 16px !important;
  padding: 10px 16px !important;
  box-shadow: 0 10px 28px -12px rgba(79, 70, 229, 0.14) !important;
}
.brand-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-right: 10px;
  cursor: pointer;
  user-select: none;
}
.brand-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border-radius: 10px;
  background: linear-gradient(135deg, #0ea5e9 0%, #6366f1 60%, #8b5cf6 100%);
  color: #fff;
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.4px;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.28);
}
.brand-name { font-size: 17px; font-weight: 700; letter-spacing: -0.2px; }
.brand-r { color: #f28482; }
.brand-p {
  background: linear-gradient(135deg, #0284c7 0%, #6366f1 100%);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
}
.nav-tabs-wrap { display: flex; align-items: center; gap: 4px; flex-wrap: wrap; }
.nav-tab {
  border-radius: 10px !important;
  padding: 7px 14px !important;
  font-size: 13.5px;
  color: #475569;
}
.nav-tab:hover { background: rgba(99, 102, 241, 0.08) !important; color: #312e81 !important; }
.nav-tab.active {
  background: linear-gradient(135deg, #e0f2fe 0%, #ede9fe 100%) !important;
  color: #3730a3 !important;
  box-shadow: inset 0 0 0 1px rgba(99, 102, 241, 0.28) !important;
}
.tab-count {
  display: inline-block;
  margin-left: 4px;
  padding: 1px 6px;
  border-radius: 999px;
  font-size: 11px;
  background: rgba(99, 102, 241, 0.12);
  color: #4338ca;
}

/* Gradient Buttons */
.btn {
  border-radius: 10px;
  font-weight: 600;
  transition: all 0.18s ease;
}
.ghost-btn {
  background: rgba(255, 255, 255, 0.9);
  border: 1px solid #dbe4f0;
  color: #334155;
}
.ghost-btn:hover { background: #f1f5f9; border-color: #cbd5e1; }
.grad-primary {
  background: linear-gradient(135deg, #0ea5e9 0%, #6366f1 55%, #8b5cf6 100%) !important;
  color: #fff !important;
  border: none !important;
  box-shadow: 0 6px 18px -4px rgba(99, 102, 241, 0.45);
}
.grad-primary:hover:not(:disabled) { transform: translateY(-1px); box-shadow: 0 10px 22px -4px rgba(99, 102, 241, 0.55); }
.grad-sky {
  background: linear-gradient(135deg, #0284c7 0%, #3b82f6 100%) !important;
  color: #fff !important;
  border: none !important;
  box-shadow: 0 4px 12px -2px rgba(2, 132, 199, 0.35);
}
.grad-ai {
  background: linear-gradient(135deg, #6366f1 0%, #8b5cf6 55%, #ec4899 100%) !important;
  color: #fff !important;
  border: none !important;
  box-shadow: 0 6px 16px -4px rgba(139, 92, 246, 0.45);
}
.grad-ai:hover:not(:disabled) { transform: translateY(-1px); }
.btn-ai-pill {
  margin-left: 6px;
  background: linear-gradient(135deg, #eef2ff 0%, #fae8ff 100%);
  color: #6d28d9;
  border: 1px solid #ddd6fe;
}
.btn-ai-pill:hover {
  background: linear-gradient(135deg, #6366f1 0%, #8b5cf6 100%);
  color: #fff;
  border-color: transparent;
}

/* 3-Section Split Bento Inputs */
.bento-inputs {
  display: grid;
  grid-template-columns: 1.35fr 1fr 1fr auto;
  gap: 12px;
  margin-bottom: 16px;
  align-items: stretch;
}
.bento-card {
  background: rgba(255, 255, 255, 0.88);
  backdrop-filter: blur(10px);
  border: 1px solid rgba(226, 232, 240, 0.9);
  border-radius: 14px;
  padding: 12px 14px;
  cursor: pointer;
  transition: all 0.18s ease;
  display: flex;
  flex-direction: column;
  gap: 8px;
  box-shadow: 0 4px 16px -8px rgba(15, 23, 42, 0.08);
  position: relative;
  overflow: hidden;
}
.bento-card::before {
  content: "";
  position: absolute;
  top: 0; left: 0; right: 0;
  height: 3px;
}
.bento-grades::before { background: linear-gradient(90deg, #0ea5e9, #6366f1); }
.bento-prefs::before { background: linear-gradient(90deg, #14b8a6, #0ea5e9); }
.bento-personality::before { background: linear-gradient(90deg, #f28482, #8b5cf6); }
.bento-card:hover {
  transform: translateY(-2px);
  border-color: #c7d2fe;
  box-shadow: 0 12px 24px -12px rgba(99, 102, 241, 0.22);
}
.bento-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
.bento-title-row { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.bento-dot { width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0; }
.dot-indigo { background: linear-gradient(135deg, #0ea5e9, #6366f1); }
.dot-sky { background: linear-gradient(135deg, #14b8a6, #0284c7); }
.dot-coral { background: linear-gradient(135deg, #f28482, #8b5cf6); }
.bento-title { font-size: 13px; font-weight: 700; color: #1e293b; }
.bento-badge {
  font-size: 11px;
  font-weight: 600;
  padding: 1px 7px;
  border-radius: 999px;
  background: #eef2ff;
  color: #4338ca;
}
.bento-edit-btn {
  border: none;
  background: #f8fafc;
  color: #4f46e5;
  font-size: 11.5px;
  font-weight: 600;
  padding: 3px 9px;
  border-radius: 999px;
  cursor: pointer;
}
.bento-edit-btn:hover { background: #eef2ff; }
.bento-pills { display: flex; flex-wrap: wrap; gap: 5px; align-items: center; }
.ctx-pill { background: #f1f5f9; color: #1e293b; padding: 3px 8px; border-radius: 7px; font-size: 12px; }
.sky-pill { background: #e0f2fe; color: #0369a1; }
.violet-pill { background: #f3e8ff; color: #6b21a8; }
.coral-pill { background: #fff1f2; color: #be123c; }
.bento-cta { display: flex; align-items: stretch; }
.recalc-big {
  padding: 0 18px;
  font-size: 13.5px;
  white-space: nowrap;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 46px;
}

/* Glass Cards & Programme Rows */
.glass-card {
  background: rgba(255, 255, 255, 0.9) !important;
  backdrop-filter: blur(12px);
  border: 1px solid rgba(226, 232, 240, 0.88) !important;
  border-radius: 16px !important;
  padding: 18px 20px !important;
  box-shadow: 0 12px 32px -16px rgba(79, 70, 229, 0.12) !important;
}
.prog-list { display: flex; flex-direction: column; gap: 10px; }
.prog-item {
  border: 1px solid #e5eaf3 !important;
  border-radius: 13px !important;
  background: #ffffff;
  transition: all 0.16s ease;
  cursor: pointer;
}
.prog-item:hover {
  border-color: #a5b4fc !important;
  box-shadow: 0 8px 22px -12px rgba(99, 102, 241, 0.28);
  transform: translateY(-1px);
}
.prog-header { padding: 12px 14px !important; }
.rank-num {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 28px;
  padding: 2px 7px;
  border-radius: 8px;
  background: #f1f5f9;
  color: #475569;
  font-weight: 700;
  font-size: 12px;
}
.rank-num.top3 {
  background: linear-gradient(135deg, #0ea5e9 0%, #6366f1 100%);
  color: #fff;
}
.prog-name-txt { font-weight: 500; color: #0f172a; }
.table-wrap { overflow-x: auto; border-radius: 12px; border: 1px solid #e2e8f0; background: #fff; }
.clickable-row { cursor: pointer; transition: background 0.14s; }
.clickable-row:hover { background: #f5f7ff !important; }
.compact-table th, .compact-table td { padding: 7px 9px !important; font-size: 12px !important; }

/* Mode / Preset Pills (Soft Gradient Active, Zero Black) */
.mode-pill.active, .preset-pill.active {
  background: linear-gradient(135deg, #e0f2fe 0%, #ede9fe 100%) !important;
  color: #3730a3 !important;
  border-color: #a5b4fc !important;
}

/* Drawers (Segmented Input Drawer + Course Detail Drawer) */
.drawer-mask { backdrop-filter: blur(4px); background: rgba(15, 23, 42, 0.36) !important; }
.drawer-panel {
  border-left: 1px solid rgba(226, 232, 240, 0.9);
  border-radius: 18px 0 0 18px;
  overflow: hidden;
}
.drawer-panel.wide-drawer { max-width: 580px; }
.grad-head {
  background: linear-gradient(135deg, #f0f9ff 0%, #eef2ff 55%, #fdf2f8 100%);
  border-bottom: 1px solid #e2e8f0;
}
.drawer-seg-tabs {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 6px;
  padding: 10px 16px;
  background: #f8fafc;
  border-bottom: 1px solid #e2e8f0;
}
.seg-tab {
  border: 1px solid transparent;
  background: transparent;
  color: #475569;
  font-size: 12.5px;
  font-weight: 600;
  padding: 7px 8px;
  border-radius: 9px;
  cursor: pointer;
  transition: all 0.15s;
}
.seg-tab:hover { background: #eef2ff; color: #3730a3; }
.seg-tab.active {
  background: linear-gradient(135deg, #e0f2fe 0%, #ede9fe 100%);
  color: #3730a3;
  border-color: #a5b4fc;
}
.detail-head-tags { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.detail-kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}
.detail-kpi {
  border-radius: 12px;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  border: 1px solid transparent;
}
.kpi-indigo { background: linear-gradient(135deg, #eef2ff, #e0e7ff); border-color: #c7d2fe; }
.kpi-sky { background: linear-gradient(135deg, #f0f9ff, #e0f2fe); border-color: #bae6fd; }
.kpi-violet { background: linear-gradient(135deg, #f5f3ff, #ede9fe); border-color: #ddd6fe; }
.kpi-coral { background: linear-gradient(135deg, #fff1f2, #ffe4e6); border-color: #fecdd3; }
.kpi-label { font-size: 11px; color: #475569; font-weight: 600; }
.kpi-val { font-size: 15px; color: #0f172a; }
.between-foot { justify-content: space-between !important; }

/* Floating AI Advisor Widget */
.ai-float-anchor {
  position: fixed;
  right: 22px;
  bottom: 22px;
  z-index: 950;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 12px;
}
.ai-fab {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 12px 18px;
  border-radius: 999px;
  border: none;
  background: linear-gradient(135deg, #0ea5e9 0%, #6366f1 55%, #8b5cf6 100%);
  color: #fff;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 12px 28px -6px rgba(99, 102, 241, 0.55);
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}
.ai-fab:hover {
  transform: translateY(-2px);
  box-shadow: 0 16px 32px -6px rgba(99, 102, 241, 0.65);
}
.ai-fab-icon { font-size: 15px; }
.ai-float-window {
  width: 400px;
  max-width: calc(100vw - 28px);
  height: 550px;
  max-height: calc(100vh - 110px);
  background: rgba(255, 255, 255, 0.96);
  backdrop-filter: blur(16px);
  border: 1px solid rgba(199, 210, 254, 0.9);
  border-radius: 18px;
  box-shadow: 0 22px 50px -12px rgba(49, 46, 129, 0.28);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.ai-float-head {
  background: linear-gradient(135deg, #0ea5e9 0%, #6366f1 55%, #8b5cf6 100%);
  color: #fff;
  padding: 13px 16px;
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 8px;
}
.ai-float-title { font-size: 14.5px; font-weight: 700; }
.ai-float-sub { font-size: 11.5px; opacity: 0.9; margin-top: 2px; }
.ai-head-actions { display: flex; align-items: center; gap: 6px; }
.ai-head-btn {
  border: 1px solid rgba(255, 255, 255, 0.35);
  background: rgba(255, 255, 255, 0.16);
  color: #fff;
  font-size: 11.5px;
  padding: 3px 8px;
  border-radius: 7px;
  cursor: pointer;
}
.ai-head-btn:hover { background: rgba(255, 255, 255, 0.28); }
.ai-head-btn.close-x { font-size: 16px; line-height: 1; padding: 2px 7px; }
.ai-course-bar {
  padding: 10px 12px;
  background: #f8fafc;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.ai-course-select {
  width: 100%;
  padding: 6px 9px;
  border-radius: 8px;
  border: 1px solid #cbd5e1;
  background: #fff;
  font-size: 12.5px;
  color: #1e293b;
}
.ai-course-meta { display: flex; align-items: center; justify-content: space-between; font-size: 12px; }
.ai-score-mini { color: #475569; font-weight: 600; }
.ai-float-messages {
  flex: 1;
  overflow-y: auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  background: #fcfdff;
}
.ai-empty-state {
  margin: auto 0;
  text-align: center;
  padding: 16px 12px;
  color: #64748b;
  font-size: 12.5px;
  line-height: 1.6;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}
.float-msg { display: flex; }
.float-msg.user { justify-content: flex-end; }
.float-msg.assistant { justify-content: flex-start; }
.float-bubble {
  max-width: 86%;
  padding: 9px 12px;
  border-radius: 13px;
  font-size: 12.8px;
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-word;
}
.float-msg.user .float-bubble {
  background: linear-gradient(135deg, #0ea5e9 0%, #6366f1 100%);
  color: #fff;
  border-bottom-right-radius: 4px;
}
.float-msg.assistant .float-bubble {
  background: #f1f5f9;
  color: #1e293b;
  border: 1px solid #e2e8f0;
  border-bottom-left-radius: 4px;
}
.float-bubble.typing { color: #6366f1; font-style: italic; }
.ai-float-quick {
  padding: 6px 12px;
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  border-top: 1px solid #f1f5f9;
  background: #fff;
}
.ai-float-input-row {
  display: flex;
  gap: 6px;
  padding: 10px 12px;
  border-top: 1px solid #e2e8f0;
  background: #fff;
}
.ai-float-input {
  flex: 1;
  border: 1px solid #cbd5e1;
  border-radius: 10px;
  padding: 8px 11px;
  font-size: 13px;
  outline: none;
}
.ai-float-input:focus { border-color: #6366f1; box-shadow: 0 0 0 3px rgba(99, 102, 241, 0.12); }
.ai-send-btn { padding: 8px 14px; font-size: 13px; }

@media (max-width: 960px) {
  .bento-inputs { grid-template-columns: 1fr; }
  .detail-kpi-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

</style>

