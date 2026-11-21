<script setup lang="ts">defineProps<{ label:string; value:string; note:string; tone?:string }>()</script>
<template><view class="card stat"><view class="accent" :style="{background:tone||'linear-gradient(180deg,var(--primary-400),var(--primary))'}"></view><text class="label">{{label}}</text><strong>{{value}}</strong><small>{{note}}</small></view></template>
<style scoped>
.stat{position:relative;padding:20px 22px;overflow:hidden;transition:transform var(--t),box-shadow var(--t)}
.stat:hover{transform:translateY(-2px);box-shadow:var(--shadow-md)}
.accent{position:absolute;left:0;top:0;bottom:0;width:4px}
.label{display:block;color:var(--muted);font-size: 15px;font-weight:500}
.stat strong{display:block;font-size: 27px;margin:9px 0 4px;color:var(--ink);font-weight:800;letter-spacing:-.01em}
.stat small{color:var(--muted-2);font-size: 13px}
</style>
