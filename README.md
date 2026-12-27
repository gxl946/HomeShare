# 桌面长按分享（HomeShare）

**仅适配 Redmi K80 Pro（miro）+ 澎湃 4（Android 17）。其他机型未适配。**

让澎湃 4 支持长按桌面图标分享安装包，已在 K80 Pro 测试。

在桌面长按任意应用图标，菜单顶栏会多出一个分享图标；点击后弹出系统分享面板，可把该应用的安装包（APK，带拆分包的应用会自动打包为 .apks）发送给其他应用。

## 使用

1. 安装 APK，在 LSPosed 中启用「桌面长按分享」
2. 勾选作用域：系统框架、桌面
3. 重启手机
4. 在桌面长按任意应用图标，点击菜单顶栏的分享图标，选择分享目标

## 说明

- 只在 Redmi K80 Pro（miro）+ 澎湃 4（Android 17）上实机验证
- 仅通过 LSPosed 注入，不刷机、不替换系统应用；卸载模块并重启即可恢复
- libxposed API 102：桌面侧原生指令补丁 + 系统框架拦截分享调用

## 构建

JDK 21、Android SDK Platform 37、Build Tools 37.0.0，运行 `./gradlew :app:assembleRelease`。签名配置需另行准备，未包含在仓库中。
