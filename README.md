# 客户经理助手（Android 原生 Kotlin + 高德地图版）

支持**零本地环境（无需安装 Android Studio 和 Java）**，直接通过 **GitHub Actions** 云端一键生成签名证书、拿到 SHA1 并打包可安装 `.apk`。

## 零本地环境：纯 GitHub 云端出包 4 步走

### 第 1 步：把代码上传到你的 GitHub 仓库
- 新建一个 GitHub 仓库（**建议选 Private 私有仓库**），把本压缩包解压后的所有文件（注意包含隐藏目录 `.github/`）上传到仓库根目录。

### 第 2 步：在 GitHub 一键生成固定证书与 SHA1（只跑一次）
1. 打开仓库顶部的 **Actions** 菜单，左侧点击 **`1. 生成固定签名证书与SHA1（仅需运行一次）`**。
2. 点右侧 **`Run workflow`**，输入一个证书密码（或直接用默认密码），点绿色按钮运行，约 20 秒完成。
3. 点进刚跑完的任务，页面上会直接显示一串 **`SHA1`**——把它复制下来，填进高德开放平台的 **「发布版安全码SHA1」** 和 **「调试版安全码SHA1」**，提交拿到 **32 位高德 Key**。
4. 同时在任务页面最底部下载 **`keystore-bundle`**，解压打开里面的 `keystore_base64.txt` 并全选复制。

### 第 3 步：把 Key 和证书填进 GitHub Secrets
打开仓库 **`Settings` → 左侧 `Secrets and variables` → `Actions` → `New repository secret`**，依次添加 4 个密钥：
- `AMAP_API_KEY`：粘贴高德开放平台生成的 32 位 Key
- `KEYSTORE_BASE64`：粘贴 `keystore_base64.txt` 里的全部内容
- `KEYSTORE_PASSWORD`：填第 2 步用的证书密码（默认 `cmassistant2026`）
- `KEY_ALIAS`：填 `amkey`

### 第 4 步：一键打包并下载 APK 安装到手机
1. 回到 **Actions** 菜单，左侧点击 **`2. 构建安卓安装包 (APK)`** → 右侧 **`Run workflow`**。
2. 等待约 3–5 分钟构建完成后，点进任务页面底部下载 **`CustomerManagerAssistant-APK`**，解压得到 `CustomerManagerAssistant.apk` 发到安卓手机安装即可。
3. 打开 App 点右上角 **「导入Excel」**，选择你的 `客户信息模板.xlsx` 即可开始使用！
