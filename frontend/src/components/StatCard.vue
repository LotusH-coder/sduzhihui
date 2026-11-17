<script setup lang="ts">defineProps<{ label:string; value:string; note:string; tone?:string }>()</script>
<template><view class="card stat"><view class="accent" :style="{background:tone||'#1769e0'}"></view><text class="label">{{label}}</text><strong>{{value}}</strong><small>{{note}}</small></view></template>
<style scoped>.stat{position:relative;padding:20px;overflow:hidden}.accent{position:absolute;left:0;top:0;bottom:0;width:4px}.label{display:block;color:var(--muted);font-size:13px}.stat strong{display:block;font-size:26px;margin:8px 0 3px}.stat small{color:#91a0b5;font-size:11px}</style>

