<script setup lang="ts">defineProps<{ icon:string; heading:string; description:string; features:string[] }>()</script>
<template><view class="card placeholder"><view class="hero-icon">{{icon}}</view><h2>{{heading}}</h2><p>{{description}}</p><view class="features"><view v-for="feature in features" :key="feature"><text>✓</text>{{feature}}</view></view><view class="notice"><text class="dot dot-warning"></text>基础框架已就绪 · 业务功能将在下一阶段接入真实数据</view></view></template>
<style scoped>
.placeholder{padding:36px;max-width:840px}
.hero-icon{width:64px;height:64px;border-radius:20px;background:linear-gradient(145deg,#e8f1ff,#f4ecff);display:grid;place-items:center;color:var(--primary);font-size: 28px;box-shadow:var(--shadow-sm)}
.placeholder h2{margin:22px 0 8px;font-size: 22px;letter-spacing:-.01em}
.placeholder p{color:var(--muted);line-height:1.8;font-size: 16px}
.features{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px;margin:24px 0}
.features view{padding:14px 16px;border:1px solid var(--line);border-radius:14px;font-size: 16px;background:var(--surface-2);transition:all var(--t-fast);display:flex;align-items:center;gap:9px}
.features view:hover{border-color:var(--primary-400);background:var(--primary-50);transform:translateY(-1px)}
.features text{color:var(--success);font-weight:700}
.notice{display:flex;align-items:center;gap:10px;padding:13px 16px;border-radius:13px;background:var(--warning-soft);color:var(--warning);font-size: 14px}
@media(max-width:600px){.placeholder{padding:24px}.features{grid-template-columns:1fr}}
</style>
