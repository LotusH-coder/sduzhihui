<script setup lang="ts">import AppShell from '../../layouts/AppShell.vue';import ModulePlaceholder from '../../components/ModulePlaceholder.vue'</script>
<template><AppShell active="assistant" title="AI 个人助手" subtitle="通过受控工具读取各模块数据，重要操作始终由你确认。"><ModulePlaceholder icon="✦" heading="统一 AI 接口已预留" description="当前未配置模型密钥，不会伪装生成结果。后端已提供能力状态接口和环境变量配置入口。" :features="['模块化工具调用','结构化提取接口','重要操作二次确认','回答证据与来源']"/></AppShell></template>

