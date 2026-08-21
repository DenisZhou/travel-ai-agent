<template>
  <div class="chat-container">
    <div class="chat-messages" ref="messagesContainer">
      <div v-for="(item, index) in displayItems" :key="item.id" class="message-wrapper">
        <div v-if="item.kind === 'process'" class="planning-process">
          <details open>
            <summary>
              <span class="process-mark">⌁</span>
              <span class="process-heading">
                <b>规划执行过程</b>
                <small>{{ processSummary(item.steps) }}</small>
              </span>
              <span class="process-state">{{ connectionStatus === 'connecting' && index === displayItems.length - 1 ? '执行中' : '已完成' }}</span>
              <span class="process-chevron">⌄</span>
            </summary>
            <button
              v-if="item.steps.length > 5"
              class="process-toggle"
              @click.stop="toggleProcess(item.id)"
            >
              {{ isProcessExpanded(item.id) ? '收起过程，仅显示最新一步' : `展开全部 ${item.steps.length} 步` }}
            </button>
            <ol class="process-steps">
              <li v-for="entry in visibleProcessSteps(item)" :key="entry.step.id ?? entry.number">
                <span class="step-index">{{ entry.number }}</span>
                <span class="step-content">{{ cleanStep(entry.step.content) }}</span>
                <span class="step-time">{{ formatTime(entry.step.time) }}</span>
              </li>
            </ol>
          </details>
        </div>

        <div v-else-if="!item.message.isUser" class="message ai-message" :class="[item.message.type]">
          <div class="avatar ai-avatar"><AiAvatarFallback :type="aiType" /></div>
          <div class="message-column">
            <div class="message-author">旅迹 AI <span v-if="item.message.type" class="type-tag">{{ typeLabel(item.message.type) }}</span></div>
            <div class="message-bubble">
              <div class="message-content">
                {{ visibleContent(item.message) }}
                <span v-if="connectionStatus === 'connecting' && index === displayItems.length - 1" class="typing-indicator"></span>
              </div>
              <a v-if="pdfUrl(item.message.content)" class="pdf-download" :href="pdfUrl(item.message.content)" target="_blank">
                <span>PDF</span><b>下载旅行计划</b><i>↓</i>
              </a>
            </div>
            <div class="message-meta">
              <div class="message-time">{{ formatTime(item.message.time) }}</div>
              <button class="copy-button" @click="copyMessage(item.message)" :title="copiedMessageId === item.message.id ? '已复制' : '复制回复'">
                <span v-if="copiedMessageId === item.message.id">✓ 已复制</span>
                <span v-else>⧉ 复制</span>
              </button>
            </div>
          </div>
        </div>

        <div v-else class="message user-message" :class="[item.message.type]">
          <div class="message-column">
            <div class="message-author user-author">你</div>
            <div class="message-bubble"><div class="message-content">{{ item.message.content }}</div></div>
            <div class="message-meta user-meta">
              <button class="copy-button user-copy" @click="copyMessage(item.message)" :title="copiedMessageId === item.message.id ? '已复制' : '复制消息'">
                <span v-if="copiedMessageId === item.message.id">✓ 已复制</span>
                <span v-else>⧉ 复制</span>
              </button>
              <div class="message-time">{{ formatTime(item.message.time) }}</div>
            </div>
          </div>
          <div class="avatar user-avatar"><div class="avatar-placeholder">旅</div></div>
        </div>
      </div>

      <div v-if="messages.length <= 1" class="quick-start">
        <div class="quick-title">可以试着这样告诉我</div>
        <div class="quick-grid">
          <button v-for="item in quickPrompts" :key="item.title" @click="usePrompt(item.prompt)">
            <span class="quick-icon">{{ item.icon }}</span>
            <span><b>{{ item.title }}</b><small>{{ item.desc }}</small></span>
            <i>→</i>
          </button>
        </div>
      </div>
    </div>

    <div class="chat-input-container">
      <div class="input-hint" v-if="connectionStatus === 'connecting'"><i></i>旅迹正在处理，请稍候…</div>
      <div class="chat-input">
        <textarea
          v-model="inputMessage"
          @keydown.enter.exact.prevent="sendMessage"
          placeholder="例如：国庆从上海出发，想去云南玩 6 天，两个人预算一万..."
          class="input-box"
          rows="1"
          :disabled="connectionStatus === 'connecting'"
        ></textarea>
        <button @click="sendMessage" class="send-button" :disabled="connectionStatus === 'connecting' || !inputMessage.trim()" aria-label="发送">
          <svg viewBox="0 0 24 24"><path d="m4 5 16 7-16 7 3-7-3-7Zm3 7h13"/></svg>
        </button>
      </div>
      <div class="input-footer"><span>Enter 发送 · Shift + Enter 换行</span><span>AI 生成内容仅供参考</span></div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick, watch } from 'vue'
