<template>
  <main class="travel-shell">
    <aside class="sidebar">
      <div>
        <div class="brand">
          <div class="brand-mark">
            <span class="route-dot"></span>
            <svg viewBox="0 0 32 32" aria-hidden="true"><path d="M8 23c3-8 7-13 16-14M19 6l5 3-3 5"/><circle cx="8" cy="23" r="3"/></svg>
          </div>
          <div>
            <div class="brand-name">旅迹 <b>AI</b></div>
            <div class="brand-caption">TRAVEL WITH INTELLIGENCE</div>
          </div>
        </div>

        <section class="sidebar-intro">
          <span class="eyebrow">你的专属规划师</span>
          <h1>从一句想法，<br>到一份完整旅程。</h1>
          <p>告诉我目的地、时间和偏好。剩下的信息梳理、路线研究与行程设计，交给旅迹。</p>
        </section>

        <ol class="journey-steps">
          <li :class="{ active: stageIndex >= 0 }"><i>1</i><div><b>了解需求</b><span>目的地 · 日期 · 预算 · 偏好</span></div></li>
          <li :class="{ active: stageIndex >= 1 }"><i>2</i><div><b>确认方案</b><span>核对旅行需求与关键细节</span></div></li>
          <li :class="{ active: stageIndex >= 2 }"><i>3</i><div><b>智能规划</b><span>检索路线并生成专属行程</span></div></li>
        </ol>
      </div>

      <div class="sidebar-bottom">
        <div class="privacy-note"><span>✓</span> 会话已安全保存，可随时回来继续</div>
        <div class="session-code">会话 {{ shortChatId }}</div>
      </div>
    </aside>

    <section class="workspace">
      <header class="topbar">
        <div class="mobile-brand"><span>旅迹</span> AI</div>
        <div class="status-pill" :class="connectionStatus"><i></i>{{ statusText }}</div>
        <div class="session-actions">
          <button class="ghost-button" @click="newConversation" :disabled="isBusy" title="创建一个全新会话">
            <span>＋</span> 新建会话
          </button>
          <button class="icon-button danger" @click="removeConversation" :disabled="isBusy" title="删除当前会话">
            <svg viewBox="0 0 24 24"><path d="M4 7h16M9 7V4h6v3m-9 0 1 13h10l1-13M10 11v5m4-5v5"/></svg>
          </button>
        </div>
      </header>

      <div class="chat-heading">
        <div>
          <span class="heading-kicker">AI TRIP PLANNER</span>
          <h2>今天想去哪里走走？</h2>
          <p>自然地描述你的想法，我会通过几轮对话把计划补充完整。</p>
        </div>
        <div class="weather-decoration" aria-hidden="true"><span class="sun"></span><span class="cloud"></span></div>
      </div>

      <div class="chat-area">
        <ChatRoom
          :messages="messages"
          :connection-status="connectionStatus"
          ai-type="super"
          @send-message="sendMessage"
        />
      </div>
    </section>
  </main>
</template>

<script setup>
import { computed, ref, onMounted, onBeforeUnmount } from 'vue'
import { useHead } from '@vueuse/head'
import ChatRoom from '../components/ChatRoom.vue'
import { chatWithTravel, getTravelConversation, deleteTravelConversation } from '../api'

useHead({
  title: '旅迹 AI - 智能旅行规划助手',
  meta: [
    { name: 'description', content: '旅迹 AI 通过自然对话了解你的旅行偏好，为你生成个性化旅行计划' },
    { name: 'keywords', content: '旅迹AI,旅行规划,AI旅行助手,智能行程,旅游攻略' }
  ]
})

const messages = ref([])
const chatId = ref('')
const connectionStatus = ref('disconnected')
const conversationStage = ref('COLLECTING')
let eventSource = null
const CHAT_ID_KEY = 'travel_ai_chat_id'
const WELCOME = '你好，我是旅迹 AI，你的专属旅行规划助手。\n\n告诉我你想从哪里出发、准备去哪里，以及大概的时间，我会一步步帮你把旅程规划完整。'

const isBusy = computed(() => connectionStatus.value === 'connecting')
const shortChatId = computed(() => chatId.value ? `${chatId.value.slice(0, 6)}…${chatId.value.slice(-4)}` : '—')
const statusText = computed(() => connectionStatus.value === 'connecting' ? '正在为你规划' : connectionStatus.value === 'error' ? '连接异常' : '在线')
const stageIndex = computed(() => {
  if (['PLANNING', 'COMPLETED'].includes(conversationStage.value)) return 2
  if (conversationStage.value === 'AWAITING_CONFIRMATION') return 1
  return 0
})

