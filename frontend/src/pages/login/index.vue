<script setup lang="ts">
import { ref } from 'vue'; import { useUserStore } from '../../stores/user'
const studentNo=ref('2024000000'), password=ref('Sdu@2026'), loading=ref(false), error=ref(''); const store=useUserStore()
async function submit(){ try{loading.value=true;error.value='';await store.login(studentNo.value,password.value);const target=store.isAdmin?'/pages/admin/index':'/pages/dashboard/index';uni.reLaunch({url:target})}catch(e){error.value=e instanceof Error?e.message:'登录失败'}finally{loading.value=false}}
</script>
<template><view class="login-page"><view class="form-side"><view class="login-card"><view class="brand-row"><view class="seal">S</view><view><strong>山大个人信息助手</strong><small>SDU Personal Assistant</small></view></view><h2>欢迎回来</h2><p>使用学号登录你的个人空间</p><label>学号</label><input v-model="studentNo" placeholder="请输入学号"/><label>密码</label><input v-model="password" password placeholder="请输入密码"/><view v-if="error" class="error">{{error}}</view><button :disabled="loading" @click="submit">{{loading?'登录中…':'进入个人空间'}}</button><small class="demo">演示账号：学生 2024000000 · 审核 8888000000 · 管理员 9999000000，密码均为 Sdu@2026。</small></view></view></view></template>
<style scoped lang="scss">
/* —— 双景背景：左侧品牌插画 + 右侧浅蓝留白 —— */
.login-page{
  height:100vh;overflow-y:auto;display:flex;justify-content:flex-end;padding:32px 0;box-sizing:border-box;
  background:#eaf3ff url('/static/bg/login-dual.png') left center / cover no-repeat;
}

/* —— 右侧登录卡片 —— */
.form-side{width:clamp(380px,46%,600px);padding:0 40px;margin:auto 0;display:grid;place-items:center}
.login-card{
  width:min(392px,100%);padding:34px 32px;border-radius:24px;
  background:rgba(255,255,255,.9);
  border:1px solid rgba(255,255,255,.95);
  box-shadow:0 24px 70px rgba(18,44,90,.18);
  backdrop-filter:blur(20px) saturate(130%);-webkit-backdrop-filter:blur(20px) saturate(130%);
  animation:fadeUp .55s var(--ease) both;
}
.brand-row{display:flex;align-items:center;gap:12px;margin-bottom:34px}
.seal{display:grid;place-items:center;width:46px;height:46px;border-radius:15px;background:linear-gradient(145deg,#1769e0,#4d9aff);color:#fff;font-size: 22px;font-weight:900;box-shadow:0 10px 22px rgba(23,105,224,.35)}
.brand-row strong,.brand-row small{display:block}
.brand-row strong{font-size: 17px}
.brand-row small{color:var(--muted);font-size: 12px;margin-top:4px;letter-spacing:.04em}
.login-card h2{font-size: 30px;margin:0 0 8px;letter-spacing:-.02em}
.login-card>p{color:var(--muted);margin-bottom:24px}
.login-card label{display:block;font-size: 15px;font-weight:650;margin:18px 0 8px;color:var(--ink-2)}
.login-card input{
  height:50px;width:100%;border:1.5px solid var(--line);border-radius:13px;padding:0 14px;
  background:rgba(246,249,253,.9);transition:all var(--t-fast);outline:none;
}
.login-card input:focus{border-color:var(--primary-400);background:#fff;box-shadow:0 0 0 4px var(--primary-soft)}
.login-card button{
  width:100%;height:52px;border-radius:14px;background:linear-gradient(135deg,var(--primary-400),var(--primary));
  color:#fff;font-weight:700;font-size: 17px;margin-top:26px;cursor:pointer;
  box-shadow:var(--shadow-primary);transition:all var(--t-fast);
}
.login-card button:hover:not(:disabled){filter:brightness(1.05);transform:translateY(-1px)}
.login-card button:disabled{opacity:.65;cursor:not-allowed}
.demo{display:block;text-align:center;color:var(--muted-2);margin-top:16px;font-size: 13px;line-height:1.6}
.error{color:var(--danger);font-size: 14px;margin-top:12px;padding:9px 12px;background:var(--danger-soft);border-radius:9px}

@keyframes fadeUp{from{opacity:0;transform:translateY(12px)}to{opacity:1;transform:none}}

@media(max-width:800px){
  .login-page{justify-content:center;background-position:22% center;padding:24px 0}
  .form-side{width:100%;padding:0 20px}
  .login-card{padding:28px 24px}
  .brand-row{margin-bottom:24px}
}
</style>
