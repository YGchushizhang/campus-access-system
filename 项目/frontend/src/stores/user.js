import { defineStore } from 'pinia'
import request from '@/api/request'

function loadJSON(key, def) {
  try {
    const v = localStorage.getItem(key)
    return v ? JSON.parse(v) : def
  } catch (e) {
    return def
  }
}

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem('campus_token') || '',
    user: loadJSON('campus_user', null),
    perms: loadJSON('campus_perms', []),
    options: null,
    optionsTime: 0
  }),
  actions: {
    setSession(data) {
      this.token = data.token
      this.user = data.user
      this.perms = data.perms || []
      localStorage.setItem('campus_token', this.token)
      localStorage.setItem('campus_user', JSON.stringify(this.user))
      localStorage.setItem('campus_perms', JSON.stringify(this.perms))
    },
    saveMe() {
      localStorage.setItem('campus_user', JSON.stringify(this.user))
      localStorage.setItem('campus_perms', JSON.stringify(this.perms))
    },
    clear() {
      this.token = ''
      this.user = null
      this.perms = []
      this.options = null
      localStorage.removeItem('campus_token')
      localStorage.removeItem('campus_user')
      localStorage.removeItem('campus_perms')
    },
    async login(form) {
      const data = await request.post('/api/auth/login', form)
      this.setSession(data)
      return data
    },
    async loadMe() {
      const data = await request.get('/api/auth/me')
      this.user = data.user
      this.perms = data.perms || []
      this.saveMe()
      return data
    },
    async logout() {
      try {
        await request.post('/api/auth/logout')
      } catch (e) {
        // ignore
      }
      this.clear()
    },
    hasPerm(code) {
      if (!code) return true
      if (Array.isArray(code)) return code.some((c) => this.perms.includes(c))
      return this.perms.includes(code)
    },
    hasAll(perms) {
      return perms.every((p) => this.perms.includes(p))
    },
    async loadOptions(force = false) {
      if (this.options && !force && Date.now() - this.optionsTime < 60000) {
        return this.options
      }
      const data = await request.get('/api/meta/options')
      this.options = data
      this.optionsTime = Date.now()
      return data
    },
    dictName(dictCode, code) {
      if (code === null || code === undefined || code === '') return ''
      const dicts = this.options && this.options.dicts ? this.options.dicts : {}
      const list = dicts[dictCode] || []
      const found = list.find((i) => i.itemCode === code)
      return found ? found.itemName : code
    }
  }
})
