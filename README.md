<img src="app/src/starRail/res/drawable-nodpi/silverwolf_icon.webp" alt="狼尊的手套应用图标" width="96" />

# Silverwolf‘s Glove 狼尊的手套

为《崩坏：星穹铁道》安卓国服提供 PC（手柄）界面和键鼠操作的 LSPosed 模块。当前适配客户端 `com.miHoYo.hkrpg` 4.7.0，运行环境为 Android 8.0 及以上、ARM64。

## 安装

1. 安装 `silverwolf-glove` APK。
2. 在 LSPosed 中启用「狼尊的手套」，作用域勾选「崩坏：星穹铁道」。
3. 完全退出并重新启动星穹铁道。

应用首页可查看客户端版本、启动游戏，以及开关 PC 界面与键鼠适配。切换后请完全退出并重新启动游戏。

## 操作

- 进入大世界时自动捕获光标，鼠标控制镜头，左键普攻，右键冲刺。
- 按住左 `Alt` 可临时释放光标并点击 HUD，松开后恢复捕获。
- 打开菜单或进入对话时自动释放，回到大世界后恢复捕获。对话中单击推进或选择，按住左键拖动可转视角。

## 已知问题

1. 在角色界面点击或拖动时，角色模型会朝光标所在方向转动。
2. `0.0.2` 的货币战争段位结算页仍可能重新捕获光标。`0.0.3` 已补充该页判定，待实机复测。

## 构建

在 Windows 上准备 Python 3.11 或更新版本、JDK、Android SDK（平台 `android-36`、Build Tools `35.0.0` 和 NDK），以及构建脚本校验的 `app/libs/api-82.jar`。

```powershell
python tools/build_star_rail.py --sdk 'X:/Android/sdk' --jdk 'X:/Android/Android Studio/jbr'
```

产物为 `dist/silverwolf-glove-<版本>.apk`。

项目采用 [GNU GPL v3](LICENSE) 许可证。模块加载与 Native Hook API 由 [LSPosed](https://github.com/LSPosed/LSPosed) 提供。
