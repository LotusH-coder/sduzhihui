<script setup lang="ts">
import { ref } from 'vue'; import { useUserStore } from '../../stores/user'
const studentNo=ref('2024000000'), password=ref('Sdu@2026'), loading=ref(false), error=ref(''); const store=useUserStore()
async function submit(){ try{loading.value=true;error.value='';await store.login(studentNo.value,password.value);uni.reLaunch({url:'/pages/dashboard/index'})}catch(e){error.value=e instanceof Error?e.message:'登录失败'}finally{loading.value=false}}
</script>
<template><view class="login-page"><view class="visual"><view class="orb one"></view><view class="orb two"></view><view class="visual-copy"><text class="eyebrow light">SDU PERSONAL SPACE</text><h1>把大学里的重要信息，<br/>放进一个清晰的空间。</h1><p>课程、实验、学分、综测与资料，在这里形成真正属于你的校园信息中枢。</p><view class="chips"><text>信息聚合</text><text>进度管理</text><text>AI 辅助</text></view></view></view><view class="form-side"><view class="login-card"><view class="brand-row"><view class="seal">S</view><view><strong>山大个人信息助手</strong><small>SDU Personal Assistant</small></view></view><h2>欢迎回来</h2><p>使用学号登录你的个人空间</p><label>学号</label><input v-model="studentNo" placeholder="请输入学号"/><label>密码</label><input v-model="password" password placeholder="请输入密码"/><view v-if="error" class="error">{{error}}</view><button :disabled="loading" @click="submit">{{loading?'登录中…':'进入个人空间'}}</button><small class="demo">开发账号已预填（学生）。学院审核演示账号：8888000000 / Sdu@2026。正式环境将关闭此提示。</small></view></view></view></template>
<style scoped lang="scss">
.login-page{min-height:100vh;display:grid;grid-template-columns:1.15fr .85fr;background:#fff}

/* —— 左侧视觉区 —— */
.visual{
  position:relative;overflow:hidden;
  background:linear-gradient(150deg,#082152 0%,#0f2f68 45%,#1769e0 100%);
  display:flex;align-items:center;padding:8vw;color:#fff;
}
.visual:after{
  content:'';position:absolute;inset:0;
  background-image:linear-gradient(rgba(255,255,255,.045) 1px,transparent 1px),linear-gradient(90deg,rgba(255,255,255,.045) 1px,transparent 1px);
  background-size:46px 46px;mask-image:radial-gradient(120% 100% at 30% 40%,#000 30%,transparent 75%);
}
.visual-copy{position:relative;z-index:2;max-width:660px;animation:fadeUp .6s var(--ease) both}
.light{color:#acd0ff !important}
.visual h1{font-size:clamp(36px,4.1vw,62px);line-height:1.18;margin:18px 0 24px;letter-spacing:-.04em;font-weight:800}
.visual p{max-width:570px;line-height:1.95;color:#d6e7ff;font-size: 17px}
.chips{display:flex;gap:10px;margin-top:32px;flex-wrap:wrap}
.chips text{padding:8px 14px;border:1px solid rgba(255,255,255,.22);border-radius:999px;font-size: 14px;background:rgba(255,255,255,.06);backdrop-filter:blur(4px)}
.orb{position:absolute;border-radius:50%;filter:blur(2px)}
.one{width:420px;height:420px;right:-150px;top:-110px;background:radial-gradient(circle,rgba(120,180,255,.5),transparent 65%)}
.two{width:240px;height:240px;left:-80px;bottom:-60px;background:radial-gradient(circle,rgba(123,82,217,.45),transparent 65%)}

/* —— 右侧表单 —— */
.form-side{display:grid;place-items:center;padding:40px;background:radial-gradient(600px 400px at 80% 110%,rgba(23,105,224,.05),transparent 60%)}
.login-card{width:min(396px,100%);animation:fadeUp .55s var(--ease) both}
.brand-row{display:flex;align-items:center;gap:12px;margin-bottom:48px}
.seal{display:grid;place-items:center;width:46px;height:46px;border-radius:15px;background:linear-gradient(145deg,#1769e0,#4d9aff);color:#fff;font-size: 22px;font-weight:900;box-shadow:0 10px 22px rgba(23,105,224,.35)}
.brand-row strong,.brand-row small{display:block}
.brand-row strong{font-size: 17px}
.brand-row small{color:var(--muted);font-size: 12px;margin-top:4px;letter-spacing:.04em}
.login-card h2{font-size: 30px;margin:0 0 8px;letter-spacing:-.02em}
.login-card>p{color:var(--muted);margin-bottom:28px}
.login-card label{display:block;font-size: 15px;font-weight:650;margin:18px 0 8px;color:var(--ink-2)}
.login-card input{
  height:50px;width:100%;border:1.5px solid var(--line);border-radius:13px;padding:0 14px;
  background:var(--surface-2);transition:all var(--t-fast);outline:none;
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
  .login-page{grid-template-columns:1fr}
  .visual{min-height:230px;padding:40px 24px}
  .visual h1{font-size: 30px}
  .visual p{display:none}
  .chips{margin-top:18px}
  .form-side{padding:28px 22px}
  .brand-row{margin-bottom:28px}
}
</style>
