// 登录组件已抽到共享包，统一维护于 shared/frontend/IdentityLogin.jsx。
// 此处 re-export 保持 App.jsx 的 import 路径不变。
export { default, getToken, LoginPrompt, platformApiBase, useIdentitySession, IdentityLoginPage, IdentityLoginLoading } from './shared/IdentityLogin'
