# DPN-Android 🚀

基于 Xray 的 Android 客户端，提供现代化界面、配置管理、诊断工具与安全分享能力。

## 功能 ✨
- 通过 `libv2ray.aar` 集成 Xray 内核
- 快速延迟测试并进行精确复测
- 自动连接最低延迟节点
- 配置分组与排序
- 配置可选备注（在延迟下方显示）
- QR/P2P 分享
- 基于 `dpns` 的 `.dpnv` 安全导入导出
- IPv6、MTU、DNS 设置
- geo 资源管理
- Android TV 支持
- EN/FA/ZH 三语界面

## 构建 📦
1. 将 `libv2ray.aar` 放入 `app/libs/`。
2. 可选放入 `libv2ray-sources.jar`。
3. 在项目根目录创建 `secrets.properties`：

```properties
UPDATE_URL=
DPNS_PATTERN=private_secret_pattern
```

4. 构建 debug：

```bash
./gradlew :app:assembleDebug
```

输出目录：
- `app/build/outputs/apk/debug/`

## 安全 🔐
- `DPNS_PATTERN` 已外置，不应提交到仓库。
- 请勿公开 token、密钥与 `secrets.properties`。

## 致谢与来源 📚
第三方内核与组件来源见 `NOTICE.md`。
