# 星铁模块存档：vovotool-star-rail

LSPosed 模块，给星铁国服 `com.miHoYo.hkrpg` 4.7.0 提供键鼠输入与指针捕获。以下 APK 为历史存档，`dist/` 是构建输出目录，`release/star-rail/` 只放存档副本。

## 存档列表

| 文件 | 版本 | versionCode | 大小 | SHA-256 |
| --- | --- | --- | --- | --- |
| `vovotool-star-rail-1.1.0-20261128.apk` | 1.1.0 | 130 | 426535 | `84db398cd15dddd632a0abee870b0ced7407d14720c1e830e58c5f4363ce98f4` |
| `vovotool-star-rail-1.3.4-20261128.apk` | 1.3.4 | 154 | 426535 | `901ff28f8e2015618a7dabe9251202e2afccb8fab491876f3e263147237d4613` |
| `vovotool-star-rail-1.3.6-20261128.apk` | 1.3.6 | 158 | 426535 | `dcbd1008559e80574a3133c38c4489aee79f44f21950c8005113f90f8bd7f607` |
| vovotool-star-rail-1.4.0-20261128.apk | 1.4.0 | 210 | 426535 | `5d197b6783f86f6351d79fc44f2d37b1b6aaabd8081fe6402f33254daea362a1` |

三份存档的 versionCode 依次递增，可以直接用较新的包覆盖安装；回退到更旧版本需要先卸载（会丢失 LSPosed 里的模块作用域配置，需重新勾选星铁）。

## APK 信息

- 包名：`com.qi.vovotool.starrail`
- minSdk 26 / targetSdk 35，arm64-v8a（含 `libvovo_starrail_mode.so`）
- 签名：`CN=vovotool Star Rail Development`（keystore `signing/star-rail.keystore`）
- 签名证书 SHA-256：`d7cf1648706afc112e46ba266a7e3d2a134c39f4019ff304347fbd18132037b2`
- 三份存档均通过 `apksigner verify`（v2/v3）和 `zipalign -c -P 16 4`

安装：

```powershell
adb install -r release/star-rail/vovotool-star-rail-1.3.6-20261128.apk
```

LSPosed 作用域选择「崩坏：星穹铁道」，安装/更新后完全退出并重新启动星铁。

## 1.4.0（当前存档）行为

在 1.3.6 基础上加了两处「大世界点击漂移」缓解：

- 每次指针捕获重新开始（关闭界面、松开 Alt、从战斗/切后台回来）时，隐藏光标重置到屏幕中心，避免回到大世界后指针留在 HUD 按钮上；
- 大世界内的 HUD 区域点击拦截：隐藏光标落在右上快捷图标、左上小地图/任务、右侧角色列、底部技能/操作栏时，该次点击直接丢弃（不普攻、不切页面），避免误触。代价是这类点击被吞掉；彻底消除点击漂移仍涉及星铁自身的鼠标输入。

## 1.3.6 行为

- 冷启动强制手柄（控制器）模式，无需连接手柄（静态 bool `libil2cpp + 0x1b7be150`，带 getter/setter 代码指纹校验）。
- 大世界：进入后第一次键盘/手柄输入才启用 Android 指针捕获，鼠标控制镜头不受屏幕边缘限制。
- 战斗（`GamePhaseManager + 0x10` 当前阶段对象为 `BattleGamePhase`）：自动释放指针，鼠标事件原生交还游戏，普攻/技能/选目标正常；回到 `AdventurePhase` 自动恢复捕获。
- 地图按页面控制器类名（`UIManager + 0x70` 对象的 `+0x10` 字符串）区分：
  - 导航地图 `SwitchAreaPage`：原生鼠标拖动/点击；滚轮翻译成点按底部 −/＋ 按钮缩放（`x=0.475W`/`0.292W, y=0.92H`）。
  - 星轨航图 `WorldMapPage`：鼠标改写为触摸（拖动/点击可用）；缩放用两根手指在屏幕上捏合（游戏原生捏合同样会误触星球，滚轮透传不映射）。
- 角色界面 `AvatarMainPage`：原生鼠标（顶部角色选择栏可拖动、滚轮缩放、点击正常）。**模型会跟随光标位置旋转**（悬停也会转，触摸拖动顶栏同样会转），属于游戏原生行为，本版未处理。
- 其它全屏界面（背包 `InventoryPage`、手机菜单 `MobilePhonePage`）：自动释放指针；鼠标移动/悬停不传给游戏（不转模型）；左键点击/拖拽改写为触摸点按/拖拽；右键忽略；滚轮透传；顶部约 10% 高度的角色栏拖动在松开位置补一次点按。
- 登录/开屏阶段不捕获，鼠标可正常点「点击进入」；`F8` 是捕获总开关。
- 页面状态/阶段校验失败时自动停用捕获（`world state unavailable`），不会盲读内存。

## 1.3.4 行为

与 1.3.6 的唯一区别：角色界面 `AvatarMainPage` 仍走触摸改写（模型不会跟光标旋转，但顶部角色栏拖动只能“松开时切换”，且滚轮缩放时角色仍会转向光标）。

## 1.1.0 行为

与 1.3.6 的区别：战斗界面仍把鼠标改写成触摸（会只切换普攻/技能）；地图统一按触摸改写（导航地图滚轮不缩放、星轨航图无鼠标拖动）；角色界面为触摸改写。

## 已知限制

- 大世界内长时间转视角后，点击位置会随隐藏的虚拟光标漂移，可能误点世界界面按钮。星铁不认 `AXIS_RELATIVE` 相对轴、视角严格按光标位置增量积分，无法在不动光标的前提下固定点击位置；彻底解耦需要 hook 游戏内部视角/鼠标输入（见 `docs/star-rail-input.md` 的 1.1.0 实验结论与「未解决」）。
- 角色界面模型跟随鼠标光标旋转（原生行为，1.3.6 起接受）。
- 星轨航图双指捏合可能误触星球（游戏原生行为）；缩放需用双指捏合。
- 强制手柄模式后，HUD 按键提示需要真实手柄输入一次才会出现（历史问题）。

## 构建来源

源码在 `app/src/starRail/`，构建脚本 `tools/build_star_rail.py`：

```powershell
python tools/build_star_rail.py --sdk E:/Android/sdk --jdk 'E:/Android/Android Studio/jbr'
```

架构与实现细节见 `docs/star-rail-input.md`。