import AiAvatarFallback from './AiAvatarFallback.vue'
import { resolveBackendUrl } from '../api'

const props = defineProps({
  messages: { type: Array, default: () => [] },
  connectionStatus: { type: String, default: 'disconnected' },
  aiType: { type: String, default: 'default' }
})

const emit = defineEmits(['send-message'])
const inputMessage = ref('')
const messagesContainer = ref(null)
const copiedMessageId = ref(null)
const expandedProcesses = ref(new Set())
let copiedTimer = null
const quickPrompts = [
  { icon: '⌁', title: '周末短途', desc: '轻松出发，不赶行程', prompt: '我想安排一次周末短途旅行，帮我一起规划吧' },
  { icon: '✈', title: '长假旅行', desc: '多日深度游玩计划', prompt: '我有一个长假，想规划一次多日旅行' },
  { icon: '♨', title: '亲子度假', desc: '舒适、安全、有趣', prompt: '我想规划一次适合亲子家庭的轻松度假' }
]

const processTypes = new Set(['planning', 'step', 'progress'])
const displayItems = computed(() => {
  const items = []
  props.messages.forEach((message, index) => {
    if (!message.isUser && processTypes.has(message.type)) {
      let process = items[items.length - 1]
      if (!process || process.kind !== 'process') {
        process = { kind: 'process', id: `process-${message.id ?? index}`, steps: [] }
        items.push(process)
      }
      process.steps.push(message)
      return
    }
    items.push({ kind: 'message', id: `message-${message.id ?? index}`, message })
  })
  return items
})

const sendMessage = () => {
  if (!inputMessage.value.trim() || props.connectionStatus === 'connecting') return
  emit('send-message', inputMessage.value.trim())
  inputMessage.value = ''
}

const usePrompt = prompt => {
  inputMessage.value = prompt
  sendMessage()
}

const typeLabel = type => ({
  question: '补充信息',
  confirm: '确认需求',
  planning: '开始规划',
  step: '规划进度',
  done: '行程方案',
  final: '行程方案',
  error: '异常提示'
}[type] || '')

