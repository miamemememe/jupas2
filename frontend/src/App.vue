<template>
  <div class="app-shell">
    <!-- 浅淡蓝白橙渐变导航栏（无 RP 图标） -->
    <nav class="top-navbar">
      <div class="nav-left">
        <div class="brand-chip" @click="activeTab = 'top20'">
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

    <!-- 左右分割工作台：左侧可折叠调整栏（展开为三段上下抽屉，收起为一列图标+浮窗），右侧主视图 -->
    <div :class="['workspace-split', { 'rail-mode': sidebarCollapsed }]">
      <aside :class="['control-sidebar', { collapsed: sidebarCollapsed }]">
        <!-- 展开态：类似可细分导航栏，三段独立上下收缩/展开 -->
        <template v-if="!sidebarCollapsed">
          <div class="sidebar-top">
            <div class="sidebar-top-left">
              <span class="sidebar-heading">{{ t('gradesAndPrefs') }}</span>
              <span class="sidebar-count">{{ subjectList.length }}{{ t('subjectsUnit') }}</span>
            </div>
            <div class="sidebar-top-actions">
              <button
                class="btn sm soft-brand-btn"
                @click="runAll"
                :disabled="loading || !subjectList.length"
              >{{ loading ? t('calculating') : t('recalc') }}</button>
              <button
                class="icon-toggle-btn"
                @click="collapseSidebar"
                :title="t('sidebarCollapse')"
              >«</button>
            </div>
          </div>

          <!-- 抽屉 1：DSE 成绩 -->
          <div class="acc-section">
            <button class="acc-header" @click="accOpen.grades = !accOpen.grades">
              <span class="acc-title-wrap">
                <span class="bento-dot dot-sky"></span>
                <span>{{ t('secGrades') }}</span>
                <span class="acc-sub">{{ subjectList.length }}{{ t('subjectsUnit') }}</span>
              </span>
              <span class="acc-arrow"><svg v-if="accOpen.grades" viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="18 15 12 9 6 15"/></svg><svg v-else viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"/></svg></span>
            </button>
            <div v-show="accOpen.grades" class="acc-body">
              <div class="preset-bar compact-presets">
                <span v-for="p in subjectPresets" :key="p.id" class="pill-with-tip" @mouseleave="closeTip('preset_side_' + p.id)">
                  <button
                    :class="['preset-pill sm-pill has-tip', { active: activePresetId === p.id }]"
                    :disabled="loading"
                    @click="applyPreset(p)"
                  >
                    <span>{{ presetLabel(p) }}</span>
                    <span
                      class="info-dot"
                      role="button"
                      tabindex="0"
                      @mouseenter="openTip('preset_side_' + p.id)"
                      @click.stop="toggleTip('preset_side_' + p.id)"
                    ><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></span>
                  </button>
                  <span v-if="activeTip === 'preset_side_' + p.id" class="info-tip-pop">{{ presetTip(p) }}</span>
                </span>
              </div>
              <!-- DSE 添加缩减为单行 -->
              <div class="add-subject-one-row">
                <select v-model="newSubject" class="text-input one-row-subj">
                  <option value="" disabled>{{ t('selectSubjectPlaceholder') }}</option>
                  <option v-for="opt in availableSubjects" :key="opt.code" :value="opt.code">
                    {{ opt.label }} ({{ opt.code }})
                  </option>
                </select>
                <select v-model="newGrade" class="text-input one-row-grade">
                  <option v-for="g in gradeOptions" :key="g" :value="g">{{ g }}</option>
                </select>
                <button class="btn sm soft-sky-btn one-row-add" @click="addSubject" :disabled="!newSubject">+</button>
              </div>
              <div v-if="subjectList.length" class="sidebar-grades-grid">
                <div v-for="subj in subjectList" :key="subj" class="grade-chip compact-chip">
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
              <div v-if="subjectList.length" class="acc-footer-row">
                <button class="btn-link muted-link" @click="clearSubjects" :disabled="loading">{{ t('clear') }}</button>
              </div>
            </div>
          </div>

          <!-- 抽屉 2：职业与学科偏好 -->
          <div class="acc-section">
            <button class="acc-header" @click="accOpen.prefs = !accOpen.prefs">
              <span class="acc-title-wrap">
                <span class="bento-dot dot-blend"></span>
                <span>{{ t('secPrefs') }}</span>
                <span v-if="selectedTopPriorities.length" class="acc-sub">{{ selectedTopPriorities.length }}/3</span>
              </span>
              <span class="acc-arrow"><svg v-if="accOpen.prefs" viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="18 15 12 9 6 15"/></svg><svg v-else viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"/></svg></span>
            </button>
            <div v-show="accOpen.prefs" class="acc-body">
              <div class="mini-sub-title">{{ t('workPrioritiesTitle') }}</div>
              <div class="priority-bar compact-priorities">
                <label
                  v-for="item in priorityOptions"
                  :key="item"
                  class="check-pill sm-pill"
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
              <div class="mini-sub-title with-tip-row" style="margin-top:8px;">
                <span>{{ t('disciplinePrompt') }}</span>
                <span class="info-tip-wrap" @mouseleave="closeTip('disc_side')">
                  <button type="button" class="info-dot" @mouseenter="openTip('disc_side')" @click.stop="toggleTip('disc_side')"><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></button>
                  <span v-if="activeTip === 'disc_side'" class="info-tip-pop">{{ t('disciplinePromptTip') }}</span>
                </span>
              </div>
              <div class="preset-bar compact-presets">
                <button
                  v-for="d in disciplineOptions.filter(x => x.value !== 'all')"
                  :key="d.value"
                  :class="['preset-pill sm-pill', { active: selectedPlanDisciplines.includes(d.value) }]"
                  @click="togglePlanDiscipline(d.value)"
                >{{ disciplineLabel(d.value) }}</button>
              </div>
            </div>
          </div>

          <!-- 抽屉 3：六型人格 -->
          <div class="acc-section">
            <button class="acc-header" @click="accOpen.personality = !accOpen.personality">
              <span class="acc-title-wrap">
                <span class="bento-dot dot-coral"></span>
                <span>{{ t('secPersonality') }}</span>
                <span v-if="usePersonality" class="acc-sub on-dot">ON</span>
              </span>
              <span class="acc-arrow"><svg v-if="accOpen.personality" viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="18 15 12 9 6 15"/></svg><svg v-else viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"/></svg></span>
            </button>
            <div v-show="accOpen.personality" class="acc-body">
              <label class="personality-toggle compact-toggle">
                <input type="checkbox" v-model="usePersonality" @change="onPersonalityToggle" />
                <span>{{ t('enablePersonality') }}</span>
              </label>
              <template v-if="usePersonality">
                <div class="personality-presets compact-presets" style="margin-top:6px;">
                  <button
                    v-for="pp in personalityPresets"
                    :key="pp.name"
                    type="button"
                    class="preset-mini"
                    @click="applyPersonalityPreset(pp.scores)"
                  >{{ lz(pp.name) }}</button>
                </div>
                <div class="sidebar-trait-list">
                  <div v-for="tr in personalityTraits" :key="tr.code" class="trait-item compact-trait">
                    <div class="trait-top">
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
              </template>
            </div>
          </div>
        </template>

        <!-- 收缩态：一列图标，点击弹出对应浮窗（不遮挡主列表） -->
        <template v-else>
          <div class="icon-rail">
            <button class="rail-btn expand-btn" @click="expandSidebar" :title="t('sidebarExpand')">»</button>
            <button
              :class="['rail-btn', { active: railPopover === 'grades' }]"
              @click="toggleRailPopover('grades')"
              :title="t('secGrades')"
            >
              <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"/></svg>
              <span class="rail-badge">{{ subjectList.length }}</span>
            </button>
            <button
              :class="['rail-btn', { active: railPopover === 'prefs' }]"
              @click="toggleRailPopover('prefs')"
              :title="t('secPrefs')"
            >
              <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="4"/><line x1="12" y1="3" x2="12" y2="5"/></svg>
            </button>
            <button
              :class="['rail-btn', { active: railPopover === 'personality' }]"
              @click="toggleRailPopover('personality')"
              :title="t('secPersonality')"
            >
              <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2a7 7 0 0 1 7 7c0 2.6-1.4 4.8-3.5 6l-.5 3h-6l-.5-3A7 7 0 0 1 12 2z"/><line x1="9" y1="21" x2="15" y2="21"/></svg>
            </button>
            <button
              class="rail-btn recalc-rail-btn"
              @click="runAll"
              :disabled="loading || !subjectList.length"
              :title="t('recalc')"
            >
              <svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="23 4 23 10 17 10"/><path d="M20.49 15a9 9 0 1 1-2.12-9.36L23 10"/></svg>
            </button>
          </div>

          <!-- 图标栏浮窗：点击图标时在右侧就地弹出，不锁屏不遮挡 -->
          <div v-if="railPopover" class="rail-popover">
            <div class="rail-popover-head">
              <strong>
                {{ railPopover === 'grades' ? t('secGrades') : (railPopover === 'prefs' ? t('secPrefs') : t('secPersonality')) }}
              </strong>
              <button class="btn-close dark" @click="railPopover = null">×</button>
            </div>
            <div class="rail-popover-body">
              <template v-if="railPopover === 'grades'">
                <div class="preset-bar compact-presets">
                  <span v-for="p in subjectPresets" :key="p.id" class="pill-with-tip" @mouseleave="closeTip('preset_rail_' + p.id)">
                  <button
                    :class="['preset-pill sm-pill has-tip', { active: activePresetId === p.id }]"
                    :disabled="loading"
                    @click="applyPreset(p)"
                  >
                    <span>{{ presetLabel(p) }}</span>
                    <span
                      class="info-dot"
                      role="button"
                      tabindex="0"
                      @mouseenter="openTip('preset_rail_' + p.id)"
                      @click.stop="toggleTip('preset_rail_' + p.id)"
                    ><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></span>
                  </button>
                  <span v-if="activeTip === 'preset_rail_' + p.id" class="info-tip-pop">{{ presetTip(p) }}</span>
                </span>
                </div>
                <div class="add-subject-one-row">
                  <select v-model="newSubject" class="text-input one-row-subj">
                    <option value="" disabled>{{ t('selectSubjectPlaceholder') }}</option>
                    <option v-for="opt in availableSubjects" :key="opt.code" :value="opt.code">
                      {{ opt.label }} ({{ opt.code }})
                    </option>
                  </select>
                  <select v-model="newGrade" class="text-input one-row-grade">
                    <option v-for="g in gradeOptions" :key="g" :value="g">{{ g }}</option>
                  </select>
                  <button class="btn sm soft-sky-btn one-row-add" @click="addSubject" :disabled="!newSubject">+</button>
                </div>
                <div v-if="subjectList.length" class="sidebar-grades-grid">
                  <div v-for="subj in subjectList" :key="subj" class="grade-chip compact-chip">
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
              </template>
              <template v-else-if="railPopover === 'prefs'">
                <div class="mini-sub-title">{{ t('workPrioritiesTitle') }}</div>
                <div class="priority-bar compact-priorities">
                  <label
                    v-for="item in priorityOptions"
                    :key="item"
                    class="check-pill sm-pill"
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
                <div class="mini-sub-title with-tip-row" style="margin-top:8px;">
                <span>{{ t('disciplinePrompt') }}</span>
                <span class="info-tip-wrap" @mouseleave="closeTip('disc_rail')">
                  <button type="button" class="info-dot" @mouseenter="openTip('disc_rail')" @click.stop="toggleTip('disc_rail')"><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></button>
                  <span v-if="activeTip === 'disc_rail'" class="info-tip-pop">{{ t('disciplinePromptTip') }}</span>
                </span>
              </div>
                <div class="preset-bar compact-presets">
                  <button
                    v-for="d in disciplineOptions.filter(x => x.value !== 'all')"
                    :key="d.value"
                    :class="['preset-pill sm-pill', { active: selectedPlanDisciplines.includes(d.value) }]"
                    @click="togglePlanDiscipline(d.value)"
                  >{{ disciplineLabel(d.value) }}</button>
                </div>
              </template>
              <template v-else>
                <label class="personality-toggle compact-toggle">
                  <input type="checkbox" v-model="usePersonality" @change="onPersonalityToggle" />
                  <span>{{ t('enablePersonality') }}</span>
                </label>
                <template v-if="usePersonality">
                  <div class="personality-presets compact-presets" style="margin-top:6px;">
                    <button
                      v-for="pp in personalityPresets"
                      :key="pp.name"
                      type="button"
                      class="preset-mini"
                      @click="applyPersonalityPreset(pp.scores)"
                    >{{ lz(pp.name) }}</button>
                  </div>
                  <div class="sidebar-trait-list">
                    <div v-for="tr in personalityTraits" :key="tr.code" class="trait-item compact-trait">
                      <div class="trait-top">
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
                </template>
              </template>
            </div>
          </div>
        </template>
      </aside>

      <!-- 右侧主内容区 -->
      <main class="workspace-main">

    <!-- 居中弹窗：保存组合管理（无侧拉栏） -->
    <div v-if="showProfilesDrawer" class="modal-mask" @click.self="showProfilesDrawer = false">
      <div class="modal-card wide-modal">
        <div class="modal-head grad-head">
          <div>
            <h3>{{ t('drawerProfilesTitle') }}</h3>
            <span class="modal-sub">{{ currentUser ? t('cloudSync') : t('localCache') }} · {{ t('autoLoadHint') }}</span>
          </div>
          <button class="btn-close dark" @click="showProfilesDrawer = false">×</button>
        </div>
        <div class="modal-body">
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
        <div class="modal-foot">
          <button class="btn ghost-btn" @click="showProfilesDrawer = false">{{ t('close') }}</button>
        </div>
      </div>
    </div>

    <!-- 功能 A：落差分析（支持打勾加入 AI 助手 + 右侧详情抽屉） -->
    <section v-if="activeTab === 'gap'" class="card glass-card">
      <div class="row-gap">
        <label class="field-label">{{ t('targetCodesLabel') }}</label>
        <input v-model="targetCodesText" class="text-input grow" :placeholder="DEFAULT_TARGET_CODES" @keyup.enter="runGapOnly" />
        <button class="btn soft-sky-btn" @click="runGapOnly" :disabled="loading">{{ t('analyzeTargets') }}</button>
      </div>

      <div v-if="gapResults.length" class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th style="width:32px;"></th>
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
              <td @click.stop>
                <input
                  type="checkbox"
                  class="course-check"
                  :checked="aiSelectedCodes.includes(item.jupasCode)"
                  :title="t('checkForAiTip')"
                  @change="toggleAiCourse(item.jupasCode)"
                />
              </td>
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
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else class="empty-tip">{{ t('emptyGapTip') }}</p>
    </section>

    <!-- 功能 C：Top 20 推荐方案（支持打勾加入 AI 助手 + 右侧详情抽屉） -->
    <section v-if="activeTab === 'top20'" class="card glass-card">
      <div class="sort-mode-bar">
        <span class="field-label">{{ t('sortModeLabel') }}</span>
        <span
          v-for="m in sortModes"
          :key="m.value"
          class="pill-with-tip"
          @mouseleave="closeTip('sort_' + m.value)"
        >
          <button
            :class="['mode-pill has-tip', { active: top20SortMode === m.value }]"
            :disabled="loading"
            @click="changeTop20Mode(m.value)"
          >
            <span>{{ m.label }}</span>
            <span
              class="info-dot"
              role="button"
              tabindex="0"
              @mouseenter="openTip('sort_' + m.value)"
              @click.stop="toggleTip('sort_' + m.value)"
            ><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></span>
          </button>
          <span v-if="activeTip === 'sort_' + m.value" class="info-tip-pop">{{ m.tip }}</span>
        </span>
      </div>
      <div v-if="displayedTop20.length" class="prog-list">
        <div
          v-for="(item, idx) in displayedTop20"
          :key="item.jupasCode"
          :class="['prog-item', { 'ai-checked-row': aiSelectedCodes.includes(item.jupasCode) }]"
          @click="openDetailDrawer(item)"
        >
          <div class="prog-header">
            <div class="prog-title">
              <input
                type="checkbox"
                class="course-check"
                :checked="aiSelectedCodes.includes(item.jupasCode)"
                :title="t('checkForAiTip')"
                @click.stop
                @change="toggleAiCourse(item.jupasCode)"
              />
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
            </div>
          </div>
        </div>
      </div>
      <p v-else class="empty-tip">{{ t('emptyTop20Tip') }}</p>
    </section>

    <!-- 功能 D：合资格清单（支持打勾加入 AI 助手 + 右侧详情抽屉） -->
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
        <button class="btn soft-sky-btn" @click="loadEligible" :disabled="loading">{{ t('filterBtn') }}</button>
      </div>
      <div v-if="filteredEligibleItems.length" class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th style="width:32px;"></th>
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
              :class="['clickable-row', { 'ai-checked-row': aiSelectedCodes.includes(item.jupasCode) }]"
              @click="openDetailDrawer(item)"
            >
              <td @click.stop>
                <input
                  type="checkbox"
                  class="course-check"
                  :checked="aiSelectedCodes.includes(item.jupasCode)"
                  :title="t('checkForAiTip')"
                  @change="toggleAiCourse(item.jupasCode)"
                />
              </td>
              <td><strong class="code-tag">{{ item.jupasCode }}</strong></td>
              <td><span class="uni-tag">{{ item.institution }}</span></td>
              <td class="prog-name-txt">{{ progName(item) }}</td>
              <td><strong class="score-num">{{ item.weightedTotal ?? '-' }}</strong> / {{ item.median ?? '-' }}</td>
              <td>{{ item.selectivityPct != null ? Math.round(item.selectivityPct) + '%' : '-' }}</td>
              <td><span :class="['badge', item.gapStatus]">{{ formatStatus(item.gapStatus) }}</span></td>
              <td style="text-align:right; white-space:nowrap;">
                <button class="btn sm ghost-btn" @click.stop="openDetailDrawer(item)">{{ t('detailBtn') }}</button>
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

      </main>
    </div>

    <!-- 居中弹窗：课程计分与录取详情（无侧拉栏） -->
    <div v-if="detailCourse" class="modal-mask" @click.self="detailCourse = null">
      <div class="modal-card course-detail-modal">
        <div class="modal-head grad-head">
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

        <div class="modal-body">
          <div class="detail-kpi-grid detail-kpi-grid-5">
            <div class="detail-kpi kpi-sky kpi-split" @mouseleave="closeTip('kpi_weighted')">
              <div class="kpi-left">
                <span class="kpi-label">{{ t('colWeightedTotal') }}</span>
                <strong class="kpi-val kpi-val-lg">{{ detailCourse.weightedTotal ?? t('pendingConfig') }}</strong>
              </div>
              <span class="info-tip-wrap kpi-tip-right">
                <button type="button" class="info-dot" @mouseenter="openTip('kpi_weighted')" @click.stop="toggleTip('kpi_weighted')"><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></button>
                <span v-if="activeTip === 'kpi_weighted'" class="info-tip-pop kpi-pop">{{ buildWeightedExplain(detailCourse) }}</span>
              </span>
            </div>

            <div class="detail-kpi kpi-white kpi-split" @mouseleave="closeTip('kpi_medlq')">
              <div class="kpi-left">
                <span class="kpi-label">{{ t('colMedLq') }}</span>
                <strong class="kpi-val kpi-val-lg">{{ detailCourse.median ?? '-' }} / {{ detailCourse.lowerQuartile ?? '-' }}</strong>
              </div>
              <span class="info-tip-wrap kpi-tip-right">
                <button type="button" class="info-dot" @mouseenter="openTip('kpi_medlq')" @click.stop="toggleTip('kpi_medlq')"><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></button>
                <span v-if="activeTip === 'kpi_medlq'" class="info-tip-pop kpi-pop">{{ buildGapFormulaZh(detailCourse) }}</span>
              </span>
            </div>

            <div class="detail-kpi kpi-sky kpi-split" @mouseleave="closeTip('kpi_sel')">
              <div class="kpi-left">
                <span class="kpi-label">{{ t('selectivityShort') }}</span>
                <strong class="kpi-val kpi-val-lg">{{ detailCourse.selectivityPct != null ? Math.round(detailCourse.selectivityPct) + '%' : '-' }}</strong>
              </div>
              <span class="info-tip-wrap kpi-tip-right">
                <button type="button" class="info-dot" @mouseenter="openTip('kpi_sel')" @click.stop="toggleTip('kpi_sel')"><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></button>
                <span v-if="activeTip === 'kpi_sel'" class="info-tip-pop kpi-pop">{{ buildSelectivityFormulaZh(detailCourse) }}</span>
              </span>
            </div>

            <div class="detail-kpi kpi-coral kpi-split" @mouseleave="closeTip('kpi_match')">
              <div class="kpi-left">
                <span class="kpi-label">{{ t('matchShort') }}</span>
                <strong class="kpi-val kpi-val-lg">{{ detailCourse.compositeRankScore ?? '-' }}</strong>
              </div>
              <span class="info-tip-wrap kpi-tip-right">
                <button type="button" class="info-dot" @mouseenter="openTip('kpi_match')" @click.stop="toggleTip('kpi_match')"><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></button>
                <span v-if="activeTip === 'kpi_match'" class="info-tip-pop kpi-pop kpi-pop-right">{{ buildMatchFormulaZh(detailCourse) }}</span>
              </span>
            </div>

            <div class="detail-kpi kpi-white kpi-split" @mouseleave="closeTip('kpi_pers')">
              <div class="kpi-left">
                <span class="kpi-label">{{ t('personalityFitShort') }}</span>
                <strong class="kpi-val kpi-val-lg">{{ detailCourse.personalityFitPct != null ? Math.round(detailCourse.personalityFitPct) + '%' : '-' }}</strong>
              </div>
              <span class="info-tip-wrap kpi-tip-right">
                <button type="button" class="info-dot" @mouseenter="openTip('kpi_pers')" @click.stop="toggleTip('kpi_pers')"><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></button>
                <span v-if="activeTip === 'kpi_pers'" class="info-tip-pop kpi-pop kpi-pop-right">{{ buildPersonalityExplain(detailCourse) }}</span>
              </span>
            </div>
          </div>

          <div class="formula-banner" v-if="detailCourse.formulaBreakdown">
            <div class="formula-title with-tip-row" @mouseleave="closeTip('formula_rule')">
              <span>{{ t('formulaRuleLabel') }}：{{ lz(detailCourse.calculationMethodName) }}</span>
              <span class="info-tip-wrap">
                <button type="button" class="info-dot" @mouseenter="openTip('formula_rule')" @click.stop="toggleTip('formula_rule')"><svg class="info-icon-svg" viewBox="0 0 16 16" width="11" height="11" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.5"/><line x1="8" y1="7.2" x2="8" y2="11.2"/><circle cx="8" cy="4.8" r="0.6" fill="currentColor" stroke="none"/></svg></button>
                <span v-if="activeTip === 'formula_rule'" class="info-tip-pop kpi-pop">{{ t('formulaOrderNote') }}</span>
              </span>
            </div>
            <div class="formula-expr-styled">
              <template v-for="(seg, sidx) in parseFormulaSegments(detailCourse.formulaBreakdown)" :key="sidx">
                <span v-if="seg.type === 'subject'" class="f-subj">{{ seg.text }}</span>
                <span v-else-if="seg.type === 'grade'" class="f-grade">{{ seg.text }}</span>
                <span v-else-if="seg.type === 'weighted'" class="f-weighted">{{ seg.text }}</span>
                <span v-else>{{ seg.text }}</span>
              </template>
            </div>
            <div v-if="detailCourse.steps && detailCourse.steps.length" class="formula-foot-row">
              <button
                type="button"
                class="formula-toggle-btn"
                @click="formulaDetailExpanded = !formulaDetailExpanded"
              >
                <span>{{ t('stepDetailTitle') }}</span>
                <svg v-if="!formulaDetailExpanded" viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"/></svg>
                <svg v-else viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="18 15 12 9 6 15"/></svg>
              </button>
            </div>
            <div v-if="formulaDetailExpanded && detailCourse.steps && detailCourse.steps.length" class="formula-dropdown-panel">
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
                      <td><span class="f-grade">{{ s.rawGrade }}</span></td>
                      <td>{{ s.convertedScore }}</td>
                      <td>×{{ s.weight }}</td>
                      <td><strong class="score-num">{{ s.weightedScore }}</strong></td>
                      <td><span class="badge">{{ formatRoleZh(s.role) }}</span></td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </div>

          <!-- JUPAS 官网实时抓取的课程资讯：简介、学费、项目网站网址 -->
          <div class="official-info-card">
            <div class="official-info-head">
              <span class="official-info-title">{{ t('officialInfoTitle') }}</span>
              <a
                :href="(officialInfoData && officialInfoData.officialUrl) || buildJupasOfficialUrl(detailCourse)"
                target="_blank"
                rel="noopener noreferrer"
                class="official-ext-link"
              >{{ t('officialLinkText') }}</a>
            </div>
            <div v-if="officialInfoLoading" class="official-loading">{{ t('officialLoading') }}</div>
            <template v-else-if="officialInfoData">
              <div class="official-fields-grid">
                <div v-if="officialInfoData.summary" class="official-summary-block">
                  <div class="official-field-k">{{ t('officialSummaryLabel') }}</div>
                  <div class="official-summary-text">{{ lz(officialInfoData.summary) }}</div>
                </div>
                <div v-if="officialInfoData.tuitionFee" class="official-field-row">
                  <span class="official-field-k">{{ t('officialTuitionLabel') }}</span>
                  <span class="official-field-v">{{ officialInfoData.tuitionFee }}</span>
                </div>
                <div v-if="officialInfoData.contactEmail" class="official-field-row">
                  <span class="official-field-k">{{ t('officialEmailLabel') }}</span>
                  <span class="official-field-v">
                    <a :href="'mailto:' + officialInfoData.contactEmail" class="official-site-link">{{ officialInfoData.contactEmail }}</a>
                  </span>
                </div>
                <div v-if="officialInfoData.contactTel" class="official-field-row">
                  <span class="official-field-k">{{ t('officialTelLabel') }}</span>
                  <span class="official-field-v">{{ officialInfoData.contactTel }}</span>
                </div>
                <div v-for="(fld, fidx) in (officialInfoData.fields || [])" :key="fidx" class="official-field-row">
                  <span class="official-field-k">{{ lz(fld.label) }}</span>
                  <span class="official-field-v">{{ lz(fld.value) }}</span>
                </div>
              </div>
              <p v-if="officialInfoData.dbRemark" class="official-remark">{{ lz(officialInfoData.dbRemark) }}</p>
              <p v-if="!officialInfoData.summary && !officialInfoData.tuitionFee && !officialInfoData.contactEmail && !officialInfoData.contactTel && !(officialInfoData.fields && officialInfoData.fields.length) && !officialInfoData.dbRemark" class="official-fallback">
                {{ t('officialFallbackTip') }}
              </p>
            </template>
          </div>
        </div>

        <div class="modal-foot end-foot">
          <button class="btn soft-brand-btn ai-detail-btn" @click="openAiWithCourse(detailCourse)">
            <svg class="ai-star-svg" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2L14.8 9.2L22 12L14.8 14.8L12 22L9.2 14.8L2 12L9.2 9.2L12 2Z" fill="currentColor"/></svg>
            <span>{{ t('askAiAboutCourse') }}</span>
          </button>
        </div>
      </div>
    </div>

    <!-- 右下角：实时变动差异对话框气泡 + AI 助手上拉抽屉 -->
    <div class="ai-float-anchor">
      <!-- 实时变动后的对话框气泡（右上角并列向上展开箭头与叉，无底部文字提示） -->
      <div v-if="simSummary && !aiFloatOpen" class="diff-dialog-bubble">
        <div class="diff-bubble-head">
          <span class="diff-bubble-title">{{ t('aiDiffTitle') }}</span>
          <div class="diff-bubble-actions">
            <button type="button" class="ai-icon-btn" :title="t('aiExpandTall')" @click="openAiFromDiff">
              <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="18 15 12 9 6 15"/></svg>
            </button>
            <button type="button" class="ai-icon-btn" :title="t('close')" @click="simSummary = null">×</button>
          </div>
        </div>
        <div class="diff-bubble-body">
          <div class="diff-main-line">{{ lz(simSummary.headline) }}</div>
          <div v-if="simSummary.statusChanges && simSummary.statusChanges.length" class="diff-sub-line">
            {{ lz(simSummary.statusChanges.join('；')) }}
          </div>
        </div>
      </div>

      <!-- 上拉抽屉式 AI 助手（极简版） -->
      <div v-if="aiFloatOpen" :class="['ai-pullup-drawer', { tall: aiDrawerTall }]">
        <div class="ai-pull-handle" @click="aiDrawerTall = !aiDrawerTall">
          <span class="pull-bar"></span>
        </div>
        <div class="ai-float-head">
          <div class="ai-float-title-row">
            <svg class="ai-star-svg" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2L14.8 9.2L22 12L14.8 14.8L12 22L9.2 14.8L2 12L9.2 9.2L12 2Z" fill="currentColor"/></svg>
            <span class="ai-float-title">{{ t('aiFloatTitle') }}</span>
          </div>
          <div class="ai-head-actions">
            <button
              type="button"
              class="ai-icon-btn"
              :title="aiDrawerTall ? t('aiCollapseStd') : t('aiExpandTall')"
              @click="aiDrawerTall = !aiDrawerTall"
            >
              <svg v-if="!aiDrawerTall" viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="18 15 12 9 6 15"/></svg>
              <svg v-else viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"/></svg>
            </button>
            <button type="button" class="ai-icon-btn" :title="t('close')" @click="aiFloatOpen = false">×</button>
          </div>
        </div>

        <!-- 指定课程勾选（向下展开，类似人格板块） -->
        <div class="ai-context-bar">
          <label class="ai-specify-toggle">
            <input type="checkbox" v-model="aiSpecifyOpen" @change="onToggleAiSpecify" />
            <span>{{ t('specifyCourseLabel') }}</span>
            <span v-if="aiSelectedCodes.length" class="ai-count-pill">{{ aiSelectedCodes.length }}</span>
          </label>
          <div v-if="aiSpecifyOpen" class="ai-specify-body">
            <div class="ai-manual-code-box">
              <input
                v-model="aiManualCode"
                class="ai-code-input"
                :placeholder="t('aiAddCodePlaceholder')"
                @keyup.enter="addManualAiCode"
              />
              <button class="btn sm soft-sky-btn" @click="addManualAiCode" :disabled="!aiManualCode.trim()">+</button>
            </div>
            <div v-if="aiSelectedCodes.length" class="ai-selected-chips">
              <span v-for="code in aiSelectedCodes" :key="code" class="ai-code-chip">
                {{ code }}
                <button class="ai-chip-x" @click="toggleAiCourse(code)">×</button>
              </span>
            </div>
          </div>
          <div v-if="simSummary" class="ai-inline-diff">
            <strong>{{ t('aiDiffTitle') }}：</strong>{{ lz(simSummary.headline) }}
            <span v-if="simSummary.statusChanges?.length">；{{ lz(simSummary.statusChanges.join('；')) }}</span>
          </div>
        </div>

        <div class="ai-float-messages" ref="aiMessagesEl">
          <div v-if="!currentAiMessages.length && !aiBusy" class="ai-empty-state">
            <button class="btn sm soft-brand-btn" @click="generateQuickAiOverview" :disabled="!subjectList.length">
              {{ t('aiQuickSummaryBtn') }}
            </button>
          </div>
          <div
            v-for="(m, midx) in currentAiMessages"
            :key="midx"
            :class="['float-msg', m.role]"
          >
            <div class="float-bubble">{{ m.content }}</div>
          </div>
          <div v-if="aiBusy" class="float-msg assistant">
            <div class="float-bubble typing">{{ t('chatThinking') }}</div>
          </div>
        </div>

        <div class="ai-float-quick">
          <button
            v-for="q in quickQuestions"
            :key="q"
            class="quick-chip"
            :disabled="aiBusy"
            @click="sendAssistantMessage(q)"
          >{{ q }}</button>
        </div>

        <div class="ai-float-input-row">
          <input
            v-model="aiFloatInput"
            class="ai-float-input"
            :placeholder="t('chatPlaceholder')"
            :disabled="aiBusy"
            @keyup.enter="submitFloatQuestion"
          />
          <button
            class="btn soft-brand-btn ai-send-btn"
            :disabled="aiBusy || !aiFloatInput.trim()"
            @click="submitFloatQuestion"
          >{{ t('sendBtn') }}</button>
          <button
            type="button"
            class="ai-refresh-btn"
            :title="t('clearChat')"
            @click="clearCurrentAiChat"
          >
            <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12a9 9 0 1 1-2.64-6.36"/><polyline points="21 3 21 9 15 9"/></svg>
          </button>
        </div>
      </div>

      <!-- 平时底部常驻入口按钮：AI 助手（四角星图标，无数字徽标提醒） -->
      <button class="ai-fab" @click="toggleAiFloat">
        <svg class="ai-star-svg" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2L14.8 9.2L22 12L14.8 14.8L12 22L9.2 14.8L2 12L9.2 9.2L12 2Z" fill="currentColor"/></svg>
        <span>{{ t('aiFabLabel') }}</span>
      </button>
    </div>

    <footer class="disclaimer">
      {{ t('disclaimerDefault') }}
    </footer>
  </div>
