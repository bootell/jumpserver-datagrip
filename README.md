# JumpServer Database Auth for DataGrip

在 DataGrip 中使用个人 API Key 连接 JumpServer 授权的 MySQL 数据库。每次建立连接时自动获取临时凭据，无需打开网页复制账号密码。

插件跟随 DataGrip 的界面语言自动切换。中文界面显示简体中文，其他语言显示英文，无需单独设置。

## 环境要求

- DataGrip 2026.3.1 及以上，JumpServer 3.10 系列。
- 已申请个人 API Access Key，并获得对应数据库和账号的访问权限。
- 使用 DataGrip 官方 MySQL 驱动，支持 Aurora MySQL 识别；暂不支持 AWS Wrapper 驱动。

DataGrip 2026.2.6 至 2026.3 用户请使用 [插件 v0.0.1](https://github.com/bootell/jumpserver-datagrip/releases/tag/v0.0.1)。

## 安装

1. 在 GitHub **Releases** 页面下载插件 ZIP，或自行构建。
2. 打开 `设置 → 插件 → 齿轮菜单 → 从磁盘安装插件`，选择 ZIP。
3. 重启 DataGrip。

## 使用

1. 打开 `设置 → 工具 → JumpServer`，填写服务器 HTTPS 地址、Access Key ID 和 Secret，验证连接后保存。
2. 在 `帮助 → 查找操作…` 中搜索 **从 JumpServer 添加连接**（英文界面为 **Add Connection from JumpServer**）。
3. 搜索数据库资产，选择授权账号，点击 **创建连接**。
4. 在 DataGrip 数据源窗口中点击 **测试连接**，确认后保存。

后续直接点击该数据源即可连接，插件会自动申请新的临时凭据。API Secret 保存在 IDE 密码库中；同一服务器和 Key ID 下，Secret 留空可保留原值。

## 连接设置

- 默认名称为 `资产名@数据库用户名`，数据库来自 JumpServer 资产配置。
- 在原生 **数据库** 字段修改目标库，在 **架构** 页选择需要显示的库。
- 新建连接默认不勾选只读，启用 30 秒保持连接查询；可在 **选项** 页自行调整。
- 已有连接的手动配置不会被默认值覆盖。

## 本地构建

需要 Java 25，Gradle 会自动下载编译所需的 DataGrip SDK。

```sh
./gradlew test buildPlugin
```

安装包位于 `build/distributions/`。使用本地 SDK 时可添加 `-PlocalIdePath=/path/to/DataGrip.app`。

## 自动构建与发布

仅推送 `v主版本.次版本.修订号` 格式的标签时，GitHub Actions 才会构建插件并将安装包上传到 GitHub Releases。标签应与 `build.gradle.kts` 中的版本一致。

例如，项目版本为 `0.0.3` 时，提交并推送代码后执行以下命令发布。

```sh
git tag v0.0.3
git push origin v0.0.3
```

## 许可证

[MIT License](LICENSE)。第三方依赖 Gson、Error Prone（Google）和 Gradle Wrapper（Gradle）使用 [Apache-2.0](src/main/resources/META-INF/licenses/Apache-2.0.txt) 许可。