const createChatId = () => crypto.randomUUID()
const useNewChatId = () => {
  chatId.value = createChatId()
  localStorage.setItem(CHAT_ID_KEY, chatId.value)
}

const addMessage = (content, isUser, type = '') => messages.value.push({
  id: `local-${crypto.randomUUID()}`, content, isUser, type, time: Date.now()
})

const resetWelcome = () => {
  messages.value = [{ id: 'welcome', content: WELCOME, isUser: false, type: '', time: Date.now() }]
  conversationStage.value = 'COLLECTING'
}

const syncHistory = async () => {
  try {
    const conversation = await getTravelConversation(chatId.value)
    if (!conversation?.messages?.length) return resetWelcome()
    conversationStage.value = conversation.stage || 'COLLECTING'
    messages.value = conversation.messages.map(item => ({
      id: item.id,
      content: item.content,
      isUser: item.role === 'USER',
      type: item.type.toLowerCase(),
      time: new Date(item.createdAt).getTime()
    }))
  } catch (error) {
    console.error('加载会话失败:', error)
    connectionStatus.value = 'error'
  }
}

const newConversation = () => {
  if (eventSource) eventSource.close()
  useNewChatId()
  resetWelcome()
  connectionStatus.value = 'disconnected'
}

const removeConversation = async () => {
  if (eventSource) eventSource.close()
  try {
    await deleteTravelConversation(chatId.value)
    newConversation()
  } catch (error) {
    console.error('删除会话失败:', error)
    connectionStatus.value = 'error'
  }
}

const sendMessage = message => {
  addMessage(message, true, 'user-question')
  if (eventSource) eventSource.close()
  connectionStatus.value = 'connecting'
  eventSource = chatWithTravel(message, chatId.value)

  let streamingMessageId = null
  let terminalReceived = false
  let terminalType = null
  const characterQueue = []
  let typingTimer = null
  let terminalFinalized = false

  const finalizeTerminal = async () => {
    if (terminalFinalized || !terminalType || characterQueue.length || typingTimer) return
    terminalFinalized = true
    if (terminalType === 'confirm') conversationStage.value = 'AWAITING_CONFIRMATION'
    if (terminalType === 'done') conversationStage.value = 'COMPLETED'
    connectionStatus.value = terminalType === 'error' ? 'error' : 'disconnected'
    await syncHistory()
  }

  const renderNextCharacter = () => {
    const streamingMessage = messages.value.find(item => item.id === streamingMessageId)
    if (streamingMessage && characterQueue.length) {
      streamingMessage.content += characterQueue.shift()
    }
    if (characterQueue.length) {
      typingTimer = setTimeout(renderNextCharacter, 16)
      return
    }
    typingTimer = null
    finalizeTerminal()
  }

  const enqueueText = text => {
    characterQueue.push(...Array.from(text || ''))
    if (!typingTimer) typingTimer = setTimeout(renderNextCharacter, 0)
  }
  eventSource.addEventListener('delta', event => {
    if (!streamingMessageId) {
      streamingMessageId = `stream-${crypto.randomUUID()}`
      messages.value.push({
        id: streamingMessageId,
        content: '',
        isUser: false,
        type: 'streaming',
        time: Date.now()
      })
    }
    enqueueText(event.data)
  })

  ;['question', 'confirm', 'planning', 'step', 'done', 'error'].forEach(type => {
    eventSource.addEventListener(type, async event => {
      if (['question', 'confirm', 'done', 'error'].includes(type)) terminalReceived = true
      const isStreamedTerminal = streamingMessageId && ['question', 'confirm', 'done'].includes(type)
      if (!isStreamedTerminal) addMessage(event.data, false, type)
      else {
        const streamingMessage = messages.value.find(item => item.id === streamingMessageId)
        if (streamingMessage) streamingMessage.type = type
      }
      if (['planning', 'step'].includes(type)) conversationStage.value = 'PLANNING'
      if (['question', 'confirm', 'done', 'error'].includes(type)) {
        terminalType = type
        eventSource.close()
        await finalizeTerminal()
      }
    })
  })

  eventSource.onerror = async error => {
    if (terminalReceived) return
    console.error('SSE Error:', error)
    connectionStatus.value = 'error'
    eventSource.close()
    await syncHistory()
  }
}

