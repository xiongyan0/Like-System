<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import BlogEditor from './BlogEditor.vue'

const page = ref(null)
const loading = ref(false)
const pageError = ref('')
const requestedPage = ref(1)
const user = ref(null)
const userId = ref('')
const loginInput = ref(null)
const authorization = ref('')
const signInError = ref('')
const signingIn = ref(false)
const detailId = ref(null)
const detail = ref(null)
const detailError = ref('')
const editor = ref(null)
const actionError = ref('')
const saving = ref(false)
const confirmingDelete = ref(false)
const busy = computed(() => loading.value || signingIn.value || saving.value)
const sessionKey = 'like-system.authorization'
const searchInput = ref('')
const titleSearchInput = ref(null)
const activeTitle = ref('')
const hotSearches = ref([])
const hotSearchError = ref('')
const loadingHotSearches = ref(false)
let hotSearchRequest = 0
let viewRequest = 0

function blogUrl(id = null, current = requestedPage.value) {
  const params = new URLSearchParams()
  if (activeTitle.value) params.set('title', activeTitle.value)
  if (current > 1) params.set('page', current)
  const query = params.toString()
  return (id === null ? '/' : `/blog/${id}`) + (query ? `?${query}` : '')
}

function writeLocation(url, replace = false) {
  if (window.location.pathname + window.location.search === url) return
  if (replace) window.history.replaceState(null, '', url)
  else window.history.pushState(null, '', url)
}

function restoreLocation() {
  const params = new URLSearchParams(window.location.search)
  const current = Number(params.get('page'))
  requestedPage.value = Number.isSafeInteger(current) && current > 0 ? current : 1
  activeTitle.value = (params.get('title') ?? '').trim().slice(0, 128)
  searchInput.value = activeTitle.value
  editor.value = null
  confirmingDelete.value = false
  const id = /^\/blog\/([1-9]\d*)\/?$/.exec(window.location.pathname)?.[1] ?? null
  if (id !== null) return openBlog(id)
  detailId.value = null
  detail.value = null
  return loadPage(requestedPage.value)
}

function changePage(current) {
  writeLocation(blogUrl(null, current))
  return loadPage(current)
}

function navigateBlog(id) {
  writeLocation(blogUrl(id))
  return openBlog(id)
}

function followBlog(event, id) {
  if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return
  event.preventDefault()
  if (!busy.value) navigateBlog(id)
}

async function request(path, { method = 'GET', body } = {}) {
  const headers = new Headers()
  if (authorization.value) headers.set('Authorization', authorization.value)
  if (typeof body === 'string') headers.set('Content-Type', 'application/json')
  const response = await fetch(path, { method, headers, body })
  if (!response.ok) throw Object.assign(new Error(`请求失败（HTTP ${response.status}）`), { code: response.status })
  const result = await response.json()
  if (result.code !== 0) {
    throw Object.assign(new Error(result.message || '请求失败'), { code: result.code })
  }
  return { data: result.data, response }
}

async function loadPage(current, { recordSearch = false } = {}) {
  const requestId = ++viewRequest
  loading.value = true
  pageError.value = ''
  actionError.value = ''
  requestedPage.value = current
  const params = new URLSearchParams({ current })
  if (activeTitle.value) params.set('title', activeTitle.value)
  try {
    const result = recordSearch
      ? await request('/api/blog/search', { method: 'POST', body: JSON.stringify({ title: activeTitle.value }) })
      : await request(`/api/blog/page?${params}`)
    if (requestId !== viewRequest) return false
    let { data } = result
    // 其他用户删除末页文章后，回到仍存在的最后一页。
    if (data.pages > 0 && current > data.pages) {
      requestedPage.value = data.pages
      params.set('current', data.pages)
      const lastPage = await request(`/api/blog/page?${params}`)
      if (requestId !== viewRequest) return false
      data = lastPage.data
      writeLocation(blogUrl(null, data.current), true)
    }
    if (data.pages === 0 && current > 1) {
      requestedPage.value = 1
      writeLocation(blogUrl(null, 1), true)
    }
    page.value = data
    return true
  } catch (error) {
    if (requestId === viewRequest) pageError.value = error.message
    return false
  } finally {
    if (requestId === viewRequest) loading.value = false
  }
}

