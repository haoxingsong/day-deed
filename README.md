# 当行（DangHang）

> 当日事，当日行。

「当行」是一款完全离线、无需账号的 Windows 桌面应用：制定每日任务 → 每天打勾 → 零点自动翻篇 → 回看历史 → 按时间段统计。所有数据只保存在本机。

## 技术栈

| 项 | 选择 |
| --- | --- |
| 语言 | Java 17（`maven.compiler.release=17`） |
| 界面 | JavaFX 17 LTS，纯 Java 构建界面 + JavaFX CSS 双主题 |
| 构建 | Maven（`javafx-maven-plugin` 运行，`jpackage` 打包） |
| 序列化 | Jackson（含 `JavaTimeModule`，`LocalDate`/`LocalDateTime`） |
| 图表 | JavaFX Charts + Canvas 自绘（年度热力图） |
| 测试 | JUnit 5 |

## 开发与运行

需要 JDK 17。项目使用 Maven：

```bat
mvn clean javafx:run
```

运行单元测试：

```bat
mvn test
```

## 打包（Windows）

前置要求：JDK 17（含 `jpackage`）、Maven，以及用于生成 MSI 的 **WiX Toolset v3**（把 `candle.exe`、`light.exe` 所在目录加入 `PATH`）。

先构建主 jar 与全部运行时依赖：

```bat
mvn clean package
if exist dist\input rmdir /s /q dist\input
mkdir dist\input
copy target\danghang.jar dist\input\
copy target\lib\*.jar dist\input\
```

生成便携版（自带 JRE，解压即用）：

```bat
jpackage --type app-image --name 当行 --app-version 1.2.1 --input dist\input ^
  --main-jar danghang.jar --main-class com.danghang.Main --dest dist\app ^
  --icon src\main\resources\icons\app.ico --java-options "-Dfile.encoding=UTF-8"
```

生成 MSI 安装包（当前用户安装，无需管理员）：

```bat
jpackage --type msi --name 当行 --app-version 1.2.1 --input dist\input ^
  --main-jar danghang.jar --main-class com.danghang.Main --dest dist ^
  --icon src\main\resources\icons\app.ico --vendor 当行 ^
  --description "当日事，当日行" --win-per-user-install --win-shortcut ^
  --win-menu --win-menu-group 当行 --win-dir-chooser ^
  --java-options "-Dfile.encoding=UTF-8"
```

产物位于 `dist\当行-1.2.1.msi`，自带 JRE，目标机器无需安装 Java。

## 自动更新

应用启动 3 秒后会静默查询 GitHub 的 latest release（`haoxingsong/day-deed`）；发现更高版本时弹窗提示，可选择「立即更新」下载并安装。

发布新版本时请确保：

1. tag 使用 `vX.Y.Z`，并发布为正式 Release（不要勾选 prerelease）；
2. Release 附件包含 `DangHang-X.Y.Z.msi`（ASCII 文件名，避免中文名被截断）；
3. 下载优先走 GitHub API 资产接口（`api.github.com`），失败时回退到 Release 下载地址；支持断点续传与自动重试；
4. 安装包下载后应用会校验文件大小、`digest`（若 GitHub 提供）与 MSI 文件头，校验失败自动取消；
5. 更新时会等待旧进程退出，再以 `msiexec /passive` 覆盖安装并自动重启。

用户可在「设置 → 关于」关闭自动检查，也可随时手动「检查更新」。

> 自动更新从 **v1.2.1** 起生效。v1.1.0 及更早版本不包含更新模块，需要手动安装一次 v1.2.1，之后的新版本才能应用内升级。

## 数据位置

| 内容 | 路径 |
| --- | --- |
| 主数据 | `%USERPROFILE%\.danghang\danghang.json` |
| 每日备份 | `%USERPROFILE%\.danghang\backups\`（保留最近 7 份） |
| 日志 | `%USERPROFILE%\.danghang\logs\app.log` |
| 单实例锁 | `%USERPROFILE%\.danghang\app.lock` |

写入采用「临时文件 + 原子重命名」，避免断电或崩溃造成数据损坏。

## 统计口径

- 某任务「应完成天数」＝所选区间内该任务已创建且未归档的日期数（创建当天计入，归档当天起不计入，未来日期不计入）。
- 完成率＝实际完成天数 ÷ 应完成天数；应完成天数为 0 时显示「—」。
- 连续打卡：从今天（今天已全部完成时）或昨天起向前，连续「全部应做任务均完成」的天数；今天尚未过完不算断签。

## 目录结构

```
src/main/java/com/danghang/
├── Main.java              启动入口（非 Application 子类，便于 jpackage）
├── model/                 数据模型（不可变 record 为主）
├── store/                 持久化、备份、单实例锁、导入校验
├── service/               跨天结算、统计、连续打卡、时间源
└── ui/                    应用外壳、主题、各页面与自绘组件
src/main/resources/
├── css/                   浅色 / 深色两套完整主题
├── audio/                 完成音效
└── icons/                 应用图标
docs/acceptance.md         验收自测记录
```

## 说明

历史记录不可变：编辑任务名称/颜色只影响当前与未来，已落盘的历史 `DayRecord` 保留当时的名称与颜色快照；归档只在「今日」消失，历史与统计原样保留，可随时恢复。

## 许可

许可证待项目所有者决定（暂未附 LICENSE）。
