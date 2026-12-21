<script setup>
import { computed, onMounted, ref } from 'vue'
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

async function loadPage(current) {
  loading.value = true
  pageError.value = ''
  actionError.value = ''
  requestedPage.value = current
  try {
    let { data } = await request(`/api/blog/page?current=${current}`)
    // 其他用户删除末页文章后，回到仍存在的最后一页。
    if (data.pages > 0 && current > data.pages) {
      requestedPage.value = data.pages
      const lastPage = await request(`/api/blog/page?current=${data.pages}`)
      data = lastPage.data
    }
    page.value = data
  } catch (error) {
    pageError.value = error.message
  } finally {
    loading.value = false
  }
}

async function openBlog(id) {
  detailId.value = id
  detail.value = null
  detailError.value = ''
  actionError.value = ''
  confirmingDelete.value = false
  loading.value = true
  try {
    const { data } = await request(`/api/blog/${id}`)
    detail.value = data
  } catch (error) {
    detailError.value = error.message
  } finally {
    loading.value = false
  }
}

async function showList(current = requestedPage.value) {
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
    const target = editor.value.blog
    const { data } = await request(target ? `/api/blog/${target.id}` : '/api/blog', {
      method: target ? 'PUT' : 'POST',
      body: JSON.stringify(draft),
    })
    editor.value = null
    if (!target) requestedPage.value = 1
    await openBlog(data.id)
  })
}

function deleteBlog() {
  return submitAction(async () => {
    await request(`/api/blog/${detailId.value}`, { method: 'DELETE' })
    confirmingDelete.value = false
    await showList()
  })
}

function toggleLike(blog) {
  return submitAction(async () => {
    const { id, hasThumb } = blog
    await request(`/api/blog/${id}/thumb`, { method: hasThumb ? 'DELETE' : 'POST' })
    blog.hasThumb = !hasThumb
    blog.likeCount = Math.max(0, (blog.likeCount ?? 0) + (hasThumb ? -1 : 1))
    const listEntry = page.value?.records.find(entry => entry.id === id)
    if (listEntry && listEntry !== blog) {
      listEntry.hasThumb = blog.hasThumb
      listEntry.likeCount = blog.likeCount
    }
  })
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
  await loadPage(1)
})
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
            <button v-if="user" class="like-button" :class="{ 'is-liked': detail.hasThumb }"
              type="button" :disabled="busy"
              @click="toggleLike(detail)">{{ detail.hasThumb ? '取消点赞' : '点赞' }}</button>
            <button v-else class="like-button" type="button" :disabled="busy"
              @click="loginInput?.focus()">登录后点赞</button>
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
      <div class="list-heading">
        <div>
          <h1>博客列表</h1>
          <p v-if="page && !pageError" class="count">共 {{ page.total }} 篇文章</p>
        </div>
        <button v-if="user" class="primary" type="button" :disabled="busy"
          @click="startEditor()">发布博客</button>
      </div>

      <p v-if="actionError" class="error-text" role="alert">{{ actionError }}</p>
      <section aria-label="博客查询结果" :aria-busy="loading">
        <div v-if="pageError" class="notice" role="alert">
          <p class="error-text">列表加载失败。{{ pageError }}</p>
          <button type="button" :disabled="loading" @click="loadPage(requestedPage)">重试</button>
        </div>
        <p v-else-if="loading" class="notice" role="status">正在加载博客…</p>
        <p v-else-if="page && page.records.length === 0" class="notice">暂无博客</p>
        <ol v-else-if="page" class="articles">
          <li v-for="blog in page.records" :key="blog.id">
            <article class="list-entry">
              <time v-if="blog.createTime" :datetime="blog.createTime">{{ formatDate(blog.createTime) }}</time>
              <div class="entry-copy">
                <h2><button class="title-link" type="button" :disabled="busy"
                  @click="openBlog(blog.id)">{{ blog.title }}</button></h2>
                <p class="excerpt">{{ blog.content }}</p>
              </div>
              <div class="actions likes" :class="{ liked: user && blog.hasThumb }">
                <button v-if="user" class="like-button" :class="{ 'is-liked': blog.hasThumb }"
                  type="button" :disabled="busy"
                  :aria-label="`${blog.hasThumb ? '取消点赞' : '点赞'} ${blog.title}`"
                  @click="toggleLike(blog)">{{ blog.hasThumb ? '取消点赞' : '点赞' }}</button>
                <button v-else class="like-button" type="button" :disabled="busy"
                  :aria-label="`登录后点赞 ${blog.title}`"
                  @click="loginInput?.focus()">登录后点赞</button>
                <span>{{ blog.likeCount ?? 0 }} 个赞</span>
              </div>
            </article>
          </li>
        </ol>
      </section>

      <nav v-if="page && page.pages > 1 && !pageError" class="pagination" aria-label="博客列表分页">
        <button type="button" :disabled="busy || page.current <= 1"
          @click="loadPage(page.current - 1)">上一页</button>
        <span>第 {{ page.current }} / {{ page.pages }} 页</span>
        <button type="button" :disabled="busy || page.current >= page.pages"
          @click="loadPage(page.current + 1)">下一页</button>
      </nav>
    </template>
  </main>
</template>