async function searchTitles(title) {
  if (busy.value) return
  activeTitle.value = title.trim()
  searchInput.value = activeTitle.value
  writeLocation(blogUrl(null, 1))
  const recordSearch = Boolean(activeTitle.value)
  const succeeded = await loadPage(1, { recordSearch })
  if (succeeded && recordSearch) await loadHotSearches()
}

async function loadHotSearches() {
  const requestId = ++hotSearchRequest
  loadingHotSearches.value = true
  hotSearchError.value = ''
  try {
    const { data } = await request('/api/blog/search/hot')
    if (requestId === hotSearchRequest) hotSearches.value = data
  } catch {
    if (requestId === hotSearchRequest) hotSearchError.value = '暂时无法读取近期热搜。'
  } finally {
    if (requestId === hotSearchRequest) loadingHotSearches.value = false
  }
}

function clearTitleSearch() {
  if (busy.value) return
  titleSearchInput.value?.focus()
  searchTitles('')
}

async function openBlog(id) {
  const requestId = ++viewRequest
  detailId.value = id
  detail.value = null
  detailError.value = ''
  actionError.value = ''
  confirmingDelete.value = false
  loading.value = true
  try {
    const { data } = await request(`/api/blog/${id}`)
    if (requestId === viewRequest) detail.value = data
  } catch (error) {
    if (requestId === viewRequest) detailError.value = error.message
  } finally {
    if (requestId === viewRequest) loading.value = false
  }
}

async function showList(current = requestedPage.value, { replace = false } = {}) {
  writeLocation(blogUrl(null, current), replace)
  detailId.value = null
  detail.value = null
  actionError.value = ''
  await loadPage(current)
}

function startEditor(blog = null) {
  actionError.value = ''
  confirmingDelete.value = false
  editor.value = { blog }
}

function cancelEditor() {
  editor.value = null
  actionError.value = ''
}

async function submitAction(action) {
  if (busy.value) return
  saving.value = true
  actionError.value = ''
  try {
    await action()
  } catch (error) {
    actionError.value = error.message
  } finally {
    saving.value = false
  }
}

function saveBlog(draft) {
  return submitAction(async () => {
    const currentEditor = editor.value
    const target = currentEditor.blog
    const { data } = await request(target ? `/api/blog/${target.id}` : '/api/blog', {
      method: target ? 'PUT' : 'POST',
      body: JSON.stringify(draft),
    })
    if (editor.value !== currentEditor) return
    editor.value = null
    if (!target) requestedPage.value = 1
    await navigateBlog(data.id)
  })
}

function deleteBlog() {
  return submitAction(async () => {
    const id = detailId.value
    await request(`/api/blog/${id}`, { method: 'DELETE' })
    if (detailId.value === id) await showList(requestedPage.value, { replace: true })
  })
}

function toggleLike(blog) {
  return submitAction(async () => {
    const { id, hasThumb } = blog
    await request(`/api/blog/${id}/thumb`, { method: hasThumb ? 'DELETE' : 'POST' })
    const { data } = await request(`/api/blog/${id}`)
    blog.hasThumb = data.hasThumb
    blog.likeCount = data.likeCount
    if (detail.value?.id === id && detail.value !== blog) {
      detail.value.hasThumb = data.hasThumb
      detail.value.likeCount = data.likeCount
    }
    const listEntry = page.value?.records.find(entry => entry.id === id)
    if (listEntry && listEntry !== blog) {
      listEntry.hasThumb = blog.hasThumb
      listEntry.likeCount = blog.likeCount
    }
  })
}

function likeLabel(blog) {
  if (!user.value) return '登录后点赞'
  return blog.hasThumb ? '取消点赞' : '点赞'
}

function reactToBlog(blog) {
  if (user.value) return toggleLike(blog)
  loginInput.value?.focus()
}

async function signIn() {
  signingIn.value = true
  signInError.value = ''
  try {
    const params = new URLSearchParams({ userId: userId.value })
    const { data, response } = await request('/api/user/login', {
      method: 'POST',
      body: params,
    })
    const token = response.headers.get('Authorization')
    if (!token) throw new Error('登录响应缺少凭证')
    authorization.value = token
    sessionStorage.setItem(sessionKey, token)
    user.value = data
    actionError.value = ''
    if (detailId.value !== null) await openBlog(detailId.value)
    else await loadPage(requestedPage.value)
  } catch (error) {
    signInError.value = error.message
  } finally {
    signingIn.value = false
  }
}

