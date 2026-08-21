<template>
  <div class="ai-avatar-fallback" :class="type">
    <span v-if="type === 'love'">❤️</span>
    <span v-else class="route-mark">✦</span>
  </div>
</template>

<script setup>
defineProps({
  type: {
    type: String,
    default: 'default'
  }
})
</script>

<style scoped>
.ai-avatar-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  border-radius: 50%;
}

.love {
  background: linear-gradient(45deg, #ff6b8b, #ff8e8e);
}

.default, .super {
  color: white;
  background: linear-gradient(145deg, #2b88f4, #1261cb);
  box-shadow: 0 5px 14px rgba(23, 107, 219, .24);
}

.route-mark { font-size: 18px; transform: translateY(-1px); }
</style>