onMounted(async () => {
  chatId.value = localStorage.getItem(CHAT_ID_KEY) || ''
  if (!chatId.value) useNewChatId()
  await syncHistory()
})

onBeforeUnmount(() => eventSource?.close())
</script>

<style scoped>
.travel-shell { min-height: 100vh; display: grid; grid-template-columns: 340px minmax(0, 1fr); background: #f5f9ff; }
.sidebar { position: relative; padding: 38px 34px 28px; color: white; background: linear-gradient(165deg, #0759bd 0%, #0b6ed9 52%, #1989ed 100%); display: flex; flex-direction: column; justify-content: space-between; overflow: hidden; }
.sidebar::before { content: ''; position: absolute; width: 430px; height: 430px; border: 1px solid rgba(255,255,255,.12); border-radius: 50%; right: -290px; top: 18%; box-shadow: 0 0 0 72px rgba(255,255,255,.035), 0 0 0 145px rgba(255,255,255,.025); }
.sidebar::after { content: ''; position: absolute; width: 150px; height: 240px; left: -80px; bottom: 90px; background: radial-gradient(circle, rgba(255,255,255,.14) 1px, transparent 1.8px); background-size: 15px 15px; transform: rotate(-12deg); }
.sidebar > * { position: relative; z-index: 1; }
.brand { display: flex; align-items: center; gap: 13px; }
.brand-mark { width: 48px; height: 48px; border-radius: 15px; display: grid; place-items: center; background: rgba(255,255,255,.15); border: 1px solid rgba(255,255,255,.25); backdrop-filter: blur(8px); position: relative; }
.brand-mark svg { width: 29px; fill: none; stroke: white; stroke-width: 2.1; stroke-linecap: round; stroke-linejoin: round; }
.route-dot { position: absolute; width: 7px; height: 7px; background: #77e2ff; border-radius: 50%; top: 8px; right: 8px; box-shadow: 0 0 0 4px rgba(119,226,255,.18); }
.brand-name { font-size: 24px; font-weight: 800; letter-spacing: .05em; }
.brand-name b { color: #8eeaff; font-weight: 800; }
.brand-caption { font-size: 8px; letter-spacing: .16em; opacity: .65; margin-top: 2px; }
.sidebar-intro { margin-top: 64px; }
.eyebrow, .heading-kicker { display: inline-block; font-size: 11px; font-weight: 800; letter-spacing: .18em; }
.eyebrow { color: #9eeaff; margin-bottom: 15px; }
.sidebar-intro h1 { font-size: 32px; line-height: 1.35; letter-spacing: -.02em; margin: 0 0 18px; }
.sidebar-intro p { color: rgba(255,255,255,.72); font-size: 14px; line-height: 1.8; margin: 0; }
.journey-steps { list-style: none; padding: 0; margin: 52px 0 0; }
.journey-steps li { display: flex; gap: 14px; position: relative; padding-bottom: 26px; opacity: .46; }
.journey-steps li:not(:last-child)::after { content: ''; position: absolute; left: 14px; top: 33px; height: 20px; border-left: 1px dashed rgba(255,255,255,.45); }
.journey-steps li.active { opacity: 1; }
.journey-steps i { width: 29px; height: 29px; flex: 0 0 auto; border-radius: 50%; display: grid; place-items: center; border: 1px solid rgba(255,255,255,.55); font-style: normal; font-size: 12px; }
.journey-steps li.active i { color: #0862c6; background: white; border-color: white; box-shadow: 0 5px 15px rgba(0,31,90,.2); }
.journey-steps b { display: block; font-size: 14px; margin: 3px 0 5px; }
.journey-steps span { display: block; font-size: 11px; color: rgba(255,255,255,.62); }
.privacy-note { font-size: 11px; color: rgba(255,255,255,.68); margin-bottom: 10px; }
.privacy-note span { display: inline-grid; place-items: center; width: 17px; height: 17px; margin-right: 6px; border-radius: 50%; background: rgba(255,255,255,.14); color: #a8f1ff; }
.session-code { font-size: 10px; color: rgba(255,255,255,.4); letter-spacing: .08em; }
.workspace { min-width: 0; height: 100vh; display: flex; flex-direction: column; overflow: hidden; background: radial-gradient(circle at 96% 8%, rgba(90,174,255,.13), transparent 28%), #f7faff; }
.topbar { height: 76px; flex: 0 0 auto; display: flex; align-items: center; justify-content: flex-end; gap: 18px; padding: 0 44px; border-bottom: 1px solid #e2ebf7; background: rgba(255,255,255,.8); backdrop-filter: blur(14px); }
.mobile-brand { display: none; font-weight: 800; color: #176bdb; }
.mobile-brand span { color: #10213d; }
.status-pill { display: flex; align-items: center; gap: 7px; padding: 7px 12px; border-radius: 99px; background: #effaf5; color: #24815a; font-size: 12px; font-weight: 700; }
.status-pill i { width: 7px; height: 7px; border-radius: 50%; background: #36bd80; box-shadow: 0 0 0 4px rgba(54,189,128,.12); }
.status-pill.connecting { background: #edf5ff; color: #176bdb; }
.status-pill.connecting i { background: #2b88f4; animation: pulse 1.2s infinite; }
.status-pill.error { color: #be4e59; background: #fff0f1; }
.status-pill.error i { background: #e25b68; }
.session-actions { display: flex; gap: 9px; }
.session-actions button { height: 39px; border-radius: 11px; cursor: pointer; transition: .2s ease; }
.ghost-button { padding: 0 15px; border: 1px solid #d7e4f4; color: #315171; background: white; font-weight: 700; font-size: 13px; }
.ghost-button span { font-size: 18px; color: #176bdb; vertical-align: -1px; margin-right: 3px; }
.icon-button { width: 40px; display: grid; place-items: center; border: 1px solid #d7e4f4; background: white; }
.icon-button svg { width: 17px; fill: none; stroke: #7890aa; stroke-width: 1.8; stroke-linecap: round; stroke-linejoin: round; }
.session-actions button:hover:not(:disabled) { border-color: #9fc3ee; transform: translateY(-1px); box-shadow: 0 5px 14px rgba(30,99,180,.1); }
.icon-button.danger:hover:not(:disabled) { border-color: #f1b7bd; background: #fff7f8; }
.icon-button.danger:hover svg { stroke: #d44d5b; }
.session-actions button:disabled { opacity: .5; cursor: not-allowed; }
.chat-heading { max-width: 980px; width: calc(100% - 80px); margin: 0 auto; padding: 33px 0 20px; display: flex; justify-content: space-between; align-items: center; }
.heading-kicker { color: #3986df; margin-bottom: 8px; }
.chat-heading h2 { color: #10213d; font-size: 28px; margin: 0 0 7px; letter-spacing: -.025em; }
.chat-heading p { color: #7689a2; font-size: 13px; margin: 0; }
.weather-decoration { width: 94px; height: 50px; position: relative; opacity: .8; }
.sun { position: absolute; width: 28px; height: 28px; border-radius: 50%; right: 9px; top: 0; background: #ffd76a; box-shadow: 0 0 0 7px rgba(255,215,106,.14); }
.cloud { position: absolute; width: 55px; height: 17px; border-radius: 20px; background: white; left: 6px; bottom: 4px; box-shadow: 0 6px 18px rgba(50,110,170,.13); }
.cloud::before, .cloud::after { content: ''; position: absolute; border-radius: 50%; background: white; }
.cloud::before { width: 24px; height: 24px; left: 9px; bottom: 2px; }.cloud::after { width: 18px; height: 18px; right: 7px; bottom: 3px; }
.chat-area { flex: 1; min-height: 0; width: calc(100% - 80px); max-width: 980px; margin: 0 auto 32px; }
@keyframes pulse { 50% { opacity: .4; transform: scale(.75); } }

@media (max-width: 920px) {
  .travel-shell { grid-template-columns: 1fr; }
  .sidebar { display: none; }
  .mobile-brand { display: block; margin-right: auto; font-size: 20px; }
  .topbar { padding: 0 22px; }
  .chat-heading, .chat-area { width: calc(100% - 36px); }
}
@media (max-width: 560px) {
  .workspace { height: 100dvh; }
  .topbar { height: 64px; padding: 0 14px; gap: 9px; }
  .status-pill { display: none; }
  .ghost-button { width: 40px; padding: 0; font-size: 0; }
  .ghost-button span { font-size: 22px; margin: 0; }
  .chat-heading { padding: 22px 0 15px; }
  .chat-heading h2 { font-size: 23px; }
  .chat-heading p { max-width: 280px; line-height: 1.6; }
  .weather-decoration { display: none; }
  .chat-area { width: calc(100% - 20px); margin-bottom: 10px; }
}
</style>
