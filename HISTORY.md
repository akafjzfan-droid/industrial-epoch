# 开发历程与测试记录

[English](#english) · [返回首页](README.md) · [下载与校验](downloads/SHA256SUMS.txt)

## 从电网到铁垣

| 日期 | 里程碑 | 玩家能做什么 |
| --- | --- | --- |
| 2026-10-14 | 0.5 测试版 | 划分供电区域、调整线路上限、管理储能和黑启动。 |
| 2026-11-01 | 0.70 战役 | 在铁垣的三个基地间共享研究，支付出发物资并保留各自进度。 |
| 2026-11-21 | 0.71.9–0.71.11 | 从早期冶炼走到电机、工业泵和重钻。普通自定义地图可直接建造标准工业设备。 |
| 2026-11-22 | 0.74.0–0.75.1-art05 | 六条单位路线覆盖 T1–T5，第二、三关各自采用 414×414 的自然地貌，铜、铅、煤、铁矿脉重新布置。 |
| 2026-12-01 | 0.75.2-art06 | 新建首关移除钛矿，细化普通水管和支管接头。 |
| 2026-12-14 | 源码同步 | 统一源码、地图、资源、离线构建与桌面发布包。 |

## 哪些内容测试过

| 受测版本 | 条件 | 观察到的结果 |
| --- | --- | --- |
| **0.75.2-art06** | 两个独立目录从源码构建，对照原桌面包 | 207 个 Java 源文件编出 450 个类。全部 485 个资源和 450 个类逐条目一致，按发行格式打包后整个 JAR 一致。 |
| **0.75.2-art06** | 隔离桌面客户端，中文与英文，载入注册的铁垣首关 | 两次均读到 414×414 地图，核心在 (185,276)，钛矿覆盖 0 格，并打开各自语言的铁垣科技树。 |
| **0.75.2-art06** | 旧基地副本中的四台泵，固定镜头检查三道接缝 | 普通管端面从 22 收至 16 源像素。该视角下，三道接缝上下取样的平均明暗差均为 0。 |
| 0.75.2-art05 | 在新地图和旧基地副本间分别读图 | 新首关移除 3,799 格钛矿。同一旧基地在升级后仍读回 3,799 格。 |
| 0.75.1 | 隔离引擎从前一关支付出发物资，进入第二、三关 | 原有指引位置试采铜、铅、煤、铁、黏土和砂，均收到实物。 |
| 0.74.0 | 战役外固定供电，三座工厂各执行两种生产方案 | 六条路线各消耗有限物料，分别产出一台 T5。货车改装途中读档后保留 17 件煤。 |
| 0.71.9 | 一小时运行、保存再载入与本机主客端专项 | 累计 216,000 逻辑刻。另一次主客端测试中，重连后仅新增一台已付费工业电机。 |

本版尚待完整新档连续通关、真人难度体验、远程多人和 Android 验证。旧版本专项记录只覆盖表中的场景。

<a id="english"></a>

## English

[Back to the overview](README.en.md) · [Checksums](downloads/SHA256SUMS.txt)

| Date | Milestone |
| --- | --- |
| 2026-10-14 | **0.5 test** introduced grid islands, transfer limits, storage and black starts. |
| 2026-11-01 | **0.70** connected three Ironwall bases through shared research and supply-funded launches. |
| 2026-11-21 | **0.71.9–0.71.11** extended production to motors, pumps and heavy drills, and opened standard industrial equipment to custom games. |
| 2026-11-22 | **0.74.0–0.75.1-art05** added six T1–T5 unit lines, distinct 414×414 terrain for the last two sectors and revised ore deposits. |
| 2026-12-01 | **0.75.2-art06** removed titanium from new starting bases and introduced slimmer conduits and branch fittings. |
| 2026-12-14 | The source tree, maps, assets and offline build were synchronized with the desktop download. |

### Verification by version

| Build | Test and observation |
| --- | --- |
| **0.75.2-art06** | Two separate source builds. The 207 Java sources yielded 450 class files. All classes and all 485 resources matched the desktop archive, as did the final packaged bytes. |
| **0.75.2-art06** | Isolated desktop runs in Chinese and English loaded a 414×414 Ironwall starting sector with its core at (185,276) and zero titanium tiles. Both opened the Ironwall research tree. |
| **0.75.2-art06** | In a saved four-pump layout, conduit ends narrowed from 22 to 16 source pixels. The sampled mean brightness difference across each of three seams was zero at the tested camera position. |
| 0.75.2-art05 | Removing 3,799 titanium tiles from the new starting map preserved all 3,799 in an existing base loaded from a save copy. |
| 0.75.1 | An isolated engine paid for launches into sectors two and three. Drills produced copper, lead, coal, iron, clay and sand at the marked sites. |
| 0.74.0 | With finite inputs and a test power supply outside the campaign, each of the six lines produced one T5 unit. A truck retained 17 coal across a mid-upgrade save and reload. |
| 0.71.9 | An hour-long run covered 216,000 ticks. A separate local host/client reconnect test completed one prepaid industrial motor order exactly once. |

The current build still needs a continuous three-sector playthrough from a fresh save, human difficulty feedback, remote multiplayer and Android testing. Earlier results apply to the indicated builds and scenarios.

## 复建环境 / Reproduction

- Mindustry desktop 160.8 · `desktop.jar` SHA256 `a63b4fcfb2c2dc537f77cd08af517b3478ec94ae7a5160b3993f09264a1d1b7f`
- Eclipse Temurin 17.0.20.1 · Python 3.10.11 · zlib 1.2.13
- [Build.java](tools/Build.java) · [Release packaging](tools/package_release.py)
- [industrial-epoch-0.75.2-art06.jar](downloads/industrial-epoch-0.75.2-art06.jar) · SHA256 `27d13d2386687a41f236e0b851d39c047c4958394974d990a60931f6b8deb5d1`