function signOut() {
  sessionStorage.removeItem(sessionKey)
  authorization.value = ''
  user.value = null
  cancelEditor()
  if (detailId.value !== null) openBlog(detailId.value)
  else loadPage(requestedPage.value)
}

function formatDate(value) {
  return value ? value.slice(0, 10).replaceAll('-', '.') : ''
}

onMounted(async () => {
  const token = sessionStorage.getItem(sessionKey)
  if (token) {
    signingIn.value = true
    authorization.value = token
    try {
      const { data } = await request('/api/user/get/login')
      user.value = data
    } catch (error) {
      authorization.value = ''
      if (error.code === 401) sessionStorage.removeItem(sessionKey)
      else signInError.value = '暂时无法恢复登录，请刷新后重试。'
    } finally {
      signingIn.value = false
    }
  }
  window.addEventListener('popstate', restoreLocation)
  await Promise.all([restoreLocation(), loadHotSearches()])
})

onBeforeUnmount(() => window.removeEventListener('popstate', restoreLocation))
</script>

<template>
  <header class="site-header">
    <div class="site-inner">
      <span class="brand"><span class="brand-mark" aria-hidden="true">文</span>博客笔记</span>
      <div v-if="user" class="account">
        <span class="account-name">{{ user.nickname }}</span>
        <button type="button" :disabled="busy" @click="signOut">退出</button>
      </div>
      <form v-else class="account" @submit.prevent="signIn">
        <label class="sr-only" for="user-id">演示用户 ID</label>
        <input id="user-id" ref="loginInput" v-model.trim="userId" placeholder="演示用户 ID" inputmode="numeric"
          pattern="[1-9][0-9]*" maxlength="19" required :disabled="signingIn" />
        <button :disabled="busy">{{ signingIn ? '登录中' : '登录' }}</button>
      </form>
    </div>
  </header>

  <main>
    <p v-if="signInError" class="error-text" role="alert">{{ signInError }}</p>
    <template v-if="editor">
      <h1 class="page-title">{{ editor.blog ? '编辑博客' : '发布博客' }}</h1>
      <BlogEditor :blog="editor.blog" :saving="saving" :error="actionError"
        @save="saveBlog" @cancel="cancelEditor" />
    </template>
    <template v-else-if="detailId !== null">
      <button class="back" type="button" :disabled="busy" @click="showList()">返回列表</button>
      <div v-if="detailError" class="notice" role="alert">
        <p class="error-text">{{ detailError }}</p>
        <button type="button" :disabled="busy" @click="openBlog(detailId)">重试</button>
      </div>
      <p v-else-if="loading" class="notice" role="status">正在加载博客…</p>
      <article v-else-if="detail" class="notice detail">
        <time v-if="detail.createTime" :datetime="detail.createTime">{{ formatDate(detail.createTime) }}</time>
        <h1>{{ detail.title }}</h1>
        <p class="body-text">{{ detail.content }}</p>
        <div class="detail-footer">
          <div class="actions">
            <button class="like-button" :class="{ 'is-liked': user && detail.hasThumb }"
              type="button" :disabled="busy" :aria-label="likeLabel(detail)" :title="likeLabel(detail)"
              @click="reactToBlog(detail)"><span aria-hidden="true">{{ user && detail.hasThumb ? '♥' : '♡' }}</span></button>
            <span class="count">{{ detail.likeCount ?? 0 }} 个赞</span>
          </div>
          <div v-if="detail.editable && !confirmingDelete" class="actions">
            <button type="button" :disabled="busy" @click="startEditor(detail)">编辑</button>
            <button class="danger" type="button" :disabled="busy"
              @click="confirmingDelete = true">删除</button>
          </div>
        </div>
        <div v-if="confirmingDelete" class="confirmation" role="group" aria-label="确认删除">
          <p>确定删除这篇博客？</p>
          <div class="actions">
            <button class="danger" type="button" :disabled="busy" @click="deleteBlog">确认删除</button>
            <button type="button" :disabled="busy" @click="confirmingDelete = false">取消</button>
          </div>
        </div>
        <p v-if="actionError" class="error-text" role="alert">{{ actionError }}</p>
      </article>
    </template>
    <template v-else>
      <form class="title-search" role="search" @submit.prevent="searchTitles(searchInput)">
        <label class="sr-only" for="title-search">搜索博客标题</label>
        <div class="search-field">
          <input id="title-search" ref="titleSearchInput" v-model="searchInput" type="search"
            maxlength="128" placeholder="搜索博客标题" @keydown.esc.prevent="clearTitleSearch" />
          <button v-if="searchInput || activeTitle" class="search-clear" type="button"
            aria-label="清除标题搜索" :disabled="busy" @click="clearTitleSearch">×</button>
        </div>
        <button class="primary" :disabled="busy">搜索</button>
      </form>
      <div class="list-heading">
        <div>
          <h1>博客列表</h1>
          <p v-if="page && !pageError" class="count">
            {{ activeTitle ? `「${activeTitle}」的搜索结果` : '全部文章' }} · 共 {{ page.total }} 篇
          </p>
        </div>
        <button v-if="user" class="primary" type="button" :disabled="busy"
          @click="startEditor()">发布博客</button>
      </div>

      <div class="feed-layout">
        <div class="feed-main">
          <p v-if="actionError" class="error-text" role="alert">{{ actionError }}</p>
          <section aria-label="博客查询结果" :aria-busy="loading">
            <div v-if="pageError" class="notice" role="alert">
              <p class="error-text">列表加载失败。{{ pageError }}</p>
              <button type="button" :disabled="loading" @click="loadPage(requestedPage)">重试</button>
            </div>
            <p v-else-if="loading" class="notice" role="status">正在加载博客…</p>
            <p v-else-if="page && page.records.length === 0" class="notice">
              {{ activeTitle ? '没有匹配的博客标题。' : '暂无博客' }}
            </p>
            <ol v-else-if="page" class="articles">
              <li v-for="blog in page.records" :key="blog.id">
                <article class="list-entry">
                  <time v-if="blog.createTime" :datetime="blog.createTime">{{ formatDate(blog.createTime) }}</time>
                  <div class="entry-copy">
                  <h2><a class="title-link" :href="blogUrl(blog.id)"
                    @click="followBlog($event, blog.id)">{{ blog.title }}</a></h2>
                    <p class="excerpt">{{ blog.content }}</p>
                  </div>
                  <div class="actions likes" :class="{ liked: user && blog.hasThumb }">
                    <button class="like-button" :class="{ 'is-liked': user && blog.hasThumb }"
                      type="button" :disabled="busy" :aria-label="`${likeLabel(blog)} ${blog.title}`"
                      :title="likeLabel(blog)" @click="reactToBlog(blog)">
                      <span aria-hidden="true">{{ user && blog.hasThumb ? '♥' : '♡' }}</span>
                    </button>
                    <span>{{ blog.likeCount ?? 0 }} 个赞</span>
                  </div>
                </article>
              </li>
            </ol>
          </section>

          <nav v-if="page && page.pages > 1 && !pageError" class="pagination" aria-label="博客列表分页">
            <button type="button" :disabled="busy || page.current <= 1"
              @click="changePage(page.current - 1)">上一页</button>
            <span>第 {{ page.current }} / {{ page.pages }} 页</span>
            <button type="button" :disabled="busy || page.current >= page.pages"
              @click="changePage(page.current + 1)">下一页</button>
          </nav>
        </div>
        <aside class="hot-panel" aria-labelledby="hot-search-heading">
          <h2 id="hot-search-heading">近期热搜</h2>
          <p class="hot-caption">全站 · 最近 7 天</p>
          <div v-if="hotSearchError" class="hot-empty" role="status">
            <p>{{ hotSearchError }}</p>
            <button type="button" @click="loadHotSearches">重试</button>
          </div>
          <p v-else-if="loadingHotSearches && !hotSearches.length" class="hot-empty">正在加载…</p>
          <p v-else-if="!hotSearches.length" class="hot-empty">暂无搜索记录。</p>
          <ol v-else class="hot-list">
            <li v-for="(item, index) in hotSearches" :key="item.title">
              <button class="hot-term" type="button" :disabled="busy"
                :style="{ '--heat': (5 - index) / 5 }"
                @click="searchTitles(item.title)">
                <span>{{ item.title }}</span><small>{{ item.count }} 次</small>
              </button>
            </li>
          </ol>
        </aside>
      </div>
    </template>
  </main>
</template>
