<script setup>
import { computed, watch } from 'vue'
const props = defineProps({ total: Number, page: Number, size: Number })
const emit = defineEmits(['update:page', 'update:size'])
const pages = computed(() => Math.max(1, Math.ceil(props.total / props.size)))
watch(pages, count => { if (props.page > count) emit('update:page', count) })
</script>

<template>
  <div class="list-pager">
    <span>共 {{ total }} 条 · 第 {{ page }} / {{ pages }} 页</span>
    <div><label>每页 <select :value="size" @change="emit('update:size', Number($event.target.value)); emit('update:page', 1)"><option :value="5">5 条</option><option :value="10">10 条</option><option :value="20">20 条</option></select></label><button class="outline" :disabled="page <= 1" @click="emit('update:page', page - 1)">上一页</button><button class="outline" :disabled="page >= pages" @click="emit('update:page', page + 1)">下一页</button></div>
  </div>
</template>