</template>

<script setup>
import { reactive, ref, computed, watch, onMounted, nextTick } from 'vue'
import { jupasApi, authApi, authStorage, adminApi } from './api'
import { LANG_STORAGE_KEY, LANG_OPTIONS, MESSAGES, SUBJECT_NAMES, PRIORITY_LABELS, TRAIT_LABELS, DISCIPLINE_LABELS, PRESET_LABELS, PRESET_TIPS, QUICK_QUESTIONS, formatRoleI18n, localizeZh } from './i18n'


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
function formatApiError(err, fallbackKey = 'errBackendNotReady') {
  const serverMsg = err?.response?.data?.message
  if (serverMsg) return lz(String(serverMsg))
  const raw = String(err?.message || '')
  const lower = raw.toLowerCase()
  if (lower.includes('network error') || lower.includes('failed to fetch') || err?.code === 'ERR_NETWORK') {
    return t('errNetwork')
  }
  if (lower.includes('timeout') || err?.code === 'ECONNABORTED') {
    return t('errTimeout')
  }
  return raw ? lz(raw) : t(fallbackKey)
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
function presetTip(preset) {
  return PRESET_TIPS[preset.id]?.[lang.value] || lz(preset.name)
}

// 通用 (!) 小圆圈提示弹窗状态（悬停/点击展开，鼠标移开消失）
const activeTip = ref(null)
function openTip(key) {
  activeTip.value = key
}
function closeTip(key) {
  if (!key || activeTip.value === key) activeTip.value = null
}
function toggleTip(key) {
  activeTip.value = activeTip.value === key ? null : key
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
let errorAutoHideTimer = null
watch(errorMsg, (val) => {
  if (errorAutoHideTimer) {
    clearTimeout(errorAutoHideTimer)
    errorAutoHideTimer = null
  }
  if (val) {
    errorAutoHideTimer = setTimeout(() => {
      errorMsg.value = ''
      errorAutoHideTimer = null
    }, 4000)
  }
})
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
  { value: 'best_fit',    label: t('sortBestFit'),    tip: t('sortBestFitTip') },
  { value: 'selectivity', label: t('sortSelectivity'), tip: t('sortSelectivityTip') },
  { value: 'safe_first',  label: t('sortSafeFirst'),  tip: t('sortSafeFirstTip') },
  { value: 'stretch',     label: t('sortStretch'),    tip: t('sortStretchTip') }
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
    name: '经典理科 (物化生)',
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
let simAutoHideTimer = null
watch(simSummary, (val) => {
  if (simAutoHideTimer) {
    clearTimeout(simAutoHideTimer)
    simAutoHideTimer = null
  }
  if (val && !aiFloatOpen.value) {
    simAutoHideTimer = setTimeout(() => {
      if (!aiFloatOpen.value) simSummary.value = null
      simAutoHideTimer = null
    }, 6000)
  }
})
const expanded = reactive({})
const sidebarCollapsed = ref(false)
const railPopover = ref(null)
const accOpen = reactive({ grades: true, prefs: false, personality: false })
const detailCourse = ref(null)
const aiFloatOpen = ref(false)
const aiDrawerTall = ref(false)
const aiScopeMode = ref('overall')
const aiSelectedCodes = ref([])
const aiManualCode = ref('')
const aiFloatInput = ref('')
const aiMessagesEl = ref(null)
const aiBusy = ref(false)

function collapseSidebar() {
  sidebarCollapsed.value = true
  railPopover.value = null
}

function expandSidebar() {
  sidebarCollapsed.value = false
  railPopover.value = null
}

function toggleRailPopover(sec) {
  railPopover.value = railPopover.value === sec ? null : sec
}

const formulaDetailExpanded = ref(false)
const officialInfoLoading = ref(false)
const officialInfoData = ref(null)
const officialInfoCache = new Map()
const aiSpecifyOpen = ref(false)

function onToggleAiSpecify() {
  aiScopeMode.value = aiSpecifyOpen.value ? 'selected' : 'overall'
}

function buildJupasOfficialUrl(item) {
  const apiLang = lang.value === 'en' ? 'en' : 'tc'
  const code = String(item?.jupasCode || '').trim().toUpperCase()
  if (!code) return `https://www.jupas.edu.hk/${apiLang}/programmes-offered/`
  const inst = String(item?.institution || '').trim().toUpperCase()
  const instMap = {
    CITYU: 'cityu', HKBU: 'hkbu', LU: 'ln', LN: 'ln', CUHK: 'cuhk',
    EDUHK: 'eduhk', POLYU: 'polyu', HKUST: 'hkust', HKU: 'hku', HKMU: 'hkmu', SSSDP: 'sssdp'
  }
  let slug = instMap[inst] || ''
  if (!slug) {
    if (code.startsWith('JS1')) slug = 'cityu'
    else if (code.startsWith('JS2')) slug = 'hkbu'
    else if (code.startsWith('JS3')) slug = 'polyu'
    else if (code.startsWith('JS4')) slug = 'cuhk'
    else if (code.startsWith('JS5')) slug = 'hkust'
    else if (code.startsWith('JS6')) slug = 'hku'
    else if (code.startsWith('JS7')) slug = 'ln'
    else if (code.startsWith('JS8')) slug = 'eduhk'
    else if (code.startsWith('JS9')) slug = 'hkmu'
    else if (code.startsWith('JSS')) slug = 'sssdp'
  }
  return slug
    ? `https://www.jupas.edu.hk/${apiLang}/programme/${slug}/${code}/`
    : `https://www.jupas.edu.hk/${apiLang}/programmes-offered/`
}

async function loadOfficialInfo(item) {
  const code = String(item?.jupasCode || '').trim().toUpperCase()
  if (!code) return
  const apiLang = lang.value === 'en' ? 'en' : 'tc'
  const fallbackUrl = buildJupasOfficialUrl(item)
  const cacheKey = `${code}_${apiLang}`
  if (officialInfoCache.has(cacheKey)) {
    officialInfoData.value = officialInfoCache.get(cacheKey)
    return
  }
  officialInfoLoading.value = true
  officialInfoData.value = { jupasCode: code, officialUrl: fallbackUrl, fields: [], summary: '', tuitionFee: '', programmeWebsite: '', dbRemark: '' }
  try {
    const res = await jupasApi.officialInfo(code, apiLang)
    const data = res?.data || res || null
    if (data) {
      const merged = { ...data, officialUrl: data.officialUrl || fallbackUrl }
      if (merged.fetchedLive) {
        officialInfoCache.set(cacheKey, merged)
      }
      officialInfoData.value = merged
    }
  } catch (e) {
    officialInfoData.value = {
      jupasCode: code,
      officialUrl: fallbackUrl,
      fields: [],
      summary: '',
      tuitionFee: '',
      programmeWebsite: '',
      dbRemark: ''
    }
  } finally {
    officialInfoLoading.value = false
  }
}

function openDetailDrawer(item) {
  detailCourse.value = item
  formulaDetailExpanded.value = false
  activeTip.value = null
  if (item && item.jupasCode) {
    loadOfficialInfo(item)
  }
}

function parseFormulaSegments(raw) {
  if (!raw) return []
  let expr = lz(String(raw)).trim()
  // 去掉开头重复的规则名（如 "E+M+Best3 + 0.2×6th: "）
  const colonIdx = expr.indexOf(':')
  if (colonIdx > 0 && colonIdx < 48 && !expr.slice(0, colonIdx).includes('(')) {
    expr = expr.slice(colonIdx + 1).trim()
  }
  const segments = []
  // 匹配类似 ENG(5=5.50×1.5=8.25) 或 MATH_CP(5**=8.50×1=8.50)
  const tokenRe = /([A-Z0-9_]+)\(([^=()]+)=([^=()]+)=([^()]+)\)/g
  let last = 0
  let m
  while ((m = tokenRe.exec(expr)) !== null) {
    if (m.index > last) {
      segments.push({ type: 'plain', text: expr.slice(last, m.index) })
    }
    segments.push({ type: 'subject', text: m[1] })
    segments.push({ type: 'plain', text: '(' })
    segments.push({ type: 'grade', text: m[2].trim() })
    segments.push({ type: 'plain', text: '：' + m[3].trim() + '=' })
    segments.push({ type: 'weighted', text: m[4].trim() })
    segments.push({ type: 'plain', text: ')' })
    last = tokenRe.lastIndex
  }
  if (last < expr.length) {
    const tail = expr.slice(last)
    // 如果尾部有 "= 38.75" 总分，高亮总分数字
    const eqIdx = tail.lastIndexOf('=')
    if (eqIdx >= 0) {
      segments.push({ type: 'plain', text: tail.slice(0, eqIdx + 1) + ' ' })
      segments.push({ type: 'weighted', text: tail.slice(eqIdx + 1).trim() })
    } else {
      segments.push({ type: 'plain', text: tail })
    }
  }
  return segments
}

function buildWeightedExplain(item) {
  if (!item) return ''
  const rule = lz(item.calculationMethodName || '')
  if (lang.value === 'en') {
    return `Calculated using rule "${rule}" (weighted first, then best qualifying subjects selected).`
  }
  return lang.value === 'zh-CN'
    ? `按规则「${rule}」先加权再挑选最佳科目得出加权总分。`
    : `按規則「${rule}」先加權再挑選最佳科目得出加權總分。`
}

function buildPersonalityExplain(item) {
  if (!item || item.personalityFitPct == null) {
    return t('personalityOffExplain')
  }
  const pct = Math.round(item.personalityFitPct)
  if (lang.value === 'en') {
    return `Your WSC-IRE 6-type personality profile matches this programme at ${pct}%.`
  }
  return lang.value === 'zh-CN'
    ? `你的 WSC-IRE 六型人格画像与该课程的契合度为 ${pct}%。`
    : `你的 WSC-IRE 六型人格畫像與該課程的契合度為 ${pct}%。`
}

function toggleAiCourse(code) {
  const norm = String(code || '').trim().toUpperCase()
  if (!norm) return
  const idx = aiSelectedCodes.value.indexOf(norm)
  if (idx >= 0) {
    aiSelectedCodes.value.splice(idx, 1)
  } else {
    aiSelectedCodes.value.push(norm)
    aiSpecifyOpen.value = true
    aiScopeMode.value = 'selected'
  }
}

function addManualAiCode() {
  const raw = (aiManualCode.value || '').trim().toUpperCase()
  if (!raw) return
  const codes = raw.split(/[,，\s]+/).map(s => s.trim()).filter(Boolean)
  for (const c of codes) {
    if (!aiSelectedCodes.value.includes(c)) {
      aiSelectedCodes.value.push(c)
    }
  }
  aiManualCode.value = ''
  aiScopeMode.value = 'selected'
}

const aiThreadKey = computed(() => {
  if (aiScopeMode.value === 'selected' && aiSelectedCodes.value.length) {
    return 'SEL:' + aiSelectedCodes.value.slice().sort().join(',')
  }
  return 'OVERALL'
})

const currentAiMessages = computed(() => {
  const key = aiThreadKey.value
  if (!chatHistories[key]) chatHistories[key] = []
  return chatHistories[key]
})

function clearCurrentAiChat() {
  chatHistories[aiThreadKey.value] = []
}

function scrollAiToBottom() {
  nextTick(() => {
    if (aiMessagesEl.value) {
      aiMessagesEl.value.scrollTop = aiMessagesEl.value.scrollHeight
    }
  })
}

function openAiWithCourse(item) {
  if (item && item.jupasCode) {
    const code = item.jupasCode.toUpperCase()
    if (!aiSelectedCodes.value.includes(code)) {
      aiSelectedCodes.value.push(code)
    }
    aiSpecifyOpen.value = true
    aiScopeMode.value = 'selected'
  }
  detailCourse.value = null
  aiFloatOpen.value = true
  scrollAiToBottom()
}

function openAiFromDiff() {
  aiScopeMode.value = 'overall'
  aiFloatOpen.value = true
  scrollAiToBottom()
}

function toggleAiFloat() {
  aiFloatOpen.value = !aiFloatOpen.value
  if (aiFloatOpen.value) scrollAiToBottom()
}

function findCourseByCode(code) {
  const target = String(code || '').toUpperCase()
  for (const arr of [top20Results.value, gapResults.value, eligibleItems.value]) {
    const found = (arr || []).find(c => c.jupasCode === target)
    if (found) return found
  }
  return null
}

function buildAiContextPrefix() {
  const lines = []
  if (simSummary.value?.headline) {
    const extra = simSummary.value.statusChanges?.length ? `；${simSummary.value.statusChanges.join('；')}` : ''
    lines.push(`【最新实时变动】${simSummary.value.headline}${extra}`)
  }
  if (aiScopeMode.value === 'selected' && aiSelectedCodes.value.length > 1) {
    const summaries = aiSelectedCodes.value.map(code => {
      const c = findCourseByCode(code)
      return c
        ? `${code}(${c.institution} ${c.nameZh || ''}, 总分=${c.weightedTotal ?? '-'}, 中位=${c.median ?? '-'}, 状态=${formatStatus(c.gapStatus)})`
        : code
    })
    lines.push(`【用户同时勾选的多个目标课程】${summaries.join('；')}`)
  } else if (aiScopeMode.value === 'overall') {
    const top5 = (displayedTop20.value || []).slice(0, 5).map((c, idx) =>
      `#${idx + 1} ${c.jupasCode}(${c.institution} ${c.nameZh || ''}, 总分=${c.weightedTotal ?? '-'}, 中位=${c.median ?? '-'}, 状态=${formatStatus(c.gapStatus)})`
    )
    lines.push(`【用户提问范围】整体变化与全局排位策略（当前合资格课程共 ${eligibleItems.value.length} 门）`)
    if (top5.length) lines.push(`【当前推荐前5】${top5.join('；')}`)
  }
  return lines.length ? lines.join('\n') + '\n\n用户问题：' : ''
}

function resolvePrimaryJupasCode() {
  if (aiScopeMode.value === 'selected' && aiSelectedCodes.value.length) {
    return aiSelectedCodes.value[0]
  }
  if (displayedTop20.value.length) return displayedTop20.value[0].jupasCode
  if (gapResults.value.length) return gapResults.value[0].jupasCode
  if (eligibleItems.value.length) return eligibleItems.value[0].jupasCode
  return 'JS6004'
}

async function sendAssistantMessage(rawQuestion) {
  const q = (rawQuestion || '').trim()
  if (!q || aiBusy.value) return
  const key = aiThreadKey.value
  if (!chatHistories[key]) chatHistories[key] = []
  const history = [...chatHistories[key]]
  chatHistories[key].push({ role: 'user', content: q })
  scrollAiToBottom()

  aiBusy.value = true
  errorMsg.value = ''
  try {
    const primaryCode = resolvePrimaryJupasCode()
    const payloadQuestion = buildAiContextPrefix() + q
    const res = await jupasApi.aiChat({
      jupasCode: primaryCode,
      grades: { ...grades },
      workPriorityRanks: buildWorkPriorityRanks(),
      history,
      question: payloadQuestion
    })
    chatHistories[key].push({ role: 'assistant', content: res?.answer || t('errAiEmptyReply') })
  } catch (err) {
    const msg = err?.response?.data?.message || err.message
    chatHistories[key].push({ role: 'assistant', content: t('errAiReplyFailed') + formatApiError(err) })
  } finally {
    aiBusy.value = false
    scrollAiToBottom()
  }
}

async function submitFloatQuestion() {
  const q = (aiFloatInput.value || '').trim()
  if (!q) return
  aiFloatInput.value = ''
  await sendAssistantMessage(q)
}

async function generateQuickAiOverview() {
  const q = aiScopeMode.value === 'overall'
    ? (lang.value === 'en' ? 'Summarize my current overall admission outlook, recent changes, and Band A strategy.' : '请结合我当前的整体成绩与最近变动，总结录取形势与 Band A 排位建议。')
    : (lang.value === 'en' ? `Analyze my selected programme(s) (${aiSelectedCodes.value.join(', ')}) and suggest score-upgrade priorities.` : `请针对我勾选的课程（${aiSelectedCodes.value.join('、')}）给出具体的追分科目优先级与排位建议。`)
  await sendAssistantMessage(q)
}

async function onPersonalityToggle() {
  const prevEligible = eligibleItems.value.length
  await runAll()
  const nextEligible = eligibleItems.value.length
  const stateTxt = usePersonality.value ? '开启六型人格匹配' : '关闭六型人格匹配'
  simSummary.value = {
    headline: `${stateTxt}后，当前合资格课程 ${nextEligible} 个（变动 ${nextEligible - prevEligible >= 0 ? '+' : ''}${nextEligible - prevEligible}）`,
    statusChanges: []
  }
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
  if (!subjectList.value.length) { errorMsg.value = t('errNeedSubject'); return }
  loading.value = true
  errorMsg.value = ''
  try {
    const gapRes = await jupasApi.gapAnalysis(buildInput(false))
    gapResults.value = gapRes.results || []
    disclaimer.value = gapRes.disclaimer || disclaimer.value
  } catch (err) {
    errorMsg.value = t('errGapFailed') + formatApiError(err)
  } finally {
    loading.value = false
  }
}

async function runAll() {
  if (!subjectList.value.length) { errorMsg.value = t('errNeedSubject'); return }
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
    errorMsg.value = t('errApiFailed') + formatApiError(err)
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
    const ans = res?.answer || t('errAiEmptyReply')
    item.aiAdvice = ans
    chatHistories[code] = [{ role: 'assistant', content: ans }]
    scrollAiToBottom()
  } catch (err) {
    errorMsg.value = t('errAiAdviceFailed') + formatApiError(err)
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
    chatHistories[code].push({ role: 'assistant', content: t('errAiReplyFailed') + formatApiError(err) })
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
    errorMsg.value = t('errSimFailed') + formatApiError(err)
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
    if (detailCourse.value && detailCourse.value.jupasCode) {
      const code = detailCourse.value.jupasCode
      const refreshed = top20Results.value.find(x => x.jupasCode === code)
        || gapResults.value.find(x => x.jupasCode === code)
        || eligibleItems.value.find(x => x.jupasCode === code)
      if (refreshed) detailCourse.value = refreshed
    }
  } catch (err) {
    errorMsg.value = t('errEligibleFailed') + formatApiError(err)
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
    errorMsg.value = t('errSortFailed') + formatApiError(err)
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
    errorMsg.value = t('errSaveProfileFailed') + formatApiError(err)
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
    errorMsg.value = t('errDeleteProfileFailed') + formatApiError(err)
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
    authError.value = formatApiError(err, 'errAuthFailed')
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
  border-image: linear-gradient(90deg, #f28482 0%, #ffffff 50%, #3da5d9 100%) 1;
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
.badge.safe { background: #e6f7ef; color: #1f7fb0; }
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
.user-badge { background: #eef8fd; color: #1f7fb0; border: 1px solid #c5e4f5; padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; }
.btn.sm { padding: 5px 10px; font-size: 12px; }
.btn.primary-outline { background: #fff; color: #1f7fb0; border: 1px solid #9ecce8; }
.btn.danger-outline { background: #fff; color: #b91c1c; border: 1px solid #fecaca; }

.saved-profiles-box { margin: 12px 0; padding: 12px 14px; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 10px; }
.saved-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 10px; }
.save-form { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.sm-input { padding: 5px 10px; font-size: 12.5px; min-width: 190px; }
.saved-list { display: flex; flex-wrap: wrap; gap: 8px; }
.saved-chip { display: inline-flex; align-items: center; gap: 4px; background: #fff; border: 1px solid #cbd5e1; border-radius: 8px; padding: 4px 8px; font-size: 12.5px; }
.saved-chip.active { border-color: #3da5d9; background: #f0f9ff; }
.saved-name-btn { background: none; border: none; cursor: pointer; display: inline-flex; align-items: center; gap: 5px; color: #1e293b; padding: 0 4px 0 0; font-size: 12.5px; }
.default-tag { background: #e8f5fc; color: #1f7fb0; font-size: 11px; padding: 1px 6px; border-radius: 999px; font-weight: 600; }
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
.detail-tag.alt { background: #eef8fd; color: #1f7fb0; }
.detail-line { margin: 4px 0; font-size: 12.5px; color: #334155; }
.muted-text { font-size: 12px; color: #94a3b8; }

.admin-tab-btn { border-color: #9ecce8; color: #1f7fb0; }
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
.status-dot { width: 9px; height: 9px; border-radius: 50%; background: #3da5d9; display: inline-block; }
.status-dot.busy { background: #f59e0b; animation: pulse 1s infinite; }
@keyframes pulse { 0%, 100% { opacity: 1; } 50% { opacity: 0.35; } }

.context-strip { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; background: #fff; border: 1px solid #e2e8f0; border-radius: 12px; padding: 10px 14px; margin-bottom: 14px; }
.context-pills { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; cursor: pointer; flex: 1; }
.ctx-pill { background: #f1f5f9; color: #1e293b; padding: 4px 9px; border-radius: 7px; font-size: 12.5px; }
.ctx-profile-tag { background: #e6f4fc; color: #1f7fb0; padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 600; }
.ctx-meta-tag { background: #fef3c7; color: #92400e; padding: 4px 9px; border-radius: 999px; font-size: 12px; font-weight: 600; }
.context-actions { display: flex; align-items: center; gap: 6px; }

.course-detail-modal { max-width: 680px !important; }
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
   Soft Brand Gradient Theme: Sky Blue (#3DA5D9) + White (#FFFFFF) + Coral (#F28482)
   浅淡不抢眼，无黑底激活按钮，左右分割 + 收缩图标浮窗 + AI 助手上拉抽屉
   ========================================================================= */
:global(body) {
  background: linear-gradient(135deg, #f3f9fd 0%, #ffffff 52%, #fff6f5 100%) !important;
  color: #1e293b;
  min-height: 100vh;
}

.app-shell {
  max-width: 1320px;
  padding: 14px 16px 88px;
}

/* 顶栏 */
.top-navbar {
  background: linear-gradient(90deg, rgba(244, 250, 254, 0.94) 0%, rgba(255, 255, 255, 0.96) 55%, rgba(255, 247, 246, 0.94) 100%) !important;
  backdrop-filter: blur(10px);
  border: 1px solid #e3eef6 !important;
  border-radius: 14px !important;
  padding: 8px 16px !important;
  margin-bottom: 14px !important;
  box-shadow: 0 4px 16px -8px rgba(61, 165, 217, 0.14) !important;
}
.brand-chip {
  display: inline-flex;
  align-items: center;
  margin-right: 12px;
  cursor: pointer;
  user-select: none;
}
.brand-name { font-size: 19px; font-weight: 700; letter-spacing: -0.2px; }
.brand-r { color: #f28482; }
.brand-p { color: #3da5d9; }
.nav-tabs-wrap { display: flex; align-items: center; gap: 4px; flex-wrap: wrap; }
.nav-tab {
  border-radius: 9px !important;
  padding: 7px 13px !important;
  font-size: 13.5px;
  color: #475569;
  background: transparent;
}
.nav-tab:hover { background: #f0f8fd !important; color: #1f7fb0 !important; }
.nav-tab.active {
  background: linear-gradient(135deg, #e7f5fc 0%, #fff4f3 100%) !important;
  color: #1f7fb0 !important;
  box-shadow: inset 0 0 0 1px #cde6f5 !important;
}
.tab-count {
  display: inline-block;
  margin-left: 4px;
  padding: 1px 6px;
  border-radius: 999px;
  font-size: 11px;
  background: rgba(61, 165, 217, 0.12);
  color: #1f7fb0;
}

/* 浅淡蓝白橙按钮体系 */
.btn {
  border-radius: 9px;
  font-weight: 600;
  transition: all 0.16s ease;
}
.ghost-btn {
  background: #ffffff;
  border: 1px solid #dce8f2;
  color: #334155;
}
.ghost-btn:hover { background: #f5fafe; border-color: #bdd9ec; }
.soft-brand-btn {
  background: linear-gradient(135deg, #e6f4fc 0%, #ffffff 50%, #fdeceb 100%) !important;
  color: #1e6f9f !important;
  border: 1px solid #c9e2f2 !important;
}
.soft-brand-btn:hover:not(:disabled) {
  background: linear-gradient(135deg, #d9effb 0%, #fffaf9 50%, #fce1df 100%) !important;
  border-color: #9ecce8 !important;
}
.soft-sky-btn {
  background: linear-gradient(135deg, #3da5d9 0%, #5bb6e3 100%) !important;
  color: #ffffff !important;
  border: none !important;
}
.soft-sky-btn:hover:not(:disabled) { opacity: 0.92; }
.btn-ai-pill {
  margin-left: 6px;
  background: linear-gradient(135deg, #eef8fd 0%, #fff4f3 100%);
  color: #217eb0;
  border: 1px solid #cfe6f5;
}
.btn-ai-pill:hover {
  background: linear-gradient(135deg, #dff2fc 0%, #fde8e6 100%);
  border-color: #a6d3ec;
}
.mode-pill.active, .preset-pill.active {
  background: linear-gradient(135deg, #e7f5fc 0%, #fff3f2 100%) !important;
  color: #1f7fb0 !important;
  border-color: #b7dcf2 !important;
}

/* 左右分割工作台 */
.workspace-split {
  display: flex;
  align-items: flex-start;
  gap: 14px;
}
.control-sidebar {
  width: 296px;
  flex-shrink: 0;
  position: sticky;
  top: 66px;
  max-height: calc(100vh - 84px);
  overflow-y: auto;
  background: linear-gradient(180deg, rgba(246, 251, 255, 0.95) 0%, rgba(255, 255, 255, 0.97) 58%, rgba(255, 248, 247, 0.95) 100%);
  border: 1px solid #e2edf5;
  border-radius: 14px;
  box-shadow: 0 6px 20px -12px rgba(61, 165, 217, 0.16);
  transition: width 0.2s ease;
}
.control-sidebar.collapsed {
  width: 54px;
  overflow: visible;
  background: rgba(255, 255, 255, 0.95);
}
.workspace-main {
  flex: 1;
  min-width: 0;
}

/* 左侧展开态头部 & 三段手风琴抽屉 */
.sidebar-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 6px;
  padding: 10px 12px;
  border-bottom: 1px solid #e6f0f7;
}
.sidebar-top-left { display: flex; align-items: center; gap: 6px; }
.sidebar-heading { font-size: 13.5px; font-weight: 700; color: #1e293b; }
.sidebar-count {
  font-size: 11px;
  font-weight: 600;
  padding: 1px 7px;
  border-radius: 999px;
  background: #eaf6fc;
  color: #1f7fb0;
}
.sidebar-top-actions { display: flex; align-items: center; gap: 5px; }
.icon-toggle-btn {
  width: 26px;
  height: 26px;
  border-radius: 7px;
  border: 1px solid #dce8f2;
  background: #fff;
  color: #475569;
  font-size: 14px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.icon-toggle-btn:hover { background: #f0f8fd; color: #1f7fb0; }

.acc-section { border-bottom: 1px solid #ecf2f7; }
.acc-section:last-child { border-bottom: none; }
.acc-header {
  width: 100%;
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 12px;
  background: transparent;
  border: none;
  cursor: pointer;
  font-size: 13px;
  font-weight: 700;
  color: #334155;
  text-align: left;
}
.acc-header:hover { background: rgba(61, 165, 217, 0.05); }
.acc-title-wrap { display: flex; align-items: center; gap: 7px; }
.bento-dot { width: 7px; height: 7px; border-radius: 50%; flex-shrink: 0; }
.dot-sky { background: #3da5d9; }
.dot-blend { background: linear-gradient(135deg, #3da5d9, #f28482); }
.dot-coral { background: #f28482; }
.acc-sub {
  font-size: 11px;
  font-weight: 600;
  color: #64748b;
  background: #f1f5f9;
  padding: 1px 6px;
  border-radius: 999px;
}
.acc-sub.on-dot { background: #fef1f0; color: #d95b59; }
.acc-arrow { color: #94a3b8; font-size: 12px; }
.acc-body { padding: 4px 12px 12px; display: flex; flex-direction: column; gap: 8px; }
.mini-sub-title { font-size: 11.5px; font-weight: 600; color: #64748b; }
.compact-presets { gap: 5px; }
.sm-pill { padding: 3px 8px !important; font-size: 11.5px !important; }

/* DSE 添加严格单行 */
.add-subject-one-row {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 5px;
  width: 100%;
}
.one-row-subj {
  flex: 1;
  min-width: 0;
  padding: 5px 6px !important;
  font-size: 12px !important;
}
.one-row-grade {
  width: 62px;
  flex-shrink: 0;
  padding: 5px 4px !important;
  font-size: 12px !important;
}
.one-row-add {
  flex-shrink: 0;
  padding: 5px 10px !important;
  font-size: 13px !important;
  line-height: 1.2;
}
.sidebar-grades-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px;
}
.compact-chip { padding: 6px 7px !important; border-radius: 8px !important; }
.compact-chip .subj-name { font-size: 11.5px; }
.acc-footer-row { display: flex; justify-content: flex-end; }
.muted-link { color: #94a3b8 !important; font-size: 11.5px !important; }
.compact-priorities { gap: 5px; }
.compact-toggle { font-size: 12px; display: flex; align-items: center; gap: 6px; cursor: pointer; }
.sidebar-trait-list { display: flex; flex-direction: column; gap: 6px; }
.compact-trait { padding: 6px 8px !important; font-size: 12px !important; }

/* 左侧收缩态：一列图标 + 右侧轻量浮窗 */
.icon-rail {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 10px 6px;
}
.rail-btn {
  position: relative;
  width: 38px;
  height: 38px;
  border-radius: 10px;
  border: 1px solid transparent;
  background: transparent;
  color: #475569;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: all 0.15s;
}
.rail-btn:hover { background: #eef7fc; color: #1f7fb0; }
.rail-btn.active {
  background: linear-gradient(135deg, #e7f5fc 0%, #fff3f2 100%);
  color: #1f7fb0;
  border-color: #c2e0f2;
}
.rail-btn.expand-btn { font-size: 15px; font-weight: 700; color: #64748b; }
.rail-btn.recalc-rail-btn { margin-top: 4px; color: #3da5d9; background: #f2f9fd; border-color: #d7ebf7; }
.rail-badge {
  position: absolute;
  top: 2px;
  right: 2px;
  min-width: 15px;
  height: 15px;
  padding: 0 3px;
  border-radius: 999px;
  background: #3da5d9;
  color: #fff;
  font-size: 10px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.rail-popover {
  position: absolute;
  top: 0;
  left: 62px;
  width: 310px;
  max-height: calc(100vh - 96px);
  overflow-y: auto;
  background: #ffffff;
  border: 1px solid #d9e8f3;
  border-radius: 14px;
  box-shadow: 0 14px 36px -10px rgba(30, 41, 59, 0.18);
  z-index: 350;
}
.rail-popover-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 14px;
  border-bottom: 1px solid #eaf1f7;
  background: linear-gradient(90deg, #f3fafe 0%, #ffffff 60%, #fff6f5 100%);
  font-size: 13.5px;
  color: #1e293b;
}
.rail-popover-body {
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

/* 右侧主卡片与课程行 */
.glass-card {
  background: rgba(255, 255, 255, 0.94) !important;
  border: 1px solid #e3eef6 !important;
  border-radius: 14px !important;
  padding: 16px 18px !important;
  box-shadow: 0 6px 20px -12px rgba(61, 165, 217, 0.12) !important;
}
.prog-list { display: flex; flex-direction: column; gap: 9px; }
.prog-item {
  border: 1px solid #e6eff6 !important;
  border-radius: 12px !important;
  background: #ffffff;
  transition: all 0.15s ease;
  cursor: pointer;
}
.prog-item:hover {
  border-color: #b7dcf2 !important;
  box-shadow: 0 6px 16px -10px rgba(61, 165, 217, 0.25);
}
.ai-checked-row {
  border-color: #a6d3ec !important;
  background: linear-gradient(90deg, #f6fbfe 0%, #ffffff 65%, #fff9f8 100%) !important;
}
.course-check {
  width: 15px;
  height: 15px;
  accent-color: #3da5d9;
  cursor: pointer;
  flex-shrink: 0;
}
.prog-header { padding: 11px 13px !important; }
.rank-num {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 26px;
  padding: 2px 6px;
  border-radius: 7px;
  background: #f1f5f9;
  color: #475569;
  font-weight: 700;
  font-size: 12px;
}
.rank-num.top3 {
  background: linear-gradient(135deg, #e5f4fc 0%, #fdebe9 100%);
  color: #1f7fb0;
  border: 1px solid #cde4f3;
}
.prog-name-txt { font-weight: 500; color: #0f172a; }
.table-wrap { overflow-x: auto; border-radius: 11px; border: 1px solid #e3edf5; background: #fff; }
.clickable-row { cursor: pointer; transition: background 0.14s; }
.clickable-row:hover { background: #f6fbfe !important; }
.compact-table th, .compact-table td { padding: 7px 9px !important; font-size: 12px !important; }

/* 居中弹窗视觉（无任何侧拉栏） */
.modal-mask { backdrop-filter: blur(3px); background: rgba(15, 23, 42, 0.30) !important; }
.modal-card.course-detail-modal .modal-body { max-height: 70vh; }
.grad-head {
  background: linear-gradient(90deg, #eff8fd 0%, #ffffff 58%, #fff4f3 100%);
  border-bottom: 1px solid #e3edf5;
}
.detail-head-tags { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.detail-kpi-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px; }
.detail-kpi { border-radius: 11px; padding: 10px 11px; display: flex; flex-direction: column; gap: 3px; border: 1px solid #e3edf5; }
.kpi-sky { background: linear-gradient(135deg, #f2f9fd, #ffffff); border-color: #d3e9f7; }
.kpi-white { background: #ffffff; border-color: #e2e8f0; }
.kpi-coral { background: linear-gradient(135deg, #fff6f5, #ffffff); border-color: #f9d8d6; }
.kpi-label { font-size: 11px; color: #64748b; font-weight: 600; }
.kpi-val { font-size: 14.5px; color: #0f172a; }
.between-foot { justify-content: space-between !important; }

/* 右下角实时差异气泡 + AI 助手上拉抽屉 */
.ai-float-anchor {
  position: fixed;
  right: 20px;
  bottom: 18px;
  z-index: 950;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 10px;
}

/* 实时变动对话框气泡 */
.diff-dialog-bubble {
  width: 340px;
  max-width: calc(100vw - 28px);
  background: linear-gradient(135deg, #f5fbfe 0%, #ffffff 55%, #fff7f6 100%);
  border: 1px solid #cce3f2;
  border-radius: 14px;
  box-shadow: 0 12px 30px -10px rgba(61, 165, 217, 0.24);
  overflow: hidden;
  animation: fadeUpIn 0.2s ease;
}
@keyframes fadeUpIn {
  from { opacity: 0; transform: translateY(8px); }
  to { opacity: 1; transform: translateY(0); }
}
.diff-bubble-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 12px 4px;
}
.diff-bubble-title { font-size: 12px; font-weight: 700; color: #1f7fb0; }
.sm-x { font-size: 16px !important; padding: 0 4px; }
.diff-bubble-body { padding: 2px 12px 8px; font-size: 12.5px; color: #334155; line-height: 1.5; }
.diff-main-line { font-weight: 600; color: #1e293b; }
.diff-sub-line { margin-top: 3px; font-size: 12px; color: #64748b; }
.diff-pull-btn {
  width: 100%;
  border: none;
  border-top: 1px solid #e4eff7;
  background: linear-gradient(90deg, #eaf6fc 0%, #ffffff 50%, #fef0ef 100%);
  color: #1f7fb0;
  font-size: 12.5px;
  font-weight: 700;
  padding: 8px 12px;
  cursor: pointer;
  text-align: center;
}
.diff-pull-btn:hover { background: linear-gradient(90deg, #ddf0fa 0%, #fffaf9 50%, #fde5e3 100%); }

/* AI 助手上拉抽屉 */
.ai-pullup-drawer {
  width: 440px;
  max-width: calc(100vw - 24px);
  height: 470px;
  max-height: calc(100vh - 96px);
  background: #ffffff;
  border: 1px solid #d4e6f3;
  border-radius: 16px;
  box-shadow: 0 18px 44px -12px rgba(30, 41, 59, 0.22);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  transition: height 0.2s ease;
}
.ai-pullup-drawer.tall { height: 74vh; }
.ai-pull-handle {
  display: flex;
  justify-content: center;
  padding: 6px 0 3px;
  background: linear-gradient(90deg, #eef8fd 0%, #ffffff 50%, #fff4f3 100%);
  cursor: pointer;
}
.pull-bar {
  width: 42px;
  height: 4px;
  border-radius: 999px;
  background: #cbd5e1;
}
.ai-float-head {
  background: linear-gradient(90deg, #eef8fd 0%, #ffffff 52%, #fff4f3 100%);
  color: #1e293b;
  padding: 6px 14px 10px;
  border-bottom: 1px solid #e4eff7;
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 8px;
}
.ai-float-title { font-size: 14.5px; font-weight: 700; color: #1e293b; }
.ai-float-sub { font-size: 11.5px; color: #64748b; margin-top: 2px; }
.ai-head-actions { display: flex; align-items: center; gap: 5px; }
.ai-head-btn {
  border: 1px solid #d6e6f2;
  background: #ffffff;
  color: #475569;
  font-size: 11.5px;
  padding: 3px 8px;
  border-radius: 7px;
  cursor: pointer;
}
.ai-head-btn:hover { background: #f2f9fd; color: #1f7fb0; }
.ai-head-btn.close-x { font-size: 15px; line-height: 1; padding: 2px 7px; }

.ai-context-bar {
  padding: 8px 12px;
  background: #fafdff;
  border-bottom: 1px solid #e8f0f6;
  display: flex;
  flex-direction: column;
  gap: 7px;
}
.ai-mode-row { display: flex; align-items: center; gap: 6px; flex-wrap: nowrap; }
.ai-mode-pill {
  border: 1px solid #dce8f2;
  background: #fff;
  color: #475569;
  font-size: 11.5px;
  font-weight: 600;
  padding: 4px 9px;
  border-radius: 999px;
  cursor: pointer;
  white-space: nowrap;
}
.ai-mode-pill.active {
  background: linear-gradient(135deg, #e7f5fc 0%, #fff3f2 100%);
  color: #1f7fb0;
  border-color: #b7dcf2;
}
.ai-manual-code-box {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: 1;
  min-width: 0;
}
.ai-code-input {
  flex: 1;
  min-width: 0;
  padding: 4px 7px;
  border: 1px solid #d5e4f0;
  border-radius: 7px;
  font-size: 11.5px;
  outline: none;
}
.ai-code-input:focus { border-color: #3da5d9; }
.ai-selected-chips { display: flex; flex-wrap: wrap; gap: 5px; }
.ai-code-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 7px;
  border-radius: 999px;
  background: #eaf6fc;
  color: #1f7fb0;
  font-size: 11.5px;
  font-weight: 600;
}
.ai-chip-x {
  border: none;
  background: transparent;
  color: #64748b;
  cursor: pointer;
  font-size: 13px;
  line-height: 1;
  padding: 0;
}
.ai-inline-diff {
  font-size: 11.5px;
  color: #475569;
  background: #fff8f7;
  border: 1px solid #f8dedc;
  border-radius: 7px;
  padding: 5px 8px;
  line-height: 1.45;
}

.ai-float-messages {
  flex: 1;
  overflow-y: auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 9px;
  background: #ffffff;
}
.ai-empty-state {
  margin: auto 0;
  text-align: center;
  padding: 14px 10px;
  color: #64748b;
  font-size: 12.5px;
  line-height: 1.6;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}
.float-msg { display: flex; }
.float-msg.user { justify-content: flex-end; }
.float-msg.assistant { justify-content: flex-start; }
.float-bubble {
  max-width: 86%;
  padding: 8px 12px;
  border-radius: 12px;
  font-size: 12.8px;
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-word;
}
.float-msg.user .float-bubble {
  background: linear-gradient(135deg, #e7f5fc 0%, #fff2f1 100%);
  color: #1e293b;
  border: 1px solid #cce3f2;
  border-bottom-right-radius: 4px;
}
.float-msg.assistant .float-bubble {
  background: #f8fafc;
  color: #1e293b;
  border: 1px solid #e6edf4;
  border-bottom-left-radius: 4px;
}
.float-bubble.typing { color: #3da5d9; font-style: italic; }
.ai-float-quick {
  padding: 6px 12px;
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  border-top: 1px solid #f1f5f9;
  background: #fafdff;
}
.ai-float-input-row {
  display: flex;
  gap: 6px;
  padding: 9px 12px;
  border-top: 1px solid #e6eff6;
  background: #ffffff;
}
.ai-float-input {
  flex: 1;
  border: 1px solid #d5e4f0;
  border-radius: 9px;
  padding: 7px 10px;
  font-size: 13px;
  outline: none;
}
.ai-float-input:focus { border-color: #3da5d9; }
.ai-send-btn { padding: 7px 14px; font-size: 13px; }

/* 底部常驻 AI 助手按钮（浅淡蓝白橙渐变） */
.ai-fab {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 16px;
  border-radius: 999px;
  border: 1px solid #c9e2f2;
  background: linear-gradient(135deg, #eaf6fc 0%, #ffffff 52%, #fef0ef 100%);
  color: #1f7fb0;
  font-size: 13.5px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 8px 22px -8px rgba(61, 165, 217, 0.35);
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}
.ai-fab:hover {
  transform: translateY(-1px);
  box-shadow: 0 12px 26px -8px rgba(61, 165, 217, 0.45);
}
.ai-fab-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: linear-gradient(135deg, #3da5d9 0%, #f28482 100%);
}
.ai-fab-badge {
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 999px;
  background: #f28482;
  color: #fff;
  font-size: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

@media (max-width: 920px) {
  .workspace-split { flex-direction: column; }
  .control-sidebar, .control-sidebar.collapsed { width: 100%; position: static; max-height: none; }
  .icon-rail { flex-direction: row; justify-content: space-around; }
  .rail-popover { position: fixed; left: 14px; right: 14px; top: 76px; width: auto; }
  .detail-kpi-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}


/* ==================== v5 精细化样式补丁（严格蓝橙白灰体系） ==================== */
.preset-mini {
  appearance: none;
  border: 1px solid rgba(61, 165, 217, 0.34);
  background: rgba(61, 165, 217, 0.08);
  color: #1f6f99;
  font-size: 12px;
  font-weight: 600;
  padding: 5px 10px;
  border-radius: 999px;
  cursor: pointer;
  transition: background 0.16s ease, border-color 0.16s ease, color 0.16s ease, transform 0.12s ease;
  line-height: 1.25;
}
.preset-mini:hover {
  background: rgba(61, 165, 217, 0.18);
  border-color: #3da5d9;
  color: #145374;
  transform: translateY(-1px);
}
.preset-mini:active {
  background: #3da5d9;
  color: #ffffff;
}

/* 通用 (!) 小圆圈提示弹窗 */
.pill-with-tip {
  position: relative;
  display: inline-flex;
  align-items: center;
}
.with-tip-row {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.info-tip-wrap {
  position: relative;
  display: inline-flex;
  align-items: center;
}
.info-dot {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 15px;
  height: 15px;
  border-radius: 50%;
  border: 1px solid rgba(61, 165, 217, 0.55);
  background: rgba(255, 255, 255, 0.92);
  color: #2484b5;
  font-size: 10px;
  font-weight: 800;
  line-height: 1;
  padding: 0;
  cursor: pointer;
  flex-shrink: 0;
  transition: background 0.15s ease, color 0.15s ease, border-color 0.15s ease;
}
.info-dot:hover {
  background: #3da5d9;
  border-color: #3da5d9;
  color: #ffffff;
}
.preset-pill.has-tip,
.mode-pill.has-tip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.preset-pill.active .info-dot,
.mode-pill.active .info-dot {
  border-color: rgba(255, 255, 255, 0.78);
  background: rgba(255, 255, 255, 0.22);
  color: #ffffff;
}
.preset-pill.active .info-dot:hover,
.mode-pill.active .info-dot:hover {
  background: #ffffff;
  color: #2484b5;
}
.info-tip-pop {
  position: absolute;
  bottom: calc(100% + 7px);
  left: 50%;
  transform: translateX(-50%);
  z-index: 160;
  min-width: 140px;
  max-width: 260px;
  width: max-content;
  padding: 7px 10px;
  border-radius: 10px;
  background: #ffffff;
  border: 1px solid rgba(61, 165, 217, 0.38);
  box-shadow: 0 8px 22px rgba(24, 58, 84, 0.14);
  color: #2c4152;
  font-size: 12px;
  font-weight: 500;
  line-height: 1.45;
  text-align: left;
  white-space: normal;
  pointer-events: none;
}
.info-tip-pop.kpi-pop {
  top: calc(100% + 6px);
  bottom: auto;
  left: 0;
  transform: none;
  min-width: 200px;
  max-width: 280px;
}
.info-tip-pop.kpi-pop-right {
  left: auto;
  right: 0;
}

/* 四角星 SVG 图标 */
.ai-star-svg {
  width: 15px;
  height: 15px;
  flex-shrink: 0;
  color: currentColor;
}
.ai-fab .ai-star-svg {
  width: 16px;
  height: 16px;
  color: #f28482;
}
.ai-float-title-row {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #1f7fb0;
}
.ai-float-title-row .ai-star-svg {
  color: #f28482;
}

/* AI 助手极简图标按钮 + 圆形刷新按钮 */
.diff-bubble-actions {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.ai-icon-btn {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  border: 1px solid rgba(61, 165, 217, 0.28);
  background: rgba(61, 165, 217, 0.08);
  color: #236e96;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  font-size: 15px;
  line-height: 1;
  padding: 0;
  transition: background 0.15s ease, color 0.15s ease, border-color 0.15s ease;
}
.ai-icon-btn:hover {
  background: rgba(61, 165, 217, 0.2);
  border-color: #3da5d9;
  color: #144d6b;
}
.ai-refresh-btn {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  border: 1px solid rgba(61, 165, 217, 0.32);
  background: rgba(61, 165, 217, 0.1);
  color: #1f7fb0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
  padding: 0;
  transition: background 0.15s ease, transform 0.2s ease, border-color 0.15s ease;
}
.ai-refresh-btn:hover {
  background: rgba(242, 132, 130, 0.16);
  border-color: rgba(242, 132, 130, 0.55);
  color: #d95d5b;
  transform: rotate(90deg);
}

/* AI 助手 指定课程勾选向下展开 */
.ai-specify-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: #27485e;
  cursor: pointer;
  user-select: none;
}
.ai-specify-toggle input[type="checkbox"] {
  accent-color: #3da5d9;
  width: 15px;
  height: 15px;
  cursor: pointer;
}
.ai-count-pill {
  background: rgba(242, 132, 130, 0.18);
  color: #c85654;
  border-radius: 999px;
  padding: 1px 7px;
  font-size: 11px;
  font-weight: 700;
}
.ai-specify-body {
  margin-top: 8px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

/* 详情弹窗：5 个 KPI 卡片 + 算式强化 + 官网资讯卡片 */
.course-detail-modal {
  max-width: 780px !important;
}
.detail-kpi-grid-5 {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 8px;
}
@media (max-width: 720px) {
  .detail-kpi-grid-5 {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
.kpi-label-row {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
}
.formula-expr-styled {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 15px;
  line-height: 1.65;
  color: #233b4d;
  word-break: break-word;
  margin-top: 6px;
}
.f-subj {
  font-weight: 700;
  color: #27485e;
}
.f-grade {
  font-weight: 800;
  color: #e06765;
}
.f-weighted {
  font-weight: 800;
  color: #1f7fb0;
}
.formula-foot-row {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}
.formula-toggle-btn {
  border: 1px solid rgba(61, 165, 217, 0.36);
  background: rgba(61, 165, 217, 0.1);
  color: #1f7fb0;
  font-size: 12px;
  font-weight: 600;
  padding: 4px 12px;
  border-radius: 999px;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease;
}
.formula-toggle-btn:hover {
  background: #3da5d9;
  color: #ffffff;
}

.official-info-card {
  margin-top: 14px;
  padding: 12px 14px;
  border-radius: 12px;
  border: 1px solid rgba(61, 165, 217, 0.24);
  background: linear-gradient(135deg, rgba(61, 165, 217, 0.05), rgba(255, 255, 255, 0.96) 55%, rgba(242, 132, 130, 0.05));
}
.official-info-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 8px;
}
.official-info-title {
  font-size: 13px;
  font-weight: 700;
  color: #1f6f99;
}
.official-ext-link {
  font-size: 12px;
  font-weight: 600;
  color: #e06765;
  text-decoration: none;
}
.official-ext-link:hover {
  text-decoration: underline;
}
.official-loading,
.official-fallback {
  font-size: 12.5px;
  color: #5b7285;
  margin: 4px 0 0;
}
.official-summary {
  font-size: 13px;
  color: #2b4254;
  line-height: 1.55;
  margin: 0 0 8px;
}
.official-fields-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 6px;
}
.official-field-row {
  display: grid;
  grid-template-columns: 140px 1fr;
  gap: 8px;
  font-size: 12.5px;
  line-height: 1.45;
  padding: 5px 8px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.78);
  border: 1px solid rgba(61, 165, 217, 0.14);
}
.official-field-k {
  font-weight: 700;
  color: #246a8f;
}
.official-field-v {
  color: #2c4152;
  word-break: break-word;
}
.official-remark {
  margin: 8px 0 0;
  padding-top: 8px;
  border-top: 1px dashed rgba(61, 165, 217, 0.22);
  font-size: 12px;
  color: #51687a;
  line-height: 1.5;
}
.modal-foot.end-foot {
  display: flex;
  justify-content: flex-end;
}
.ai-detail-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

/* ==================== v6 视觉精修：纯色主题按钮、紧凑分数选框、下拉框与白色勾选 ==================== */
.soft-brand-btn,
.ai-send-btn,
.ai-detail-btn {
  background: #3da5d9 !important;
  border: 1px solid #3da5d9 !important;
  color: #ffffff !important;
  box-shadow: 0 4px 12px rgba(61, 165, 217, 0.24);
}
.soft-brand-btn:hover:not(:disabled),
.ai-send-btn:hover:not(:disabled),
.ai-detail-btn:hover:not(:disabled) {
  background: #2b92c6 !important;
  border-color: #2b92c6 !important;
}
.soft-brand-btn:disabled,
.ai-send-btn:disabled {
  opacity: 0.55;
  box-shadow: none;
}

.ai-fab {
  background: #3da5d9 !important;
  border: 1px solid #3da5d9 !important;
  color: #ffffff !important;
  box-shadow: 0 8px 22px rgba(61, 165, 217, 0.34) !important;
}
.ai-fab:hover {
  background: #2b92c6 !important;
  border-color: #2b92c6 !important;
}
.ai-fab .ai-star-svg {
  color: #ffffff !important;
}

.one-row-add {
  background: #3da5d9 !important;
  border: 1px solid #3da5d9 !important;
  color: #ffffff !important;
  font-weight: 700;
}
.one-row-add:hover:not(:disabled) {
  background: #2b92c6 !important;
}

.preset-pill.active,
.mode-pill.active {
  background: #3da5d9 !important;
  border-color: #3da5d9 !important;
  color: #ffffff !important;
}
.preset-mini {
  background: rgba(61, 165, 217, 0.12);
  border: 1px solid rgba(61, 165, 217, 0.42);
  color: #1c6b94;
}
.preset-mini:hover {
  background: #3da5d9;
  border-color: #3da5d9;
  color: #ffffff;
}

/* 缩小添加课程的分数下拉宽度 */
.one-row-grade {
  width: 52px !important;
  min-width: 50px !important;
  max-width: 54px !important;
  flex: 0 0 52px !important;
  padding: 5px 18px 5px 6px !important;
  font-size: 12px !important;
}

/* 全局优化下拉选框 UI（自定义主题蓝箭头 + 圆角 + 焦点高光） */
select.text-input,
select.grade-select,
select.filter-select,
select {
  appearance: none;
  -webkit-appearance: none;
  -moz-appearance: none;
  background-color: #ffffff;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='12' viewBox='0 0 24 24' fill='none' stroke='%233da5d9' stroke-width='2.6' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpolyline points='6 9 12 15 18 9'/%3E%3C/svg%3E");
  background-repeat: no-repeat;
  background-position: right 8px center;
  background-size: 12px 12px;
  padding-right: 26px !important;
  border: 1px solid rgba(61, 165, 217, 0.34);
  border-radius: 10px;
  color: #1f394d;
  cursor: pointer;
  transition: border-color 0.16s ease, box-shadow 0.16s ease, background-color 0.16s ease;
}
select.one-row-grade {
  background-position: right 5px center;
  background-size: 10px 10px;
  padding-right: 18px !important;
}
select:hover:not(:disabled) {
  border-color: #3da5d9;
  background-color: #fafdff;
}
select:focus {
  outline: none;
  border-color: #3da5d9;
  box-shadow: 0 0 0 3px rgba(61, 165, 217, 0.18);
}

/* 全局优化复选框打勾：纯白勾选符号 + 主题蓝底色 */
input[type="checkbox"] {
  appearance: none;
  -webkit-appearance: none;
  width: 16px;
  height: 16px;
  min-width: 16px;
  border: 1.5px solid rgba(61, 165, 217, 0.55);
  border-radius: 5px;
  background-color: #ffffff;
  display: inline-grid;
  place-content: center;
  cursor: pointer;
  vertical-align: middle;
  transition: background-color 0.15s ease, border-color 0.15s ease, box-shadow 0.15s ease;
}
input[type="checkbox"]:hover {
  border-color: #3da5d9;
}
input[type="checkbox"]:checked {
  background-color: #3da5d9;
  border-color: #3da5d9;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 16 16' fill='none' stroke='%23ffffff' stroke-width='2.4' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpolyline points='3.2 8.4 6.6 11.6 12.8 4.6'/%3E%3C/svg%3E");
  background-repeat: no-repeat;
  background-position: center;
  background-size: 12px 12px;
}
input[type="checkbox"]:focus-visible {
  outline: none;
  box-shadow: 0 0 0 3px rgba(61, 165, 217, 0.22);
}

/* 算式下拉栏（逐科明细无缝展开） */
.formula-toggle-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.formula-dropdown-panel {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px dashed rgba(61, 165, 217, 0.28);
}
.official-site-link {
  color: #1f7fb0;
  text-decoration: none;
  word-break: break-all;
}
.official-site-link:hover {
  text-decoration: underline;
  color: #e06765;
}

/* ==================== v7 视觉精修：极简小巧 ? 提示符、KPI 大数字左对齐、非灰偏好图标 ==================== */
.dot-sky { background: #3da5d9 !important; }
.dot-blend { background: #f28482 !important; }
.dot-coral { background: #2689bd !important; }

.rail-btn {
  color: #3da5d9 !important;
}
.rail-btn:nth-child(3) {
  color: #f28482 !important;
}
.rail-btn:hover {
  background: rgba(61, 165, 217, 0.14) !important;
}
.rail-btn.active {
  background: #3da5d9 !important;
  color: #ffffff !important;
}

.acc-arrow {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #3da5d9;
}

/* 极简轻量 ? 提示符号（告别大圆圈感叹号） */
.info-dot {
  width: 13px !important;
  height: 13px !important;
  border: 1px solid rgba(61, 165, 217, 0.36) !important;
  background: transparent !important;
  color: rgba(36, 132, 181, 0.72) !important;
  font-size: 9.5px !important;
  font-weight: 700 !important;
  line-height: 1 !important;
  opacity: 0.78;
}
.info-dot:hover {
  opacity: 1;
  background: rgba(61, 165, 217, 0.14) !important;
  border-color: #3da5d9 !important;
  color: #1f7fb0 !important;
}
.preset-pill.active .info-dot,
.mode-pill.active .info-dot {
  border-color: rgba(255, 255, 255, 0.65) !important;
  background: transparent !important;
  color: rgba(255, 255, 255, 0.9) !important;
}

/* KPI 卡片：左侧标签+大号数字，右侧垂直居中 ? 提示符号 */
.detail-kpi.kpi-split {
  display: flex !important;
  flex-direction: row !important;
  align-items: center !important;
  justify-content: space-between !important;
  text-align: left !important;
  padding: 11px 12px !important;
  gap: 6px;
}
.kpi-left {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  min-width: 0;
  gap: 3px;
}
.kpi-left .kpi-label {
  font-size: 11.5px;
  line-height: 1.25;
}
.kpi-val-lg {
  font-size: 21px !important;
  font-weight: 800 !important;
  line-height: 1.15 !important;
  letter-spacing: -0.02em;
}
.kpi-tip-right {
  align-self: center;
  flex-shrink: 0;
}

/* v8: 多段课程简介全宽清晰排版 */
.official-summary-block {
  padding: 8px 10px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.85);
  border: 1px solid rgba(61, 165, 217, 0.14);
}
.official-summary-text {
  margin-top: 5px;
  font-size: 13px;
  line-height: 1.65;
  color: #263d4f;
  white-space: pre-line;
  word-break: break-word;
}

/* v9: 移除提示按钮外框，改为 11px 极简矢量信息图标 */
.info-dot {
  width: 12px !important;
  height: 12px !important;
  min-width: 12px !important;
  border: none !important;
  background: transparent !important;
  padding: 0 !important;
  margin: 0 !important;
  color: rgba(36, 132, 181, 0.62) !important;
  opacity: 0.85;
  display: inline-flex !important;
  align-items: center !important;
  justify-content: center !important;
}
.info-dot:hover {
  opacity: 1;
  background: transparent !important;
  border: none !important;
  color: #1f7fb0 !important;
  transform: scale(1.12);
}
.info-icon-svg {
  width: 11px;
  height: 11px;
  display: block;
}
.preset-pill.active .info-dot,
.mode-pill.active .info-dot {
  border: none !important;
  background: transparent !important;
  color: rgba(255, 255, 255, 0.86) !important;
}
.preset-pill.active .info-dot:hover,
.mode-pill.active .info-dot:hover {
  color: #ffffff !important;
}
</style>

