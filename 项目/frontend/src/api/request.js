import axios from 'axios'
import { ElMessage } from 'element-plus'

const service = axios.create({
  timeout: 60000
})

service.interceptors.request.use((config) => {
  const token = localStorage.getItem('campus_token')
  if (token) {
    config.headers.Authorization = 'Bearer ' + token
  }
  return config
})

function toLogin() {
  localStorage.removeItem('campus_token')
  localStorage.removeItem('campus_user')
  localStorage.removeItem('campus_perms')
  if (!window.location.pathname.startsWith('/login')) {
    window.location.href = '/login'
  }
}

service.interceptors.response.use(
  async (response) => {
    if (response.config.responseType === 'blob') {
      const ct = (response.headers['content-type'] || '').toLowerCase()
      if (ct.includes('application/json')) {
        let body = null
        try {
          const text = await response.data.text()
          body = JSON.parse(text)
        } catch (e) {
          body = null
        }
        const msg = (body && body.message) || '请求失败'
        if (body && body.code === 401) {
          toLogin()
        } else {
          ElMessage.error(msg)
        }
        return Promise.reject(new Error(msg))
      }
      return response
    }
    const body = response.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 0) {
        return body.data
      }
      const msg = body.message || '请求失败'
      if (body.code === 401) {
        ElMessage.error(msg)
        toLogin()
      } else {
        ElMessage.error(msg)
      }
      return Promise.reject(Object.assign(new Error(msg), body))
    }
    return body
  },
  (error) => {
    const status = error.response && error.response.status
    if (status === 401) {
      ElMessage.error('未登录或会话已超时，请重新登录')
      toLogin()
    } else {
      const msg = (error.response && error.response.data && error.response.data.message) || error.message || '网络异常'
      ElMessage.error(msg)
    }
    return Promise.reject(error)
  }
)

export function saveBlob(response, fallbackName) {
  const blob = response.data
  const cd = response.headers['content-disposition'] || ''
  let fileName = fallbackName || '下载文件'
  const star = /filename\*=UTF-8''([^;]+)/i.exec(cd)
  if (star) {
    try {
      fileName = decodeURIComponent(star[1])
    } catch (e) {
      // ignore
    }
  } else {
    const plain = /filename="?([^";]+)"?/i.exec(cd)
    if (plain) {
      try {
        fileName = decodeURIComponent(plain[1])
      } catch (e) {
        fileName = plain[1]
      }
    }
  }
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export async function download(url, { method = 'get', data, params, fallbackName } = {}) {
  const resp = await service.request({ url, method, data, params, responseType: 'blob' })
  saveBlob(resp, fallbackName)
}

export default service
