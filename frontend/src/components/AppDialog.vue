<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
const props = defineProps({ title: String, busy: Boolean })
const emit = defineEmits(['close'])
const dialog = ref(null)
let previousFocus
function close() { if (!props.busy) emit('close') }
function keydown(event) {
  if (event.key === 'Escape') { event.preventDefault(); close() }
  if (event.key !== 'Tab') return
  const focusable = [...dialog.value.querySelectorAll('button:not(:disabled), input:not(:disabled), select:not(:disabled), textarea:not(:disabled), a[href]')]
  if (!focusable.length) { event.preventDefault(); dialog.value.focus(); return }
  const first = focusable[0], last = focusable.at(-1)
  if (event.shiftKey && (document.activeElement === first || document.activeElement === dialog.value)) { event.preventDefault(); last.focus() }
  else if (!event.shiftKey && (document.activeElement === last || document.activeElement === dialog.value)) { event.preventDefault(); first.focus() }
}
onMounted(() => { previousFocus = document.activeElement; dialog.value.focus() })
onUnmounted(() => previousFocus?.isConnected && previousFocus.focus())
</script>

<template>
  <div class="modal-backdrop" @click.self="close">
    <div ref="dialog" class="modal-card detail-dialog" role="dialog" aria-modal="true" :aria-label="title" tabindex="-1" @keydown="keydown">
      <div class="modal-head"><h2>{{ title }}</h2><button :disabled="busy" @click="close" aria-label="关闭">×</button></div>
      <slot />
    </div>
  </div>
</template>