const cleanStep = content => String(content || '').replace(/^Step\s*\d+\s*[：:]\s*/i, '')
const pdfPattern = /\[\[PDF_URL:([^\]]+)\]\]/
const pdfUrl = content => resolveBackendUrl(String(content || '').match(pdfPattern)?.[1] || '')
const stripMarkdown = content => String(content || '')
  .replace(pdfPattern, '')
  .replace(/```(?:[a-zA-Z0-9_-]+)?\s*([\s\S]*?)```/g, '$1')
  .replace(/^\s*#{1,6}\s+/gm, '')
  .replace(/^\s*>\s?/gm, '')
  .replace(/^\s*[-*_]{3,}\s*$/gm, '')
  .replace(/\[([^\]]+)]\((https?:\/\/[^)]+)\)/g, '$1（$2）')
  .replace(/\*\*|__|`/g, '')
  .replace(/^\s*[-*+]\s+/gm, '• ')
  .replace(/\n{3,}/g, '\n\n')
  .trim()
const visibleContent = message => ['done', 'final'].includes(message?.type)
  ? stripMarkdown(message.content)
  : String(message?.content || '').replace(pdfPattern, '').trim()

const copyMessage = async message => {
  const text = visibleContent(message)
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
  } catch {
    const textarea = document.createElement('textarea')
    textarea.value = text
    textarea.style.position = 'fixed'
    textarea.style.opacity = '0'
    document.body.appendChild(textarea)
    textarea.select()
    document.execCommand('copy')
    textarea.remove()
  }
  copiedMessageId.value = message.id
  if (copiedTimer) clearTimeout(copiedTimer)
  copiedTimer = setTimeout(() => { copiedMessageId.value = null }, 1600)
}
const processSummary = steps => {
  const toolSteps = steps.filter(step => ['step', 'progress'].includes(step.type))
  if (!toolSteps.length) return '正在准备旅行规划'
  return `已记录 ${toolSteps.length} 个工具执行步骤`
}

const isProcessExpanded = id => expandedProcesses.value.has(id)
const toggleProcess = id => {
  const next = new Set(expandedProcesses.value)
  next.has(id) ? next.delete(id) : next.add(id)
  expandedProcesses.value = next
}
const visibleProcessSteps = item => {
  const entries = item.steps.map((step, index) => ({ step, number: index + 1 }))
  if (item.steps.length <= 5 || isProcessExpanded(item.id)) return entries
  return entries.slice(-1)
}

const formatTime = timestamp => new Date(timestamp).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })

const scrollToBottom = async () => {
  await nextTick()
  if (messagesContainer.value) messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight
}

watch(() => props.messages.length, scrollToBottom)
watch(() => props.messages.map(m => m.content).join(''), scrollToBottom)
onMounted(scrollToBottom)
onBeforeUnmount(() => { if (copiedTimer) clearTimeout(copiedTimer) })
</script>

<style scoped>
.chat-container { height: 100%; min-height: 460px; display: flex; flex-direction: column; overflow: hidden; border: 1px solid #dce8f6; border-radius: 22px; background: rgba(255,255,255,.92); box-shadow: 0 18px 55px rgba(43,91,148,.1); }
.chat-messages { flex: 1; min-height: 0; overflow-y: auto; padding: 28px 30px 20px; scroll-behavior: smooth; }
.message-wrapper { width: 100%; margin-bottom: 25px; }
.message { display: flex; align-items: flex-start; max-width: 84%; gap: 11px; }
.ai-message { margin-right: auto; }
.user-message { margin-left: auto; justify-content: flex-end; }
.avatar { width: 38px; height: 38px; flex: 0 0 auto; border-radius: 12px; overflow: hidden; }
.user-avatar { margin-top: 22px; }
.avatar-placeholder { width: 100%; height: 100%; display: grid; place-items: center; color: #176bdb; background: #eaf3ff; font-weight: 800; font-size: 13px; }
.message-column { min-width: 0; }
.message-author { height: 18px; display: flex; align-items: center; gap: 8px; color: #294462; font-size: 11px; font-weight: 800; margin: 0 0 5px 3px; }
.user-author { justify-content: flex-end; margin-right: 3px; }
.type-tag { padding: 2px 7px; border-radius: 99px; color: #3175c7; background: #edf5ff; font-size: 9px; letter-spacing: .04em; }
.message-bubble { padding: 12px 15px; border-radius: 8px 17px 17px 17px; word-break: break-word; }
.ai-message .message-bubble { color: #263b55; background: #f1f6fc; border: 1px solid #e5edf7; }
.user-message .message-bubble { color: white; background: linear-gradient(145deg, #237de7, #1264ca); border-radius: 17px 8px 17px 17px; box-shadow: 0 7px 18px rgba(23,107,219,.18); }
.ai-message.confirm .message-bubble { background: #f2f8ff; border-color: #bdd8f8; box-shadow: inset 3px 0 #3c8deb; }
.ai-message.done .message-bubble { background: #f0faf7; border-color: #bfe9d9; box-shadow: inset 3px 0 #38ac7e; }
.ai-message.final .message-bubble { background: #f0faf7; border-color: #bfe9d9; box-shadow: inset 3px 0 #38ac7e; }
.ai-message.error .message-bubble { background: #fff5f5; border-color: #f3ced1; color: #9b3e48; }
.message-content { white-space: pre-wrap; font-size: 14px; line-height: 1.75; }
.pdf-download { margin-top: 13px; display: flex; align-items: center; gap: 9px; padding: 10px 12px; color: #2168aa; background: white; border: 1px solid #b9ddcf; border-radius: 11px; text-decoration: none; }
.pdf-download span { padding: 3px 5px; color: white; background: #35a879; border-radius: 5px; font-size: 8px; font-weight: 800; }
.pdf-download b { font-size: 11px; }
.pdf-download i { margin-left: auto; font-style: normal; font-size: 15px; }
.pdf-download:hover { border-color: #6ec4a3; box-shadow: 0 5px 14px rgba(43,154,111,.12); }
.message-time { margin: 5px 3px 0; color: #a0afc1; font-size: 9px; }
.message-meta { min-height: 22px; display: flex; align-items: center; gap: 8px; }
.user-meta { justify-content: flex-end; }
.user-message .message-time { text-align: right; }
.copy-button { margin-top: 5px; padding: 2px 5px; color: #8da0b5; background: transparent; border: 0; border-radius: 5px; font-size: 9px; cursor: pointer; opacity: 0; transition: .18s ease; }
.message:hover .copy-button, .copy-button:focus { opacity: 1; }
.copy-button:hover { color: #176bdb; background: #edf5ff; }
.user-copy { color: #8da0b5; }
.typing-indicator { display: inline-block; width: 5px; height: 14px; margin-left: 4px; vertical-align: -2px; border-radius: 2px; background: #287cde; animation: blink .75s infinite; }
.planning-process { max-width: 78%; margin: 0 0 0 49px; color: #38526e; }
.planning-process details { overflow: hidden; border: 1px solid #dbe7f4; border-radius: 14px; background: #f8fbff; }
.planning-process summary { min-height: 52px; display: flex; align-items: center; gap: 10px; padding: 10px 13px; cursor: pointer; list-style: none; user-select: none; }
.planning-process summary::-webkit-details-marker { display: none; }
.process-mark { width: 30px; height: 30px; display: grid; place-items: center; flex: 0 0 auto; color: #2378dc; background: #e5f1ff; border-radius: 9px; font-size: 17px; font-weight: 800; }
.process-heading { min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.process-heading b { color: #274663; font-size: 12px; }
.process-heading small { color: #879bb1; font-size: 9px; }
.process-state { margin-left: auto; padding: 3px 8px; color: #3b78bb; background: #eaf4ff; border-radius: 99px; font-size: 9px; white-space: nowrap; }
.process-chevron { color: #8298b0; transition: transform .2s; }
.planning-process details[open] .process-chevron { transform: rotate(180deg); }
.process-steps { margin: 0 13px 12px 27px; padding: 2px 0 0 17px; border-left: 1px solid #cddff2; list-style: none; }
.process-toggle { display: block; margin: 0 13px 8px auto; padding: 5px 9px; color: #3978bb; background: #edf5ff; border: 1px solid #d5e6f8; border-radius: 8px; font-size: 9px; cursor: pointer; }
.process-toggle:hover { color: #176bdb; border-color: #a9cbed; background: #e5f1ff; }
.process-steps li { position: relative; display: grid; grid-template-columns: 22px minmax(0, 1fr) auto; align-items: start; gap: 7px; padding: 8px 0; }
.step-index { width: 20px; height: 20px; display: grid; place-items: center; margin-left: -28px; color: #307bd0; background: white; border: 1px solid #bcd5f0; border-radius: 50%; font-size: 8px; font-weight: 800; }
.step-content { color: #49627d; font-size: 11px; line-height: 1.55; }
.step-time { color: #9caec0; font-size: 8px; white-space: nowrap; }
.quick-start { margin: 6px 0 3px 49px; }
.quick-title { color: #8a9bb0; font-size: 11px; margin-bottom: 10px; }
.quick-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 9px; }
.quick-grid button { min-width: 0; display: flex; align-items: center; gap: 10px; text-align: left; padding: 12px; color: #27435f; background: white; border: 1px solid #dfeaf7; border-radius: 13px; cursor: pointer; transition: .2s ease; }
.quick-grid button:hover { transform: translateY(-2px); border-color: #a8cbf3; box-shadow: 0 8px 20px rgba(42,105,180,.1); }
.quick-icon { width: 31px; height: 31px; display: grid; place-items: center; flex: 0 0 auto; color: #176bdb; background: #eaf3ff; border-radius: 9px; font-weight: 800; }
.quick-grid b { display: block; font-size: 11px; margin-bottom: 3px; }
.quick-grid small { display: block; color: #91a0b2; font-size: 9px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.quick-grid i { color: #a6b9cf; font-style: normal; margin-left: auto; }
.chat-input-container { flex: 0 0 auto; padding: 14px 18px 11px; border-top: 1px solid #e5edf7; background: #fff; }
.chat-input { display: flex; align-items: flex-end; gap: 10px; padding: 5px 6px 5px 16px; border: 1px solid #d6e3f3; border-radius: 16px; background: #f9fbfe; transition: .2s; }
.chat-input:focus-within { border-color: #7fb2ed; background: white; box-shadow: 0 0 0 4px rgba(23,107,219,.07); }
.input-box { flex: 1; height: 42px; max-height: 90px; padding: 10px 0 6px; color: #1f3855; background: transparent; border: 0; outline: 0; resize: none; font-size: 13px; line-height: 1.55; }
.input-box::placeholder { color: #9babbc; }
.send-button { width: 40px; height: 40px; flex: 0 0 auto; display: grid; place-items: center; color: white; border: 0; border-radius: 12px; background: linear-gradient(145deg, #2b88f4, #1263ca); cursor: pointer; box-shadow: 0 6px 14px rgba(23,107,219,.24); transition: .2s; }
.send-button:hover:not(:disabled) { transform: translateY(-1px); box-shadow: 0 8px 18px rgba(23,107,219,.3); }
.send-button svg { width: 19px; fill: none; stroke: currentColor; stroke-width: 1.8; stroke-linecap: round; stroke-linejoin: round; }
.send-button:disabled, .input-box:disabled { cursor: not-allowed; opacity: .5; }
.input-footer { display: flex; justify-content: space-between; padding: 7px 4px 0; color: #a2afbf; font-size: 9px; }
.input-hint { color: #4c7caf; font-size: 10px; margin: -3px 0 7px 5px; }
.input-hint i { display: inline-block; width: 6px; height: 6px; margin-right: 6px; border-radius: 50%; background: #2b88f4; animation: blink .8s infinite; }
@keyframes blink { 50% { opacity: .25; } }

@media (max-width: 700px) {
  .chat-messages { padding: 20px 16px 16px; }
  .message { max-width: 94%; }
  .planning-process { max-width: 94%; margin-left: 45px; }
  .quick-start { margin-left: 0; }
  .quick-grid { grid-template-columns: 1fr; }
  .quick-grid button { padding: 10px 12px; }
  .chat-input-container { padding: 10px; }
  .input-footer span:first-child { display: none; }
  .input-footer { justify-content: flex-end; }
  .copy-button { opacity: .75; }
}
@media (max-width: 480px) {
  .chat-container { min-height: 0; border-radius: 17px; }
  .message-content { font-size: 13px; }
  .avatar { width: 34px; height: 34px; }
  .message-bubble { padding: 10px 12px; }
}
</style>
