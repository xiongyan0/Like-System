<script setup>
import { ref } from 'vue'

const props = defineProps({
  blog: { type: Object, default: null },
  saving: Boolean,
  error: { type: String, default: '' },
})
const emit = defineEmits(['save', 'cancel'])
const title = ref(props.blog?.title ?? '')
const content = ref(props.blog?.content ?? '')
</script>

<template>
  <form class="notice editor" @submit.prevent="emit('save', { title: title.trim(), content })">
    <label for="blog-title">标题</label>
    <input id="blog-title" class="editor-title" v-model="title" placeholder="输入文章标题"
      required maxlength="128" :disabled="saving" />

    <label for="blog-content">正文</label>
    <textarea id="blog-content" v-model="content" rows="10" placeholder="写下正文"
      :disabled="saving"></textarea>

    <p v-if="error" class="error-text" role="alert">{{ error }}</p>
    <div class="actions">
      <button class="primary" type="submit" :disabled="saving || !title.trim()">
        {{ saving ? '保存中…' : blog ? '保存修改' : '发布' }}
      </button>
      <button type="button" :disabled="saving" @click="emit('cancel')">取消</button>
    </div>
  </form>
</template>
