# PVE Monitor

Proxmox VE 服务器监控与管理的 Android 应用。

通过 PVE API 连接 Proxmox VE 主机，实时显示节点状态，列出 QEMU 虚拟机和 LXC 容器，支持虚拟机/容器的基本生命周期操作（启动、停止、关机、重启）。

## 功能特性

- **节点监控** — 实时显示 CPU 负载、内存使用、运行时间、内核版本及 PVE 版本
- **虚拟机管理** — 列出所有 QEMU 虚拟机及状态，支持启动/停止/关机/重启操作
- **容器管理** — 列出所有 LXC 容器及状态，支持同样的生命周期操作
- **节点切换** — 通过下拉菜单在 Proxmox 集群的多个节点间切换
- **登录认证** — 使用用户名/密码通过 Proxmox VE API 进行身份验证

## 截图

| 登录 | 首页 | 虚拟机 | 容器 |
|------|------|--------|------|
| 登录界面 | 节点状态 | 虚拟机列表 | 容器列表 |

## 技术栈

- **开发语言：** Java 8
- **最低版本：** Android 8.0（SDK 26）
- **目标版本：** SDK 33
- **编译版本：** SDK 34
- **构建工具：** Gradle 8.2, AGP 4.0+
- **架构：** Activity + Fragment + BottomNavigationView
- **网络请求：** HttpURLConnection + org.json（自实现 PVE API 客户端）

## 项目结构

```
app/src/main/java/com/xsoft/
├── pve/                            # Proxmox VE API 客户端
│   ├── PveClient.java
│   └── Result.java
└── virtualmonitor/
    ├── MainActivity.java               # 登录界面
    ├── HomeActivity.java               # 主界面（底部导航：首页/虚拟机/容器）
    ├── vmDetailsActivity.java          # 虚拟机详情
    ├── ContainerDetailsActivity.java   # 容器详情
    ├── Constants.java                  # 常量定义
    ├── ObjectWrapperForBinder.java     # Binder IPC，用于跨 Activity 传递 PveClient
    ├── adapters/
    │   ├── VMAdapter.java              # 虚拟机列表适配器
    │   └── ContainerAdapter.java       # 容器列表适配器
    ├── fragments/
    │   ├── HomeFragment.java           # 节点状态轮询（3秒间隔）
    │   ├── VMSFragment.java            # QEMU 虚拟机列表
    │   └── ContainersFragment.java     # LXC 容器列表
    ├── models/
    │   ├── VM.java                     # 虚拟机数据模型
    │   ├── Container.java              # 容器数据模型
    │   └── LoginValidationResult.java  # 登录验证结果
    └── workers/
        └── LoginWorker.java            # 后台登录验证
```

## 构建说明

```bash
# 构建 Debug APK
./gradlew assembleDebug

# 构建 Release APK（需要 key.properties）
./gradlew assembleRelease

# 运行测试
./gradlew test
```

### Release 签名配置

在项目根目录创建 `key.properties` 文件：

```properties
storeFile=密钥库文件路径.jks
storePassword=密钥库密码
keyAlias=密钥别名
keyPassword=密钥密码
```

## 环境要求

- Proxmox VE 6.x / 7.x / 8.x
- Android 8.0 及以上设备
- 能访问 Proxmox VE API 的网络环境（默认端口 8006）

## 许可证

[Apache License 2.0](LICENSE)

Copyright 2025 xsoft
