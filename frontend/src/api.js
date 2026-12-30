import axios from 'axios'

const TOKEN_KEY = 'rp_auth_token'
const DEFAULT_API_KEY = import.meta.env.VITE_API_KEY || 'rp-client-dev-key-2026'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/v1',
  timeout: 65000
})

// 自动附带前端 API Key 与登录态 Bearer Token
api.interceptors.request.use((config) => {
  config.headers = config.headers || {}
  if (DEFAULT_API_KEY && !config.headers['X-API-Key']) {
    config.headers['X-API-Key'] = DEFAULT_API_KEY
  }
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers['Authorization'] = `Bearer ${token}`
  }
  return config
})

// 自动解包后端统一外壳 { code, message, data, disclaimer }
const unwrap = (r) => {
  const body = r.data
  if (body && typeof body === 'object' && 'code' in body && 'data' in body) {
    return body.data
  }
  return body
}

export const authStorage = {
  getToken: () => localStorage.getItem(TOKEN_KEY),
  setToken: (t) => localStorage.setItem(TOKEN_KEY, t),
  clearToken: () => localStorage.removeItem(TOKEN_KEY)
}

export const authApi = {
  register: (payload) => api.post('/auth/register', payload).then(unwrap),
  login: (payload) => api.post('/auth/login', payload).then(unwrap),
  logout: () => api.post('/auth/logout').then(unwrap),
  me: () => api.get('/auth/me').then(unwrap),
  listProfiles: () => api.get('/user/profiles').then(unwrap),
  saveProfile: (payload) => api.post('/user/profiles', payload).then(unwrap),
  activateProfile: (id) => api.post(`/user/profiles/${id}/activate`).then(unwrap),
  deleteProfile: (id) => api.delete(`/user/profiles/${id}`).then(unwrap)
}

export const jupasApi = {
  previewWeights: (ranks) => api.post('/jupas/weights-preview', ranks).then(unwrap),
  gapAnalysis: (payload) => api.post('/jupas/gap-analysis', payload).then(unwrap),
  simulate: (payload) => api.post('/jupas/simulate', payload).then(unwrap),
  top20: (payload, sortMode = 'best_fit') =>
    api.post('/jupas/top20', payload, { params: { sortMode } }).then(unwrap),
  eligible: (payload) => api.post('/jupas/eligible', payload).then(unwrap),
  officialInfo: (jupasCode, lang = 'tc') => api.get(`/jupas/programmes/${encodeURIComponent(jupasCode)}/official-info`, { params: { lang }, timeout: 12000 }).then(unwrap),
  aiChat: (payload) => api.post('/jupas/ai-chat', payload, { timeout: 65000 }).then(unwrap),
  submitQuestionnaire: (payload) => api.post('/jupas/questionnaire', payload).then(unwrap)
}

export const adminApi = {
  listAdminProgrammes: (params) => api.get('/admin/programmes', { params }).then(unwrap),
  upsertAdminProgramme: (jupasCode, payload) => api.put(`/admin/programmes/${encodeURIComponent(jupasCode)}`, payload).then(unwrap),
  bulkUpsertAdminProgrammes: (items) => api.post('/admin/programmes/bulk-upsert', items, { timeout: 65000 }).then(unwrap),
  listDrafts: (status = 'DRAFT') => api.get('/admin/drafts', { params: { status } }).then(unwrap),
  createDraft: (payload) => api.post('/admin/drafts', payload).then(unwrap),
  reviewDraft: (draftId, payload) => api.post(`/admin/drafts/${draftId}/review`, payload).then(unwrap),
  upsertProfiles: (items) => api.post('/admin/profiles/upsert', items).then(unwrap),
  getProfile: (jupasCode) => api.get(`/admin/profiles/${encodeURIComponent(jupasCode)}`).then(unwrap),
  listQuestionnaires: (params) => api.get('/jupas/questionnaire', { params }).then(unwrap)
}
